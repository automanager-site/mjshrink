/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 既定ポリシーを広げるオプション。{@link MjShrinker#withOptions(ShrinkOptions)} に渡す。不変。
 *
 * <pre>{@code
 * ShrinkOptions options = ShrinkOptions.builder()
 *         .enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)   // 告示582号別表第四 その二
 *         .enable(FallbackSource.DICTIONARY_RELATED)           // 辞書類等による関連字
 *         .chooser(CandidateChooser.SINGLE_ONLY)               // 候補が1種類のときだけ置き換える（既定）
 *         .replaceMs932Symbols(true)                           // ～→〜、－→− など
 *         .jisRange(JisRange.IPA_JISX0213_UCS)                 // 範囲の判定（既定）
 *         .build();
 * MjShrinker shrinker = MjShrinker.getDefault().withOptions(options);
 * }</pre>
 *
 * <p>何も指定しない場合（{@link #DEFAULT}）は、既定ポリシーと同じ結果になる。
 * オプションを有効にした結果は、IPAの「MJ縮退マップ 一意な変換表」とは一致しない。
 *
 * <h2>オプションの情報源</h2>
 * <p>{@link #sources()} の情報源は、既定ポリシーで {@link UnconvertibleReason#NO_CANDIDATE} になった字にだけ、
 * 並んだ順に試す。最初に候補のあった情報源で、{@link #chooser()} が選べば置き換え（根拠は {@link FallbackSource#basis()}）、
 * 選ばなければ {@link UnconvertibleReason#AMBIGUOUS_FALLBACK}（候補の一覧付き）とし、あとの情報源は試さない。
 *
 * <h2>MS932 系の記号</h2>
 * <p>{@link #replaceMs932Symbols()} が {@code true} なら、Windows（MS932）で入力された次の10字を JIS 系の記号に置き換える
 * （根拠は {@link Basis#MS932_SYMBOL}）。ただし {@link #jisRange()} で範囲内の字はそのまま残す
 * （例: {@link JisRange#JDK_SJIS_0213} では ～ は範囲内なので置き換えない）。
 * <table>
 *   <caption>置き換える記号</caption>
 *   <tr><th>MS932 系</th><th>JIS 系（面区点番号）</th></tr>
 *   <tr><td>～ U+FF5E</td><td>〜 U+301C（1-01-33）</td></tr>
 *   <tr><td>－ U+FF0D</td><td>− U+2212（1-01-61）</td></tr>
 *   <tr><td>― U+2015</td><td>— U+2014（1-01-29）</td></tr>
 *   <tr><td>￠ U+FFE0</td><td>¢ U+00A2（1-01-81）</td></tr>
 *   <tr><td>￡ U+FFE1</td><td>£ U+00A3（1-01-82）</td></tr>
 *   <tr><td>￢ U+FFE2</td><td>¬ U+00AC（1-02-44）</td></tr>
 *   <tr><td>￤ U+FFE4</td><td>¦ U+00A6（1-09-05）</td></tr>
 *   <tr><td>＼ U+FF3C</td><td>\ U+005C（1-01-32）</td></tr>
 *   <tr><td>＇ U+FF07</td><td>' U+0027（1-02-15）</td></tr>
 *   <tr><td>＂ U+FF02</td><td>" U+0022（1-02-16）</td></tr>
 * </table>
 * <p>置き換え後の 〜 − — などは MS932 では表せない。変換後のテキストを MS932 で扱う相手に渡す場合は有効にしないこと。
 */
public final class ShrinkOptions {

    /** 何も有効にしないオプション。既定ポリシーと同じ結果になる。 */
    public static final ShrinkOptions DEFAULT = builder().build();

    private final List<FallbackSource> sources;
    private final CandidateChooser chooser;
    private final boolean replaceMs932Symbols;
    private final JisRange jisRange;

    private ShrinkOptions(Builder b) {
        List<FallbackSource> order = b.order != null ? b.order : new ArrayList<>(b.enabled);
        this.sources = List.copyOf(order);
        this.chooser = b.chooser;
        this.replaceMs932Symbols = b.replaceMs932Symbols;
        this.jisRange = b.jisRange;
    }

    /**
     * 新しいビルダーを返す。
     *
     * @return ビルダー（何も有効にしていない状態）
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 有効にしたオプションの情報源を、試す順に返す。
     *
     * @return 情報源の変更できない一覧（有効にしていなければ空）
     */
    public List<FallbackSource> sources() {
        return sources;
    }

    /**
     * オプションの情報源の候補から置き換え先を選ぶ方法を返す。
     *
     * @return 選び方（既定は {@link CandidateChooser#SINGLE_ONLY}）
     */
    public CandidateChooser chooser() {
        return chooser;
    }

    /**
     * MS932 系の記号を JIS 系の記号に置き換えるかを返す。
     *
     * @return 置き換えるなら {@code true}（既定は {@code false}）
     */
    public boolean replaceMs932Symbols() {
        return replaceMs932Symbols;
    }

    /**
     * JIS X 0213 の範囲を判定する表を返す。
     *
     * @return 範囲の表（既定は {@link JisRange#IPA_JISX0213_UCS}）
     */
    public JisRange jisRange() {
        return jisRange;
    }

    @Override
    public String toString() {
        String c = chooser == CandidateChooser.SINGLE_ONLY ? "SINGLE_ONLY"
                : chooser == CandidateChooser.FIRST_RANK ? "FIRST_RANK" : "custom";
        return "ShrinkOptions[sources=" + sources + ", chooser=" + c + ", replaceMs932Symbols=" + replaceMs932Symbols
                + ", jisRange=" + jisRange + "]";
    }

    /** {@link ShrinkOptions} を組み立てる。スレッドセーフではない。 */
    public static final class Builder {

        private final Set<FallbackSource> enabled = EnumSet.noneOf(FallbackSource.class);
        private List<FallbackSource> order;
        private CandidateChooser chooser = CandidateChooser.SINGLE_ONLY;
        private boolean replaceMs932Symbols;
        private JisRange jisRange = JisRange.IPA_JISX0213_UCS;

        private Builder() {
        }

        /**
         * オプションの情報源を有効にする。{@link #order(FallbackSource...)} を指定しなければ、
         * {@link FallbackSource} の宣言の順（告示582号その二 → 辞書類 → 読み・字形による類推）に試す。
         *
         * @param sources 有効にする情報源
         * @return このビルダー
         * @throws NullPointerException {@code sources} またはその要素が {@code null} の場合
         */
        public Builder enable(FallbackSource... sources) {
            for (FallbackSource s : sources) {
                enabled.add(Objects.requireNonNull(s, "source"));
            }
            return this;
        }

        /**
         * 有効にした情報源を試す順を指定する。有効にした情報源をすべて、1回ずつ並べること。
         *
         * @param sources 試す順に並べた情報源
         * @return このビルダー
         * @throws NullPointerException {@code sources} またはその要素が {@code null} の場合
         */
        public Builder order(FallbackSource... sources) {
            List<FallbackSource> list = Arrays.asList(sources.clone());
            list.forEach(s -> Objects.requireNonNull(s, "source"));
            this.order = list;
            return this;
        }

        /**
         * オプションの情報源の候補から置き換え先を選ぶ方法を指定する。
         *
         * @param chooser 選び方（{@link CandidateChooser#SINGLE_ONLY}、{@link CandidateChooser#FIRST_RANK}、または独自の実装）
         * @return このビルダー
         * @throws NullPointerException {@code chooser} が {@code null} の場合
         */
        public Builder chooser(CandidateChooser chooser) {
            this.chooser = Objects.requireNonNull(chooser, "chooser");
            return this;
        }

        /**
         * MS932 系の記号（～ － ― ￠ ￡ ￢ ￤ ＼ ＇ ＂）を JIS 系の記号に置き換えるかを指定する。
         *
         * @param replace 置き換えるなら {@code true}
         * @return このビルダー
         */
        public Builder replaceMs932Symbols(boolean replace) {
            this.replaceMs932Symbols = replace;
            return this;
        }

        /**
         * JIS X 0213 の範囲を判定する表を指定する。
         *
         * @param jisRange 範囲の表
         * @return このビルダー
         * @throws NullPointerException {@code jisRange} が {@code null} の場合
         */
        public Builder jisRange(JisRange jisRange) {
            this.jisRange = Objects.requireNonNull(jisRange, "jisRange");
            return this;
        }

        /**
         * オプションを作る。
         *
         * @return オプション
         * @throws IllegalArgumentException {@link #order(FallbackSource...)} が、有効にした情報源をちょうど1回ずつ並べていない場合
         */
        public ShrinkOptions build() {
            if (order != null && (order.size() != enabled.size() || !new HashSet<>(order).equals(enabled))) {
                throw new IllegalArgumentException("order には有効にした情報源 " + enabled + " を1回ずつ並べてください: " + order);
            }
            return new ShrinkOptions(this);
        }
    }
}
