/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 置き換えなかった1文字（変換不可）。{@link ShrinkResult#text()} には、この文字が入力のまま残る。
 *
 * <p>例: 入力 {@code "～"}（U+FF5E、Windows の全角チルダ）は
 * {@code Unconvertible[start=0, end=1, original=～, mjName=Optional.empty, reason=NOT_MJ_CHARACTER, candidates=[]]}。
 * 理由ごとの意味と対処の目安は {@link UnconvertibleReason} を参照。
 *
 * @param start    入力の文字列での開始位置（UTF-16のインデックス、{@link String#substring(int, int)} と同じ数え方）
 * @param end      入力の文字列での終了位置（この位置は含まない）。異体字セレクタも含む
 * @param original 元の文字（異体字セレクタ付きの場合はセレクタも含む）。{@code input.substring(start, end)} と等しい
 * @param mjName   MJ文字図形名。MJ文字でない場合（{@link UnconvertibleReason#UNKNOWN_VARIATION_SEQUENCE}、
 *                 {@link UnconvertibleReason#NOT_MJ_CHARACTER}、{@link UnconvertibleReason#UNPAIRED_SURROGATE}、MS932 系の記号の
 *                 {@link UnconvertibleReason#REPLACEMENT_OUT_OF_RANGE}）は空
 * @param reason   置き換えなかった理由
 * @param candidates 候補の一覧。{@link UnconvertibleReason#AMBIGUOUS_FALLBACK} のときだけ入り、それ以外は空（変更できない）
 */
public record Unconvertible(int start, int end, String original, Optional<String> mjName,
                            UnconvertibleReason reason, List<Candidate> candidates) {
    /**
     * 変換不可の1文字を作る。
     *
     * @param start      入力の文字列での開始位置
     * @param end        入力の文字列での終了位置（この位置は含まない）
     * @param original   元の文字
     * @param mjName     MJ文字図形名（MJ文字でない場合は空）
     * @param reason     置き換えなかった理由
     * @param candidates 候補の一覧（なければ空。変更できない一覧として複製する）
     * @throws NullPointerException {@code start}・{@code end} 以外のいずれかが {@code null} の場合
     */
    public Unconvertible {
        Objects.requireNonNull(original);
        Objects.requireNonNull(mjName);
        Objects.requireNonNull(reason);
        candidates = List.copyOf(candidates);
    }

    /**
     * 候補の一覧のない、変換不可の1文字を作る。
     *
     * @param start    入力の文字列での開始位置
     * @param end      入力の文字列での終了位置（この位置は含まない）
     * @param original 元の文字
     * @param mjName   MJ文字図形名（MJ文字でない場合は空）
     * @param reason   置き換えなかった理由
     * @throws NullPointerException {@code start}・{@code end} 以外のいずれかが {@code null} の場合
     */
    public Unconvertible(int start, int end, String original, Optional<String> mjName, UnconvertibleReason reason) {
        this(start, end, original, mjName, reason, List.of());
    }
}
