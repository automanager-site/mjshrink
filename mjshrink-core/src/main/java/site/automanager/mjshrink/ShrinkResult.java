/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.List;

/**
 * 変換の結果。
 *
 * @param text           置き換え後の文字列
 * @param replacements   置き換えた文字の一覧（入力での出現順）
 * @param unconvertibles 置き換えられなかった文字の一覧（入力での出現順）
 */
public record ShrinkResult(String text, List<Replacement> replacements, List<Unconvertible> unconvertibles) {
    public ShrinkResult {
        replacements = List.copyOf(replacements);
        unconvertibles = List.copyOf(unconvertibles);
    }

    /** 変換できない文字が1つもなければ {@code true}。 */
    public boolean isFullyConverted() {
        return unconvertibles.isEmpty();
    }
}
