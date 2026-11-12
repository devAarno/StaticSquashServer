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

import io.helidon.common.media.type.MediaTypes;
import io.helidon.http.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ru.devaarno.staticsquashserver.archive.ArchiveEntryInfo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.helidon.http.HeaderNames.CONTENT_TYPE;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertFalseStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNotNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;
import static ru.devaarno.staticsquashserver.Crc32.APP_JS_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.INDEX_HTML_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.REPORT_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.STYLE_CSS_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.crc32;

/**
 * Unit tests for the interaction mechanics of {@link ContentProvider#scan()},
 * {@link ContentProvider#fillOutput} and {@link ContentProvider#stop()}.
 *
 * <p>The four files exercised here are all present in the shared test archive
 * {@code /test_archives/test.zip}; their CRC32 values are the same ones asserted by
 * {@code ArchiveWebServerIntegrationTest}. All non-empty subsets of these four files
 * are enumerated to cover every batch combination.
 */
class ContentProviderTest {

    private static final String ARCHIVE_RESOURCE = "/test_archives/test.zip";

    private static final String INDEX_HTML = "index.html";
    private static final String REPORT_JSON = "data/report.json";
    private static final String STYLE_CSS = "css/style.css";
    private static final String APP_JS = "js/app.js";

    private ContentProvider provider;
    private Map<String, ArchiveEntryInfo> entries;

    @BeforeEach
    void setUp() {
        final Path archivePath = assertDoesNotThrowStep(
                () -> Path.of(Objects.requireNonNull(
                        ContentProviderTest.class.getResource(ARCHIVE_RESOURCE),
                        "test archive resource must be present"
                ).toURI()),
                "test archive URI should be resolved"
        );
        provider = new ContentProvider(archivePath);
        entries = provider.getEntries().stream()
                .collect(Collectors.toMap(ArchiveEntryInfo::path, Function.identity()));
    }

    @AfterEach
    void tearDown() {
        if (provider != null) {
            provider.stop();
        }
    }

    @Test
    void testSingleExistingFileIsServed() {
        final var response = new FakeServerResponse();
        final CompletableFuture<Boolean> future = provider.fillOutput(null, response, entry(INDEX_HTML));

        final var result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertTrueStep(result, "future should complete true for " + INDEX_HTML);
        assertEqualsStep(Status.OK_200.code(), response.status().code(), "status should be 200 for " + INDEX_HTML);
        assertEqualsStep(INDEX_HTML_CRC32, crc32(response.body()), "CRC mismatch for " + INDEX_HTML);
        assertEqualsStep(MediaTypes.TEXT_HTML.text(), contentTypeOf(response), "content type mismatch for " + INDEX_HTML);
    }

    @Test
    void testAllFourFilesServedInOneBatch() {
        final List<String> paths = List.of(INDEX_HTML, REPORT_JSON, STYLE_CSS, APP_JS);
        final var responses = requestAll(paths);

        for (int i = 0; i < paths.size(); i++) {
            final String path = paths.get(i);
            assertEqualsStep(Status.OK_200.code(), responses.get(i).status().code(), "status should be 200 for " + path);
            assertEqualsStep(expectedCrc(path), crc32(responses.get(i).body()), "CRC mismatch for " + path);
            assertEqualsStep(expectedContentType(path), contentTypeOf(responses.get(i)), "content type mismatch for " + path);
        }
    }

    @Test
    void testDuplicateRequestsToSameFileAllServed() {
        final int duplicates = 3;
        final List<FakeServerResponse> responses = new ArrayList<>();
        final List<CompletableFuture<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < duplicates; i++) {
            final var response = new FakeServerResponse();
            responses.add(response);
            futures.add(provider.fillOutput(null, response, entry(INDEX_HTML)));
        }

        for (int i = 0; i < duplicates; i++) {
            final var j = i;
            final var result = assertDoesNotThrowStep(
                    () -> futures.get(j).get(5, TimeUnit.SECONDS),
                    "future should not fail with a timeout"
            );

            assertTrueStep(result, "duplicate " + j + " future should complete true");
            assertEqualsStep(Status.OK_200.code(), responses.get(i).status().code(), "duplicate " + i + " status should be 200");
            assertEqualsStep(INDEX_HTML_CRC32, crc32(responses.get(i).body()), "duplicate " + i + " CRC mismatch");
        }
    }

    @Test
    void testNonexistentFileFailsAfterTwoPasses() {
        final var entry = new ArchiveEntryInfo("nonexistent.txt", 0, MediaTypes.TEXT_PLAIN, Instant.now());
        final var response = new FakeServerResponse();
        final CompletableFuture<Boolean> future = provider.fillOutput(null, response, entry);

        final var result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertTrueStep(result, "future should complete true on the error path");
        assertEqualsStep(Status.INTERNAL_SERVER_ERROR_500.code(), response.status().code(),
                "status should be 500 for a file absent from the archive");
    }

    @Test
    void testWorkerWakesFromParkedState() {
        final var first = new FakeServerResponse();

        var result = assertDoesNotThrowStep(
                () -> provider.fillOutput(null, first, entry(INDEX_HTML)).get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertTrueStep(result, "first request should be served");

        assertDoesNotThrowStep(() -> Thread.sleep(50), "queue.take() parking should not fail");

        final var second = new FakeServerResponse();
        result = assertDoesNotThrowStep(
                () -> provider.fillOutput(null, second, entry(REPORT_JSON)).get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );
        assertTrueStep(result, "second request should wake the parked worker and be served");
        assertEqualsStep(Status.OK_200.code(), second.status().code(), "status should be 200 for the second request");
        assertEqualsStep(REPORT_JSON_CRC32, crc32(second.body()), "CRC mismatch for the second request");
    }

    @Test
    void testStopBeforeRequestReturns503() {
        provider.stop();

        final var response = new FakeServerResponse();
        final CompletableFuture<Boolean> future = provider.fillOutput(null, response, entry(INDEX_HTML));

        final var result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertFalseStep(result, "future should complete false after stop");
        assertEqualsStep(Status.SERVICE_UNAVAILABLE_503.code(), response.status().code(),
                "status should be 503 for a request after stop");
    }

    @Test
    void testStopPreventsNewRequestsAfterWorkerStarted() {
        final var first = new FakeServerResponse();

        var result = assertDoesNotThrowStep(
                () -> provider.fillOutput(null, first, entry(INDEX_HTML)).get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertTrueStep(result, "first request should be served before stop");

        provider.stop();

        final var second = new FakeServerResponse();
        final CompletableFuture<Boolean> future = provider.fillOutput(null, second, entry(INDEX_HTML));

        result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should not fail with a timeout"
        );

        assertFalseStep(result, "future should complete false for a request after stop");
        assertEqualsStep(Status.SERVICE_UNAVAILABLE_503.code(), second.status().code(),
                "status should be 503 for a request after stop");
    }

    @Test
    void testStopFailsQueuedTasks() {
        final List<String> paths = List.of(INDEX_HTML, REPORT_JSON, STYLE_CSS, APP_JS);
        final List<FakeServerResponse> responses = new ArrayList<>();
        final List<CompletableFuture<Boolean>> futures = new ArrayList<>();
        for (final String path : paths) {
            final var response = new FakeServerResponse();
            responses.add(response);
            futures.add(provider.fillOutput(null, response, entry(path)));
        }

        provider.stop();

        for (int i = 0; i < futures.size(); i++) {
            final var j = i;
            final var result = assertDoesNotThrowStep(
                    () -> futures.get(j).get(5, TimeUnit.SECONDS),
                    "future should not fail with a timeout"
            );

            assertTrueStep(result,
                    "task " + i + " future should complete after stop");
            final int code = responses.get(i).status().code();
            assertTrueStep(code == Status.OK_200.code() || code == Status.INTERNAL_SERVER_ERROR_500.code(),
                    "task " + i + " status should be 200 (served) or 500 (failed), but was " + code);
        }
    }

    @ParameterizedTest(name = "Subset: {0}")
    @MethodSource("allNonEmptySubsets")
    void testEveryNonEmptySubsetServed(final List<String> paths) {
        final var responses = requestAll(paths);

        for (int i = 0; i < paths.size(); i++) {
            final String path = paths.get(i);
            assertEqualsStep(Status.OK_200.code(), responses.get(i).status().code(), "status should be 200 for " + path);
            assertEqualsStep(expectedCrc(path), crc32(responses.get(i).body()), "CRC mismatch for " + path);
            assertEqualsStep(expectedContentType(path), contentTypeOf(responses.get(i)), "content type mismatch for " + path);
        }
    }

    static Stream<Arguments> allNonEmptySubsets() {
        final List<String> files = List.of(INDEX_HTML, REPORT_JSON, STYLE_CSS, APP_JS);
        final int n = files.size();
        final List<List<String>> subsets = new ArrayList<>();
        for (int mask = 1; mask < (1 << n); mask++) {
            final List<String> subset = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    subset.add(files.get(i));
                }
            }
            subsets.add(subset);
        }
        return subsets.stream().map(Arguments::of);
    }

    private List<FakeServerResponse> requestAll(final List<String> paths) {
        final List<FakeServerResponse> responses = new ArrayList<>();
        final List<CompletableFuture<Boolean>> futures = new ArrayList<>();
        for (final String path : paths) {
            final var response = new FakeServerResponse();
            responses.add(response);
            futures.add(provider.fillOutput(null, response, entry(path)));
        }
        for (int i = 0; i < futures.size(); i++) {
            final var j = i;
            final var result = assertDoesNotThrowStep(
                    () -> futures.get(j).get(5, TimeUnit.SECONDS),
                    "future should not fail with a timeout"
            );
            assertTrueStep(result, "future should complete true for " + paths.get(j));
        }
        return responses;
    }

    private ArchiveEntryInfo entry(final String path) {
        final ArchiveEntryInfo info = entries.get(path);
        assertNotNullStep(info, "entry should exist in the archive for " + path);
        return info;
    }

    private static long expectedCrc(final String path) {
        return switch (path) {
            case INDEX_HTML -> INDEX_HTML_CRC32;
            case REPORT_JSON -> REPORT_JSON_CRC32;
            case STYLE_CSS -> STYLE_CSS_CRC32;
            case APP_JS -> APP_JS_CRC32;
            default -> throw new IllegalArgumentException("No expected CRC for " + path);
        };
    }

    private static String expectedContentType(final String path) {
        return switch (path) {
            case INDEX_HTML -> MediaTypes.TEXT_HTML.text();
            case REPORT_JSON -> MediaTypes.APPLICATION_JSON.text();
            case STYLE_CSS -> "text/css";
            case APP_JS -> "text/javascript";
            default -> throw new IllegalArgumentException("No expected content type for " + path);
        };
    }

    private static String contentTypeOf(final FakeServerResponse response) {
        return response.headers().first(CONTENT_TYPE).orElse("");
    }

}
