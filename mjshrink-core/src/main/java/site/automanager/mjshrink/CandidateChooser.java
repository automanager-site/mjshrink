/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * オプションの情報源（{@link FallbackSource}）の候補から、置き換え先を1つ選ぶ方法。{@link ShrinkOptions} で指定する。
 *
 * <p>選ばなかった（空を返した）場合、その字は変換不可（{@link UnconvertibleReason#AMBIGUOUS_FALLBACK}）として、
 * 候補の一覧とともに報告される。そのあとの情報源は試さない。
 *
 * <p>独自の選び方を渡すこともできる。例: 常用漢字が1つだけなら、それを選ぶ。
 * <pre>{@code
 * CandidateChooser joyoFirst = (mjName, source, candidates) -> {
 *     List<Candidate> joyo = candidates.stream().filter(c -> c.kanjiPolicy().equals("常用漢字")).toList();
 *     return joyo.size() == 1 ? Optional.of(joyo.get(0)) : CandidateChooser.SINGLE_ONLY.choose(mjName, source, candidates);
 * };
 * }</pre>
 *
 * <p>実装は、複数のスレッドから同時に呼ばれてもよいようにすること。返す候補は、渡された一覧の要素でなければならない。
 */
@FunctionalInterface
public interface CandidateChooser {

    /**
     * 置き換え先が1種類（同じ文字の候補しかない）ならそれを選び、2種類以上なら選ばない。既定の選び方。
     *
     * <p>例: 「㐖」（候補 乱）→ 乱。「㐄」（候補 牛・井）→ 選ばない。
     */
    CandidateChooser SINGLE_ONLY = (mjName, source, candidates) ->
            distinctReplacements(candidates).size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();

    /**
     * 第1順位の候補の置き換え先が1種類ならそれを選ぶ。第1順位の候補がなければ選ばない。
     * 順位のない情報源（辞書類等による関連字、読み・字形による類推）では {@link #SINGLE_ONLY} と同じ。
     *
     * <p>例: 「㐄」（牛 第1順位、井 第2順位）→ 牛。「㐩」（井 第2順位のみ）→ 選ばない。
     */
    CandidateChooser FIRST_RANK = (mjName, source, candidates) -> {
        if (source != FallbackSource.KOKUJI_582_APPENDIX4_PART2) {
            return SINGLE_ONLY.choose(mjName, source, candidates);
        }
        List<Candidate> first = candidates.stream().filter(c -> Candidate.FIRST_RANK.equals(c.rank())).toList();
        return distinctReplacements(first).size() == 1 ? Optional.of(first.get(0)) : Optional.empty();
    };

    /**
     * 候補から置き換え先を1つ選ぶ。
     *
     * @param mjName     元の文字のMJ文字図形名
     * @param source     候補の情報源
     * @param candidates 候補（1件以上。縮退マップでの順序のまま、同じ内容の候補は1件にまとめてある。変更できない）
     * @return 選んだ候補。選ばない場合は空
     */
    Optional<Candidate> choose(String mjName, FallbackSource source, List<Candidate> candidates);

    private static Set<String> distinctReplacements(List<Candidate> candidates) {
        Set<String> s = new LinkedHashSet<>();
        for (Candidate c : candidates) {
            s.add(c.replacement());
        }
        return s;
    }
}
