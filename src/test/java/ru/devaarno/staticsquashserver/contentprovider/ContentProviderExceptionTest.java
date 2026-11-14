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

import io.helidon.http.ServerResponseHeaders;
import io.helidon.http.Status;
import io.helidon.webserver.http.ServerResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.devaarno.staticsquashserver.archive.ArchiveEntryInfo;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertFalseStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNotNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;

/**
 * Unit tests for the exception-to-HTTP mapping of {@link ContentProvider}.
 *
 * <p>Focuses on the behaviour changed by the exception-handling refactor: a failure
 * while writing to an already-committed response must not attempt to set a status
 * (it is too late), and requests arriving after shutdown must yield {@code 503}.</p>
 */
class ContentProviderExceptionTest {

    private static final String ARCHIVE_RESOURCE = "/test_archives/test.zip";
    private static final String INDEX_HTML = "index.html";

    private ContentProvider provider;
    private Map<String, ArchiveEntryInfo> entries;

    @BeforeEach
    void setUp() {
        final Path archivePath = assertDoesNotThrowStep(
                () -> Path.of(Objects.requireNonNull(
                        ContentProviderExceptionTest.class.getResource(ARCHIVE_RESOURCE),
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
    void testTransferFailureCompletesFutureWithout500() {
        final ServerResponse response = mock(ServerResponse.class);
        when(response.headers()).thenReturn(ServerResponseHeaders.create());
        when(response.outputStream()).thenReturn(new OutputStream() {
            @Override
            public void write(final int b) throws IOException {
                throw new IOException("simulated client disconnect");
            }
        });

        final CompletableFuture<Boolean> future = provider.fillOutput(null, response, entry(INDEX_HTML));

        final var result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should complete even when the output stream fails"
        );
        assertTrueStep(result, "future should complete true on transfer failure");
        verify(response, never()).status(Status.INTERNAL_SERVER_ERROR_500);
    }

    @Test
    void testFillOutputAfterStopReturns503() {
        provider.stop();
        final ServerResponse response = mock(ServerResponse.class);

        final CompletableFuture<Boolean> future = provider.fillOutput(null, response, entry(INDEX_HTML));

        final var result = assertDoesNotThrowStep(
                () -> future.get(5, TimeUnit.SECONDS),
                "future should complete after stop"
        );
        assertFalseStep(result, "future should complete false after stop");
        verify(response).status(Status.SERVICE_UNAVAILABLE_503);
        verify(response).send("Service temporarily unavailable.");
    }

    private ArchiveEntryInfo entry(final String path) {
        final ArchiveEntryInfo info = entries.get(path);
        assertNotNullStep(info, "entry should exist in the archive for " + path);
        return info;
    }
}
