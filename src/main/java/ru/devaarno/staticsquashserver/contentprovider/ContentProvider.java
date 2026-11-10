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
import io.helidon.webserver.http.ServerRequest;
import io.helidon.webserver.http.ServerResponse;
import ru.devaarno.staticsquashserver.archive.ArchiveDescriptor;
import ru.devaarno.staticsquashserver.archive.ArchiveEntryInfo;
import ru.devaarno.staticsquashserver.archive.ArchiveParser;
import ru.devaarno.staticsquashserver.archive.ArchiveParserFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

import static io.helidon.http.Status.INTERNAL_SERVER_ERROR_500;
import static io.helidon.http.Status.SERVICE_UNAVAILABLE_503;

public class ContentProvider {

    private static final Logger LOGGER = Logger.getLogger(ContentProvider.class.getName());

    private final ArchiveParser archiveParser;
    private final ArchiveDescriptor archiveDescriptor;
    private final ArrayBlockingQueue<RequestResponseTask> queue = new ArrayBlockingQueue<>(2000);
    private final AtomicBoolean stopping = new AtomicBoolean(false);
    private final AtomicReference<Thread> scanThread = new AtomicReference<>();

    public ContentProvider(final Path archivePath) {
        this.archiveParser = ArchiveParserFactory.create(archivePath);
        this.archiveDescriptor = archiveParser.initScan();
    }

    // This method works at Helidon virtual thread.
    public CompletableFuture<Boolean> fillOutput(final ServerRequest request, final ServerResponse response, final ArchiveEntryInfo archiveEntryInfo) {
        final var ret = new CompletableFuture<Boolean>();

        if (stopping.get()) {
            response.status(SERVICE_UNAVAILABLE_503);
            response.send("Service temporarily unavailable.");
            ret.complete(false);
            return ret;
        }

        try {
            if (queue.offer(new RequestResponseTask(request, response, archiveEntryInfo, ret), 1, TimeUnit.SECONDS)) {
                ensureScanStarted();
            } else {
                response.status(SERVICE_UNAVAILABLE_503);
                response.send("Service temporarily unavailable.");
                ret.complete(false);
                LOGGER.log(Level.WARNING, "Server is overloaded.");
                return ret;
            }
        } catch (final InterruptedException e) {
            LOGGER.log(Level.SEVERE, "Interrupted", e);
            response.status(SERVICE_UNAVAILABLE_503);
            response.send("Service temporarily unavailable.");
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
                } catch (final InterruptedException e) {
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
                        serve(inputStream, matching.get(0));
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

            tenured.forEach(it -> {
                // or 404 ?
                it.response().status(INTERNAL_SERVER_ERROR_500);
                it.isDone().complete(true);
                LOGGER.log(Level.SEVERE, "Unable to complete task: {0}", it);
            });

            // Drop the just-errored tasks from the plan so they are not carried over again.
            plan.removeAll(tenured);

            tenured.clear();
            tenured.addAll(plan);
        }
        LOGGER.log(Level.INFO, "Archive scan loop has been finished.");
    }

    private void serve(final InputStream inputStream, final RequestResponseTask item) {
        item.response().headers().contentLength(item.archiveEntryInfo().size());
        item.response().headers().set(HeaderNames.CONTENT_TYPE, item.archiveEntryInfo().mediaType().text());
        try {
            inputStream.transferTo(item.response().outputStream());
        } catch (final IOException e) {
            item.response().status(INTERNAL_SERVER_ERROR_500);
            LOGGER.log(Level.SEVERE, "Unable to transfer data.", e);
        }
        item.isDone().complete(true);
        LOGGER.log(Level.INFO, "Done: {0}", item.archiveEntryInfo().path());
    }

    private void serve(final InputStream inputStream, final Iterable<RequestResponseTask> items) {

        for (final var item : items) {
            item.response().headers().contentLength(item.archiveEntryInfo().size());
            item.response().headers().set(HeaderNames.CONTENT_TYPE, item.archiveEntryInfo().mediaType().text());
        }

        byte[] buffer = new byte[16 * 1024];
        int bytesRead;

        try {
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                final byte[] dataChunk = Arrays.copyOf(buffer, bytesRead);

                // Create and close the executor FOR EACH data chunk.
                // When exiting this try-block, the code STOPS and waits for all threads.
                try (final var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                    for (final var item : items) {
                        executor.submit(() -> {
                            try {
                                item.response().outputStream().write(dataChunk);
                            } catch (final IOException e) {
                                LOGGER.log(Level.SEVERE, "Write error: {0}", e.getMessage());
                                // No actions ?
                            }
                        });
                    }
                }
            }
        } catch (final IOException e) {
            for (final var item : items) {
                item.response().status(INTERNAL_SERVER_ERROR_500);
            }
            LOGGER.log(Level.SEVERE, "Unable to transfer data.", e);
        }

        for (final var item : items) {
            item.isDone().complete(true);
            LOGGER.log(Level.INFO, "Done: {0}", item.archiveEntryInfo().path());
        }
    }

    private void failAll(final Iterable<RequestResponseTask> tasks) {
        for (final var item : tasks) {
            item.response().status(INTERNAL_SERVER_ERROR_500);
            item.isDone().complete(true);
        }
    }
}
