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

import io.helidon.common.media.type.MediaTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNotNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;

class ArchiveDescriptorTest {

    @Test
    void testConstructorAndGetters(@TempDir Path tempDir) {
        final var archivePath = tempDir.resolve("test.zip");
        final var entry = new ArchiveEntryInfo("file.txt", 100, MediaTypes.TEXT_PLAIN, Instant.EPOCH);
        final var entries = List.of(entry);

        final var descriptor = new ArchiveDescriptor(archivePath, ArchiveFormat.ZIP, entries);

        assertEqualsStep(archivePath, descriptor.archivePath(), "Archive path should match");
        assertEqualsStep(ArchiveFormat.ZIP, descriptor.format(), "Format should be ZIP");
        assertEqualsStep(1, descriptor.entries().size(), "Should have 1 entry");
        assertEqualsStep(entry, descriptor.entries().getFirst(), "First entry should match");
    }

    @Test
    void testEmptyEntries(@TempDir Path tempDir) {
        final var archivePath = tempDir.resolve("empty.tar.gz");
        final var descriptor = new ArchiveDescriptor(archivePath, ArchiveFormat.TAR_GZ, List.of());

        assertTrueStep(descriptor.entries().isEmpty(), "Entries should be empty");
    }

    @Test
    void testArchiveFormatValues() {
        assertNotNullStep(ArchiveFormat.ZIP, "ZIP format should not be null");
        assertNotNullStep(ArchiveFormat.TAR_GZ, "TAR_GZ format should not be null");
        assertNotNullStep(ArchiveFormat.TAR_XZ, "TAR_XZ format should not be null");
    }
}
