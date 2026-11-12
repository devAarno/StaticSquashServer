package ru.devaarno.staticsquashserver;

import java.io.InputStream;
import java.util.zip.CRC32;

import static ru.devaarno.staticsquashserver.AllureWrapper.assertDoesNotThrowStep;

public final class Crc32 {

    private static final int READ_PACK = 81920;

    public static final long INDEX_HTML_CRC32 = 3005742938L;
    public static final long REPORT_JSON_CRC32 = 2840432823L;
    public static final long STYLE_CSS_CRC32 = 791642431L;
    public static final long LEVEL3_JSON_CRC32 = 4118783144L;
    public static final long FILE_WITH_SPACES_CRC32 = 832580676L;
    public static final long HIDDEN_FILE_CRC32 = 3550211444L;
    public static final long ALLURE_INDEX_HTML_CRC32 = 925851897L;
    public static final long ALLURE_SUMMARY_JSON_CRC32 = 1374149304L;
    public static final long LOGO_PNG_CRC32 = 3173656689L;
    public static final long SMALL_SVG_CRC32 = 2192869760L;
    public static final long APP_JS_CRC32 = 1244231727L;
    public static final long VENDOR_JS_CRC32 = 3801644746L;
    public static final long LARGE_DUMMY_BIN_CRC32 = 2694514304L;

    public static final String CHECKSUM_MISMATCH = "CRC32 checksum mismatch";
    
    public static long crc32(final byte[] data) {
        final CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    public static long crc32(final InputStream inputStream) {
        return assertDoesNotThrowStep(
                () -> {
                    final CRC32 crc32 = new CRC32();
                    byte[] buffer = new byte[READ_PACK];
                    int readLength;
                    try (inputStream) {
                        while (true) {
                            readLength = inputStream.read(buffer);
                            if (0 > readLength) {
                                break;
                            }
                            crc32.update(buffer, 0, readLength);
                        }
                    }
                    return crc32.getValue();
                },
                "CRC32 calculation should not fall"
        );
    }
}
