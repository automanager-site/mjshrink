/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 *
 * このクラスの選択手順は、IPAの参照プログラム「MJ縮退マップから一意な選択」
 * MJ2JISX0213.es Ver.0.2.1 の関数「一意な変換」を Java に移したものです。
 *   https://github.com/mandel59/mj2jisx0213
 *   Copyright (c) 2015 Information-technology Promotion Agency, Japan
 *   MIT License（全文は META-INF/third_party/mj2jisx0213/LICENSE）
 */
package site.automanager.mjshrink;

import site.automanager.mjshrink.MapCandidate.Source;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 既定ポリシー: MJ2JISX0213.es の「一意な変換」を忠実に再現する。
 *
 * <ol start="0">
 *   <li>例外リスト（exceptions.js）にあれば、それに従う</li>
 *   <li>JIS包摂規準・UCS統合規則があれば、その先頭の候補</li>
 *   <li>法務省戸籍法関連通達・通知（別字の除外、民二5202号、戸籍統一文字の親字・正字とホップ数、
 *       民一2842号の無印、常用漢字→人名用漢字→JIS水準の順）</li>
 *   <li>法務省告示582号別表第四 その一の先頭の候補（第1順位）</li>
 *   <li>いずれもなければ変換しない</li>
 * </ol>
 *
 * <p>「辞書類等による関連字」「読み・字形による類推」「法務省告示582号別表第四 その二」は使わない。
 * 参照プログラムの細部（配列の順序、件数の比較、最小値の選び方）もそのまま写している。
 */
final class UniqueSelection {

    static final String KIND_PARENT = "戸籍統一文字情報 親字・正字";
    static final String KIND_2842 = "民一2842号通達別表 誤字俗字・正字一覧表";
    static final String KIND_5202 = "民二5202号通知別表 正字・俗字等対照表";
    static final String NOTE_DIFFERENT_CHARACTER = "別字";
    static final String NOTE_UNMARKED = "無印";
    static final String POLICY_JOYO = "常用漢字";
    static final String POLICY_JINMEI = "人名用漢字";
    /** 参照プログラムが「変換先なし」の意味で使う「＿」（FULLWIDTH LOW LINE）。 */
    static final String NO_TARGET_UCS = "U+FF3F";

    /** 例外リストの1件。 */
    record ExceptionEntry(String mjName, String jisX0213, String ucs) {
    }

    private final Map<String, ExceptionEntry> exceptions;

    UniqueSelection(Map<String, ExceptionEntry> exceptions) {
        this.exceptions = Map.copyOf(exceptions);
    }

    Decision decide(ShrinkMapEntry entry) {
        String mj = entry.mjName();

        // 0. 例外の処理
        ExceptionEntry ex = exceptions.get(mj);
        if (ex != null) {
            if (ex.ucs().equals(NO_TARGET_UCS)) {
                return new Decision.NoConversion(mj, UnconvertibleReason.EXCLUDED_BY_EXCEPTION_LIST);
            }
            return new Decision.Convert(mj, CodePoints.parseUcs(ex.ucs()), ex.jisX0213(), Basis.EXCEPTION_LIST);
        }

        // 1. JIS包摂規準・UCS統合規則
        List<MapCandidate> jisRule = entry.get(Source.JIS_UNIFICATION_RULE);
        if (!jisRule.isEmpty()) {
            return convert(mj, jisRule.get(0), Basis.JIS_UNIFICATION_RULE);
        }

        // 2. 法務省戸籍法関連通達・通知
        List<MapCandidate> koseki = entry.get(Source.KOSEKI);
        List<MapCandidate> kokuji = entry.get(Source.KOKUJI_582_APPENDIX4);
        if (!koseki.isEmpty()) {
            // 2.1 別字とされるUCSを、戸籍・告示582号（・辞書類）の候補から除く
            Set<String> different = new HashSet<>();
            for (MapCandidate c : koseki) {
                if (NOTE_DIFFERENT_CHARACTER.equals(c.note())) {
                    different.add(c.ucs());
                }
            }
            if (!different.isEmpty()) {
                koseki = reject(koseki, different);
                kokuji = reject(kokuji, different);
            }

            // 2.2 一つなら、それを選ぶ
            if (koseki.size() == 1) {
                MapCandidate c = koseki.get(0);
                return convert(mj, c, Basis.ofKosekiKind(c.kind()));
            } else if (koseki.size() > 1) {
                // 二つ以上で、民二5202号のものが一つだけあれば、それを選ぶ
                List<MapCandidate> f = whereKind(koseki, KIND_5202);
                if (f.size() == 1) {
                    return convert(mj, f.get(0), Basis.MINJI_5202);
                }
                // 戸籍統一文字情報 親字・正字のうち、ホップ数が最小のもの
                List<MapCandidate> result = whereKind(koseki, KIND_PARENT);
                Integer minHops = null;
                for (MapCandidate c : result) {
                    if (c.hops() != null && (minHops == null || c.hops() < minHops)) {
                        minHops = c.hops();
                    }
                }
                List<MapCandidate> nearest = new ArrayList<>();
                for (MapCandidate c : result) {
                    if (minHops != null && minHops.equals(c.hops())) {
                        nearest.add(c);
                    }
                }
                result = nearest;

                if (result.size() == 1) {
                    return convert(mj, result.get(0), Basis.KOSEKI_TOITSU_PARENT);
                } else if (result.size() > 1) {
                    // 民一2842号通達別表（無印）を参照する
                    List<MapCandidate> gozoku = new ArrayList<>();
                    for (MapCandidate c : koseki) {
                        if (KIND_2842.equals(c.kind()) && NOTE_UNMARKED.equals(c.note())) {
                            gozoku.add(c);
                        }
                    }
                    if (!gozoku.isEmpty()) {
                        List<MapCandidate> merged = new ArrayList<>(result);
                        merged.addAll(gozoku);
                        // 出現回数がちょうど2回のUCS（参照プログラムと同じく、初出順）
                        Map<String, Integer> counts = new LinkedHashMap<>();
                        for (MapCandidate c : merged) {
                            counts.merge(c.ucs(), 1, Integer::sum);
                        }
                        List<String> twice = new ArrayList<>();
                        counts.forEach((ucs, n) -> {
                            if (n == 2) {
                                twice.add(ucs);
                            }
                        });
                        if (twice.size() == 1) {
                            for (MapCandidate c : merged) {
                                if (c.ucs().equals(twice.get(0))) {
                                    return convert(mj, c, Basis.KOSEKI_TOITSU_PARENT_AND_MINICHI_2842);
                                }
                            }
                        }
                        return byKanjiPolicy(mj, merged, Basis.KOSEKI_TOITSU_PARENT);
                    }
                    return byKanjiPolicy(mj, result, Basis.KOSEKI_TOITSU_PARENT);
                } else {
                    // 戸籍統一文字情報 親字・正字がないもの
                    return byKanjiPolicy(mj, whereKind(koseki, KIND_2842), Basis.MINICHI_2842);
                }
            }
            // 別字を除いた結果、候補がなくなった場合は 3. に進む
        }

        // 3. 法務省告示582号別表第四 その一（先頭の候補。データ上は第1順位が先に来る）
        for (MapCandidate c : kokuji) {
            if ("一".equals(c.table())) {
                return convert(mj, c, Basis.KOKUJI_582_APPENDIX4_PART1);
            }
        }

        // 4. 候補なし
        return new Decision.NoConversion(mj, UnconvertibleReason.NO_CANDIDATE);
    }

    /**
     * 漢字施策とJIS水準で決める: 常用漢字が一つならそれ、常用漢字がなく人名用漢字が一つならそれ、
     * 常用漢字がなく人名用漢字が複数なら水準が最小のもの（同じなら先のもの）。
     * それ以外は参照プログラムでは変換先が未定義になるため、変換しない。
     */
    private static Decision byKanjiPolicy(String mj, List<MapCandidate> list, Basis basis) {
        List<MapCandidate> joyo = new ArrayList<>();
        List<MapCandidate> jinmei = new ArrayList<>();
        for (MapCandidate c : list) {
            if (POLICY_JOYO.equals(c.policy())) {
                joyo.add(c);
            } else if (POLICY_JINMEI.equals(c.policy())) {
                jinmei.add(c);
            }
        }
        MapCandidate chosen = null;
        if (joyo.size() == 1) {
            chosen = joyo.get(0);
        } else if (joyo.isEmpty() && jinmei.size() == 1) {
            chosen = jinmei.get(0);
        } else if (joyo.isEmpty() && jinmei.size() > 1) {
            // underscore の _.min と同じ: 比較値が「より小さい」ときだけ更新する（同値なら先のもの）
            double last = Double.POSITIVE_INFINITY;
            for (MapCandidate c : jinmei) {
                Double v = c.levelForComparison();
                if (v != null && v < last) {
                    chosen = c;
                    last = v;
                }
            }
        }
        if (chosen == null) {
            return new Decision.NoConversion(mj, UnconvertibleReason.UNDETERMINED);
        }
        return convert(mj, chosen, basis);
    }

    private static Decision convert(String mj, MapCandidate c, Basis basis) {
        return new Decision.Convert(mj, CodePoints.parseUcs(c.ucs()), c.jisX0213(), basis);
    }

    private static List<MapCandidate> whereKind(List<MapCandidate> list, String kind) {
        List<MapCandidate> out = new ArrayList<>();
        for (MapCandidate c : list) {
            if (kind.equals(c.kind())) {
                out.add(c);
            }
        }
        return out;
    }

    private static List<MapCandidate> reject(List<MapCandidate> list, Set<String> ucs) {
        List<MapCandidate> out = new ArrayList<>();
        for (MapCandidate c : list) {
            if (!ucs.contains(c.ucs())) {
                out.add(c);
            }
        }
        return out;
    }
}
