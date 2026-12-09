/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.List;

/**
 * {@link MjShrinker#shrink(CharSequence)} の結果。
 *
 * <p>入力のすべての文字は、次のいずれか1つに当たる。
 * <ul>
 *   <li>そのまま残した（もともと JIS X 0213 の範囲、ASCII、半角カタカナ）: どちらの一覧にも入らない</li>
 *   <li>置き換えた: {@link #replacements()} に入る</li>
 *   <li>置き換えなかった（変換不可）: {@link #unconvertibles()} に入り、{@link #text()} には入力のまま残る</li>
 * </ul>
 *
 * <pre>{@code
 * ShrinkResult r = shrinker.shrink(input);
 * if (r.isFullyConverted()) {
 *     save(r.text());                      // JIS X 0213（と ASCII・半角カタカナ）の範囲に収まった
 * } else {
 *     for (Unconvertible u : r.unconvertibles()) {
 *         log.warn("位置 {}: {} を変換できません（{}）", u.start(), u.original(), u.reason().label());
 *     }
 * }
 * }</pre>
 *
 * <p>一覧の位置（{@code start}・{@code end}）は、入力の文字列での位置で、{@link #text()} での位置ではない。
 *
 * @param text           置き換え後の文字列。変換不可の文字は入力のまま含まれる
 * @param replacements   置き換えた文字の一覧（入力での出現順、変更できない）
 * @param unconvertibles 置き換えなかった文字の一覧（入力での出現順、変更できない）
 */
public record ShrinkResult(String text, List<Replacement> replacements, List<Unconvertible> unconvertibles) {
    /**
     * 結果を作る。一覧は複製して、変更できないものにする。
     *
     * @param text           置き換え後の文字列
     * @param replacements   置き換えた文字の一覧
     * @param unconvertibles 置き換えなかった文字の一覧
     * @throws NullPointerException いずれかの一覧、またはその要素が {@code null} の場合
     */
    public ShrinkResult {
        replacements = List.copyOf(replacements);
        unconvertibles = List.copyOf(unconvertibles);
    }

    /**
     * 変換不可の文字が1つもなければ {@code true}。
     *
     * <p>{@code true} なら、{@link #text()} は JIS X 0213 の範囲の文字、ASCII、JIS X 0201 の半角カタカナだけでできている。
     *
     * @return 変換不可の文字がなければ {@code true}
     */
    public boolean isFullyConverted() {
        return unconvertibles.isEmpty();
    }
}
