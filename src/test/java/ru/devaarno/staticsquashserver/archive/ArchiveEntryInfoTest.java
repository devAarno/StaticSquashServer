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

import java.time.Instant;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertEqualsStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertNotNullStep;
import static ru.devaarno.staticsquashserver.AllureWrapper.assertTrueStep;

class ArchiveEntryInfoTest {

    @Test
    void testConstructorAndGetters() {
        final var now = Instant.now();
        final var info = new ArchiveEntryInfo("report/index.html", 12345, MediaTypes.TEXT_HTML, now);

        assertEqualsStep("report/index.html", info.path(), "Path should match");
        assertEqualsStep(12345, info.size(), "Size should match");
        assertEqualsStep(MediaTypes.TEXT_HTML, info.mediaType(), "MediaType should match");
        assertEqualsStep(now, info.modificationTime(), "Modification time should match");
    }

    @Test
    void testImmutability() {
        final var info = new ArchiveEntryInfo("test.txt", 100, MediaTypes.TEXT_PLAIN, Instant.EPOCH);

        assertNotNullStep(info.path(), "Path should not be null");
        assertTrueStep(info.size() > 0, "Size should be greater than 0");
        assertNotNullStep(info.mediaType(), "MediaType should not be null");
        assertNotNullStep(info.modificationTime(), "Modification time should not be null");
    }
}
