/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * 置き換えなかった理由。置き換えなかった文字は入力のまま残る。
 *
 * <p>{@link #NO_CANDIDATE}、{@link #EXCLUDED_BY_EXCEPTION_LIST}、{@link #UNDETERMINED}、{@link #AMBIGUOUS_FALLBACK} は MJ文字で、
 * {@link Unconvertible#mjName()} にMJ文字図形名が入る。{@link #UNKNOWN_VARIATION_SEQUENCE} と {@link #NOT_MJ_CHARACTER} は
 * MJ文字ではなく、MJ文字図形名は空になる。{@link #REPLACEMENT_OUT_OF_RANGE} は、MJ文字ならMJ文字図形名が入り、
 * MS932 系の記号（{@link ShrinkOptions#replaceMs932Symbols()}）なら空になる。
 *
 * <p>値は今後の版で増えることがある。{@code switch} で扱う場合は、知らない値の扱い（{@code default}）も書いておくとよい。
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
     * MJ文字で、{@link ShrinkOptions} で有効にしたオプションの情報源に候補があるが、{@link CandidateChooser} が選ばなかった
     * （既定の {@link CandidateChooser#SINGLE_ONLY} では置き換え先が2種類以上ある場合、{@link CandidateChooser#FIRST_RANK} では
     * 第1順位の置き換え先が1種類でない場合）。
     *
     * <p>候補の一覧は {@link Unconvertible#candidates()}・{@link Decision.NoConversion#candidates()} で得られる。
     * 例: 辞書類等による関連字を有効にしたときの MJ059589（候補 衛・衞）。既定ポリシー（オプションなし）では出ない。
     */
    AMBIGUOUS_FALLBACK("オプションの情報源に候補があるが選べない"),

    /**
     * 異体字セレクタ付きの文字だが、その組み合わせがMJ文字情報一覧表に登録されていない。
     *
     * <p>一覧表にない IVS・SVS や、文字列の先頭にセレクタだけがある場合などに当たる。
     * セレクタを外した基底の文字で扱ってよいかは、利用する側で判断する。
     */
    UNKNOWN_VARIATION_SEQUENCE("MJ文字情報一覧表にない異体字シーケンス"),

    /**
     * MJ文字でも、JIS X 0213 の範囲（{@link ShrinkOptions#jisRange()}）の文字でもない。
     * 絵文字、ハングル、Windows（MS932）系の記号（全角チルダ「～」U+FF5E、全角ハイフンマイナス「－」U+FF0D、水平線「―」U+2015 など）が当たる。
     *
     * <p>既定の範囲（{@link JisRange#IPA_JISX0213_UCS}）では、全角の英数字・記号（Ａ １ （ など）もこれに当たる。
     * IPA の表では JIS の全角英数字・記号が半角の ASCII に対応づけられているため。
     * 全角の英数字・記号をそのまま残したい場合は {@link JisRange#JDK_SJIS_0213} を選ぶ。
     *
     * <p>既定の範囲では、ASCII（U+0000〜U+007F）と JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）は、範囲内としてそのまま残し、報告しない。
     */
    NOT_MJ_CHARACTER("MJ文字でもJIS X 0213の文字でもない"),

    /**
     * 置き換え先はあるが、その字が {@link ShrinkOptions#jisRange()} の範囲にないため、置き換えなかった。
     *
     * <p>{@link JisRange#custom(String, java.util.function.IntPredicate)} で範囲を狭めた場合に起きる。
     * 置き換え先は常に IPA の JIS X 0213 の表の字なので、既定の範囲（{@link JisRange#IPA_JISX0213_UCS}）では起きない。
     * 例: MS932 で書き出せる字だけを範囲にすると、「鷗」（U+9DD7、MJ文字で置き換え先は自分自身）はこれに当たる。
     * 範囲に入らない字に置き換えても、受け取る側のシステムでは扱えないため、置き換えずに入力のまま残す。
     *
     * <p>置き換え先が何だったかは、範囲を変えていないインスタンス（{@link MjShrinker#getDefault()} など）の
     * {@link MjShrinker#decide(String)} で確かめられる。
     */
    REPLACEMENT_OUT_OF_RANGE("置き換え先が範囲外");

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
