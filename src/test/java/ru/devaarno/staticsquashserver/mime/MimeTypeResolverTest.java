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

package ru.devaarno.staticsquashserver.mime;

import io.helidon.common.media.type.MediaTypes;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.Messages.HTML_TYPE_SHOULD_BE_RESOLVED;
import static ru.devaarno.staticsquashserver.Messages.IMAGE_TYPE_SHOULD_BE_RESOLVED;
import static ru.devaarno.staticsquashserver.Messages.JAVASCRIPT_TYPE_SHOULD_BE_RESOLVED;
import static ru.devaarno.staticsquashserver.Messages.JSON_TYPE_SHOULD_BE_RESOLVED;
import static ru.devaarno.staticsquashserver.Messages.TEXT_TYPE_SHOULD_BE_RESOLVED;

/**
 * Unit tests for MIME type resolution.
 */
class MimeTypeResolverTest {
    
    @Test
    void testHtmlTypes() {
        assertAll(
                Stream
                        .of("index.html", "report.htm", "UPPERCASE.HTML")
                        .map(
                                it ->
                                        () -> assertEqualsStep(
                                                MediaTypes.TEXT_HTML,
                                                MimeTypeResolver.resolve(it),
                                                HTML_TYPE_SHOULD_BE_RESOLVED + it
                                        )
                        )
        );
    }
    
    @Test
    void testCssType() {
        assertEqualsStep(
                MediaTypes.create("text/css"),
                MimeTypeResolver.resolve("style.css"),
                "CSS type should be resolved for style.css"
        );
    }
    
    @Test
    void testJavaScriptTypes() {
        final var textJavascript = MediaTypes.create("text/javascript");
        assertAll(
                Stream
                        .of("app.js", "vendor.js")
                        .map(
                                it ->
                                        () -> assertEqualsStep(
                                                textJavascript,
                                                MimeTypeResolver.resolve(it),
                                                JAVASCRIPT_TYPE_SHOULD_BE_RESOLVED + it
                                        )
                        )
        );
    }
    
    @Test
    void testJsonType() {
        assertAll(
                Stream
                        .of("data.json", "report.json")
                        .map(
                                it ->
                                        () -> assertEqualsStep(
                                                MediaTypes.APPLICATION_JSON,
                                                MimeTypeResolver.resolve(it),
                                                JSON_TYPE_SHOULD_BE_RESOLVED + it
                                        )
                        )
        );
    }
    
    @Test
    void testImageTypes() {
        assertAll(
                () -> assertEqualsStep(
                        MediaTypes.create("image/png"),
                        MimeTypeResolver.resolve("logo.png"),
                        IMAGE_TYPE_SHOULD_BE_RESOLVED + "logo.png"
                ),
                () -> assertEqualsStep(
                        MediaTypes.create("image/jpeg"),
                        MimeTypeResolver.resolve("photo.jpg"),
                        IMAGE_TYPE_SHOULD_BE_RESOLVED + "photo.jpg"
                ),
                () -> assertEqualsStep(
                        MediaTypes.create("image/jpeg"),
                        MimeTypeResolver.resolve("image.jpeg"),
                        IMAGE_TYPE_SHOULD_BE_RESOLVED + "image.jpeg"
                ),
                () -> assertEqualsStep(
                        MediaTypes.create("image/gif"),
                        MimeTypeResolver.resolve("animation.gif"),
                        IMAGE_TYPE_SHOULD_BE_RESOLVED + "animation.gif"
                ),
                () -> assertEqualsStep(
                        MediaTypes.create("image/svg+xml"),
                        MimeTypeResolver.resolve("icon.svg"),
                        IMAGE_TYPE_SHOULD_BE_RESOLVED + "icon.svg"
                )
        );
    }
    
    @Test
    void testTextType() {
        assertAll(
                Stream
                        .of("readme.txt", "data.txt")
                        .map(
                                it ->
                                        () -> assertEqualsStep(
                                                MediaTypes.TEXT_PLAIN,
                                                MimeTypeResolver.resolve(it),
                                                TEXT_TYPE_SHOULD_BE_RESOLVED + it
                                        )
                        )
        );
    }
    
    @Test
    void testXmlType() {
        assertEqualsStep(
                MediaTypes.APPLICATION_XML,
                MimeTypeResolver.resolve("config.xml"),
                "XML type should be resolved for config.xml"
        );
    }
    
    @Test
    void testFavicon() {
        final var favicon = MimeTypeResolver.resolve("favicon.ico");
        assertEqualsStep("image/x-icon", favicon.text(), "Favicon type should be resolved");
    }
    
    @Test
    void testUnknownExtension() {
        final var type = MimeTypeResolver.resolve("file.unknown");
        assertEqualsStep(
                MediaTypes.APPLICATION_OCTET_STREAM,
                type,
                "Unknown extension should resolve to octet-stream"
        );
    }
    
    @Test
    void testNoExtension() {
        var type = MimeTypeResolver.resolve(".hidden_file");
        assertEqualsStep(MediaTypes.APPLICATION_OCTET_STREAM, type,
                "File without extension should resolve to octet-stream");
    }
    
    @Test
    void testCaseInsensitiveExtension() {
        assertAll(
                () -> assertEqualsStep(
                        MediaTypes.TEXT_HTML,
                        MimeTypeResolver.resolve("file.HTML"),
                        HTML_TYPE_SHOULD_BE_RESOLVED + "file.HTML"
                ),
                () -> assertEqualsStep(
                        MediaTypes.TEXT_HTML,
                        MimeTypeResolver.resolve("file.Html"),
                        HTML_TYPE_SHOULD_BE_RESOLVED + "file.Html"
                ),
                () -> assertEqualsStep(
                        MediaTypes.APPLICATION_JSON,
                        MimeTypeResolver.resolve("data.JSON"),
                        JSON_TYPE_SHOULD_BE_RESOLVED + "data.JSON"
                )
        );
    }
    
    @Test
    void testExtensionWithMultipleDots() {
        assertAll(
                () -> assertEqualsStep(
                        MediaTypes.TEXT_HTML,
                        MimeTypeResolver.resolve("file.test.html"),
                        HTML_TYPE_SHOULD_BE_RESOLVED + "file.test.html"
                ),
                () -> assertEqualsStep(
                        MediaTypes.APPLICATION_JSON,
                        MimeTypeResolver.resolve("data.v1.json"),
                        JSON_TYPE_SHOULD_BE_RESOLVED + "data.v1.json"
                )
        );
    }
}
