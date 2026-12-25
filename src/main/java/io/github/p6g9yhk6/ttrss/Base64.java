package io.github.p6g9yhk6.ttrss;

/** java.util.Base64 only exists since Android 8, PipePipe runs on 7. */
final class Base64 {
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

    private Base64() { }

    static String encode(final byte[] data) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < data.length; i += 3) {
            final int left = data.length - i;
            final int bits = (data[i] & 0xff) << 16
                    | (left > 1 ? (data[i + 1] & 0xff) << 8 : 0)
                    | (left > 2 ? data[i + 2] & 0xff : 0);
            out.append(ALPHABET.charAt(bits >> 18)).append(ALPHABET.charAt(bits >> 12 & 63));
            out.append(left > 1 ? ALPHABET.charAt(bits >> 6 & 63) : '=');
            out.append(left > 2 ? ALPHABET.charAt(bits & 63) : '=');
        }
        return out.toString();
    }
}
