/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * 置き換えなかった理由。置き換えなかった文字は入力のまま残る。
 *
 * <p>前の3つ（{@link #NO_CANDIDATE}、{@link #EXCLUDED_BY_EXCEPTION_LIST}、{@link #UNDETERMINED}）は MJ文字で、
 * {@link Unconvertible#mjName()} にMJ文字図形名が入る。後の2つは MJ文字ではなく、MJ文字図形名は空になる。
 *
 * <p>本ライブラリは、置き換え先を推測で補わない。変換不可の文字をどう扱うか（人が確認する、別の字に置き換える、
 * 「〓」などの代替文字にする、そのまま通すなど）は、利用する側で決める。
 */
public enum UnconvertibleReason {

    /**
     * MJ文字だが、既定ポリシーで使う情報源に候補がない（参照プログラムの「候補なし」）。
     *
     * <p>MJ縮退マップ Ver.1.2.0 の 58,862字のうち 31,265字がこれに当たる。
     * 縮退マップの「辞書類等による関連字」などに候補がある場合もあるが、既定では使わない
     * （例: MJ059589 は 衛・衞 の2候補だけを持つ）。人が字形を確認して決める必要がある。
     */
    NO_CANDIDATE("候補なし"),

    /**
     * MJ文字だが、参照プログラムの例外リストで変換先なし（「＿」U+FF3F）とされている（13字）。
     * 本ライブラリは「＿」には置き換えず、そのまま残して報告する。
     */
    EXCLUDED_BY_EXCEPTION_LIST("例外リストにより変換先なし"),

    /**
     * MJ文字で候補はあるが、参照プログラムの手順では変換先が定まらない
     * （参照プログラムでは変換先が未定義になる経路。MJ縮退マップ Ver.1.2.0 では該当なし）。
     */
    UNDETERMINED("変換先が一意に定まらない"),

    /**
     * 異体字セレクタ付きの文字だが、その組み合わせがMJ文字情報一覧表に登録されていない。
     *
     * <p>一覧表にない IVS・SVS や、文字列の先頭にセレクタだけがある場合などに当たる。
     * セレクタを外した基底の文字で扱ってよいかは、利用する側で判断する。
     */
    UNKNOWN_VARIATION_SEQUENCE("MJ文字情報一覧表にない異体字シーケンス"),

    /**
     * MJ文字でもJIS X 0213の文字でもない。絵文字、ハングル、Windows（MS932）系の記号
     * （全角チルダ「～」U+FF5E、全角ハイフンマイナス「－」U+FF0D、水平線「―」U+2015 など）が当たる。
     *
     * <p>ASCII（U+0000〜U+007F）と JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）は、対象外としてそのまま残し、報告しない。
     */
    NOT_MJ_CHARACTER("MJ文字でもJIS X 0213の文字でもない");

    private final String label;

    UnconvertibleReason(String label) {
        this.label = label;
    }

    /**
     * 日本語の説明を返す。ログや画面に出すときに使う。
     *
     * @return 日本語の説明（例: 「候補なし」）
     */
    public String label() {
        return label;
    }
}
