/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.List;
import java.util.Objects;

/**
 * 1つのMJ文字図形名に対する判定。{@link MjShrinker#decide(String)} などで得る。
 * オプション付きのインスタンス（{@link MjShrinker#withOptions(ShrinkOptions)}）では、オプション込みの判定になる。
 *
 * <pre>{@code
 * Decision d = shrinker.decide("MJ041450").orElseThrow();
 * if (d instanceof Decision.Convert c) {
 *     System.out.println(c.replacement() + "（" + c.basis().label() + "）");   // 校（戸籍統一文字情報 親字・正字）
 * } else if (d instanceof Decision.NoConversion n) {
 *     System.out.println("変換不可: " + n.reason().label());
 * }
 * }</pre>
 */
public sealed interface Decision permits Decision.Convert, Decision.NoConversion {

    /**
     * MJ文字図形名を返す。
     *
     * @return MJ文字図形名（例: {@code MJ041450}）
     */
    String mjName();

    /**
     * 置き換える。
     *
     * @param mjName      MJ文字図形名
     * @param replacement 置き換え先の文字（JIS X 0213 の範囲の文字）
     * @param jisX0213    置き換え先の JIS X 0213 の面区点番号（例: {@code 1-25-27}）
     * @param basis       根拠の種類
     */
    record Convert(String mjName, String replacement, String jisX0213, Basis basis) implements Decision {
        /**
         * 判定を作る。
         *
         * @param mjName      MJ文字図形名
         * @param replacement 置き換え先の文字
         * @param jisX0213    置き換え先の面区点番号
         * @param basis       根拠の種類
         * @throws NullPointerException いずれかの引数が {@code null} の場合
         */
        public Convert {
            Objects.requireNonNull(mjName);
            Objects.requireNonNull(replacement);
            Objects.requireNonNull(jisX0213);
            Objects.requireNonNull(basis);
        }
    }

    /**
     * 置き換えない。
     *
     * @param mjName     MJ文字図形名
     * @param reason     理由
     * @param candidates 候補の一覧。{@link UnconvertibleReason#AMBIGUOUS_FALLBACK} のときだけ入り、それ以外は空（変更できない）
     */
    record NoConversion(String mjName, UnconvertibleReason reason, List<Candidate> candidates) implements Decision {
        /**
         * 判定を作る。
         *
         * @param mjName     MJ文字図形名
         * @param reason     理由
         * @param candidates 候補の一覧（なければ空。変更できない一覧として複製する）
         * @throws NullPointerException いずれかの引数が {@code null} の場合
         */
        public NoConversion {
            Objects.requireNonNull(mjName);
            Objects.requireNonNull(reason);
            candidates = List.copyOf(candidates);
        }

        /**
         * 候補の一覧のない判定を作る。
         *
         * @param mjName MJ文字図形名
         * @param reason 理由
         * @throws NullPointerException いずれかの引数が {@code null} の場合
         */
        public NoConversion(String mjName, UnconvertibleReason reason) {
            this(mjName, reason, List.of());
        }
    }
}
