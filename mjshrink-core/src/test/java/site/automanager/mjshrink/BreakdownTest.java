/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * README の「縮退する字としない字の内訳」と {@code docs/breakdown.md} に書いた件数を確かめる
 * （README・docs を直したら、ここも合わせる）。
 *
 * <p>全字の結果そのものは {@link ResultsFingerprintTest} が守る。このテストは、文書の分け方での件数が
 * 文書と一致していることだけを確かめる。
 */
class BreakdownTest {

    private static final MjShrinker DEFAULT = MjShrinker.getDefault();
    private static final MjShrinker ALL_SOURCES = DEFAULT.withOptions(
            ShrinkOptions.builder().enable(FallbackSource.values()).build());

    private static ShrinkData data;

    @BeforeAll
    static void load() {
        data = ShrinkData.load(MjShrinker.class.getClassLoader());
    }

    /** 1つの符号位置を変換した結果を、文書の分け方で表す。置き換えは根拠、変換不可は理由も付ける。 */
    private static String kind(ShrinkResult r) {
        if (!r.unconvertibles().isEmpty()) {
            return "U." + r.unconvertibles().get(0).reason().name();
        }
        if (!r.replacements().isEmpty()) {
            return "R." + r.replacements().get(0).basis().name();
        }
        return "KEEP";
    }

    private static boolean isSurrogate(int cp) {
        return cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE;
    }

    private static Map<String, Integer> countCodePoints(MjShrinker s, boolean assignedOnly) {
        Map<String, Integer> m = new TreeMap<>();
        for (int cp = 0; cp <= Character.MAX_CODE_POINT; cp++) {
            if (assignedOnly && (isSurrogate(cp) || Character.getType(cp) == Character.UNASSIGNED)) {
                continue;
            }
            String k = kind(s.shrink(Character.toString(cp)));
            m.merge(k, 1, Integer::sum);
            if (k.startsWith("R.")) {
                m.merge("R", 1, Integer::sum);   // 根拠を問わず、縮退した字の数
            }
        }
        return m;
    }

    @Test
    void すべての符号位置を1つずつ変換したときの内訳() {
        Map<String, Integer> m = countCodePoints(DEFAULT, false);
        assertEquals(11_306, m.get("KEEP"), "そのまま通る");
        assertEquals(12_561, m.get("R"), "縮退する");
        assertEquals(10_295, m.get("R.KOSEKI_TOITSU_PARENT"));
        assertEquals(1_778, m.get("R.KOKUJI_582_APPENDIX4_PART1"));
        assertEquals(218, m.get("R.JIS_UNIFICATION_RULE"));
        assertEquals(171, m.get("R.MINICHI_2842"));
        assertEquals(93, m.get("R.MINJI_5202"));
        assertEquals(5, m.get("R.KOSEKI_TOITSU_PARENT_AND_MINICHI_2842"));
        assertEquals(1, m.get("R.EXCEPTION_LIST"));
        assertEquals(29_981, m.get("U.NO_CANDIDATE"), "MJ文字だが縮退しない（候補なし）");
        assertEquals(11, m.get("U.EXCLUDED_BY_EXCEPTION_LIST"), "MJ文字だが縮退しない（例外リスト）");
        assertEquals(1_057_949, m.get("U.NOT_MJ_CHARACTER"), "MJ文字ではない（割り当てのない符号位置を含む）");
        assertEquals(2_048, m.get("U.UNPAIRED_SURROGATE"), "サロゲート（U+D800〜U+DFFF）を1つだけ渡した場合");
        assertEquals(256, m.get("U.UNKNOWN_VARIATION_SEQUENCE"), "異体字セレクタ単体");
        assertEquals(Character.MAX_CODE_POINT + 1, m.entrySet().stream()
                .filter(e -> !e.getKey().startsWith("R.")).mapToInt(Map.Entry::getValue).sum());
    }

    @Test
    void Java21で割り当て済みの字だけを数えたときのMJ文字ではない字() {
        // 割り当て済みかどうかは実行中の JDK の Unicode の版で決まる。文書の値は Java 21（Unicode 15.1）で数えたもの
        assumeTrue(Runtime.version().feature() == 21, "Java 21 でだけ確かめる");
        Map<String, Integer> m = countCodePoints(DEFAULT, true);
        assertEquals(232_604, m.get("U.NOT_MJ_CHARACTER"));
        int privateUse = 0;
        for (int cp = 0; cp <= Character.MAX_CODE_POINT; cp++) {
            if (Character.getType(cp) == Character.PRIVATE_USE) {
                privateUse++;
            }
        }
        assertEquals(137_468, privateUse, "私用領域");
        // ほかの分類は、割り当て済みの字に限っても、すべての符号位置と同じ
        Map<String, Integer> all = countCodePoints(DEFAULT, false);
        for (String k : List.of("KEEP", "R", "U.NO_CANDIDATE", "U.EXCLUDED_BY_EXCEPTION_LIST", "U.UNKNOWN_VARIATION_SEQUENCE")) {
            assertEquals(all.get(k), m.get(k), k);
        }
    }

    @Test
    void 候補なしの字の中身() {
        int none = 0;
        int optionalOnly = 0;
        int rejectedAsDifferent = 0;
        int rejectedWithOptional = 0;
        for (Map.Entry<String, Decision> e : DEFAULT.decisions().entrySet()) {
            if (!(e.getValue() instanceof Decision.NoConversion n) || n.reason() != UnconvertibleReason.NO_CANDIDATE) {
                continue;
            }
            ShrinkMapEntry entry = data.entries.get(e.getKey());
            boolean inDefaultSources = !entry.get(MapCandidate.Source.JIS_UNIFICATION_RULE).isEmpty()
                    || !entry.get(MapCandidate.Source.KOSEKI).isEmpty()
                    || entry.get(MapCandidate.Source.KOKUJI_582_APPENDIX4).stream().anyMatch(c -> "一".equals(c.table()));
            boolean inOptionalSources = !entry.get(MapCandidate.Source.DICTIONARY).isEmpty()
                    || !entry.get(MapCandidate.Source.READING_SHAPE).isEmpty()
                    || entry.get(MapCandidate.Source.KOKUJI_582_APPENDIX4).stream().anyMatch(c -> "二".equals(c.table()));
            if (entry.candidates().isEmpty()) {
                none++;
            } else if (inDefaultSources) {
                // 既定の情報源の候補が、戸籍の通達で「別字」とされて除かれた
                rejectedAsDifferent++;
                if (inOptionalSources) {
                    rejectedWithOptional++;
                }
            } else if (inOptionalSources) {
                optionalOnly++;
            }
        }
        assertEquals(23_011, none, "縮退マップに候補が1つもない");
        assertEquals(8_186, optionalOnly, "既定で使わない情報源にだけ候補がある");
        assertEquals(68, rejectedAsDifferent, "既定の情報源の候補が「別字」として除かれた");
        assertEquals(13, rejectedWithOptional, "そのうち、既定で使わない情報源にも候補がある");
        assertEquals(31_265, none + optionalOnly + rejectedAsDifferent);
    }

    @Test
    void 文書に載せた例() {
        assertEquals(UnconvertibleReason.NO_CANDIDATE, reason(DEFAULT, "MJ000005"));      // 㐁 候補が1つもない
        assertEquals(UnconvertibleReason.NO_CANDIDATE, reason(ALL_SOURCES, "MJ000005"));
        assertEquals("㐁", data.mjByText.entrySet().stream()
                .filter(e -> e.getValue().equals("MJ000005") && e.getKey().codePointCount(0, e.getKey().length()) == 1)
                .map(Map.Entry::getKey).findFirst().orElseThrow());
        assertEquals(UnconvertibleReason.NO_CANDIDATE, DEFAULT.shrink(Character.toString(0x3416)).unconvertibles().get(0).reason());
        assertEquals("乱", ALL_SOURCES.shrink(Character.toString(0x3416)).text());   // 㐖 告示582号その二にだけ候補
        assertEquals(UnconvertibleReason.NO_CANDIDATE, DEFAULT.shrink(Character.toString(0x3B0C)).unconvertibles().get(0).reason());
        assertEquals("景", ALL_SOURCES.shrink(Character.toString(0x3B0C)).text());   // 㬌 戸籍では「景」は別字
    }

    @Test
    void 既定で使わない情報源をすべて有効にしたときの内訳() {
        Map<String, Integer> m = countCodePoints(ALL_SOURCES, false);
        int fallback = m.getOrDefault("R.FALLBACK_KOKUJI_582_APPENDIX4_PART2", 0)
                + m.getOrDefault("R.FALLBACK_DICTIONARY_RELATED", 0)
                + m.getOrDefault("R.FALLBACK_READING_SHAPE_ANALOGY", 0);
        assertEquals(6_105, fallback, "オプションの情報源で縮退する");
        assertEquals(1_620, m.get("U.AMBIGUOUS_FALLBACK"));
        assertEquals(22_256, m.get("U.NO_CANDIDATE"));
        assertEquals(11_306, m.get("KEEP"));
    }

    private static UnconvertibleReason reason(MjShrinker s, String mjName) {
        return ((Decision.NoConversion) s.decide(mjName).orElseThrow()).reason();
    }
}
