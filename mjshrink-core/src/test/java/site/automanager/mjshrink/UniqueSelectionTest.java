/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;
import site.automanager.mjshrink.MapCandidate.Source;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 既定ポリシーの各分岐を、作った候補で確かめる（MJ2JISX0213.es の「一意な変換」と同じ結果になること）。 */
class UniqueSelectionTest {

    private static final String P = UniqueSelection.KIND_PARENT;
    private static final String G = UniqueSelection.KIND_2842;
    private static final String S = UniqueSelection.KIND_5202;

    private final UniqueSelection selection = new UniqueSelection(Map.of(
            "MJ000900", new UniqueSelection.ExceptionEntry("MJ000900", "1-30-71", "U+4E1E"),
            "MJ000901", new UniqueSelection.ExceptionEntry("MJ000901", "1-01-18", "U+FF3F")));

    /** 候補を組み立てる小さなビルダー。 */
    private static final class Entry {
        final Map<Source, List<MapCandidate>> map = new EnumMap<>(Source.class);

        Entry add(Source s, String ucs, String kind, String note, Integer hops, String table, String level, String policy) {
            map.computeIfAbsent(s, k -> new ArrayList<>())
                    .add(new MapCandidate(s, "1-01-01", ucs, kind, note, hops, table, "", level, policy));
            return this;
        }

        Entry koseki(String ucs, String kind, String note, Integer hops, String policy, String level) {
            return add(Source.KOSEKI, ucs, kind, note, hops, "", level, policy);
        }

        Entry koseki(String ucs, String kind, String note, Integer hops) {
            return koseki(ucs, kind, note, hops, "", "1");
        }

        ShrinkMapEntry build(String mj) {
            return new ShrinkMapEntry(mj, map, "");
        }
    }

    private Decision decide(Entry e) {
        return selection.decide(e.build("MJ000001"));
    }

    private static Decision.Convert convert(String ucs, Basis basis) {
        return new Decision.Convert("MJ000001", CodePoints.parseUcs(ucs), "1-01-01", basis);
    }

    @Test
    void 例外リストが最優先() {
        Entry e = new Entry().add(Source.JIS_UNIFICATION_RULE, "U+4E9F", "", "", null, "", "1", "");
        assertEquals(new Decision.Convert("MJ000900", "丞", "1-30-71", Basis.EXCEPTION_LIST),
                selection.decide(e.build("MJ000900")));
        assertEquals(new Decision.NoConversion("MJ000901", UnconvertibleReason.EXCLUDED_BY_EXCEPTION_LIST),
                selection.decide(e.build("MJ000901")));
    }

    @Test
    void JIS包摂規準は先頭の候補() {
        Entry e = new Entry()
                .add(Source.JIS_UNIFICATION_RULE, "U+6821", "", "", null, "", "1", "")
                .add(Source.JIS_UNIFICATION_RULE, "U+539F", "", "", null, "", "1", "")
                .koseki("U+4E00", P, "", 1);
        assertEquals(convert("U+6821", Basis.JIS_UNIFICATION_RULE), decide(e));
    }

    @Test
    void 戸籍の候補が一つなら_その種別が根拠になる() {
        assertEquals(convert("U+6821", Basis.MINICHI_2842), decide(new Entry().koseki("U+6821", G, "俗字", null)));
        assertEquals(convert("U+6821", Basis.KOSEKI_TOITSU_PARENT), decide(new Entry().koseki("U+6821", P, "", 2)));
    }

    @Test
    void 別字を除いて候補がなくなれば告示582号に進み_告示からも別字を除く() {
        Entry e = new Entry()
                .koseki("U+6821", G, "別字", null)
                .add(Source.KOKUJI_582_APPENDIX4, "U+6821", "", "", null, "一", "1", "")
                .add(Source.KOKUJI_582_APPENDIX4, "U+539F", "", "", null, "一", "1", "");
        assertEquals(convert("U+539F", Basis.KOKUJI_582_APPENDIX4_PART1), decide(e));
    }

    @Test
    void 民二5202号が一つだけなら_それを選ぶ() {
        Entry e = new Entry().koseki("U+6821", P, "", 1).koseki("U+539F", S, "", null);
        assertEquals(convert("U+539F", Basis.MINJI_5202), decide(e));
    }

    @Test
    void 親字正字はホップ数が最小のもの() {
        Entry e = new Entry().koseki("U+6821", P, "", 2).koseki("U+539F", P, "", 1).koseki("U+4E00", P, "", 3);
        assertEquals(convert("U+539F", Basis.KOSEKI_TOITSU_PARENT), decide(e));
    }

    @Test
    void 最小ホップが複数なら_民一2842号の無印と重なるもの() {
        Entry e = new Entry()
                .koseki("U+6821", P, "", 1)
                .koseki("U+539F", P, "", 1)
                .koseki("U+539F", G, "無印", null);
        assertEquals(convert("U+539F", Basis.KOSEKI_TOITSU_PARENT_AND_MINICHI_2842), decide(e));
    }

    @Test
    void 重なりで決まらなければ_常用漢字_人名用漢字_JIS水準の順() {
        // 無印の候補がない場合: 常用漢字が一つ
        Entry joyo = new Entry()
                .koseki("U+6821", P, "", 1, "", "1")
                .koseki("U+539F", P, "", 1, "常用漢字", "1");
        assertEquals(convert("U+539F", Basis.KOSEKI_TOITSU_PARENT), decide(joyo));

        // 人名用漢字が複数: 水準が最小のもの（同じなら先のもの）
        Entry jinmei = new Entry()
                .koseki("U+6821", P, "", 1, "人名用漢字", "2")
                .koseki("U+539F", P, "", 1, "人名用漢字", "1")
                .koseki("U+4E00", P, "", 1, "人名用漢字", "1");
        assertEquals(convert("U+539F", Basis.KOSEKI_TOITSU_PARENT), decide(jinmei));

        // 水準が空（参照プログラムでは "" < 1 が真）は 0 として比べる
        Entry emptyLevel = new Entry()
                .koseki("U+6821", P, "", 1, "人名用漢字", "1")
                .koseki("U+539F", P, "", 1, "人名用漢字", "");
        assertEquals(convert("U+539F", Basis.KOSEKI_TOITSU_PARENT), decide(emptyLevel));
    }

    @Test
    void 無印と合わせても重なりが一つに決まらなければ_合わせた候補を漢字施策で選ぶ() {
        // 合わせた一覧では 常用漢字の 原 が2回現れる（親字・正字と無印）。参照プログラムは
        // 「常用漢字がちょうど一つ」の条件を満たさないため変換先を決められない。
        Entry e = new Entry()
                .koseki("U+6821", P, "", 1, "常用漢字", "1")
                .koseki("U+539F", P, "", 1, "常用漢字", "1")
                .koseki("U+6821", G, "無印", null, "常用漢字", "1")
                .koseki("U+539F", G, "無印", null, "常用漢字", "1");
        assertEquals(new Decision.NoConversion("MJ000001", UnconvertibleReason.UNDETERMINED), decide(e));
    }

    @Test
    void 親字正字がなければ_民一2842号を漢字施策で選ぶ() {
        Entry e = new Entry()
                .koseki("U+6821", G, "俗字", null, "人名用漢字", "1")
                .koseki("U+539F", G, "俗字", null, "常用漢字", "1");
        assertEquals(convert("U+539F", Basis.MINICHI_2842), decide(e));
    }

    @Test
    void 告示582号はその一だけを見る_その二と辞書類は使わない() {
        Entry e = new Entry()
                .add(Source.KOKUJI_582_APPENDIX4, "U+6821", "", "", null, "二", "1", "")
                .add(Source.DICTIONARY, "U+539F", "", "", null, "", "1", "")
                .add(Source.READING_SHAPE, "U+4E00", "", "", null, "", "1", "");
        assertEquals(new Decision.NoConversion("MJ000001", UnconvertibleReason.NO_CANDIDATE), decide(e));
    }
}
