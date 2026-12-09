/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/** 符号位置の表記（{@code U+6821}、{@code 2D6DD_E0101}、{@code <U+304B,U+309A>}）と文字列の変換。 */
final class CodePoints {

    private CodePoints() {
    }

    /** {@code U+XXXX} を文字列にする。 */
    static String parseUcs(String notation) {
        if (!notation.startsWith("U+")) {
            throw new IllegalArgumentException("UCSの表記ではありません: " + notation);
        }
        return Character.toString(Integer.parseInt(notation.substring(2), 16));
    }

    /** {@code 2D6DD_E0101}（基底文字_異体字セレクタ）を文字列にする。 */
    static String parseSequence(String notation) {
        StringBuilder sb = new StringBuilder();
        for (String part : notation.split("_", -1)) {
            sb.appendCodePoint(Integer.parseInt(part, 16));
        }
        return sb.toString();
    }

    /** JISX0213_UCS.json の UCS 欄（{@code U+XXXX} または {@code <U+XXXX,U+YYYY>}）を文字列にする。 */
    static String parseJisUcs(String notation) {
        if (notation.startsWith("<") && notation.endsWith(">")) {
            StringBuilder sb = new StringBuilder();
            for (String part : notation.substring(1, notation.length() - 1).split(",", -1)) {
                sb.append(parseUcs(part));
            }
            return sb.toString();
        }
        return parseUcs(notation);
    }

    /** 異体字セレクタ（VS1〜VS16: U+FE00〜U+FE0F、VS17〜VS256: U+E0100〜U+E01EF）なら {@code true}。 */
    static boolean isVariationSelector(int cp) {
        return (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0xE0100 && cp <= 0xE01EF);
    }

    /** {@code U+XXXX} 形式で表す（デバッグ・メッセージ用）。 */
    static String format(String s) {
        StringBuilder sb = new StringBuilder();
        s.codePoints().forEach(cp -> {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(String.format("U+%04X", cp));
        });
        return sb.toString();
    }
}
