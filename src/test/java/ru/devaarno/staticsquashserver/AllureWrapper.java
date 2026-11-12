package ru.devaarno.staticsquashserver;

import io.helidon.common.media.type.MediaType;
import io.qameta.allure.Allure;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.function.ThrowingSupplier;
import ru.devaarno.staticsquashserver.archive.ArchiveEntryInfo;
import ru.devaarno.staticsquashserver.archive.ArchiveFormat;

import java.nio.file.Path;
import java.time.Instant;

import static io.qameta.allure.Allure.step;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class AllureWrapper {

    private static final String EXPECTED = "Expected: ";
    private static final String ACTUAL = "Actual: ";
    private static final String HEADER = "Equals";

    public static void assertTrueStep(final boolean condition, final @NonNull String message) {
        step(
                message,
                () -> assertTrue(condition, message)
        );
    }

    public static void assertFalseStep(final boolean condition, final @NonNull String message) {
        step(
                message,
                () -> assertFalse(condition, message)
        );
    }

    public static void assertNotNullStep(final @Nullable Object actual, final @NonNull String message) {
        step(
                message,
                () -> assertNotNull(actual, message)
        );
    }

    public static void assertNullStep(final @Nullable Object actual, final @NonNull String message) {
        step(
                message,
                () -> assertNull(actual, message)
        );
    }

    public static <T extends @Nullable Object> T assertDoesNotThrowStep(final ThrowingSupplier<T> supplier, final @NonNull String message) {
        return step(
                message,
                () -> assertDoesNotThrow(supplier, message)
        );
    }

    public static void assertDoesNotThrowStep(final Executable executable, final @NonNull String message) {
        step(
                message,
                () -> assertDoesNotThrow(executable, message)
        );
    }

    public static <T extends Throwable> T assertThrowsStep(final Class<T> expectedType, final Executable executable, final @NonNull String message) {
        return step(
                message,
                () -> assertThrows(expectedType, executable, message)
        );
    }

    public static <T extends Throwable> T assertThrowsExactlyStep(final Class<T> expectedType, final Executable executable, final @NonNull String message) {
        return step(
                message,
                () -> assertThrowsExactly(expectedType, executable, message)
        );
    }

    public static void assertEqualsStep(final int expected, final int actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected)
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual)
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final long expected, final long actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected)
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual)
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final String expected, final String actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected)
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual)
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final MediaType expected, final MediaType actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected.text())
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual.text())
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final ArchiveFormat expected, final ArchiveFormat actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected.name())
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual.name())
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final Path expected, final Path actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected.toAbsolutePath())
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual.toAbsolutePath())
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final ArchiveEntryInfo expected, final ArchiveEntryInfo actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected)
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual)
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }

    public static void assertEqualsStep(final Instant expected, final Instant actual, final @NonNull String message) {
        step(
                message,
                () -> {
                    try {
                        assertEquals(expected, actual, message);
                    } finally {
                        final var buffer = new StringBuilder()
                                .append(EXPECTED)
                                .append(expected)
                                .append(System.lineSeparator())
                                .append(ACTUAL)
                                .append(actual)
                                .toString();
                        Allure.attachment(HEADER, buffer);
                    }

                }
        );
    }
}
