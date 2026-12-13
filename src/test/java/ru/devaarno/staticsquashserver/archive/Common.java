package ru.devaarno.staticsquashserver.archive;

import io.qameta.allure.Allure;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;

final class Common {

    static final String FILE_SHOULD_BE_FOUND = "File should be found";

    /**
     * Reads the content of a single archive entry by its raw name via {@link ArchiveParser#forEachEntry}.
     *
     */
    static byte[] readEntry(final ArchiveParser parser, final String entryPath) {
        return Allure.step(
                "Try to get a file: " + entryPath,
                () -> {
                    try (final var baos = new ByteArrayOutputStream()) {
                        final var isFound = new AtomicBoolean(false);
                        parser.forEachEntry(
                                (final String name, final InputStream in) -> {
                                    if (name.equals(entryPath)) {
                                        isFound.set(true);
                                        assertDoesNotThrowStep(
                                                () -> in.transferTo(baos),
                                                "A transfer should not raise an exception"
                                        );
                                    }
                        });
                        if (!isFound.get()) {
                            throw new FileNotFoundException();
                        }
                        return baos.toByteArray();
                    }
                }
        );
    }
}
