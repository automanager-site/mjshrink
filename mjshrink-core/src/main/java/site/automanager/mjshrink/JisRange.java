/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.CharBuffer;
import java.util.BitSet;
import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * 「JIS X 0213 の範囲内なので、置き換えずにそのまま残してよい字」を決める表。{@link ShrinkOptions} で指定する。
 *
 * <p>異体字セレクタの付いていない字が範囲内なら、{@link MjShrinker#shrink(CharSequence)} はその字を置き換えず、報告もしない。
 * 範囲外の字は、MJ文字なら縮退マップで判定し、そうでなければ変換不可（{@link UnconvertibleReason#NOT_MJ_CHARACTER}）として報告する。
 *
 * <p>JIS X 0213 の面区点番号と UCS の対応は表によって違う。どれを使うかは、変換後のテキストを受け取るシステムに合わせる。
 *
 * <table>
 *   <caption>表による違いの例</caption>
 *   <tr><th>字</th><th>{@link #IPA_JISX0213_UCS}（既定）</th><th>{@link #JDK_SJIS_0213}</th></tr>
 *   <tr><td>全角の英数字・記号（Ａ １ （ ～ － ＇ ＂ ＼ など94字）、￣、￥</td><td>範囲外</td><td>範囲内</td></tr>
 *   <tr><td>‾（U+203E）、¥（U+00A5）</td><td>範囲内</td><td>範囲外</td></tr>
 *   <tr><td>漢字・かな・ASCII・半角カタカナ</td><td>範囲内</td><td>範囲内</td></tr>
 * </table>
 *
 * <p>MJ文字の置き換え先は、どの表を選んでも IPA の表で JIS X 0213 の範囲の字になる。
 * 置き換え先が選んだ表の範囲にない場合は置き換えず、{@link UnconvertibleReason#REPLACEMENT_OUT_OF_RANGE} として報告する
 * （MS932 系の記号の置き換えも同じ）。そのため {@link ShrinkResult#isFullyConverted()} が {@code true} なら、
 * 出力の字はすべて、選んだ表の範囲の字になる。
 */
public final class JisRange {

    /**
     * IPAの参照プログラム MJ2JISX0213 に同梱の JISX0213_UCS.json（11,233字）と、
     * ASCII（U+0000〜U+007F）・JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F）。既定。0.1版と同じ。
     *
     * <p>この表では、JIS の全角英数字・記号（1-01区・1-03区など）が半角の ASCII に対応づけられているため、
     * 全角の Ａ １ （ などは範囲外になる。
     */
    public static final JisRange IPA_JISX0213_UCS = new JisRange("IPA_JISX0213_UCS", null);

    /**
     * JDK の文字コード x-SJIS_0213（Shift_JIS-2004）で書き出して、同じ字に読み戻せる字。
     * 全角の英数字・記号も範囲内になる。
     *
     * <p>最初に使うときに、実行中の JDK の変換器から範囲を作る（1度だけ）。JDK に x-SJIS_0213 がない場合
     * （jlink で jdk.charsets を含めずに作った実行環境など）は、{@link MjShrinker#withOptions(ShrinkOptions)} が
     * {@link IllegalStateException} を投げる。
     */
    public static final JisRange JDK_SJIS_0213 = new JisRange("JDK_SJIS_0213", null);

    private static volatile BitSet jdkSet;

    private final String name;
    private final IntPredicate custom;

    private JisRange(String name, IntPredicate custom) {
        this.name = name;
        this.custom = custom;
    }

    /**
     * 利用者が範囲を与える。
     *
     * <p>{@code inRange} が {@code true} を返す符号位置を範囲内とする。ASCII なども、範囲内にしたければ {@code true} を返すこと。
     * {@code inRange} は複数のスレッドから同時に呼ばれてもよいようにすること。
     *
     * <p>置き換え先がこの範囲にない字は、置き換えずに {@link UnconvertibleReason#REPLACEMENT_OUT_OF_RANGE} として報告する。
     * たとえば MS932 で書き出せる字だけを範囲にすると、置き換え先が MS932 にない字（「鷗」など）は変換不可になる。
     *
     * @param name    名前（{@link #toString()} に使う）
     * @param inRange 符号位置を受け取り、範囲内なら {@code true} を返す関数
     * @return 範囲
     * @throws NullPointerException いずれかの引数が {@code null} の場合
     */
    public static JisRange custom(String name, IntPredicate inRange) {
        return new JisRange(Objects.requireNonNull(name, "name"), Objects.requireNonNull(inRange, "inRange"));
    }

    /**
     * 名前を返す。
     *
     * @return {@code IPA_JISX0213_UCS}、{@code JDK_SJIS_0213}、または {@link #custom(String, IntPredicate)} に渡した名前
     */
    @Override
    public String toString() {
        return name;
    }

    /** 範囲の判定。IPA の表はデータに依存するため、呼び出し側から渡す。 */
    IntPredicate resolve(IntPredicate ipa) {
        if (this == IPA_JISX0213_UCS) {
            return ipa;
        }
        if (this == JDK_SJIS_0213) {
            BitSet set = jdkSet();
            return set::get;
        }
        return custom;
    }

    private static BitSet jdkSet() {
        BitSet s = jdkSet;
        if (s == null) {
            synchronized (JisRange.class) {
                s = jdkSet;
                if (s == null) {
                    s = buildRoundTripSet("x-SJIS_0213");
                    jdkSet = s;
                }
            }
        }
        return s;
    }

    /** 文字コードで書き出して同じ字に読み戻せる符号位置（U+0000〜U+2FFFF）。 */
    static BitSet buildRoundTripSet(String charsetName) {
        Charset cs;
        try {
            cs = Charset.forName(charsetName);
        } catch (RuntimeException e) {
            throw new IllegalStateException("この JDK では文字コード " + charsetName
                    + " を使えません（jdk.charsets モジュールが必要です）", e);
        }
        CharsetEncoder enc = cs.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        CharsetDecoder dec = cs.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        BitSet set = new BitSet(0x30000);
        for (int cp = 0; cp < 0x30000; cp++) {
            if (Character.getType(cp) == Character.SURROGATE || Character.getType(cp) == Character.UNASSIGNED) {
                continue;
            }
            String s = Character.toString(cp);
            try {
                String back = dec.decode(enc.encode(CharBuffer.wrap(s))).toString();
                if (back.equals(s)) {
                    set.set(cp);
                }
            } catch (CharacterCodingException e) {
                // 書き出せない字
            }
        }
        return set;
    }
}
