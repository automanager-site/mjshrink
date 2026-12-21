/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 実データ（mjshrink-data）での変換のテスト。
 * 期待値は既定ポリシー（MJ2JISX0213.es の「一意な変換」）で導き、MJ縮退マップ Ver.1.2.0 と
 * MJ文字情報一覧表 Ver.006.02 の実データで確認したもの。
 */
class MjShrinkerTest {

    private static final MjShrinker SHRINKER = MjShrinker.getDefault();

    private static String cp(int... codePoints) {
        return new String(codePoints, 0, codePoints.length);
    }

    private static Replacement onlyReplacement(ShrinkResult r) {
        assertEquals(1, r.replacements().size(), () -> "置き換え: " + r.replacements());
        assertTrue(r.unconvertibles().isEmpty(), () -> "変換不可: " + r.unconvertibles());
        return r.replacements().get(0);
    }

    private static Unconvertible onlyUnconvertible(ShrinkResult r) {
        assertEquals(1, r.unconvertibles().size(), () -> "変換不可: " + r.unconvertibles());
        assertTrue(r.replacements().isEmpty(), () -> "置き換え: " + r.replacements());
        return r.unconvertibles().get(0);
    }

    @Test
    void mj041450_戸籍統一文字情報の親字正字で校になる() {
        String in = cp(0x24CBD); // MJ041450 実装したUCS
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("校", r.text());
        Replacement rep = onlyReplacement(r);
        assertEquals(new Replacement(0, 2, in, "MJ041450", "校", "1-25-27", Basis.KOSEKI_TOITSU_PARENT), rep);
    }

    @Test
    void mj031883_原になり_辞書類の源は使わない() {
        // 縮退マップでは 告示582号別表第四 その一（第1順位）も「原」だが、参照プログラムは
        // 法務省戸籍法関連通達・通知を先に見るため、根拠は民二5202号通知別表になる（一意な変換表と同じ）。
        String in = cp(0x20A64); // MJ031883
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("原", r.text());
        Replacement rep = onlyReplacement(r);
        assertEquals(Optional.of("MJ031883"), rep.mjName());
        assertEquals("1-24-22", rep.jisX0213());
        assertEquals(Basis.MINJI_5202, rep.basis());
    }

    @Test
    void mj000131_告示582号別表第四その一で仙になる() {
        // 戸籍の情報がなく、告示582号別表第四 その一（第1順位）だけで決まる字。
        // 辞書類等による関連字には 僲・僊 もあるが、既定では見ない。
        String in = cp(0x34A8); // MJ000131
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("仙", r.text());
        Replacement rep = onlyReplacement(r);
        assertEquals(Optional.of("MJ000131"), rep.mjName());
        assertEquals("1-32-71", rep.jisX0213());
        assertEquals(Basis.KOKUJI_582_APPENDIX4_PART1, rep.basis());
    }

    @Test
    void mj059589_辞書類等の候補しかないIVS付きの字は変換不可で_セレクタも残る() {
        String in = cp(0x2D6DD, 0xE0101); // MJ059589 IVS
        ShrinkResult r = SHRINKER.shrink("a" + in + "b");
        assertEquals("a" + in + "b", r.text());
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(new Unconvertible(1, 5, in, Optional.of("MJ059589"), UnconvertibleReason.NO_CANDIDATE), u);
    }

    @Test
    void mj007582_候補なしは変換不可() {
        String in = cp(0x5278); // MJ007582
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(Optional.of("MJ007582"), u.mjName());
        assertEquals(UnconvertibleReason.NO_CANDIDATE, u.reason());
    }

    @Test
    void mj006457_例外リストが_JIS包摂規準より優先される() {
        // JIS包摂規準・UCS統合規則では 亟（U+4E9F）だが、例外リストでは 丞（U+4E1E）
        String in = cp(0x4E9F, 0xE0102); // MJ006457 IVS
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("丞", r.text());
        assertEquals(new Replacement(0, 3, in, "MJ006457", "丞", "1-30-71", Basis.EXCEPTION_LIST), onlyReplacement(r));
    }

    @Test
    void mj016011_例外リストで漫になる() {
        String in = cp(0x6FAB, 0xE0100); // MJ016011 IVS
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("漫", r.text());
        assertEquals(Basis.EXCEPTION_LIST, onlyReplacement(r).basis());
    }

    @Test
    void mj019374_例外リストで変換先なしとされた字は変換不可() {
        String in = cp(0x7B01); // MJ019374
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text()); // 「＿」には置き換えない
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(Optional.of("MJ019374"), u.mjName());
        assertEquals(UnconvertibleReason.EXCLUDED_BY_EXCEPTION_LIST, u.reason());
    }

    @Test
    void 位置はUTF16のインデックスで_出現順に報告される() {
        String mj041450 = cp(0x24CBD);
        String mj059589 = cp(0x2D6DD, 0xE0101);
        String emoji = cp(0x1F600);
        String in = "A" + mj041450 + "校" + mj059589 + emoji + cp(0x20A64);
        ShrinkResult r = SHRINKER.shrink(in);

        assertEquals("A校校" + mj059589 + emoji + "原", r.text());
        assertEquals(2, r.replacements().size());
        assertEquals(1, r.replacements().get(0).start());
        assertEquals(3, r.replacements().get(0).end());
        assertEquals(10, r.replacements().get(1).start());
        assertEquals(12, r.replacements().get(1).end());

        assertEquals(2, r.unconvertibles().size());
        Unconvertible u0 = r.unconvertibles().get(0);
        assertEquals(4, u0.start());
        assertEquals(8, u0.end());
        assertEquals(mj059589, in.substring(u0.start(), u0.end()));
        Unconvertible u1 = r.unconvertibles().get(1);
        assertEquals(new Unconvertible(8, 10, emoji, Optional.empty(), UnconvertibleReason.NOT_MJ_CHARACTER), u1);
        assertTrue(!r.isFullyConverted());
    }

    @Test
    void 入力での位置を出力での位置に変えられる() {
        String mj041450 = cp(0x24CBD);                 // 2単位 → 校（1単位）
        String mj059589 = cp(0x2D6DD, 0xE0101);        // 4単位、変換不可でそのまま残る
        String mj006457 = cp(0x4E9F, 0xE0102);         // 3単位 → 丞（1単位）
        String in = "A" + mj041450 + "校" + mj059589 + mj006457 + "z";
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("A校校" + mj059589 + "丞z", r.text());

        assertEquals(0, r.outputIndexOf(0));
        assertEquals(1, r.outputIndexOf(1));            // 置き換えた字の始まり
        assertEquals(2, r.outputIndexOf(3));            // 置き換えた字の終わり
        assertEquals(3, r.outputIndexOf(4));            // 変換不可の字の始まり
        assertEquals(5, r.outputIndexOf(6));            // 変換不可の字の途中（長さは変わらない）
        assertEquals(7, r.outputIndexOf(8));
        assertEquals(8, r.outputIndexOf(11));
        assertEquals(r.text().length(), r.outputIndexOf(in.length()));

        for (Replacement rep : r.replacements()) {
            assertEquals(rep.replacement(), r.text().substring(r.outputIndexOf(rep.start()), r.outputIndexOf(rep.end())));
        }
        for (Unconvertible u : r.unconvertibles()) {
            assertEquals(u.original(), r.text().substring(r.outputIndexOf(u.start()), r.outputIndexOf(u.end())));
        }
    }

    @Test
    void 置き換えた字の途中や範囲外の位置は出力での位置に変えられない() {
        String in = cp(0x20BB7) + "野";                  // 𠮷（2単位）→ 吉
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("吉野", r.text());
        assertThrows(IllegalArgumentException.class, () -> r.outputIndexOf(1));
        assertThrows(IndexOutOfBoundsException.class, () -> r.outputIndexOf(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> r.outputIndexOf(in.length() + 1));
        assertEquals(0, SHRINKER.shrink("").outputIndexOf(0));
    }

    @Test
    void 登録されていないIVSはセレクタを付けたまま残し_変換不可として報告する() {
        String in = "校" + cp(0xE01EF);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(new Unconvertible(0, 3, in, Optional.empty(), UnconvertibleReason.UNKNOWN_VARIATION_SEQUENCE), u);
    }

    @Test
    void 先頭にある単独の異体字セレクタも切り離さずに報告する() {
        String in = cp(0xFE00) + "a";
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(0, u.start());
        assertEquals(1, u.end());
        assertEquals(UnconvertibleReason.UNKNOWN_VARIATION_SEQUENCE, u.reason());
    }

    @Test
    void 複数のセレクタが続く場合も1文字として扱う() {
        String in = cp(0x2D6DD, 0xE0101, 0xE0102);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        Unconvertible u = onlyUnconvertible(r);
        assertEquals(in, u.original());
        assertEquals(UnconvertibleReason.UNKNOWN_VARIATION_SEQUENCE, u.reason());
    }

    @Test
    void ASCIIと半角カタカナとJIS_X_0213の文字はそのまま残し_報告しない() {
        // 﨑（U+FA11）は JIS X 0213 の 1-47-82、か゚（U+304B U+309A）は 1-04-87
        // 半角カタカナ（JIS X 0201、U+FF61〜U+FF9F）は JIS X 0213 に含まれないが、対象外として報告しない
        String in = "Hello, 世界。﨑 ｱｲｳ " + cp(0x304B, 0x309A) + "\t\n" + cp(0xFF61) + cp(0xFF9F);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals(in, r.text());
        assertTrue(r.replacements().isEmpty());
        assertTrue(r.unconvertibles().isEmpty(), () -> "変換不可: " + r.unconvertibles());
        assertTrue(r.isFullyConverted());
        assertEquals("", SHRINKER.shrink("").text());
    }

    @Test
    void 半角カタカナの範囲外の半角形は報告する() {
        // U+FFA0（HALFWIDTH HANGUL FILLER）は半角カタカナの範囲（U+FF61〜U+FF9F）の外で、MJ・JIS X 0213 にもない
        String in = cp(0xFFA0);
        Unconvertible u = onlyUnconvertible(SHRINKER.shrink(in));
        assertEquals(new Unconvertible(0, 1, in, Optional.empty(), UnconvertibleReason.NOT_MJ_CHARACTER), u);
    }

    @Test
    void セレクタ付きの半角カタカナは_登録されていない異体字シーケンスとして報告する() {
        String in = "ｱ" + cp(0xFE00);
        Unconvertible u = onlyUnconvertible(SHRINKER.shrink(in));
        assertEquals(new Unconvertible(0, 2, in, Optional.empty(), UnconvertibleReason.UNKNOWN_VARIATION_SEQUENCE), u);
    }

    @Test
    void 対になっていないサロゲートは壊れた文字列として報告し_そのまま残す() {
        String high = String.valueOf((char) 0xD842);   // 𠮷（U+20BB7 = D842 DFB7）の上位だけ
        String low = String.valueOf((char) 0xDFB7);    // 下位だけ
        for (String in : new String[] {high, low}) {
            ShrinkResult r = SHRINKER.shrink(in);
            assertEquals(in, r.text());
            assertEquals(new Unconvertible(0, 1, in, Optional.empty(), UnconvertibleReason.UNPAIRED_SURROGATE),
                    onlyUnconvertible(r));
        }
        // 文字列の途中で切れた上位、順序が逆の対、正しい対
        String in = "髙" + high + "a" + low + high + cp(0x20BB7);
        ShrinkResult r = SHRINKER.shrink(in);
        assertEquals("高" + high + "a" + low + high + "吉", r.text());
        assertEquals(2, r.replacements().size());
        assertEquals(java.util.List.of(
                new Unconvertible(1, 2, high, Optional.empty(), UnconvertibleReason.UNPAIRED_SURROGATE),
                new Unconvertible(3, 4, low, Optional.empty(), UnconvertibleReason.UNPAIRED_SURROGATE),
                new Unconvertible(4, 5, high, Optional.empty(), UnconvertibleReason.UNPAIRED_SURROGATE)),
                r.unconvertibles());
    }

    @Test
    void 対になっていないサロゲートに続く異体字セレクタは_まとめて1文字として報告する() {
        String in = String.valueOf((char) 0xD842) + cp(0xE0100);
        Unconvertible u = onlyUnconvertible(SHRINKER.shrink(in));
        assertEquals(new Unconvertible(0, 3, in, Optional.empty(), UnconvertibleReason.UNPAIRED_SURROGATE), u);
    }

    @Test
    void JIS_X_0213にない髙はMJ文字として高に置き換える() {
        // 髙（U+9AD9）は JIS X 0213 に含まれない（Windows の拡張文字）。MJ文字として縮退マップに従う。
        ShrinkResult r = SHRINKER.shrink("髙橋");
        assertEquals("高橋", r.text());
        Replacement rep = onlyReplacement(r);
        assertEquals(0, rep.start());
        assertEquals(1, rep.end());
        assertEquals("高", rep.replacement());
        assertEquals(SHRINKER.mjNameOf("髙"), rep.mjName());
    }

    @Test
    void 一覧表で複数のIVSを持つ字は_どちらのIVSでも引ける() {
        assertEquals(Optional.of("MJ059399"), SHRINKER.mjNameOf(cp(0x2B9E4, 0xE0100)));
        assertEquals(Optional.of("MJ059399"), SHRINKER.mjNameOf(cp(0x535A, 0xE010A)));
    }

    @Test
    void MJ文字図形名から判定を引ける() {
        Decision d = SHRINKER.decide("MJ041450").orElseThrow();
        Decision.Convert c = assertInstanceOf(Decision.Convert.class, d);
        assertEquals("校", c.replacement());
        assertEquals(Optional.empty(), SHRINKER.decide("MJ999999"));
    }

    /**
     * 根拠の種類ごとの件数。IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 の「備考」の件数と同じ
     * （全件の突き合わせは mjshrink-tools の verify-unique-map プロファイルで行う）。
     */
    @Test
    void 全字の判定の内訳が一意な変換表と同じ() {
        Map<Basis, Integer> basis = new EnumMap<>(Basis.class);
        Map<UnconvertibleReason, Integer> reasons = new EnumMap<>(UnconvertibleReason.class);
        for (Decision d : SHRINKER.decisions().values()) {
            if (d instanceof Decision.Convert c) {
                basis.merge(c.basis(), 1, Integer::sum);
            } else {
                reasons.merge(((Decision.NoConversion) d).reason(), 1, Integer::sum);
            }
        }
        assertEquals(58862, SHRINKER.decisions().size());
        assertEquals(14508, basis.get(Basis.JIS_UNIFICATION_RULE));
        assertEquals(10754, basis.get(Basis.KOSEKI_TOITSU_PARENT));
        assertEquals(5, basis.get(Basis.KOSEKI_TOITSU_PARENT_AND_MINICHI_2842));
        assertEquals(244, basis.get(Basis.MINICHI_2842));
        assertEquals(108, basis.get(Basis.MINJI_5202));
        assertEquals(1959, basis.get(Basis.KOKUJI_582_APPENDIX4_PART1));
        // 例外リスト19字 = 置き換え6字 + 変換先なし（「＿」）13字
        assertEquals(6, basis.get(Basis.EXCEPTION_LIST));
        assertEquals(13, reasons.get(UnconvertibleReason.EXCLUDED_BY_EXCEPTION_LIST));
        assertEquals(31265, reasons.get(UnconvertibleReason.NO_CANDIDATE));
        assertEquals(null, reasons.get(UnconvertibleReason.UNDETERMINED));
    }

    @Test
    void データの生成元が読める() {
        Map<String, String> p = SHRINKER.dataProperties();
        assertEquals("1.2.0", p.get("shrinkMap.version"));
        assertEquals("006.02", p.get("mji.version"));
    }

    // ---- README の「名寄せに使う」の例（README を直したら、ここも合わせる） ----

    private enum Match { SAME, DIFFERENT, NEEDS_REVIEW }

    private static Match compare(MjShrinker shrinker, String x, String y) {
        ShrinkResult a = shrinker.shrink(x);
        ShrinkResult b = shrinker.shrink(y);
        if (a.text().equals(b.text())) {
            return Match.SAME;
        }
        if (!a.isFullyConverted() || !b.isFullyConverted()) {
            return Match.NEEDS_REVIEW;
        }
        return Match.DIFFERENT;
    }

    private static String fold(String s) {
        StringBuilder b = new StringBuilder(s.length());
        s.codePoints().forEach(c -> {
            if (c >= 0xFF01 && c <= 0xFF5E) {
                c -= 0xFEE0;
            } else if (c >= 0x3041 && c <= 0x3096) {
                c += 0x60;
            }
            b.appendCodePoint(c);
        });
        return b.toString();
    }

    @Test
    void READMEの名寄せの例() {
        assertEquals(Match.SAME, compare(SHRINKER, "髙橋", "高橋"));
        assertEquals(Match.SAME, compare(SHRINKER, cp(0x20BB7) + "田", "吉田"));
        assertEquals(Match.DIFFERENT, compare(SHRINKER, "斎藤", "齋藤"));
        assertEquals(Match.NEEDS_REVIEW, compare(SHRINKER, cp(0x3416) + "田", "乱田"));
        assertEquals(Match.NEEDS_REVIEW, compare(SHRINKER, "ＡＢＣ商事", "ABC商事"));
        assertEquals(Match.DIFFERENT, compare(SHRINKER, "たかはし", "タカハシ"));
        assertEquals(Match.SAME, compare(SHRINKER, fold("ＡＢＣ商事"), fold("ABC商事")));
        assertEquals(Match.SAME, compare(SHRINKER, fold("たかはし"), fold("タカハシ")));
        // JIS X 0213 の範囲の字どうしは揃えない
        String kept = "斎齋齊辺邊邉";
        ShrinkResult r = SHRINKER.shrink(kept);
        assertEquals(kept, r.text());
        assertTrue(r.replacements().isEmpty() && r.unconvertibles().isEmpty());
    }

    // ---- README の「「が」が「か」と濁点に分かれていて…」の例（README を直したら、ここも合わせる） ----

    private static final Pattern KANA_WITH_MARK =
            Pattern.compile("[\\u3041-\\u3096\\u309D\\u30A1-\\u30FA\\u30FD][\\u3099\\u309A]");

    static String composeKanaMarks(String s) {
        return KANA_WITH_MARK.matcher(s).replaceAll(
                m -> Matcher.quoteReplacement(Normalizer.normalize(m.group(), Normalizer.Form.NFC)));
    }

    @Test
    void READMEの濁点を合成する例() {
        String nfd = Normalizer.normalize("がぱゞヴヷ", Normalizer.Form.NFD);
        assertEquals(cp(0x304B, 0x3099, 0x306F, 0x309A, 0x309D, 0x3099, 0x30A6, 0x3099, 0x30EF, 0x3099), nfd);

        // そのまま渡すと、濁点 U+3099 は変換不可。分かれた「ぱ」は分かれたまま範囲内として残る
        ShrinkResult raw = SHRINKER.shrink(nfd);
        assertEquals(nfd, raw.text());
        assertEquals(4, raw.unconvertibles().size());
        assertTrue(raw.unconvertibles().stream().allMatch(
                u -> u.original().equals(cp(0x3099)) && u.reason() == UnconvertibleReason.NOT_MJ_CHARACTER));
        assertTrue(SHRINKER.shrink(cp(0x306F, 0x309A)).isFullyConverted());

        // 合成してから渡すと、1文字のかなになる
        ShrinkResult composed = SHRINKER.shrink(composeKanaMarks(nfd));
        assertEquals("がぱゞヴヷ", composed.text());
        assertTrue(composed.isFullyConverted());

        // 1文字にできない組（か゚ は JIS X 0213 の結合文字列）と CJK互換漢字（塚 U+FA10）は変わらない。NFC なら 塚 は変わる
        String other = cp(0x304B, 0x309A, 0xFA10);
        assertEquals(other, composeKanaMarks(other));
        assertEquals(cp(0x304B, 0x309A, 0x585A), Normalizer.normalize(other, Normalizer.Form.NFC));
        ShrinkResult kept = SHRINKER.shrink(composeKanaMarks(other));
        assertEquals(other, kept.text());
        assertTrue(kept.replacements().isEmpty() && kept.unconvertibles().isEmpty());
    }
}
