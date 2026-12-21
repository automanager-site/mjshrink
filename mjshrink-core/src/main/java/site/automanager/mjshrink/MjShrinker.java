/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntPredicate;

/**
 * MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤（MJ）の文字を JIS X 0213 の範囲の文字に置き換える。
 *
 * <h2>使い方</h2>
 * <pre>{@code
 * MjShrinker shrinker = MjShrinker.getDefault();          // 1回目だけデータを読み込む（約1秒）
 * ShrinkResult r = shrinker.shrink("髙橋" + Character.toString(0x24CBD));
 * r.text();            // "高橋校"
 * r.replacements();    // 髙→高（MJ028902）、𤲽→校（MJ041450）
 * r.unconvertibles();  // []
 * if (!r.isFullyConverted()) {
 *     // text() には JIS X 0213 の範囲外の文字が残っている。unconvertibles() で場所と理由を確かめる
 * }
 * }</pre>
 *
 * <h2>文字の扱い</h2>
 * <p>文字列は「基底の文字＋それに続く異体字セレクタ（U+FE00〜U+FE0F、U+E0100〜U+E01EF）」を1文字として扱い、
 * セレクタだけを切り離すことはない。各文字は次のように扱う。
 * <ol>
 *   <li>対になっていないサロゲート（U+D800〜U+DFFF の片方だけ）は、そのまま残して
 *       {@link UnconvertibleReason#UNPAIRED_SURROGATE} として報告する（範囲の判定より先に判定する）</li>
 *   <li>異体字セレクタなしの ASCII（U+0000〜U+007F）、JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）、
 *       および JIS X 0213 に含まれる文字は、そのまま残す（報告しない）。
 *       「校」のようにMJ文字でもある字も、セレクタがなければここに当たる</li>
 *   <li>MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」に一致する文字は、
 *       そのMJ文字図形名について既定ポリシーで判定し、置き換える（{@link ShrinkResult#replacements()}）か、
 *       そのまま残して報告する（{@link ShrinkResult#unconvertibles()}）。置き換えた場合、セレクタは外れる。
 *       置き換え先が {@link ShrinkOptions#jisRange()} の範囲にない場合は置き換えず、
 *       {@link UnconvertibleReason#REPLACEMENT_OUT_OF_RANGE} として報告する（既定の範囲では起きない）</li>
 *   <li>異体字セレクタ付きで、その組み合わせが一覧表にないものは、そのまま残して
 *       {@link UnconvertibleReason#UNKNOWN_VARIATION_SEQUENCE} として報告する</li>
 *   <li>それ以外（絵文字、ハングル、Windows の全角チルダ「～」U+FF5E など）は、そのまま残して
 *       {@link UnconvertibleReason#NOT_MJ_CHARACTER} として報告する</li>
 * </ol>
 *
 * <p>Unicode の正規化（NFC など）は行わない。置き換え先の文字は、もう一度 {@link #shrink(CharSequence)} に
 * 渡しても変わらない（置き換え先はすべて JIS X 0213 の範囲の文字）。
 *
 * <h2>既定ポリシー</h2>
 * <p>候補の選び方は、IPAの参照プログラム MJ2JISX0213 の「一意な変換」を再現したもので、
 * IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と全字で一致する。
 * 「辞書類等による関連字」「読み・字形による類推」「法務省告示582号別表第四 その二」は使わない。
 *
 * <h2>オプション</h2>
 * <p>{@link #withOptions(ShrinkOptions)} で、オプション付きのインスタンスを作れる。既定で使わない情報源を使う、
 * MS932 系の記号を置き換える、JIS X 0213 の範囲の判定に使う表を変える、といったことができる（{@link ShrinkOptions}）。
 * 元のインスタンスは変わらない。
 *
 * <h2>スレッドと性能</h2>
 * <p>このクラスは不変で、複数のスレッドから同時に使える。データの読み込みには時間とメモリがかかる
 * （目安: 約1秒、ヒープ約40MB）ため、インスタンスは使い回すこと。{@link #getDefault()} は1度だけ読み込む。
 * {@link #withOptions(ShrinkOptions)} はデータを読み込み直さず、元のインスタンスと共有する。
 *
 * @see ShrinkResult
 * @see UnconvertibleReason
 * @see Basis
 */
public final class MjShrinker {

    private final ShrinkData data;
    /** 既定ポリシーでの判定（オプション付きのインスタンスでも共有する）。 */
    private final Map<String, Decision> defaultDecisions;
    private final Map<String, Decision> decisions;
    private final ShrinkOptions options;
    private final IntPredicate inRange;

    private MjShrinker(ShrinkData data) {
        this.data = data;
        UniqueSelection policy = new UniqueSelection(data.exceptions);
        Map<String, Decision> map = new LinkedHashMap<>();
        for (ShrinkMapEntry e : data.entries.values()) {
            map.put(e.mjName(), policy.decide(e));
        }
        this.defaultDecisions = Collections.unmodifiableMap(map);
        this.decisions = defaultDecisions;
        this.options = ShrinkOptions.DEFAULT;
        this.inRange = ipaRange(data);
    }

    private MjShrinker(MjShrinker base, ShrinkOptions options) {
        this.data = base.data;
        this.defaultDecisions = base.defaultDecisions;
        this.options = options;
        this.inRange = options.jisRange().resolve(ipaRange(data));
        Map<String, Decision> withSources;
        if (options.sources().isEmpty()) {
            withSources = defaultDecisions;
        } else {
            FallbackSelection fallback = new FallbackSelection(options.sources(), options.chooser());
            Map<String, Decision> map = new LinkedHashMap<>(defaultDecisions);
            for (Map.Entry<String, Decision> e : map.entrySet()) {
                if (e.getValue() instanceof Decision.NoConversion n && n.reason() == UnconvertibleReason.NO_CANDIDATE) {
                    fallback.decide(data.entries.get(e.getKey())).ifPresent(e::setValue);
                }
            }
            withSources = Collections.unmodifiableMap(map);
        }
        this.decisions = restrictToRange(withSources, inRange);
    }

    /**
     * 置き換え先が範囲外の判定を、{@link UnconvertibleReason#REPLACEMENT_OUT_OF_RANGE} の変換不可に変える。
     * 置き換え先は IPA の JIS X 0213 の表の字なので、既定の範囲では何も変わらない（そのときは元のマップをそのまま返す）。
     */
    private static Map<String, Decision> restrictToRange(Map<String, Decision> decisions, IntPredicate inRange) {
        Map<String, Decision> map = null;
        for (Map.Entry<String, Decision> e : decisions.entrySet()) {
            if (e.getValue() instanceof Decision.Convert c && !allInRange(c.replacement(), inRange)) {
                if (map == null) {
                    map = new LinkedHashMap<>(decisions);
                }
                map.put(e.getKey(), new Decision.NoConversion(c.mjName(), UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE));
            }
        }
        return map == null ? decisions : Collections.unmodifiableMap(map);
    }

    /** 文字列のすべての符号位置が範囲内なら {@code true}。 */
    private static boolean allInRange(String s, IntPredicate inRange) {
        return s.codePoints().allMatch(inRange);
    }

    /** 既定の範囲: ASCII・JIS X 0201 の半角カタカナと、IPA の JIS X 0213 の表。 */
    private static IntPredicate ipaRange(ShrinkData data) {
        return cp -> isJisX0201(cp) || data.jisCodePoints.contains(cp);
    }

    private static volatile MjShrinker defaultInstance;

    /**
     * クラスパス上の mjshrink-data を読み込んだ、共有のインスタンスを返す。
     *
     * <p>最初の呼び出しでデータを読み込み、以降は同じインスタンスを返す。
     * 読み込みに失敗した場合はインスタンスを保持しないため、次の呼び出しで再び読み込みを試みる。
     *
     * @return 共有のインスタンス
     * @throws IllegalStateException mjshrink-data がクラスパスにない場合、または読み込めない・内容が不正な場合
     */
    public static MjShrinker getDefault() {
        MjShrinker s = defaultInstance;
        if (s == null) {
            synchronized (MjShrinker.class) {
                s = defaultInstance;
                if (s == null) {
                    s = load(MjShrinker.class.getClassLoader());
                    defaultInstance = s;
                }
            }
        }
        return s;
    }

    /**
     * 指定したクラスローダーから mjshrink-data を読み込み、新しいインスタンスを作る。
     *
     * <p>通常は {@link #getDefault()} を使う。アプリケーションサーバーやプラグインの仕組みなどで、
     * mjshrink-core と mjshrink-data が別のクラスローダーにある場合に使う。呼び出すたびにデータを読み込む。
     *
     * @param loader mjshrink-data を読み込むクラスローダー
     * @return 新しいインスタンス
     * @throws NullPointerException  {@code loader} が {@code null} の場合
     * @throws IllegalStateException mjshrink-data が見つからない場合、または読み込めない・内容が不正な場合
     */
    public static MjShrinker load(ClassLoader loader) {
        Objects.requireNonNull(loader, "loader");
        try {
            return new MjShrinker(ShrinkData.load(loader));
        } catch (IllegalArgumentException e) {
            // データの値の形式が想定と違う（符号位置の表記、情報源・種別の名前など）
            throw new IllegalStateException("mjshrink-data の内容が不正です: " + e.getMessage(), e);
        }
    }

    /**
     * このインスタンスとデータを共有し、オプションだけが違うインスタンスを返す。
     *
     * <p>データは読み込み直さない。オプションの情報源を有効にした場合は、全字の判定をこのときに済ませる
     * （数十ミリ秒程度）ので、返ったインスタンスは使い回すこと。このインスタンスは変わらない。
     * オプションは置き換わり、このインスタンスのオプションは引き継がない。
     *
     * <pre>{@code
     * MjShrinker shrinker = MjShrinker.getDefault().withOptions(ShrinkOptions.builder()
     *         .enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)
     *         .build());
     * shrinker.shrink(Character.toString(0x3416)).text();   // "乱"（MJ000013。既定ポリシーでは候補なし）
     * }</pre>
     *
     * @param options オプション
     * @return オプション付きのインスタンス
     * @throws NullPointerException  {@code options} が {@code null} の場合
     * @throws IllegalStateException {@link CandidateChooser} が不正な値を返した場合、
     *                               または {@link JisRange#JDK_SJIS_0213} を選んだが JDK に x-SJIS_0213 がない場合
     */
    public MjShrinker withOptions(ShrinkOptions options) {
        return new MjShrinker(this, Objects.requireNonNull(options, "options"));
    }

    /**
     * このインスタンスのオプションを返す。
     *
     * @return オプション（{@link #getDefault()}・{@link #load(ClassLoader)} で作ったインスタンスでは {@link ShrinkOptions#DEFAULT}）
     */
    public ShrinkOptions options() {
        return options;
    }

    /**
     * 文字列を変換する。
     *
     * <p>置き換えた文字は {@link ShrinkResult#replacements()}、置き換えなかった文字（変換不可）は
     * {@link ShrinkResult#unconvertibles()} に、入力での出現順に入る。変換不可の文字は {@link ShrinkResult#text()} に
     * 入力のまま残るため、結果が JIS X 0213 の範囲に収まったかは {@link ShrinkResult#isFullyConverted()} で確かめる。
     *
     * <p>報告される位置（{@code start}・{@code end}）は、<strong>入力</strong>の文字列での UTF-16 のインデックスで、
     * 出力（{@code text()}）での位置ではない。置き換えで長さが変わる（例: 𠮷 は2単位、置き換え先の 吉 は1単位）ため、
     * 出力での位置が必要な場合は、{@link ShrinkResult#outputIndexOf(int)} で変える。
     *
     * @param text 変換する文字列。空でもよい
     * @return 変換の結果
     * @throws NullPointerException {@code text} が {@code null} の場合
     */
    public ShrinkResult shrink(CharSequence text) {
        String s = text.toString();
        StringBuilder out = new StringBuilder(s.length());
        List<Replacement> replacements = new ArrayList<>();
        List<Unconvertible> unconvertibles = new ArrayList<>();

        int i = 0;
        while (i < s.length()) {
            int start = i;
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            // 基底の文字に続く異体字セレクタをまとめて1文字とする
            while (i < s.length() && CodePoints.isVariationSelector(s.codePointAt(i))) {
                i += Character.charCount(s.codePointAt(i));
            }
            String element = s.substring(start, i);
            boolean hasSelector = i - start > Character.charCount(cp) || CodePoints.isVariationSelector(cp);

            if (isSurrogate(cp)) {
                // codePointAt が対になっていないサロゲートをそのまま返した場合（正しい対なら補助面の符号位置になる）
                unconvertibles.add(new Unconvertible(start, i, element, Optional.empty(),
                        UnconvertibleReason.UNPAIRED_SURROGATE));
                out.append(element);
                continue;
            }
            if (!hasSelector && inRange.test(cp)) {
                out.append(element);
                continue;
            }
            String mj = data.mjByText.get(element);
            if (mj == null) {
                Ms932Symbols.Target symbol = !hasSelector && options.replaceMs932Symbols() ? Ms932Symbols.TABLE.get(cp) : null;
                if (symbol != null && !allInRange(symbol.replacement(), inRange)) {
                    unconvertibles.add(new Unconvertible(start, i, element, Optional.empty(),
                            UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE));
                    out.append(element);
                    continue;
                }
                if (symbol != null) {
                    replacements.add(new Replacement(start, i, element, Optional.empty(), symbol.replacement(),
                            symbol.jisX0213(), Basis.MS932_SYMBOL));
                    out.append(symbol.replacement());
                    continue;
                }
                unconvertibles.add(new Unconvertible(start, i, element, Optional.empty(),
                        hasSelector ? UnconvertibleReason.UNKNOWN_VARIATION_SEQUENCE : UnconvertibleReason.NOT_MJ_CHARACTER));
                out.append(element);
                continue;
            }
            Decision d = decisionOrNoCandidate(mj);
            if (d instanceof Decision.Convert c) {
                replacements.add(new Replacement(start, i, element, mj, c.replacement(), c.jisX0213(), c.basis()));
                out.append(c.replacement());
            } else {
                Decision.NoConversion n = (Decision.NoConversion) d;
                unconvertibles.add(new Unconvertible(start, i, element, Optional.of(mj), n.reason(), n.candidates()));
                out.append(element);
            }
        }
        return new ShrinkResult(out.toString(), replacements, unconvertibles);
    }

    /**
     * MJ文字図形名に対する判定を返す。オプション付きのインスタンスでは、オプション込みの判定を返す。
     *
     * <p>文字列ではなくMJ文字図形名から判定を引く。{@link #shrink(CharSequence)} と違い、
     * JIS X 0213 に含まれる字（例: 「校」MJ013846）でも、縮退マップに従った判定を返す。
     *
     * <pre>{@code
     * shrinker.decide("MJ041450");   // Optional[Convert[mjName=MJ041450, replacement=校, jisX0213=1-25-27, basis=KOSEKI_TOITSU_PARENT]]
     * shrinker.decide("MJ007582");   // Optional[NoConversion[mjName=MJ007582, reason=NO_CANDIDATE]]
     * shrinker.decide("MJ999999");   // Optional.empty
     * }</pre>
     *
     * @param mjName MJ文字図形名（例: {@code MJ041450}）。大文字・小文字は区別する
     * @return 判定。MJ縮退マップに載っていないMJ文字図形名なら空
     * @throws NullPointerException {@code mjName} が {@code null} の場合
     */
    public Optional<Decision> decide(String mjName) {
        return Optional.ofNullable(decisions.get(Objects.requireNonNull(mjName, "mjName")));
    }

    /**
     * 1文字に対応するMJ文字図形名を返す。
     *
     * <p>MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」と完全に一致する場合だけ見つかる。
     * 「対応する互換漢字」の列は使わない（同じ値が複数のMJ文字図形名に割り当てられているため）。
     * 一覧表で符号位置を持たない19字は、文字からは引けない。
     *
     * <pre>{@code
     * shrinker.mjNameOf("髙");                                   // Optional[MJ028902]
     * shrinker.mjNameOf("校");                                   // Optional[MJ013846]（shrink では置き換えも報告もしない）
     * shrinker.mjNameOf(Character.toString(0x2D6DD) + Character.toString(0xE0101));  // Optional[MJ059589]
     * shrinker.mjNameOf("校校");                                 // Optional.empty（1文字ではない）
     * }</pre>
     *
     * @param character 1文字（異体字セレクタ付きの場合はセレクタも含める）
     * @return MJ文字図形名。一覧表にない場合や、1文字でない場合は空
     * @throws NullPointerException {@code character} が {@code null} の場合
     */
    public Optional<String> mjNameOf(String character) {
        return Optional.ofNullable(data.mjByText.get(Objects.requireNonNull(character, "character")));
    }

    /**
     * MJ縮退マップに載っているすべてのMJ文字図形名の判定を返す。
     *
     * <p>順序は縮退マップの順（MJ文字図形名の昇順）。全字の一覧を作る場合や、集計に使う。
     * オプション付きのインスタンスでは、オプション込みの判定を返す（{@link #shrink(CharSequence)} の結果と食い違わない）。
     * 既定ポリシーの判定が必要なら {@link #getDefault()} のほうで呼ぶ。
     *
     * @return MJ文字図形名から判定への変更できないマップ（58,862字）
     */
    public Map<String, Decision> decisions() {
        return decisions;
    }

    /**
     * 読み込んだデータの生成元を返す。
     *
     * <p>mjshrink-data の生成元と、mjshrink-core に同梱の JIS X 0213 の表の生成元（{@code jisx0213.*}）をまとめ、キーの順に並べたもの。
     * キーの例: {@code shrinkMap.version}（{@code 1.2.0}）、{@code shrinkMap.issued}、{@code mji.version}（{@code 006.02}）、
     * 各ファイルの {@code *.file}・{@code *.sha256}・{@code *.entries}。ログに残しておくと、どの版のデータで変換したかを後から確かめられる。
     *
     * @return キーから値への変更できないマップ
     */
    public Map<String, String> dataProperties() {
        return data.dataProperties;
    }

    /**
     * ASCII（U+0000〜U+007F）または JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）なら {@code true}。
     * JIS X 0213 を扱うシステムの多くは JIS X 0201 も一緒に扱えるため、そのまま残して報告しない。
     */
    static boolean isJisX0201(int cp) {
        return cp < 0x80 || (cp >= 0xFF61 && cp <= 0xFF9F);
    }

    /** サロゲートの符号位置（U+D800〜U+DFFF）なら {@code true}。 */
    private static boolean isSurrogate(int cp) {
        return cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE;
    }

    private Decision decisionOrNoCandidate(String mj) {
        Decision d = decisions.get(mj);
        // MJ文字情報一覧表にあって縮退マップにない字（版の違いによる）は、候補なしとして扱う
        return d != null ? d : new Decision.NoConversion(mj, UnconvertibleReason.NO_CANDIDATE);
    }
}
