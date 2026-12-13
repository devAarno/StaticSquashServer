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

package ru.devaarno.staticsquashserver.server;

import io.helidon.common.media.type.MediaTypes;
import io.helidon.webclient.http1.Http1Client;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.AfterParameterizedClassInvocation;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.devaarno.staticsquashserver.server.shared.CliConfigBuilder;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static io.helidon.http.HeaderNames.CONTENT_LENGTH;
import static io.helidon.http.HeaderNames.CONTENT_TYPE;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertFalseStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;
import static ru.devaarno.staticsquashserver.Crc32.ALLURE_INDEX_HTML_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.ALLURE_SUMMARY_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.APP_JS_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.FILE_WITH_SPACES_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.HIDDEN_FILE_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.INDEX_HTML_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LEVEL3_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LOGO_PNG_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.REPORT_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.SMALL_SVG_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.STYLE_CSS_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.VENDOR_JS_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.crc32;

@ParameterizedClass
@ValueSource(strings = {"tar.gz", "tar.xz", "zip"})
// @TestInstance(PER_CLASS) does not allow here due to compilation errors
class ArchiveWebServerIntegrationTest {

    private static final String MSG_RESPONSE_STATUS = "Response status should be";
    private static final String MSG_CONTENT_TYPE = "Content type should be";
    private static final String MSG_ENTITY_EXISTS = "Response should have entity";
    private static final String MSG_CRC32_MISMATCH = "CRC32 mismatch for %s";
    private static final String URI_SHOULD_BE_RESOLVED = "Test archive URI should be resolved";

    private static ArchiveWebServer server;
    private static Http1Client client;

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    ArchiveWebServerIntegrationTest(final String extension) {
        if (INITIALIZED.compareAndSet(false, true)) {
            server = new ArchiveWebServer(
                    CliConfigBuilder.build(
                            assertDoesNotThrowStep(
                                    () -> Path.of(Objects.requireNonNull(
                                            ArchiveWebServerIntegrationTest.class.getResource("/test_archives/test." + extension)
                                    ).toURI()),
                                    URI_SHOULD_BE_RESOLVED
                            )
                    )
            );
            server.start();

            client = Http1Client.builder()
                    .baseUri("http://localhost:" + server.port())
                    .build();
        }
    }

    @AfterParameterizedClassInvocation
    static void resetFlag() {
        INITIALIZED.set(false);
        if (null != server) {
            server.stop();
        }
        server = null;
    }

    private Http1Client getClient() {
        return client;
    }

    @ParameterizedTest(name = "Test file: {0}")
    @MethodSource("filesWithCrc32")
    void testFileWithCrc32(final String path, final String contentType, final long expectedCrc32) {
        try (final var response = getClient().get(path).request()) {
            assertEqualsStep(200, response.status().code(), MSG_RESPONSE_STATUS + " 200 for " + path);
            assertEqualsStep(contentType, response.headers().first(CONTENT_TYPE).orElse(""), MSG_CONTENT_TYPE + " " + path);
            assertTrueStep(response.entity().hasEntity(), MSG_ENTITY_EXISTS + " " + path);
            assertEqualsStep(expectedCrc32, crc32(response.entity().as(byte[].class)), String.format(MSG_CRC32_MISMATCH, path));
        }
    }

    @Test
    void testNotFound() {
        try (final var response = getClient().get("/nonexistent.txt").request()) {
            assertEqualsStep(404, response.status().code(), "404 status for nonexistent file");
            assertTrueStep(response.entity().hasEntity(), "Response should have entity for 404");
            assertEqualsStep("Not found", response.entity().as(String.class), "404 response body");
        }
    }

    @Test
    void testEmptyFile() {
        try (final var response = getClient().get("/empty_file.txt").request()) {
            assertEqualsStep(200, response.status().code(), MSG_RESPONSE_STATUS + " 200 for empty file");
            assertEqualsStep(MediaTypes.TEXT_PLAIN.text(), response.headers().first(CONTENT_TYPE).orElse(""), MSG_CONTENT_TYPE + " empty file");
            assertEqualsStep("0", response.headers().first(CONTENT_LENGTH).orElse("0"), "Content length should be 0");
            assertFalseStep(response.entity().hasEntity(), "Empty file should not have entity");
        }
    }

    static Stream<Arguments> filesWithCrc32() {
        return Stream.of(
                arguments("/index.html", MediaTypes.TEXT_HTML.text(), INDEX_HTML_CRC32),
                arguments("/data/report.json", MediaTypes.APPLICATION_JSON.text(), REPORT_JSON_CRC32),
                arguments("/css/style.css", "text/css", STYLE_CSS_CRC32),
                arguments("/data/nested/deep/level3.json", MediaTypes.APPLICATION_JSON.text(), LEVEL3_JSON_CRC32),
                arguments("/file with spaces.txt", MediaTypes.TEXT_PLAIN.text(), FILE_WITH_SPACES_CRC32),
                arguments("/.hidden_file", MediaTypes.APPLICATION_OCTET_STREAM.text(), HIDDEN_FILE_CRC32),
                arguments("/allure-report/index.html", MediaTypes.TEXT_HTML.text(), ALLURE_INDEX_HTML_CRC32),
                arguments("/allure-report/widgets/summary.json", MediaTypes.APPLICATION_JSON.text(), ALLURE_SUMMARY_JSON_CRC32),
                arguments("/images/logo.png", "image/png", LOGO_PNG_CRC32),
                arguments("/images/icons/small.svg", "image/svg+xml", SMALL_SVG_CRC32),
                arguments("/js/app.js", "text/javascript", APP_JS_CRC32),
                arguments("/js/lib/vendor.js", "text/javascript", VENDOR_JS_CRC32)
        );
    }
}
