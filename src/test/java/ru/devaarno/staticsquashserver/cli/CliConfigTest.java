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

package ru.devaarno.staticsquashserver.cli;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertThrowsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;
import static ru.devaarno.staticsquashserver.Messages.ARCHIVE_PATH_SHOULD_MATCH;
import static ru.devaarno.staticsquashserver.Messages.FILE_CREATION_SHOULD_NOT_THROW;
import static ru.devaarno.staticsquashserver.Messages.HELP_OUTPUT_SHOULD_CONTAIN;

class CliConfigTest {

    @Test
    void testDefaultPort(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--archive", archiveFile.toString()};
        final var config = CliConfig.parse(args);

        assertEqualsStep(8080, config.getPort(), "Default port should be 8080");
    }

    @Test
    void testCustomPort(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--port", "9090", "--archive", archiveFile.toString()};
        final var config = CliConfig.parse(args);

        assertEqualsStep(9090, config.getPort(), "Custom port should be 9090");
    }

    @Test
    void testShortPortOption(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"-p", "8888", "-a", archiveFile.toString()};
        final var config = CliConfig.parse(args);

        assertEqualsStep(8888, config.getPort(), "Short port option should be 8888");
        assertEqualsStep(archiveFile, config.getArchivePath(), ARCHIVE_PATH_SHOULD_MATCH);
    }

    @Test
    void testArchivePath(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("archive.tar.gz");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--archive", archiveFile.toString()};
        final var config = CliConfig.parse(args);

        assertEqualsStep(archiveFile, config.getArchivePath(), ARCHIVE_PATH_SHOULD_MATCH);
    }

    @Test
    void testMissingArchivePath(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("archive.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--archive", archiveFile.toString()};
        final var config = CliConfig.parse(args);

        assertEqualsStep(archiveFile, config.getArchivePath(), ARCHIVE_PATH_SHOULD_MATCH);
    }

    @Test
    void testArchivePathRequired() {
        String[] args = {"--port", "8080"};

        final var exception = assertThrowsStep(
                ParameterException.class,
                () -> CliConfig.parse(args),
                "Should throw ParameterException when archive path is missing"
        );
        assertEqualsStep("The following option is required: [-a | --archive]", exception.getMessage(),
                "Required option message should match");
    }

    @Test
    void testArchiveFileMustExist() {
        String[] args = {"--archive", "/nonexistent/path/archive.zip"};

        final var exception = assertThrowsStep(
                ParameterException.class,
                () -> CliConfig.parse(args),
                "Should throw ParameterException when file does not exist"
        );
        assertTrueStep(
                exception.getMessage().startsWith("File is not existed"),
                "Exception message should start with 'File is not existed'"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void testArchiveFileMustBeReadable(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("archive.zip");
        assertDoesNotThrowStep(
                () -> {
                    Files.createFile(archiveFile);
                    Files.setPosixFilePermissions(archiveFile, java.nio.file.attribute.PosixFilePermissions.fromString("---------"));
                },
                "Archive file setup should not throw"
        );


        String[] args = {"--archive", archiveFile.toString()};

        final var exception = assertThrowsStep(
                ParameterException.class,
                () -> CliConfig.parse(args),
                "Should throw ParameterException when file is not readable"
        );
        assertTrueStep(
                exception.getMessage().contains("not readable"),
                "Exception message should contain 'not readable'"
        );
    }

    @Test
    void testPortOutOfRangeLow(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--port", "0", "--archive", archiveFile.toString()};

        final var exception = assertThrowsStep(ParameterException.class, () -> CliConfig.parse(args),
                "Should throw ParameterException when port is too low");
        assertTrueStep(
                exception.getMessage().contains("Port must be between"),
                "Exception message should contain 'Port must be between'"
        );
    }

    @Test
    void testPortOutOfRangeHigh(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);
        String[] args = {"--port", "65536", "--archive", archiveFile.toString()};

        final var exception = assertThrowsStep(ParameterException.class, () -> CliConfig.parse(args),
                "Should throw ParameterException when port is too high");
        assertTrueStep(
                exception.getMessage().contains("Port must be between"),
                "Exception message should contain 'Port must be between'"
        );
    }

    @Test
    void testValidPortBoundaryMin(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--port", "1", "--archive", archiveFile.toString()};

        final var config = CliConfig.parse(args);
        assertEqualsStep(1, config.getPort(), "Minimum valid port should be 1");
    }

    @Test
    void testValidPortBoundaryMax(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("test.zip");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--port", "65535", "--archive", archiveFile.toString()};

        final var config = CliConfig.parse(args);
        assertEqualsStep(65535, config.getPort(), "Maximum valid port should be 65535");
    }

    @Test
    void testSupportsTarGzArchive(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("archive.tar.gz");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--archive", archiveFile.toString()};

        final var config = CliConfig.parse(args);
        assertTrueStep(
                String.valueOf(config.getArchivePath()).endsWith(".tar.gz"),
                "Archive path should end with .tar.gz"
        );
    }

    @Test
    void testSupportsXzArchive(final @TempDir Path tempDir) {
        final var archiveFile = tempDir.resolve("archive.tar.xz");
        assertDoesNotThrowStep(() -> Files.createFile(archiveFile), FILE_CREATION_SHOULD_NOT_THROW);

        String[] args = {"--archive", archiveFile.toString()};

        final var config = CliConfig.parse(args);
        assertTrueStep(
                String.valueOf(config.getArchivePath()).endsWith(".tar.xz"),
                "Archive path should end with .tar.xz"
        );
    }

    @Test
    void testUsageHelpOutput() {

        final var jc = JCommander
                .newBuilder()
                .addObject(new CliConfig())
                .build();

        final var sb = new StringBuilder(128);
        jc.usage(sb);

        final var helpOutput = sb.toString();
        assertTrueStep(helpOutput.contains("-p, --port"), HELP_OUTPUT_SHOULD_CONTAIN + "-p, --port");
        assertTrueStep(helpOutput.contains("* -a, --archive"), HELP_OUTPUT_SHOULD_CONTAIN + "* -a, --archive");
        assertTrueStep(helpOutput.contains("-h, --help"), HELP_OUTPUT_SHOULD_CONTAIN + "-h, --help");
    }

    @Test
    void testUsageHelpCall() {
        // This test fills `reachability-metadata.json`
        final var config = assertDoesNotThrowStep(
                () -> CliConfig.parse(new String[] {"-h"}),
                "Help parsing should not throw"
        );
        assertTrueStep(config.isHelp(), "Config should be in help mode");
    }
}
