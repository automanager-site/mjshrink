/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * 置き換えた1文字。
 *
 * @param start       入力文字列での開始位置（UTF-16のインデックス、{@link String#substring(int, int)} と同じ数え方）
 * @param end         入力文字列での終了位置（この位置は含まない）。異体字セレクタも含む
 * @param original    元の文字（異体字セレクタ付きの場合はセレクタも含む）
 * @param mjName      MJ文字図形名
 * @param replacement 置き換え先の文字
 * @param jisX0213    置き換え先の JIS X 0213 の面区点番号
 * @param basis       根拠の種類
 */
public record Replacement(int start, int end, String original, String mjName,
                          String replacement, String jisX0213, Basis basis) {
}
