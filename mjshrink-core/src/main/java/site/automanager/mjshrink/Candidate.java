/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.Objects;

/**
 * オプションの情報源（{@link FallbackSource}）にある縮退候補1件。
 *
 * <p>{@link CandidateChooser} に渡される。また、候補が複数あって選べなかった字
 * （{@link UnconvertibleReason#AMBIGUOUS_FALLBACK}）の報告に、候補の一覧として付く。
 * 文字列の値は MJ縮退マップと、IPAの参照プログラムに同梱の JISX0213_UCS.json の表記のまま持つ。
 *
 * <p>例: MJ000007「㐄」の告示582号別表第四 その二の候補は
 * {@code Candidate[replacement=牛, jisX0213=1-21-77, source=KOKUJI_582_APPENDIX4_PART2, rank=第1順位, kanjiPolicy=常用漢字, jisLevel=1]}
 * と {@code Candidate[replacement=井, jisX0213=1-16-70, source=KOKUJI_582_APPENDIX4_PART2, rank=第2順位, kanjiPolicy=常用漢字, jisLevel=1]}。
 *
 * @param replacement 置き換え先の文字（JIS X 0213 の範囲の文字）
 * @param jisX0213    置き換え先の JIS X 0213 の面区点番号（例: {@code 1-21-77}）
 * @param source      情報源
 * @param rank        順位（告示582号別表第四 その二の「第1順位」「第2順位」。ほかの情報源では空文字列）
 * @param kanjiPolicy 置き換え先の漢字施策（「常用漢字」「人名用漢字」。どちらでもなければ空文字列）
 * @param jisLevel    置き換え先の JIS水準（「1」〜「4」。水準のない字は空文字列）
 */
public record Candidate(String replacement, String jisX0213, FallbackSource source, String rank,
                        String kanjiPolicy, String jisLevel) {

    /** 告示582号別表第四の第1順位を表す {@link #rank()} の値。 */
    public static final String FIRST_RANK = "第1順位";

    /**
     * 候補を作る。
     *
     * @param replacement 置き換え先の文字
     * @param jisX0213    置き換え先の面区点番号
     * @param source      情報源
     * @param rank        順位（なければ空文字列）
     * @param kanjiPolicy 漢字施策（なければ空文字列）
     * @param jisLevel    JIS水準（なければ空文字列）
     * @throws NullPointerException いずれかの引数が {@code null} の場合
     */
    public Candidate {
        Objects.requireNonNull(replacement);
        Objects.requireNonNull(jisX0213);
        Objects.requireNonNull(source);
        Objects.requireNonNull(rank);
        Objects.requireNonNull(kanjiPolicy);
        Objects.requireNonNull(jisLevel);
    }
}
