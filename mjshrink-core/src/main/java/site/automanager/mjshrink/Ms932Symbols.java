/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.Map;

/**
 * MS932 系の記号から JIS 系の記号への置き換え表（{@link ShrinkOptions#replaceMs932Symbols()}）。
 *
 * <p>外部の対応表は使わず、ここに直接書く。置き換え先の面区点番号が IPA の JIS X 0213 の表と一致すること、
 * 元の字が MS932（windows-31j）で書き出せることは、テストで確かめる。
 */
final class Ms932Symbols {

    /** 置き換え先。 */
    record Target(String replacement, String jisX0213) {
    }

    static final Map<Integer, Target> TABLE = Map.of(
            0xFF5E, new Target(Character.toString(0x301C), "1-01-33"),   // ～ → 〜
            0xFF0D, new Target(Character.toString(0x2212), "1-01-61"),   // － → −
            0x2015, new Target(Character.toString(0x2014), "1-01-29"),   // ― → —
            0xFFE0, new Target(Character.toString(0x00A2), "1-01-81"),   // ￠ → ¢
            0xFFE1, new Target(Character.toString(0x00A3), "1-01-82"),   // ￡ → £
            0xFFE2, new Target(Character.toString(0x00AC), "1-02-44"),   // ￢ → ¬
            0xFFE4, new Target(Character.toString(0x00A6), "1-09-05"),   // ￤ → ¦
            0xFF3C, new Target(Character.toString(0x005C), "1-01-32"),   // ＼ → \
            0xFF07, new Target(Character.toString(0x0027), "1-02-15"),   // ＇ → '
            0xFF02, new Target(Character.toString(0x0022), "1-02-16"));   // ＂ → "

    private Ms932Symbols() {
    }
}
