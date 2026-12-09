/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.Charset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MS932（Windows-31J）と UTF-8 の違いで不具合が起きやすい文字のテスト。
 *
 * <p>このPCの Java 17 は既定の文字コードが MS932、Java 18 以降は UTF-8 なので、
 * {@code -Dfile.encoding=MS932} と {@code -Dfile.encoding=UTF-8} の両方で実行して、結果が同じになることを確かめる。
 * データ（mjshrinkmap.tsv の「種別」など）は日本語を含むため、既定の文字コードで読んでいれば
 * MS932 での実行時に判定が崩れる。
 *
 * <p>期待値は MJ縮退マップ Ver.1.2.0、MJ文字情報一覧表 Ver.006.02、JISX0213_UCS.json の実データで確認したもの。
 */
class EncodingPitfallsTest {

    private static final MjShrinker SHRINKER = MjShrinker.getDefault();
    private static final Charset MS932 = Charset.forName("windows-31j");

    private static String cp(int... codePoints) {
        return new String(codePoints, 0, codePoints.length);
    }

    private static void assertUnchangedAndUnreported(String in) {
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        assertTrue(r.replacements().isEmpty(), () -> "置き換え: " + r.replacements());
        assertTrue(r.unconvertibles().isEmpty(), () -> "変換不可: " + r.unconvertibles());
    }

    /** MS932 で往復（エンコード→デコード）させると別の文字列になる、つまり MS932 では表せないことを確かめる。 */
    private static void assertNotRepresentableInMs932(String s) {
        assertNotEquals(s, new String(s.getBytes(MS932), MS932), () -> s + " は MS932 でも表せる");
    }

    /**
     * JIS X 0213 の対応表（JIS式）と MS932 とで、同じ字に別の符号位置を割り当てている記号。
     * JIS式の符号位置は JIS X 0213 の文字なのでそのまま残る。MS932式の符号位置（全角形など）は
     * JIS X 0213 にも MJ にもないため、勝手に置き換えずに変換不可として報告する。
     */
    @ParameterizedTest(name = "{0}: JIS式 U+{1} はそのまま、MS932式 U+{2} は変換不可")
    @CsvSource(delimiter = '|', value = {
            "波ダッシュ / 全角チルダ    | 301C | FF5E",
            "マイナス / 全角ハイフンマイナス | 2212 | FF0D",
            "全角ダッシュ / 水平線     | 2014 | 2015",
            "セント                 | 00A2 | FFE0",
            "ポンド                 | 00A3 | FFE1",
            "否定                   | 00AC | FFE2",
            "破線の縦線             | 00A6 | FFE4",
            "逆斜線                 | 005C | FF3C",
    })
    void JIS式とMS932式で符号位置が異なる記号(String name, String jisHex, String ms932Hex) {
        String jis = cp(Integer.parseInt(jisHex, 16));
        String ms932 = cp(Integer.parseInt(ms932Hex, 16));

        assertUnchangedAndUnreported(jis);

        String in = "a" + jis + ms932 + "b";
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        assertTrue(r.replacements().isEmpty(), () -> "置き換え: " + r.replacements());
        assertEquals(1, r.unconvertibles().size(), () -> "変換不可: " + r.unconvertibles());
        assertEquals(new Unconvertible(2, 3, ms932, Optional.empty(), UnconvertibleReason.NOT_MJ_CHARACTER),
                r.unconvertibles().get(0));
    }

    @Test
    void 二重縦線と平行記号は_どちらも_JIS_X_0213の文字() {
        // MS932 では 0x8161 が U+2225（∥）になるが、JIS X 0213 では U+2016（‖）が 1-01-34、U+2225 が 1-02-52
        assertUnchangedAndUnreported(cp(0x2016, 0x2225));
    }

    @Test
    void 円記号とオーバーラインは_JIS_X_0213の文字() {
        // JIS X 0201 由来の 0x5C・0x7E と取り違えやすい。¥（U+00A5）は 1-01-79、‾（U+203E）は 1-01-17
        assertUnchangedAndUnreported(cp(0x00A5, 0x203E));
    }

    @Test
    void Shift_JISの2バイト目が0x5Cになる字はそのまま残る() {
        // ソ 表 能 十 予 貼 噂 構 は MS932 で2バイト目が 0x5C（\）になる。バイト単位で扱うと壊れやすい
        String in = "ソ表能十予貼噂構";
        for (char c : in.toCharArray()) {
            byte[] b = String.valueOf(c).getBytes(MS932);
            assertEquals(2, b.length, () -> c + " のバイト数");
            assertEquals(0x5C, b[1], () -> c + " の2バイト目");
        }
        assertUnchangedAndUnreported(in);
        assertUnchangedAndUnreported("C:\\表\\ソフト");
    }

    @Test
    void NEC特殊文字は_JIS_X_0213の文字としてそのまま残る() {
        // ① ㈱ № ≒ ∪ は MS932 の13区（NEC特殊文字）。JIS X 0213 にも含まれる
        assertUnchangedAndUnreported("①㈱№≒∪");
    }

    @Test
    void IBM拡張漢字の晴はMJ文字として晴に置き換える() {
        // U+FA12（晴、CJK互換漢字）は MS932 では IBM拡張文字だが、JIS X 0213 にはない。
        // MJ030199 の「実装したUCS」で、JIS包摂規準・UCS統合規則により U+6674（晴、1-32-18）になる
        String in = cp(0xFA12);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(cp(0x6674), r.text());
        assertEquals(1, r.replacements().size());
        assertTrue(r.unconvertibles().isEmpty());
        assertEquals(new Replacement(0, 1, in, "MJ030199", cp(0x6674), "1-32-18", Basis.JIS_UNIFICATION_RULE),
                r.replacements().get(0));
    }

    @Test
    void IBM拡張漢字の﨑は_JIS_X_0213の文字としてそのまま残る() {
        // U+FA11（﨑）は MS932 では IBM拡張文字、JIS X 0213 では 1-47-82
        assertUnchangedAndUnreported(cp(0xFA11));
    }

    @Test
    void MS932で表せないJIS_X_0213の字はそのまま残る() {
        // 鷗 彅 繫 黑 は JIS X 0213 の第3・第4水準などにあり、MS932 にはない
        String in = "森鷗外 草彅 繫 黑";
        assertNotRepresentableInMs932(in);
        assertUnchangedAndUnreported(in);
    }

    @Test
    void サロゲートペアの𠮷は吉に置き換え_位置はUTF16で数える() {
        // 𠮷（U+20BB7）は MS932 では表せず、UTF-16 では2単位（サロゲートペア）になる
        String yoshi = cp(0x20BB7);
        String in = "株式会社" + yoshi + "野家";
        assertNotRepresentableInMs932(in);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("株式会社吉野家", r.text());
        assertTrue(r.unconvertibles().isEmpty(), () -> "変換不可: " + r.unconvertibles());
        assertEquals(1, r.replacements().size());
        assertEquals(new Replacement(4, 6, yoshi, "MJ032129", "吉", "1-21-40", Basis.JIS_UNIFICATION_RULE),
                r.replacements().get(0));
    }

    @Test
    void 混在した文字列でも_位置と置き換えが崩れない() {
        String yoshi = cp(0x20BB7);
        String in = "〜" + yoshi + "～髙" + cp(0xFA12) + "ソ表";
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("〜吉～高" + cp(0x6674) + "ソ表", r.text());
        assertEquals(3, r.replacements().size(), () -> "置き換え: " + r.replacements());
        assertEquals(1, r.replacements().get(0).start());
        assertEquals(3, r.replacements().get(0).end());
        assertEquals("髙", r.replacements().get(1).original());
        assertEquals(4, r.replacements().get(1).start());
        assertEquals(5, r.replacements().get(2).start());
        assertEquals(new Unconvertible(3, 4, "～", Optional.empty(), UnconvertibleReason.NOT_MJ_CHARACTER),
                r.unconvertibles().get(0));
        assertEquals(1, r.unconvertibles().size());
    }
}
