/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.Objects;
import java.util.Optional;

/**
 * 置き換えなかった1文字。出力にはこの文字が入力のまま残る。
 *
 * @param start    入力文字列での開始位置（UTF-16のインデックス）
 * @param end      入力文字列での終了位置（この位置は含まない）。異体字セレクタも含む
 * @param original 元の文字（異体字セレクタ付きの場合はセレクタも含む）
 * @param mjName   MJ文字図形名（MJ文字でない場合は空）
 * @param reason   理由
 */
public record Unconvertible(int start, int end, String original, Optional<String> mjName,
                            UnconvertibleReason reason) {
    public Unconvertible {
        Objects.requireNonNull(original);
        Objects.requireNonNull(mjName);
        Objects.requireNonNull(reason);
    }
}
