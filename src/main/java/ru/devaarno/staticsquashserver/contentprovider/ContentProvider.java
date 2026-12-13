/*
 * Static Squash Server --- a HTTP server for archived content
 *
 * Copyright (C) 2026 Parkhomenko Stanislav
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package ru.devaarno.staticsquashserver.contentprovider;

import io.helidon.http.HeaderNames;
import io.helidon.http.Status;
import io.helidon.webserver.http.ServerRequest;
import io.helidon.webserver.http.ServerResponse;
import ru.devaarno.staticsquashserver.archive.ArchiveDescriptor;
import ru.devaarno.staticsquashserver.archive.ArchiveEntryInfo;
import ru.devaarno.staticsquashserver.archive.ArchiveParser;
import ru.devaarno.staticsquashserver.archive.ArchiveParserFactory;
import ru.devaarno.staticsquashserver.server.HttpResponses;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

import static io.helidon.http.Status.INTERNAL_SERVER_ERROR_500;

public final class ContentProvider {

    private static final Logger LOGGER = Logger.getLogger(ContentProvider.class.getName());
    private static final int INTERNAL_MULTI_BUFFER = 16 * 1024;

    private final ArchiveParser archiveParser;
    private final ArchiveDescriptor archiveDescriptor;
    private final ArrayBlockingQueue<RequestResponseTask> queue = new ArrayBlockingQueue<>(2000);
    private final AtomicBoolean stopping = new AtomicBoolean(false);
    private final AtomicReference<Thread> scanThread = new AtomicReference<>();

    private final ExecutorService fanOutExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public ContentProvider(final Path archivePath) {
        this.archiveParser = ArchiveParserFactory.create(archivePath);
        this.archiveDescriptor = archiveParser.initScan();
    }

    // This method works at Helidon virtual thread.
    public CompletableFuture<Boolean> fillOutput(final ServerRequest request, final ServerResponse response, final ArchiveEntryInfo archiveEntryInfo) {
        final var ret = new CompletableFuture<Boolean>();

        if (stopping.get()) {
            HttpResponses.serviceUnavailable(response);
            ret.complete(false);
            return ret;
        }

        try {
            if (queue.offer(new RequestResponseTask(request, response, archiveEntryInfo, ret), 1, TimeUnit.SECONDS)) {
                ensureScanStarted();
            } else {
                LOGGER.log(Level.WARNING, "Server is overloaded.");
                HttpResponses.serviceUnavailable(response);
                ret.complete(false);
                return ret;
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.log(Level.SEVERE, "Interrupted while enqueueing request", e);
            HttpResponses.serviceUnavailable(response);
            ret.complete(false);
            return ret;
        }

        return ret;
    }

    /**
     * Lazily starts the single persistent scan worker exactly once. The worker never dies until
     * {@link #stop()} is called, so no restart (and hence no thread chaining) is ever needed.
     */
    private void ensureScanStarted() {
        if (scanThread.get() == null) {
            final var thread = Thread.ofPlatform().name("scan-thread").unstarted(this::scan);
            if (scanThread.compareAndSet(null, thread)) {
                LOGGER.log(Level.INFO, "Start a scan thread");
                thread.start();
            }
        }
    }

    public List<ArchiveEntryInfo> getEntries() {
        return this.archiveDescriptor.entries();
    }

    /**
     * Signals the scan loop to stop and prevents it from being restarted.
     * Pending queued tasks are failed on shutdown.
     */
    public void stop() {
        stopping.set(true);

        final var thread = scanThread.get();
        if (thread != null) {
            thread.interrupt();   // wake the worker from queue.take()
        }

        final var queued = new ArrayList<RequestResponseTask>();
        queue.drainTo(queued);
        failAll(queued);

        fanOutExecutor.close();
    }

    // This method works at a real system thread.
    private void scan() {
        LOGGER.log(Level.INFO, "Archive scan loop has been started.");

        // Local to this scan thread; never shared with HTTP threads, so no synchronization is needed.
        // Tasks not served in a pass are carried over here for one more full scan before being
        // treated as an error (2 full scans total).
        final var tenured = new HashSet<RequestResponseTask>();
        while (!stopping.get() && !Thread.currentThread().isInterrupted()) {
            final var plan = new HashSet<>(tenured);

            // move from queue to plan
            queue.drainTo(plan);

            if (plan.isEmpty()) {
                // Nothing to do: park on the queue until a task arrives or we are interrupted.
                try {
                    plan.add(queue.take());
                } catch (final InterruptedException _) {
                    Thread.currentThread().interrupt();
                    break;
                }
                queue.drainTo(plan);
            }

            LOGGER.log(Level.INFO, "The scan plan contains {0} entities.", plan.size());
            try {
                archiveParser.forEachEntry((final String name, final InputStream inputStream) -> {
                    final var matching = plan.stream()
                            .filter(item -> item.archiveEntryInfo().path().equals(name))
                            .toList();
                    if (matching.size() == 1) {
                        // Common case: stream the entry directly without buffering.
                        serve(inputStream, matching.getFirst());
                    } else if (matching.size() > 1) {
                        // Duplicate requests for the same entry share one archive stream, which can
                        // be consumed only once. Buffer it and fan out to every requester. This is a
                        // rare duplicate-request edge case; the single-request path still streams.
                        serve(inputStream, matching);
                    }
                });
            } catch (final IOException e) {
                LOGGER.log(Level.SEVERE, "Archive is corrupted", e);
                failAll(plan);

                final var queued = new ArrayList<RequestResponseTask>();
                queue.drainTo(queued);
                failAll(queued);

                tenured.clear();
                continue;
            }

            plan.removeIf(it -> it.isDone().isDone());
            tenured.retainAll(plan);

            tenured.forEach((final RequestResponseTask it) -> {
                // Entry was registered at startup but never produced by the archive scan.
                fail(it, INTERNAL_SERVER_ERROR_500);
                LOGGER.log(Level.SEVERE, "Unable to complete task: {0}", it.archiveEntryInfo().path());
            });

            // Drop the just-errored tasks from the plan so they are not carried over again.
            plan.removeAll(tenured);

            tenured.clear();
            tenured.addAll(plan);
        }
        LOGGER.log(Level.INFO, "Archive scan loop has been finished.");
    }

    private static void serve(final InputStream inputStream, final RequestResponseTask item) {
        prepareHeaders(item);
        try {
            inputStream.transferTo(item.response().outputStream());
        } catch (final IOException e) {
            logTransferFailure(item, e);
            return;
        }
        item.isDone().complete(true);
        LOGGER.log(Level.INFO, "Done: {0}", item.archiveEntryInfo().path());
    }

    private void serve(final InputStream inputStream, final Collection<RequestResponseTask> items) {

        for (final var item : items) {
            prepareHeaders(item);
        }

        final var buffer = new byte[INTERNAL_MULTI_BUFFER];
        int bytesRead;

        try {
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                final byte[] dataChunk = Arrays.copyOf(buffer, bytesRead);

                // Fan out the chunk to every requester on a shared virtual-thread executor.
                // The scan thread joins all writes of this chunk before reading the next one,
                // preserving back-pressure and per-response chunk ordering.
                CompletableFuture
                        .allOf(
                                items
                                        .stream()
                                        .map(item -> CompletableFuture.runAsync(() -> writeChunk(item, dataChunk), fanOutExecutor))
                                        .toArray(CompletableFuture[]::new)
                        )
                        .join();
            }
        } catch (final IOException e) {
            LOGGER.log(Level.SEVERE, "Unable to read archive entry.", e);
        }

        for (final var item : items) {
            if (!item.isDone().isDone()) {
                item.isDone().complete(true);
            }
            LOGGER.log(Level.INFO, "Done: {0}", item.archiveEntryInfo().path());
        }
    }

    private static void failAll(final Iterable<RequestResponseTask> tasks) {
        for (final var item : tasks) {
            fail(item, INTERNAL_SERVER_ERROR_500);
        }
    }

    private static void fail(final RequestResponseTask task, final Status status) {
        task.response().status(status);
        task.isDone().complete(true);
    }

    private static void prepareHeaders(final RequestResponseTask item) {
        item.response().headers().contentLength(item.archiveEntryInfo().size());
        item.response().headers().set(HeaderNames.CONTENT_TYPE, item.archiveEntryInfo().mediaType().text());
    }

    private static void logTransferFailure(final RequestResponseTask task, final Throwable t) {
        LOGGER.log(Level.WARNING, t, () -> "Failed to stream " + task.archiveEntryInfo().path());
        task.isDone().complete(true);
    }

    private static void writeChunk(final RequestResponseTask item, final byte[] dataChunk) {
        // NOSONAR S2095: the stream is owned by Helidon's ServerResponse and is closed
        // by the framework after the handler returns; closing it here would commit the
        // response prematurely from the scan thread.
        try {
            item.response().outputStream().write(dataChunk);
        } catch (final IOException e) {
            logTransferFailure(item, e);
        }
    }
}
