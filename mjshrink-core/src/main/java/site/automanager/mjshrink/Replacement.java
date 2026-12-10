/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.Objects;
import java.util.Optional;

/**
 * 置き換えた1文字。
 *
 * <p>例: 入力 {@code "髙橋"} の「髙」は
 * {@code Replacement[start=0, end=1, original=髙, mjName=Optional[MJ028902], replacement=高, jisX0213=1-25-66, basis=JIS_UNIFICATION_RULE]}。
 *
 * <p>{@code original} と {@code replacement} の長さは同じとは限らない。サロゲートペアの字（𠮷、2単位）が
 * 1単位の字（吉）になることや、異体字セレクタ付きの字（MJ006457 = U+4E9F U+E0102、3単位）が
 * セレクタなしの字（丞）になることがある。置き換え先に異体字セレクタは付かない。
 *
 * @param start       入力の文字列での開始位置（UTF-16のインデックス、{@link String#substring(int, int)} と同じ数え方）
 * @param end         入力の文字列での終了位置（この位置は含まない）。異体字セレクタも含む
 * @param original    元の文字（異体字セレクタ付きの場合はセレクタも含む）。{@code input.substring(start, end)} と等しい
 * @param mjName      元の文字のMJ文字図形名（例: {@code MJ028902}）。MS932 系の記号の置き換え（{@link Basis#MS932_SYMBOL}）では空
 * @param replacement 置き換え先の文字（JIS X 0213 の範囲の文字）
 * @param jisX0213    置き換え先の JIS X 0213 の面区点番号（例: {@code 1-25-66}）
 * @param basis       置き換え先を決めた根拠の種類
 */
public record Replacement(int start, int end, String original, Optional<String> mjName,
                          String replacement, String jisX0213, Basis basis) {

    /**
     * 置き換えた1文字を作る。
     *
     * @param start       入力の文字列での開始位置
     * @param end         入力の文字列での終了位置（この位置は含まない）
     * @param original    元の文字
     * @param mjName      元の文字のMJ文字図形名（MJ文字でない場合は空）
     * @param replacement 置き換え先の文字
     * @param jisX0213    置き換え先の面区点番号
     * @param basis       根拠の種類
     * @throws NullPointerException {@code start}・{@code end} 以外のいずれかが {@code null} の場合
     */
    public Replacement {
        Objects.requireNonNull(original);
        Objects.requireNonNull(mjName);
        Objects.requireNonNull(replacement);
        Objects.requireNonNull(jisX0213);
        Objects.requireNonNull(basis);
    }

    /**
     * MJ文字を置き換えた1文字を作る。
     *
     * @param start       入力の文字列での開始位置
     * @param end         入力の文字列での終了位置（この位置は含まない）
     * @param original    元の文字
     * @param mjName      元の文字のMJ文字図形名
     * @param replacement 置き換え先の文字
     * @param jisX0213    置き換え先の面区点番号
     * @param basis       根拠の種類
     * @throws NullPointerException {@code start}・{@code end} 以外のいずれかが {@code null} の場合
     */
    public Replacement(int start, int end, String original, String mjName,
                       String replacement, String jisX0213, Basis basis) {
        this(start, end, original, Optional.of(mjName), replacement, jisX0213, basis);
    }
}
