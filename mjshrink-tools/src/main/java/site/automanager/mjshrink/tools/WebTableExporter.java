/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import site.automanager.mjshrink.Basis;
import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.Replacement;
import site.automanager.mjshrink.ShrinkResult;
import site.automanager.mjshrink.Unconvertible;
import site.automanager.mjshrink.UnconvertibleReason;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * ブラウザなど Java の外で mjshrink と同じ変換をするための表と、その確認用の正解データを書き出すコマンド。
 *
 * <pre>
 * WebTableExporter --out target/web-table [--version 0.5.0]
 * </pre>
 *
 * <p>{@link MjShrinker#shrink(CharSequence)} は、入力を「1字＋続く異体字セレクタ」の単位に分け、単位ごとに表を引いて
 * 変換する。前後の字は結果に影響しない。そこで、既定の設定（{@link MjShrinker#getDefault()}）で次を書き出す。
 * 表を引く処理は、この表と正解データを使えば Java 以外の言語でも同じ結果になることを確かめられる。
 *
 * <p>出力（UTF-8、LF、タブ区切り、{@code #} で始まる行は注記）:
 * <ul>
 *   <li>{@code mjshrink-table.tsv}: MJ文字情報一覧表のすべての文字（IVS・SVS を含む）を1字ずつ変換した結果と、
 *       そのまま残る（範囲内の）符号位置の一覧。MJ縮退マップと MJ文字情報一覧表を加工したデータなので、
 *       CC BY-SA 2.1 JP（原著作物はIPA）。</li>
 *   <li>{@code mjshrink-golden.tsv}: いろいろな文字列を変換した結果（正解データ）。入出力は UTF-16 の単位ごとに
 *       16進で書く（対になっていないサロゲートも書けるようにするため）。</li>
 * </ul>
 * 同じ版の mjshrink からは同じ出力になる（日時などは書き込まない。乱数は種を固定している）。
 */
public final class WebTableExporter {

    /** 表のファイル名。 */
    static final String TABLE = "mjshrink-table.tsv";
    /** 正解データのファイル名。 */
    static final String GOLDEN = "mjshrink-golden.tsv";

    private static final String MJI = "site/automanager/mjshrink/data/mji.tsv";
    private static final int RANDOM_CASES = 3000;
    private static final long SEED = 1;

    /** 単独でも、MJ文字に混ぜても確かめたい文字列（ASCII、半角カナ、絵文字、異体字セレクタ、サロゲートなど）。 */
    static final List<String> EDGE_CASES = List.of(
            "", "abc", "ｱｲｳ", "亜", "髙橋", "𠮷野", "渡邉", "😀", "①Ⅱ㈱", "～－",
            "\uFE00", "漢\uFE00", "\uDB40\uDD00", "葛\uDB40\uDD01", "渡\uDB40\uDD10",
            "\uD800", "\uDC00", "a\uDC00b", "\uD842", "𠮷\uD842");

    private WebTableExporter() {
    }

    /**
     * コマンドラインから実行する。引数はクラスの説明を参照。
     *
     * @param args コマンドライン引数
     * @throws IOException 入力の読み込み、または出力の書き込みに失敗した場合
     * @throws IllegalArgumentException 必須の引数がない場合
     */
    public static void main(String[] args) throws IOException {
        Map<String, String> opts = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("引数が不正です: " + args[i]);
            }
            opts.put(args[i], args[++i]);
        }
        String outArg = opts.get("--out");
        if (outArg == null) {
            throw new IllegalArgumentException("--out を指定してください");
        }
        Path out = Path.of(outArg);
        String version = opts.getOrDefault("--version", "unknown");
        Files.createDirectories(out);
        MjShrinker shrinker = MjShrinker.getDefault();
        List<String> texts = mjiTexts(WebTableExporter.class.getClassLoader());
        int rows;
        try (Writer w = Files.newBufferedWriter(out.resolve(TABLE), StandardCharsets.UTF_8)) {
            rows = writeTable(shrinker, texts, version, w);
        }
        int cases;
        try (Writer w = Files.newBufferedWriter(out.resolve(GOLDEN), StandardCharsets.UTF_8)) {
            cases = writeGolden(shrinker, texts, version, w);
        }
        System.out.printf("%s: %d行%n%s: %d件%n出力先: %s%n", TABLE, rows, GOLDEN, cases, out.toAbsolutePath());
    }

    /**
     * MJ文字情報一覧表（mjshrink-data の {@code mji.tsv}）にあるすべての文字を、一覧表の順で返す。
     * 実装したUCS・IVS・SVS のそれぞれを1つの文字として数える。
     */
    static List<String> mjiTexts(ClassLoader loader) throws IOException {
        Set<String> texts = new LinkedHashSet<>();
        try (InputStream in = loader.getResourceAsStream(MJI)) {
            if (in == null) {
                throw new IllegalStateException("mjshrink-data の " + MJI + " が見つかりません");
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split("\t", -1);
                for (int col = 1; col < f.length; col++) {
                    for (String v : f[col].split(";")) {
                        if (v.isEmpty()) {
                            continue;
                        }
                        texts.add(v.startsWith("U+") ? Character.toString(Integer.parseInt(v.substring(2), 16))
                                : parseSequence(v));
                    }
                }
            }
        }
        return new ArrayList<>(texts);
    }

    private static String parseSequence(String notation) {
        StringBuilder sb = new StringBuilder();
        for (String part : notation.split("_", -1)) {
            sb.appendCodePoint(Integer.parseInt(part, 16));
        }
        return sb.toString();
    }

    /**
     * 表を書き出す。行の種類は先頭の列で表す。
     * <ul>
     *   <li>{@code @version}・{@code @shrinkMap}・{@code @mji}: 生成元の版</li>
     *   <li>{@code @basis}・{@code @reason}: 根拠と変換できない理由の名前と表示名</li>
     *   <li>{@code @range}: 単独ならそのまま残る符号位置（16進、{@code 開始-終了} をカンマで区切る）</li>
     *   <li>{@code R}: 置き換わる文字（文字、MJ文字図形名、置き換え先、面区点番号、根拠）</li>
     *   <li>{@code U}: 変換できない文字（文字、MJ文字図形名、理由）</li>
     * </ul>
     * MJ文字情報一覧表にあっても範囲内でそのまま残る文字は書かない（{@code @range} に含まれる）。
     *
     * @return 書き出した {@code R} と {@code U} の行数
     */
    static int writeTable(MjShrinker shrinker, List<String> texts, String version, Writer w) throws IOException {
        Map<String, String> props = shrinker.dataProperties();
        w.write("# mjshrink の変換表（mjshrink-tools の WebTableExporter が出力）\n");
        w.write("# 原著作物: MJ縮退マップ Ver." + props.get("shrinkMap.version") + "、MJ文字情報一覧表 Ver."
                + props.get("mji.version") + " 独立行政法人情報処理推進機構（IPA） CC BY-SA 2.1 JP\n");
        w.write("# https://moji.or.jp/mojikiban/  https://creativecommons.org/licenses/by-sa/2.1/jp/\n");
        w.write("# 加工内容: mjshrink " + version + " の既定の設定で、MJ文字情報一覧表のすべての文字を1字ずつ変換した結果。"
                + "このファイルも CC BY-SA 2.1 JP で提供する。\n");
        Tsv.writeRow(w, List.of("@version", version));
        Tsv.writeRow(w, List.of("@shrinkMap", props.get("shrinkMap.version")));
        Tsv.writeRow(w, List.of("@mji", props.get("mji.version")));
        for (Basis b : Basis.values()) {
            Tsv.writeRow(w, List.of("@basis", b.name(), b.label()));
        }
        for (UnconvertibleReason r : UnconvertibleReason.values()) {
            Tsv.writeRow(w, List.of("@reason", r.name(), r.label()));
        }
        Tsv.writeRow(w, List.of("@range", ranges(shrinker)));
        int rows = 0;
        for (String text : texts) {
            ShrinkResult res = shrinker.shrink(text);
            int n = res.replacements().size() + res.unconvertibles().size();
            if (n == 0) {
                continue;
            }
            if (n != 1) {
                throw new IllegalStateException("1字の変換で結果が " + n + " 件になりました: " + hex(text));
            }
            if (!res.replacements().isEmpty()) {
                Replacement x = res.replacements().get(0);
                Tsv.writeRow(w, List.of("R", text, x.mjName().orElse(""), x.replacement(), x.jisX0213(), x.basis().name()));
            } else {
                Unconvertible u = res.unconvertibles().get(0);
                Tsv.writeRow(w, List.of("U", text, u.mjName().orElse(""), u.reason().name()));
            }
            rows++;
        }
        return rows;
    }

    /** 1つだけで変換しても結果が出ない（そのまま残る）符号位置を、範囲の一覧にする。サロゲートは含めない。 */
    static String ranges(MjShrinker shrinker) {
        StringBuilder sb = new StringBuilder();
        int start = -1;
        for (int cp = 0; cp <= Character.MAX_CODE_POINT + 1; cp++) {
            boolean keep = cp <= Character.MAX_CODE_POINT && !(cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE)
                    && isKept(shrinker.shrink(Character.toString(cp)));
            if (keep && start < 0) {
                start = cp;
            } else if (!keep && start >= 0) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(Integer.toHexString(start));
                if (cp - 1 != start) {
                    sb.append('-').append(Integer.toHexString(cp - 1));
                }
                start = -1;
            }
        }
        return sb.toString();
    }

    private static boolean isKept(ShrinkResult r) {
        return r.replacements().isEmpty() && r.unconvertibles().isEmpty();
    }

    /**
     * 正解データを書き出す。1行が1件で、列は「入力」「出力」「結果」。
     * 入力と出力は UTF-16 の単位ごとに4桁の16進を {@code .} で区切って並べる。
     * 結果は置き換え・変換できない文字の順に、{@link #event} の形式で {@code ;} で区切って並べる。
     *
     * @return 書き出した件数
     */
    static int writeGolden(MjShrinker shrinker, List<String> texts, String version, Writer w) throws IOException {
        w.write("# mjshrink の正解データ（mjshrink-tools の WebTableExporter が出力、mjshrink " + version + " の既定の設定）\n");
        w.write("# 列: 入力, 出力, 結果（UTF-16の単位を16進で表す。結果は R=置き換え、U=変換できない）\n");
        List<String> inputs = new ArrayList<>(EDGE_CASES);
        Random random = new Random(SEED);
        for (int i = 0; i < RANDOM_CASES; i++) {
            StringBuilder sb = new StringBuilder();
            int len = 1 + random.nextInt(8);
            for (int j = 0; j < len; j++) {
                switch (random.nextInt(4)) {
                    case 0 -> sb.append(texts.get(random.nextInt(texts.size())));
                    case 1 -> sb.append(EDGE_CASES.get(random.nextInt(EDGE_CASES.size())));
                    case 2 -> sb.appendCodePoint(0x4E00 + random.nextInt(0x5200));
                    default -> sb.appendCodePoint(0x20000 + random.nextInt(0x2000));
                }
            }
            inputs.add(sb.toString());
        }
        for (String in : inputs) {
            ShrinkResult res = shrinker.shrink(in);
            List<String> events = new ArrayList<>();
            for (Replacement x : res.replacements()) {
                events.add(event("R", x.start(), x.end(), x.mjName().orElse(""), x.basis().name()));
            }
            for (Unconvertible u : res.unconvertibles()) {
                events.add(event("U", u.start(), u.end(), u.mjName().orElse(""), u.reason().name()));
            }
            Tsv.writeRow(w, List.of(hex(in), hex(res.text()), String.join(";", events)));
        }
        return inputs.size();
    }

    /** 結果1件を {@code 種類:開始:終了:MJ文字図形名:根拠または理由} の形にする。 */
    static String event(String kind, int start, int end, String mjName, String code) {
        return kind + ":" + start + ":" + end + ":" + mjName + ":" + code;
    }

    /** 文字列を UTF-16 の単位ごとに4桁の16進にし、{@code .} で区切る。空文字列は {@code -}。 */
    static String hex(String s) {
        if (s.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) {
                sb.append('.');
            }
            sb.append(String.format("%04x", (int) s.charAt(i)));
        }
        return sb.toString();
    }
}
