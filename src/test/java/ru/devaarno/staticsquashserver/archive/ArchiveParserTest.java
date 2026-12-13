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

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.URI;
import java.util.Enumeration;
import java.util.Objects;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertFalseStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNotNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;
import static ru.devaarno.staticsquashserver.Crc32.CHECKSUM_MISMATCH;
import static ru.devaarno.staticsquashserver.Crc32.FILE_WITH_SPACES_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LARGE_DUMMY_BIN_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.LEVEL3_JSON_CRC32;
import static ru.devaarno.staticsquashserver.Crc32.crc32;
import static ru.devaarno.staticsquashserver.Messages.ARCHIVE_PARSING_SHOULD_NOT_THROW;

/**
 * Unit tests for ArchiveParser implementations.
 * Tests edge cases in tree structure handling.
 */
class ArchiveParserTest {

    private static final URI ZIP_FILE_URI = assertDoesNotThrowStep(
            () -> Objects.requireNonNull(
                    ArchiveParserTest.class.getResource("/test_archives/test.zip")
            ).toURI(),
            "Test archive URI should be resolved without exceptions"
    );

    @Test
    void testZipParsing() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final Enumeration<ZipArchiveEntry> entries = zipFile.getEntries();
                        int fileCount = 0;

                        while (entries.hasMoreElements()) {
                            final ZipArchiveEntry entry = entries.nextElement();
                            assertFalseStep(
                                    entry.getName().startsWith("/"),
                                    "Entry name should not start with /: " + entry.getName()
                            );

                            if (!entry.isDirectory()) {
                                fileCount++;
                                try (final InputStream is = zipFile.getInputStream(entry)) {
                                    assertNotNullStep(is, "Input stream should not be null for: " + entry.getName());
                                }
                            }
                        }

                        assertEqualsStep(16, fileCount, "Should have 16 files");
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testDeepNesting() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final var entry = zipFile.getEntry("data/nested/deep/level3.json");
                        assertNotNullStep(entry, "Deep nested file should exist");
                        assertFalseStep(entry.isDirectory(), "level3.json should not be a directory");

                        try (final InputStream is = zipFile.getInputStream(entry)) {
                            assertNotNullStep(is, "Input stream should not be null for level3.json");
                            assertEqualsStep(LEVEL3_JSON_CRC32, crc32(is.readAllBytes()), CHECKSUM_MISMATCH);
                        }
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testEmptyFile() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final ZipArchiveEntry entry = zipFile.getEntry("empty_file.txt");
                        assertNotNullStep(entry, "Empty file should exist");
                        assertEqualsStep(0, entry.getSize(), "Empty file size should be 0");

                        try (InputStream is = zipFile.getInputStream(entry)) {
                            assertEqualsStep(0, is.readAllBytes().length, "Empty file content length should be 0");
                        }
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testFileWithSpaces() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final ZipArchiveEntry entry = zipFile.getEntry("file with spaces.txt");
                        assertNotNullStep(entry, "File with spaces should exist");

                        try (final InputStream is = zipFile.getInputStream(entry)) {
                            assertEqualsStep(FILE_WITH_SPACES_CRC32, crc32(is.readAllBytes()), CHECKSUM_MISMATCH);
                        }
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testHiddenFile() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final ZipArchiveEntry entry = zipFile.getEntry(".hidden_file");
                        assertNotNullStep(entry, "Hidden file should exist");
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testCaseSensitivity() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        assertNotNullStep(zipFile.getEntry("UPPERCASE.HTML"), "UPPERCASE.HTML should exist");
                        assertNotNullStep(zipFile.getEntry("index.html"), "index.html should exist");
                        assertNullStep(zipFile.getEntry("uppercase.html"),
                                "ZIP should be case-sensitive");
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }

    @Test
    void testLargeFileStreaming() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final ZipArchiveEntry entry = zipFile.getEntry("data/large_dummy.bin");
                        assertNotNullStep(entry, "Large dummy file should exist");
                        assertEqualsStep(65536, entry.getSize(), "Large dummy file size should be 65536");

                        try (final InputStream is = zipFile.getInputStream(entry)) {
                            final byte[] buffer = is.readAllBytes();
                            assertEqualsStep(65536, buffer.length, "Large dummy file buffer length should be 65536");
                            assertEqualsStep(LARGE_DUMMY_BIN_CRC32, crc32(buffer), CHECKSUM_MISMATCH);
                        }
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }
    
    @Test
    void testDirectoryEntriesSkipped() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        final Enumeration<ZipArchiveEntry> entries = zipFile.getEntries();

                        while (entries.hasMoreElements()) {
                            ZipArchiveEntry entry = entries.nextElement();
                            if (entry.getName().equals("css/")) {
                                assertTrueStep(entry.isDirectory(), "css/ entry should be a directory");
                            }
                        }
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }
    
    @Test
    void testAllureReportStructure() {
        assertDoesNotThrowStep(
                () -> {
                    try (final var zipFile = ZipFile.builder().setURI(ZIP_FILE_URI).get()) {
                        assertNotNullStep(zipFile.getEntry("allure-report/index.html"), "Allure index.html should exist");
                        assertNotNullStep(zipFile.getEntry("allure-report/widgets/summary.json"), "Allure summary.json should exist");
                    }
                },
                ARCHIVE_PARSING_SHOULD_NOT_THROW
        );
    }
}
