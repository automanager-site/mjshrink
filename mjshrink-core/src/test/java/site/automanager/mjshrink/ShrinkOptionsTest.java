/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ShrinkOptions} と {@link MjShrinker#withOptions(ShrinkOptions)} を確かめる。
 * 期待値は MJ縮退マップ Ver.1.2.0 の実データで確認したもの。
 */
class ShrinkOptionsTest {

    private static final MjShrinker DEFAULT = MjShrinker.getDefault();

    private static MjShrinker with(ShrinkOptions.Builder b) {
        return DEFAULT.withOptions(b.build());
    }

    private static String cp(int... cps) {
        StringBuilder b = new StringBuilder();
        for (int c : cps) {
            b.appendCodePoint(c);
        }
        return b.toString();
    }

    private static Map<String, Integer> count(MjShrinker s) {
        Map<String, Integer> m = new TreeMap<>();
        s.decisions().values().forEach(d -> m.merge(d instanceof Decision.Convert c ? c.basis().name()
                : ((Decision.NoConversion) d).reason().name(), 1, Integer::sum));
        return m;
    }

    // ---- 既定 ----

    @Test
    void 何も指定しなければ既定ポリシーと同じ() {
        MjShrinker s = DEFAULT.withOptions(ShrinkOptions.DEFAULT);
        assertEquals(DEFAULT.decisions(), s.decisions());
        assertSame(ShrinkOptions.DEFAULT, DEFAULT.options());
        String in = "髙橋" + cp(0x3416) + "～Ａ" + cp(0x2D6DD, 0xE0101);
        assertEquals(DEFAULT.shrink(in), s.shrink(in));
        assertEquals("ShrinkOptions[sources=[], chooser=SINGLE_ONLY, replaceMs932Symbols=false, jisRange=IPA_JISX0213_UCS]",
                ShrinkOptions.DEFAULT.toString());
    }

    @Test
    void 元のインスタンスは変わらず_オプションは引き継がない() {
        MjShrinker part2 = with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2));
        assertEquals(31265, count(DEFAULT).get("NO_CANDIDATE"));
        assertEquals(DEFAULT.decisions(), part2.withOptions(ShrinkOptions.DEFAULT).decisions());
        MjShrinker dict = part2.withOptions(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED).build());
        assertFalse(count(dict).containsKey("FALLBACK_KOKUJI_582_APPENDIX4_PART2"));
    }

    // ---- 告示582号別表第四 その二 ----

    @Test
    void その二_候補が1つならその字に置き換える() {
        MjShrinker s = with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2));
        String in = cp(0x3416);   // 㐖 MJ000013、その二の候補は 乱（第1順位）のみ
        assertEquals(Optional.of("MJ000013"), DEFAULT.mjNameOf(in));
        ShrinkResult r = s.shrink(in);
        assertEquals("乱", r.text());
        assertEquals(List.of(new Replacement(0, 1, in, "MJ000013", "乱", "1-45-80", Basis.FALLBACK_KOKUJI_582_APPENDIX4_PART2)),
                r.replacements());
        assertTrue(Basis.FALLBACK_KOKUJI_582_APPENDIX4_PART2.isOption());
        assertEquals("（オプション）法務省告示582号別表第四 その二", r.replacements().get(0).basis().label());
        // 既定ポリシーでは候補なし
        assertEquals(UnconvertibleReason.NO_CANDIDATE, DEFAULT.shrink(in).unconvertibles().get(0).reason());
    }

    @Test
    void その二_候補が2つなら既定では選ばず候補の一覧を報告する() {
        MjShrinker s = with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2));
        String in = cp(0x3404, 0xE0101);   // 㐄 MJ000007、牛（第1順位）と 井（第2順位）
        List<Candidate> expected = List.of(
                new Candidate("牛", "1-21-77", FallbackSource.KOKUJI_582_APPENDIX4_PART2, "第1順位", "常用漢字", "1"),
                new Candidate("井", "1-16-70", FallbackSource.KOKUJI_582_APPENDIX4_PART2, "第2順位", "常用漢字", "1"));
        ShrinkResult r = s.shrink(in);
        assertEquals(in, r.text());
        assertEquals(List.of(new Unconvertible(0, 3, in, Optional.of("MJ000007"), UnconvertibleReason.AMBIGUOUS_FALLBACK, expected)),
                r.unconvertibles());
        // decide() にも同じ候補が付く
        assertEquals(Optional.of(new Decision.NoConversion("MJ000007", UnconvertibleReason.AMBIGUOUS_FALLBACK, expected)),
                s.decide("MJ000007"));
    }

    @Test
    void その二_第1順位で選ぶ() {
        MjShrinker s = with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)
                .chooser(CandidateChooser.FIRST_RANK));
        assertEquals("牛", s.shrink(cp(0x3404, 0xE0101)).text());
        // 㐩 MJ000021 は 井（第2順位）だけ。SINGLE_ONLY なら置き換え、FIRST_RANK なら選ばない
        String in = cp(0x3429);
        assertEquals(Optional.of("MJ000021"), DEFAULT.mjNameOf(in));
        Unconvertible u = s.shrink(in).unconvertibles().get(0);
        assertEquals(UnconvertibleReason.AMBIGUOUS_FALLBACK, u.reason());
        assertEquals(List.of("井"), u.candidates().stream().map(Candidate::replacement).toList());
        assertEquals("井", with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)).shrink(in).text());
    }

    @Test
    void その二_戸籍の通達で別字とされた候補も除かない() {
        // 褔 MJ024067（衣偏）: 民一2842号では 福 は別字。既定ポリシーでは除くため候補なし
        String in = cp(0x8914);
        assertEquals(Optional.of("MJ024067"), DEFAULT.mjNameOf(in));
        assertEquals(UnconvertibleReason.NO_CANDIDATE, DEFAULT.shrink(in).unconvertibles().get(0).reason());
        assertEquals("福", with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)).shrink(in).text());
    }

    // ---- 辞書類等による関連字・読み・字形による類推 ----

    @Test
    void 辞書類_候補が2つなら選ばない() {
        MjShrinker s = with(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED));
        Decision.NoConversion n = (Decision.NoConversion) s.decide("MJ059589").orElseThrow();
        assertEquals(UnconvertibleReason.AMBIGUOUS_FALLBACK, n.reason());
        assertEquals(List.of("衛", "衞"), n.candidates().stream().map(Candidate::replacement).toList());
        assertEquals(List.of("", ""), n.candidates().stream().map(Candidate::rank).toList());
    }

    @Test
    void 辞書類_戸籍の通達で別字とされた候補も除かない() {
        // 㬌 MJ001633: 民一2842号では 景 は別字
        String in = cp(0x3B0C);
        assertEquals(Optional.of("MJ001633"), DEFAULT.mjNameOf(in));
        ShrinkResult r = with(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED)).shrink(in);
        assertEquals("景", r.text());
        assertEquals(Basis.FALLBACK_DICTIONARY_RELATED, r.replacements().get(0).basis());
    }

    @Test
    void 情報源ごとと全部の件数() {
        Map<String, Integer> part2 = count(with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)));
        assertEquals(4828, part2.get("FALLBACK_KOKUJI_582_APPENDIX4_PART2"));
        assertEquals(1345, part2.get("AMBIGUOUS_FALLBACK"));
        Map<String, Integer> dict = count(with(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED)));
        assertEquals(1299, dict.get("FALLBACK_DICTIONARY_RELATED"));
        assertEquals(410, dict.get("AMBIGUOUS_FALLBACK"));
        Map<String, Integer> reading = count(with(ShrinkOptions.builder().enable(FallbackSource.READING_SHAPE_ANALOGY)));
        assertEquals(406, reading.get("FALLBACK_READING_SHAPE_ANALOGY"));
        assertFalse(reading.containsKey("AMBIGUOUS_FALLBACK"));

        Map<String, Integer> all = count(with(ShrinkOptions.builder().enable(FallbackSource.values())));
        assertEquals(4828, all.get("FALLBACK_KOKUJI_582_APPENDIX4_PART2"));
        assertEquals(1222, all.get("FALLBACK_DICTIONARY_RELATED"));
        assertEquals(406, all.get("FALLBACK_READING_SHAPE_ANALOGY"));
        assertEquals(1743, all.get("AMBIGUOUS_FALLBACK"));
        assertEquals(23066, all.get("NO_CANDIDATE"));
        // 既定ポリシーの結果は変わらない
        assertEquals(14508, all.get("JIS_UNIFICATION_RULE"));
        assertEquals(13, all.get("EXCLUDED_BY_EXCEPTION_LIST"));
        Map<String, Integer> firstRank = count(with(ShrinkOptions.builder().enable(FallbackSource.values())
                .chooser(CandidateChooser.FIRST_RANK)));
        assertEquals(5715, firstRank.get("FALLBACK_KOKUJI_582_APPENDIX4_PART2"));
    }

    @Test
    void 既定ポリシーで判定が決まる字には使わない() {
        MjShrinker all = with(ShrinkOptions.builder().enable(FallbackSource.values()));
        DEFAULT.decisions().forEach((mj, d) -> {
            boolean noCandidate = d instanceof Decision.NoConversion n && n.reason() == UnconvertibleReason.NO_CANDIDATE;
            if (!noCandidate) {
                assertEquals(d, all.decide(mj).orElseThrow(), mj);
            }
        });
    }

    @Test
    void 試す順を変えられ_選べなければあとの情報源は試さない() {
        String in = cp(0x3707);   // 㜇 MJ000672: その二は 嬈、辞書類は 恚
        assertEquals(Optional.of("MJ000672"), DEFAULT.mjNameOf(in));
        assertEquals("嬈", with(ShrinkOptions.builder().enable(FallbackSource.values())).shrink(in).text());
        assertEquals("恚", with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2, FallbackSource.DICTIONARY_RELATED)
                .order(FallbackSource.DICTIONARY_RELATED, FallbackSource.KOKUJI_582_APPENDIX4_PART2)).shrink(in).text());

        CandidateChooser neverDictionary = (mj, source, cs) -> source == FallbackSource.DICTIONARY_RELATED
                ? Optional.empty() : CandidateChooser.SINGLE_ONLY.choose(mj, source, cs);
        Unconvertible u = with(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2, FallbackSource.DICTIONARY_RELATED)
                .order(FallbackSource.DICTIONARY_RELATED, FallbackSource.KOKUJI_582_APPENDIX4_PART2).chooser(neverDictionary))
                .shrink(in).unconvertibles().get(0);
        assertEquals(UnconvertibleReason.AMBIGUOUS_FALLBACK, u.reason());
        assertEquals(FallbackSource.DICTIONARY_RELATED, u.candidates().get(0).source());
    }

    @Test
    void 独自の選び方_常用漢字を優先する() {
        CandidateChooser joyoFirst = (mjName, source, candidates) -> {
            List<Candidate> joyo = candidates.stream().filter(c -> c.kanjiPolicy().equals("常用漢字")).toList();
            return joyo.size() == 1 ? Optional.of(joyo.get(0)) : CandidateChooser.SINGLE_ONLY.choose(mjName, source, candidates);
        };
        MjShrinker s = with(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED).chooser(joyoFirst));
        // 衛（常用漢字）と 衞（人名用漢字でも常用漢字でもない）
        Decision d = s.decide("MJ059589").orElseThrow();
        assertEquals(new Decision.Convert("MJ059589", "衛", "1-17-50", Basis.FALLBACK_DICTIONARY_RELATED), d);
    }

    @Test
    void 選び方が不正な値を返したら止める() {
        ShrinkOptions.Builder b = ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED);
        assertThrows(IllegalStateException.class, () -> DEFAULT.withOptions(b.chooser((m, s, c) -> null).build()));
        Candidate foreign = new Candidate("A", "1-03-33", FallbackSource.DICTIONARY_RELATED, "", "", "");
        assertThrows(IllegalStateException.class, () -> DEFAULT.withOptions(b.chooser((m, s, c) -> Optional.of(foreign)).build()));
        assertThrows(UnsupportedOperationException.class, () -> DEFAULT.withOptions(b.chooser((m, s, c) -> {
            c.clear();
            return Optional.empty();
        }).build()));
    }

    @Test
    void オプションの置き換え先はもう一度変換しても変わらない() {
        MjShrinker all = with(ShrinkOptions.builder().enable(FallbackSource.values()).replaceMs932Symbols(true));
        all.decisions().values().forEach(d -> {
            if (d instanceof Decision.Convert c) {
                ShrinkResult r = all.shrink(c.replacement());
                assertEquals(c.replacement(), r.text(), c.mjName());
                assertTrue(r.isFullyConverted(), c.mjName());
            }
        });
    }

    // ---- MS932 系の記号 ----

    private static final String MS932 = "～－―￠￡￢￤＼＇＂";
    private static final String JIS = cp(0x301C, 0x2212, 0x2014, 0xA2, 0xA3, 0xAC, 0xA6, 0x5C, 0x27, 0x22);

    @Test
    void MS932系の記号を置き換える() {
        MjShrinker s = with(ShrinkOptions.builder().replaceMs932Symbols(true));
        ShrinkResult r = s.shrink(MS932);
        assertEquals(JIS, r.text());
        assertEquals(10, r.replacements().size());
        assertEquals(new Replacement(0, 1, "～", Optional.empty(), cp(0x301C), "1-01-33", Basis.MS932_SYMBOL), r.replacements().get(0));
        assertTrue(r.isFullyConverted());
        // 既定では置き換えない
        assertEquals(10, DEFAULT.shrink(MS932).unconvertibles().size());
    }

    @Test
    void MS932系の記号の表の裏付け() {
        Map<String, ShrinkData.JisInfo> ipa = ShrinkData.loadJisTable().byUcs();
        Charset ms932 = Charset.forName("windows-31j");
        assertEquals(10, Ms932Symbols.TABLE.size());
        Ms932Symbols.TABLE.forEach((from, to) -> {
            String src = Character.toString(from);
            // 置き換え先の面区点番号は IPA の表と一致する
            assertEquals(to.jisX0213(), ipa.get(String.format("U+%04X", to.replacement().codePointAt(0))).jisX0213(), src);
            // 元の字は MS932 で書き出せ、MJ文字ではなく、IPA の表の範囲外
            assertEquals(src, new String(src.getBytes(ms932), ms932));
            assertEquals(Optional.empty(), DEFAULT.mjNameOf(src));
            assertEquals(UnconvertibleReason.NOT_MJ_CHARACTER, DEFAULT.shrink(src).unconvertibles().get(0).reason());
        });
    }

    // ---- JIS X 0213 の範囲 ----

    @Test
    void 既定の範囲では全角英数字を報告する() {
        ShrinkResult r = DEFAULT.shrink("Ａ１（");
        assertEquals(3, r.unconvertibles().size());
        assertEquals(UnconvertibleReason.NOT_MJ_CHARACTER, r.unconvertibles().get(0).reason());
    }

    @Test
    void JDKの表では全角英数字をそのまま残す() {
        MjShrinker s = with(ShrinkOptions.builder().jisRange(JisRange.JDK_SJIS_0213));
        String fullwidth = "Ａ１（～－＇＂＼￥￣ｱ";
        ShrinkResult r = s.shrink(fullwidth + "髙");
        assertEquals(fullwidth + "高", r.text());
        assertTrue(r.isFullyConverted());
        // IPA の表にあって JDK で書き出せない2字は報告する
        ShrinkResult r2 = s.shrink(cp(0x203E, 0xA5));
        assertEquals(List.of(UnconvertibleReason.NOT_MJ_CHARACTER, UnconvertibleReason.NOT_MJ_CHARACTER),
                r2.unconvertibles().stream().map(Unconvertible::reason).toList());
        assertTrue(DEFAULT.shrink(cp(0x203E, 0xA5)).isFullyConverted());
    }

    @Test
    void 範囲内なら記号の置き換えより優先してそのまま残す() {
        MjShrinker s = with(ShrinkOptions.builder().jisRange(JisRange.JDK_SJIS_0213).replaceMs932Symbols(true));
        ShrinkResult r = s.shrink(MS932);
        // JDK の表で範囲内: ～ － ＼ ＇ ＂。範囲外: ― ￠ ￡ ￢ ￤
        assertEquals("～－" + cp(0x2014, 0xA2, 0xA3, 0xAC, 0xA6) + "＼＇＂", r.text());
        assertEquals(List.of("―", "￠", "￡", "￢", "￤"), r.replacements().stream().map(Replacement::original).toList());
    }

    @Test
    void 範囲を利用者が与える() {
        JisRange everything = JisRange.custom("everything", c -> true);
        assertEquals("everything", everything.toString());
        ShrinkResult r = with(ShrinkOptions.builder().jisRange(everything)).shrink("髙～");
        assertEquals("髙～", r.text());
        assertTrue(r.replacements().isEmpty() && r.unconvertibles().isEmpty());
        // 異体字セレクタ付きの字は範囲の判定に使わない
        String ivs = cp(0x2D6DD, 0xE0101);
        assertEquals(UnconvertibleReason.NO_CANDIDATE,
                with(ShrinkOptions.builder().jisRange(everything)).shrink(ivs).unconvertibles().get(0).reason());
        // 対になっていないサロゲートは、範囲がすべてを含んでいても報告する
        assertEquals(UnconvertibleReason.UNPAIRED_SURROGATE,
                with(ShrinkOptions.builder().jisRange(everything)).shrink(String.valueOf((char) 0xDC00))
                        .unconvertibles().get(0).reason());
    }

    // ---- 置き換え先が範囲外 ----

    /** MS932（windows-31j）で書き出せる字だけを範囲にする。 */
    private static JisRange ms932Range() {
        Charset ms932 = Charset.forName("windows-31j");
        return JisRange.custom("MS932", c -> ms932.newEncoder().canEncode(Character.toString(c)));
    }

    @Test
    void 範囲を狭めると置き換え先が範囲外の字は変換不可として報告する() {
        MjShrinker s = with(ShrinkOptions.builder().jisRange(ms932Range()));
        // 𩸽 U+29E3D・俱 U+4FF1・鷗 U+9DD7 は、既定ポリシーでは自分自身に置き換わる（JIS X 0213 の字）が、MS932 にはない
        // 𠮷 U+20BB7 は MS932 にある 吉 に置き換わる。髙 U+9AD9 は MS932 にあるので範囲内としてそのまま残す
        String hokke = cp(0x29E3D);
        String yoshi = cp(0x20BB7);
        ShrinkResult r = s.shrink(hokke + "\u4FF1\u9DD7" + yoshi + "髙");
        assertEquals(hokke + "\u4FF1\u9DD7吉髙", r.text());
        assertEquals(List.of(yoshi), r.replacements().stream().map(Replacement::original).toList());
        assertEquals(List.of(
                new Unconvertible(0, 2, hokke, Optional.of("MJ055217"), UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE),
                new Unconvertible(2, 3, "\u4FF1", Optional.of("MJ006798"), UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE),
                new Unconvertible(3, 4, "\u9DD7", Optional.of("MJ029690"), UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE)),
                r.unconvertibles());
        assertFalse(r.isFullyConverted());
        // decide も shrink と食い違わない。範囲を変えていないインスタンスでは置き換え先を引ける
        assertEquals(Optional.of(new Decision.NoConversion("MJ029690", UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE)),
                s.decide("MJ029690"));
        assertTrue(DEFAULT.decide("MJ029690").orElseThrow() instanceof Decision.Convert);
    }

    @Test
    void 範囲を狭めても置き換えた字はすべて範囲内() {
        Charset ms932 = Charset.forName("windows-31j");
        MjShrinker s = with(ShrinkOptions.builder().jisRange(ms932Range()).enable(FallbackSource.values()));
        MjShrinker wide = with(ShrinkOptions.builder().enable(FallbackSource.values()));
        int outOfRange = 0;
        for (Map.Entry<String, Decision> e : s.decisions().entrySet()) {
            Decision d = e.getValue();
            if (d instanceof Decision.Convert c) {
                assertTrue(ms932.newEncoder().canEncode(c.replacement()), c.mjName());
                assertEquals(wide.decisions().get(e.getKey()), d);
            } else if (((Decision.NoConversion) d).reason() == UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE) {
                // 範囲を変えなければ置き換えていた字で、その置き換え先は MS932 にない
                Decision.Convert c = (Decision.Convert) wide.decisions().get(e.getKey());
                assertFalse(ms932.newEncoder().canEncode(c.replacement()), c.mjName());
                outOfRange++;
            } else {
                assertEquals(wide.decisions().get(e.getKey()), d);
            }
        }
        assertTrue(outOfRange > 0);
        // 既定ポリシーで置き換える 27,584字のうち、置き換え先が MS932 にないのは 6,989字
        assertEquals(6989, count(with(ShrinkOptions.builder().jisRange(ms932Range()))).get("REPLACEMENT_OUT_OF_RANGE"));
    }

    @Test
    void 記号の置き換え先が範囲外なら変換不可として報告する() {
        // ASCII だけを範囲にすると、＼→\ は範囲内、～→〜 は範囲外
        MjShrinker s = with(ShrinkOptions.builder().jisRange(JisRange.custom("ASCII", c -> c < 0x80)).replaceMs932Symbols(true));
        ShrinkResult r = s.shrink("＼～");
        assertEquals("\\～", r.text());
        assertEquals(List.of(new Replacement(0, 1, "＼", Optional.empty(), "\\", "1-01-32", Basis.MS932_SYMBOL)), r.replacements());
        assertEquals(List.of(new Unconvertible(1, 2, "～", Optional.empty(), UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE)),
                r.unconvertibles());
    }

    @Test
    void 既定と組み込みの範囲では置き換え先が範囲外にならない() {
        // 置き換え先はすべて IPA の表の字なので、既定の範囲では範囲外の報告は出ない（0.3.0 と同じ結果）
        Set<Integer> ipa = ShrinkData.loadJisTable().codePoints();
        MjShrinker all = with(ShrinkOptions.builder().enable(FallbackSource.values()));
        all.decisions().values().forEach(d -> {
            if (d instanceof Decision.Convert c) {
                c.replacement().codePoints().forEach(x -> assertTrue(ipa.contains(x) || MjShrinker.isJisX0201(x), c.mjName()));
            }
        });
        for (MjShrinker s : List.of(DEFAULT, all,
                with(ShrinkOptions.builder().jisRange(JisRange.JDK_SJIS_0213).enable(FallbackSource.values())))) {
            assertFalse(count(s).containsKey("REPLACEMENT_OUT_OF_RANGE"), s.options().toString());
        }
        assertEquals(DEFAULT.decisions(), with(ShrinkOptions.builder().jisRange(JisRange.JDK_SJIS_0213)).decisions());
    }

    // ---- ビルダー ----

    @Test
    void ビルダーの検査() {
        assertEquals(List.of(FallbackSource.KOKUJI_582_APPENDIX4_PART2, FallbackSource.READING_SHAPE_ANALOGY),
                ShrinkOptions.builder().enable(FallbackSource.READING_SHAPE_ANALOGY, FallbackSource.KOKUJI_582_APPENDIX4_PART2)
                        .build().sources());
        assertThrows(IllegalArgumentException.class, () -> ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED)
                .order(FallbackSource.READING_SHAPE_ANALOGY).build());
        assertThrows(IllegalArgumentException.class, () -> ShrinkOptions.builder()
                .enable(FallbackSource.DICTIONARY_RELATED, FallbackSource.READING_SHAPE_ANALOGY)
                .order(FallbackSource.DICTIONARY_RELATED, FallbackSource.DICTIONARY_RELATED).build());
        assertThrows(IllegalArgumentException.class, () -> ShrinkOptions.builder().order(FallbackSource.DICTIONARY_RELATED).build());
        assertThrows(NullPointerException.class, () -> ShrinkOptions.builder().enable((FallbackSource) null));
        assertThrows(NullPointerException.class, () -> ShrinkOptions.builder().chooser(null));
        assertThrows(NullPointerException.class, () -> ShrinkOptions.builder().jisRange(null));
        assertThrows(NullPointerException.class, () -> DEFAULT.withOptions(null));
        assertThrows(UnsupportedOperationException.class, () -> ShrinkOptions.DEFAULT.sources().clear());
    }
}
