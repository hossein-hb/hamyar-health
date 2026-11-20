package ir.ArkByte.hamyar.common.util;

/** Digit normalisation shared by the account and address services. */
public final class Digits {

    private Digits() {
    }

    /**
     * Converts Persian (U+06F0…U+06F9) and Arabic-Indic (U+0660…U+0669) digits to ASCII.
     *
     * <p>The database CHECKs reject the non-ASCII forms, so every stored digit string goes through
     * this method first.</p>
     */
    public static String toAscii(String value) {
        if (value == null) {
            return null;
        }
        StringBuilder normalized = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character >= '\u06F0' && character <= '\u06F9') {
                normalized.append((char) ('0' + character - '\u06F0'));
            } else if (character >= '\u0660' && character <= '\u0669') {
                normalized.append((char) ('0' + character - '\u0660'));
            } else {
                normalized.append(character);
            }
        }
        return normalized.toString();
    }
}
