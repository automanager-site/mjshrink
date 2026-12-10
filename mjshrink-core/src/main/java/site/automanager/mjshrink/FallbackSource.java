/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * 既定ポリシーでは使わず、{@link ShrinkOptions} で明示的に有効にしたときだけ使う、MJ縮退マップの情報源。
 *
 * <p>これらは、既定ポリシーで {@link UnconvertibleReason#NO_CANDIDATE}（候補なし）になった字にだけ使う。
 * 既定ポリシーで置き換える字や、例外リストで変換先なしとされた字の結果は変わらない。
 * 括弧内は、MJ縮退マップ Ver.1.2.0 で既定ポリシーでは候補なしになる 31,265字のうち、この情報源に候補がある字数。
 *
 * <p>戸籍の通達で「別字」とされた候補も、これらの情報源では除かずに使う（既定ポリシーでは除く）。
 * 該当するのは 法務省告示582号別表第四 その二の3字（矌→曠 など）と、辞書類等による関連字の4字（㬌→景 など）。
 */
public enum FallbackSource {

    /**
     * 法務省告示582号別表第四 その二（6,173字）。候補に第1順位・第2順位がある。
     * 例: MJ000013「㐖」→ 乱（第1順位のみ）。MJ000007「㐄」は 牛（第1順位）と 井（第2順位）。
     */
    KOKUJI_582_APPENDIX4_PART2("法務省告示582号別表第四 その二", Basis.FALLBACK_KOKUJI_582_APPENDIX4_PART2),

    /**
     * 辞書類等による関連字（1,709字）。候補が複数並ぶことが多い。例: MJ059589 は 衛・衞 の2候補。
     */
    DICTIONARY_RELATED("辞書類等による関連字", Basis.FALLBACK_DICTIONARY_RELATED),

    /**
     * 読み・字形による類推（406字）。類推であり、根拠は弱い。
     */
    READING_SHAPE_ANALOGY("読み・字形による類推", Basis.FALLBACK_READING_SHAPE_ANALOGY);

    private final String label;
    private final Basis basis;

    FallbackSource(String label, Basis basis) {
        this.label = label;
        this.basis = basis;
    }

    /**
     * 日本語の名前を返す。
     *
     * @return 日本語の名前（例: 「辞書類等による関連字」）
     */
    public String label() {
        return label;
    }

    /**
     * この情報源の候補で置き換えたときの根拠の種類を返す。
     *
     * @return 根拠の種類（例: {@link Basis#FALLBACK_DICTIONARY_RELATED}）
     */
    public Basis basis() {
        return basis;
    }
}
