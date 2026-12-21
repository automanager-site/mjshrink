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
 * {@link #text()} での位置は {@link #outputIndexOf(int)} で求める。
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

    /**
     * 入力の文字列での位置を、{@link #text()} での位置に変える。
     *
     * <p>置き換えで長さが変わる（例: 𠮷 は2単位、置き換え先の 吉 は1単位）ため、{@link Replacement}・{@link Unconvertible} の
     * {@code start}・{@code end} はそのままでは {@link #text()} に使えない。このメソッドで変えてから使う。
     *
     * <pre>{@code
     * ShrinkResult r = shrinker.shrink(Character.toString(0x20BB7) + "野");   // "𠮷野"（入力は3単位）
     * r.text();              // "吉野"（出力は2単位）
     * r.outputIndexOf(2);    // 1（「野」の位置）
     * for (Replacement rep : r.replacements()) {
     *     String shown = r.text().substring(r.outputIndexOf(rep.start()), r.outputIndexOf(rep.end()));   // "吉"
     * }
     * }</pre>
     *
     * <p>置き換えた字の始まり（{@code start}）と終わり（{@code end}）は、置き換え先の始まりと終わりに対応する。
     * 置き換えなかった字（変換不可）とそのまま残した字は長さが変わらないため、その途中の位置も対応する。
     *
     * <p>{@link #replacements()} の長さの差を前から足し合わせて求める（呼び出しごとに、置き換えの数に比例した時間がかかる）。
     * {@link MjShrinker#shrink(CharSequence)} の結果のように、{@link #replacements()} が入力での出現順に並び、
     * 互いに重ならないことを前提にする。
     *
     * @param inputIndex 入力の文字列での位置（UTF-16のインデックス、{@link String#substring(int, int)} と同じ数え方）
     * @return {@link #text()} での位置
     * @throws IndexOutOfBoundsException {@code inputIndex} が負の場合、または対応する位置が {@link #text()} の長さを超える場合
     * @throws IllegalArgumentException  {@code inputIndex} が置き換えた字の途中（{@code start} より後、{@code end} より前）にあり、
     *                                   対応する位置がない場合
     */
    public int outputIndexOf(int inputIndex) {
        if (inputIndex < 0) {
            throw new IndexOutOfBoundsException("入力での位置が負です: " + inputIndex);
        }
        int delta = 0;
        for (Replacement r : replacements) {
            if (r.end() <= inputIndex) {
                delta += r.replacement().length() - (r.end() - r.start());
            } else if (r.start() < inputIndex) {
                throw new IllegalArgumentException("入力での位置 " + inputIndex + " は、置き換えた字（" + r.start() + "〜"
                        + r.end() + "）の途中にあり、出力での位置がありません");
            } else {
                break;
            }
        }
        int out = inputIndex + delta;
        if (out > text.length()) {
            throw new IndexOutOfBoundsException("入力での位置 " + inputIndex + " は、出力（長さ " + text.length() + "）の範囲を超えます");
        }
        return out;
    }
}
