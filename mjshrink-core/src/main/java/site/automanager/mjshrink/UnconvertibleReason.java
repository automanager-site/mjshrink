/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/** 置き換えなかった理由。置き換えなかった文字は入力のまま残る。 */
public enum UnconvertibleReason {

    /** MJ文字だが、既定ポリシーで使う情報源に候補がない（参照プログラムの「候補なし」）。 */
    NO_CANDIDATE("候補なし"),

    /** MJ文字だが、参照プログラムの例外リストで変換先なし（「＿」U+FF3F）とされている。 */
    EXCLUDED_BY_EXCEPTION_LIST("例外リストにより変換先なし"),

    /**
     * MJ文字で候補はあるが、参照プログラムの手順では変換先が定まらない
     * （参照プログラムでは変換先が未定義になる経路。MJ縮退マップ Ver.1.2.0 では該当なし）。
     */
    UNDETERMINED("変換先が一意に定まらない"),

    /** 異体字セレクタ付きの文字だが、その組み合わせがMJ文字情報一覧表に登録されていない。 */
    UNKNOWN_VARIATION_SEQUENCE("MJ文字情報一覧表にない異体字シーケンス"),

    /**
     * MJ文字でもJIS X 0213の文字でもない。
     * ASCII（U+0000〜U+007F）と JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）は対象外として報告しない。
     */
    NOT_MJ_CHARACTER("MJ文字でもJIS X 0213の文字でもない");

    private final String label;

    UnconvertibleReason(String label) {
        this.label = label;
    }

    /** 日本語の説明。 */
    public String label() {
        return label;
    }
}
