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

/**
 * MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤（MJ）の文字を JIS X 0213 の範囲の文字に置き換える。
 *
 * <pre>{@code
 * MjShrinker shrinker = MjShrinker.getDefault();
 * ShrinkResult r = shrinker.shrink(Character.toString(0x24CBD));   // MJ041450
 * r.text();            // "校"
 * r.replacements();    // [Replacement[start=0, end=2, original=𤲽, mjName=MJ041450, replacement=校, ...]]
 * r.unconvertibles();  // []
 * }</pre>
 *
 * <p>文字列は「基底の文字＋それに続く異体字セレクタ」を1文字として扱い、セレクタだけを切り離すことはない。
 * 各文字は次のように扱う。
 * <ul>
 *   <li>異体字セレクタなしの ASCII（U+0000〜U+007F）、JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）、
 *       および JIS X 0213 に含まれる文字は、そのまま残す（報告しない）</li>
 *   <li>MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」に一致する文字は、
 *       そのMJ文字図形名について既定ポリシー（{@link UniqueSelection}）で判定し、置き換えるか、変換不可として報告する</li>
 *   <li>異体字セレクタ付きで、その組み合わせが一覧表にないものは、そのまま残して変換不可として報告する</li>
 *   <li>それ以外（MJ文字でもJIS X 0213の文字でもない）は、そのまま残して変換不可として報告する</li>
 * </ul>
 *
 * <p>このクラスは不変で、複数のスレッドから共有できる。データの読み込みに時間がかかるため、
 * インスタンスは使い回すこと（{@link #getDefault()} は1度だけ読み込む）。
 */
public final class MjShrinker {

    private final ShrinkData data;
    private final Map<String, Decision> decisions;

    private MjShrinker(ShrinkData data) {
        this.data = data;
        UniqueSelection policy = new UniqueSelection(data.exceptions);
        Map<String, Decision> map = new LinkedHashMap<>();
        for (ShrinkMapEntry e : data.entries.values()) {
            map.put(e.mjName(), policy.decide(e));
        }
        this.decisions = Collections.unmodifiableMap(map);
    }

    private static final class DefaultHolder {
        static final MjShrinker INSTANCE = load(MjShrinker.class.getClassLoader());
    }

    /**
     * クラスパス上の mjshrink-data を読み込んだ、共有のインスタンスを返す。
     *
     * @throws IllegalStateException mjshrink-data がクラスパスにない場合
     */
    public static MjShrinker getDefault() {
        return DefaultHolder.INSTANCE;
    }

    /**
     * 指定したクラスローダーから mjshrink-data を読み込む。
     *
     * @throws IllegalStateException mjshrink-data が見つからない場合
     */
    public static MjShrinker load(ClassLoader loader) {
        return new MjShrinker(ShrinkData.load(Objects.requireNonNull(loader)));
    }

    /** 文字列を変換する。 */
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

            if (!hasSelector && (isJisX0201(cp) || data.jisCodePoints.contains(cp))) {
                out.append(element);
                continue;
            }
            String mj = data.mjByText.get(element);
            if (mj == null) {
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
                unconvertibles.add(new Unconvertible(start, i, element, Optional.of(mj), n.reason()));
                out.append(element);
            }
        }
        return new ShrinkResult(out.toString(), replacements, unconvertibles);
    }

    /**
     * MJ文字図形名に対する既定ポリシーでの判定を返す。
     *
     * @param mjName MJ文字図形名（例: {@code MJ041450}）
     * @return MJ縮退マップに載っていないMJ文字図形名なら空
     */
    public Optional<Decision> decide(String mjName) {
        return Optional.ofNullable(decisions.get(mjName));
    }

    /**
     * 1文字（異体字セレクタ付きならセレクタも含む）に対応するMJ文字図形名を返す。
     * MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」で引く。
     */
    public Optional<String> mjNameOf(String character) {
        return Optional.ofNullable(data.mjByText.get(character));
    }

    /** MJ縮退マップに載っているすべてのMJ文字図形名の判定（縮退マップでの順序）。 */
    public Map<String, Decision> decisions() {
        return decisions;
    }

    /** 読み込んだ mjshrink-data の生成元（各データの版・SHA-256 など）。 */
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

    private Decision decisionOrNoCandidate(String mj) {
        Decision d = decisions.get(mj);
        // MJ文字情報一覧表にあって縮退マップにない字（版の違いによる）は、候補なしとして扱う
        return d != null ? d : new Decision.NoConversion(mj, UnconvertibleReason.NO_CANDIDATE);
    }
}
