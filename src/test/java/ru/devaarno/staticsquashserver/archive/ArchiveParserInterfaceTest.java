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

package ru.devaarno.staticsquashserver.archive;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.FileNotFoundException;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ru.devaarno.staticsquashserver.Crc32.CHECKSUM_MISMATCH;
import static ru.devaarno.staticsquashserver.Crc32.FILE_WITH_SPACES_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.INDEX_HTML_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LARGE_DUMMY_BIN_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LEVEL3_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.crc32;
import static ru.devaarno.staticsquashserver.Messages.ENTRY_SHOULD_BE_PRESENT;
import static ru.devaarno.staticsquashserver.Messages.FOR;
import static ru.devaarno.staticsquashserver.Messages.MEDIA_TYPE_SHOULD_BE;
import static ru.devaarno.staticsquashserver.Messages.PARSER_FORMAT_SHOULD_BE;
import static ru.devaarno.staticsquashserver.archive.Common.FILE_SHOULD_BE_FOUND;
import static ru.devaarno.staticsquashserver.archive.Common.readEntry;

/**
 * Integration tests for ArchiveParser implementations using test archives.
 * Tests all ArchiveParser interface methods across ZIP, TAR.GZ, and TAR.XZ formats.
 *
 * The method `readEntry` is an internal test function.
 */
class ArchiveParserInterfaceTest {

    private static final Path ZIP_ARCHIVE = assertDoesNotThrow(
            () -> Path.of(Objects.requireNonNull(
                    ArchiveParserInterfaceTest.class.getResource("/test_archives/test.zip")
            ).toURI()),
            "Test archive URI should be resolved without exceptions"
    );

    private static final Path TAR_GZ_ARCHIVE = assertDoesNotThrow(
            () -> Path.of(Objects.requireNonNull(
                    ArchiveParserInterfaceTest.class.getResource("/test_archives/test.tar.gz")
            ).toURI()),
            "Test archive URI should be resolved without exceptions"
    );

    private static final Path TAR_XZ_ARCHIVE = assertDoesNotThrow(
            () -> Path.of(Objects.requireNonNull(
                    ArchiveParserInterfaceTest.class.getResource("/test_archives/test.tar.xz")
            ).toURI()),
            "Test TAR.XZ archive URI should be resolved without exceptions"
    );

    @Test
    void testZipParserFormat() {
        final var parser = ArchiveParserFactory.create(ZIP_ARCHIVE);
        assertEquals(ArchiveFormat.ZIP, parser.format(), PARSER_FORMAT_SHOULD_BE + "ZIP");
    }

    @Test
    void testTarGzParserFormat() {
        final var parser = ArchiveParserFactory.create(TAR_GZ_ARCHIVE);
        assertEquals(ArchiveFormat.TAR_GZ, parser.format(), PARSER_FORMAT_SHOULD_BE + "TAR_GZ");
    }

    @Test
    void testTarXzParserFormat() {
        final var parser = ArchiveParserFactory.create(TAR_XZ_ARCHIVE);
        assertEquals(ArchiveFormat.TAR_XZ, parser.format(), PARSER_FORMAT_SHOULD_BE + "TAR_XZ");
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testInitScanReturnsCorrectFileCount(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);
        final var descriptor = parser.initScan();

        assertEquals(
                16,
                descriptor.entries().size(),
                "Should have 16 files in " + format + " archive"
        );
        assertEquals(format, descriptor.format(), "Descriptor format should match the archive format");
        assertEquals(archive, descriptor.archivePath(), "Descriptor archive path should match the archive path");
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testInitScanContainsAllExpectedFiles(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);
        final var descriptor = parser.initScan();

        final var entryPaths = descriptor.entries().stream()
            .map(ArchiveEntryInfo::path)
            .toList();

        assertTrue(entryPaths.contains("index.html"), "index.html should be present");
        assertTrue(entryPaths.contains("empty_file.txt"), "empty_file.txt should be present");
        assertTrue(entryPaths.contains("file with spaces.txt"), "file with spaces.txt should be present");
        assertTrue(entryPaths.contains("special-chars_@#.txt"), "special-chars_@#.txt should be present");
        assertTrue(entryPaths.contains("UPPERCASE.HTML"), "UPPERCASE.HTML should be present");
        assertTrue(entryPaths.contains(".hidden_file"), ".hidden_file should be present");
        assertTrue(entryPaths.contains("css/style.css"), "css/style.css should be present");
        assertTrue(entryPaths.contains("js/app.js"), "js/app.js should be present");
        assertTrue(entryPaths.contains("js/lib/vendor.js"), "js/lib/vendor.js should be present");
        assertTrue(entryPaths.contains("data/report.json"), "data/report.json should be present");
        assertTrue(entryPaths.contains("data/large_dummy.bin"), "data/large_dummy.bin should be present");
        assertTrue(entryPaths.contains("data/nested/deep/level3.json"), "data/nested/deep/level3.json should be present");
        assertTrue(entryPaths.contains("images/logo.png"), "images/logo.png should be present");
        assertTrue(entryPaths.contains("images/icons/small.svg"), "images/icons/small.svg should be present");
        assertTrue(entryPaths.contains("allure-report/index.html"), "allure-report/index.html should be present");
        assertTrue(entryPaths.contains("allure-report/widgets/summary.json"), "allure-report/widgets/summary.json should be present");
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testInitScanEntrySizes(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);
        final var descriptor = parser.initScan();

        final var emptyFile = descriptor.entries().stream()
            .filter(e -> e.path().equals("empty_file.txt"))
            .findFirst()
            .orElseThrow();
        assertEquals(0, emptyFile.size(), "empty_file.txt should be 0 bytes");

        final var largeFile = descriptor.entries().stream()
            .filter(e -> e.path().equals("data/large_dummy.bin"))
            .findFirst()
            .orElseThrow();
        assertEquals(65536, largeFile.size(), "data/large_dummy.bin should be 65536 bytes");
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testForEachEntryStreamsEntryContent(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);

        final var bytes = assertDoesNotThrow(
                () -> readEntry(parser, "index.html"),
                FILE_SHOULD_BE_FOUND
        );

        assertNotNull(bytes, "`index.html` bytes should not be null");
        assertTrue(bytes.length > 0, "`index.html` should have content");

        assertEquals(INDEX_HTML_CRC32, crc32(bytes), CHECKSUM_MISMATCH);
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testForEachEntryDeepNested(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);

        final var bytes = assertDoesNotThrow(
                () -> readEntry(parser, "data/nested/deep/level3.json"),
                FILE_SHOULD_BE_FOUND
        );

        assertNotNull(bytes, "`level3.json` bytes should not be null");
        assertTrue(bytes.length > 0, "`level3.json` should have content");

        assertEquals(LEVEL3_JSON_CRC32, crc32(bytes), CHECKSUM_MISMATCH);
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testForEachEntryFileWithSpaces(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);

        final var bytes = assertDoesNotThrow(
                () -> readEntry(parser, "file with spaces.txt"),
                FILE_SHOULD_BE_FOUND
        );

        assertNotNull(bytes, "`file with spaces.txt` stream should not be null");
        assertTrue(bytes.length > 0, "`file with spaces.txt` should have content");

        assertEquals(FILE_WITH_SPACES_CRC32, crc32(bytes), CHECKSUM_MISMATCH);
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testForEachEntryLargeFile(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);

        final var bytes = assertDoesNotThrow(
                () -> readEntry(parser, "data/large_dummy.bin"),
                FILE_SHOULD_BE_FOUND
        );

        assertNotNull(bytes, "`large_dummy.bin` bytes should not be null");
        assertEquals(65536, bytes.length, "`large_dummy.bin` should be 65536 bytes");

        assertEquals(LARGE_DUMMY_BIN_CRC32, crc32(bytes), CHECKSUM_MISMATCH);
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testForEachEntryNotFound(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);

        assertThrowsExactly(
                FileNotFoundException.class,
                () -> readEntry(parser, "nonexistent_file.txt"),
                "A file should not be found"
        );
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testMediaTypeDetection(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);
        final var descriptor = parser.initScan();

        final var htmlEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("index.html"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                io.helidon.common.media.type.MediaTypes.TEXT_HTML,
                htmlEntry.mediaType(),
                MEDIA_TYPE_SHOULD_BE + "text/html" + FOR + "index.html"
        );

        final var cssEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("css/style.css"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                io.helidon.common.media.type.MediaTypes.create("text/css"),
                cssEntry.mediaType(),
                MEDIA_TYPE_SHOULD_BE + "text/css" + FOR + "css/style.css"
        );

        final var jsEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("js/app.js"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                "text/javascript",
                jsEntry.mediaType().text(),
                MEDIA_TYPE_SHOULD_BE + "text/javascript" + FOR + "js/app.js"
        );

        final var jsonEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("data/report.json"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                io.helidon.common.media.type.MediaTypes.APPLICATION_JSON,
                jsonEntry.mediaType(),
                MEDIA_TYPE_SHOULD_BE + "application/json" + FOR + "data/report.json"
        );

        final var pngEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("images/logo.png"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                io.helidon.common.media.type.MediaTypes.create("image/png"),
                pngEntry.mediaType(),
                MEDIA_TYPE_SHOULD_BE + "image/png" + FOR + "images/logo.png"
        );

        final var svgEntry = descriptor.entries().stream()
            .filter(e -> e.path().equals("images/icons/small.svg"))
            .findFirst()
            .orElseThrow();
        assertEquals(
                io.helidon.common.media.type.MediaTypes.create("image/svg+xml"),
                svgEntry.mediaType(),
                MEDIA_TYPE_SHOULD_BE + "image/svg+xml" + FOR + "images/icons/small.svg"
        );
    }

    @ParameterizedTest
    @EnumSource(ArchiveFormat.class)
    void testAllureReportEntries(ArchiveFormat format) {
        final var archive = getArchivePath(format);
        final var parser = ArchiveParserFactory.create(archive);
        final var descriptor = parser.initScan();

        final var entryPaths = descriptor.entries().stream()
            .map(ArchiveEntryInfo::path)
            .toList();

        assertTrue(
                entryPaths.contains("allure-report/index.html"),
                "allure-report/index.html" + ENTRY_SHOULD_BE_PRESENT
        );
        assertTrue(
                entryPaths.contains("allure-report/widgets/summary.json"),
                "allure-report/widgets/summary.json" + ENTRY_SHOULD_BE_PRESENT
        );
    }

    @Test
    void testInvalidArchiveFormatThrowsException() {
        final var invalidArchive = Path.of("src/test/resources/test_archives/invalid.xyz");
        assertThrows(IllegalArgumentException.class, () -> 
            ArchiveParserFactory.create(invalidArchive),
            "Should throw IllegalArgumentException for invalid archive format"
        );
    }

    private Path getArchivePath(ArchiveFormat format) {
        return switch (format) {
            case ZIP -> ZIP_ARCHIVE;
            case TAR_GZ -> TAR_GZ_ARCHIVE;
            case TAR_XZ -> TAR_XZ_ARCHIVE;
        };
    }
}
