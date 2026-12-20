/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * 全字の変換結果が、記録してある結果（{@code expected-results.properties}）と変わっていないことを確かめる。
 *
 * <p>README の「変換結果の互換性とバージョンの付け方」の約束（既定の変換結果が変わればメジャーバージョンを上げる）を、
 * 仕組みで守るためのテスト。設定ごとに次の3つを1行ずつの文字列にし、その SHA-256 と、結果の種類ごとの件数を比べる。
 * <ol>
 *   <li>{@code decisions()}: MJ縮退マップの全58,862字の判定</li>
 *   <li>{@code shrink()}: MJ文字情報一覧表のすべての文字（IVS・SVS を含む）を1文字ずつ変換した結果</li>
 *   <li>{@code shrink()}: U+0000〜U+10FFFF のすべての符号位置を1つずつ変換した結果（範囲の判定と MS932 系の記号も含む）</li>
 * </ol>
 *
 * <p>記録するのは SHA-256 と件数だけで、変換結果そのもの（縮退マップ由来のデータ）はリポジトリに置かない
 * （mjshrink-core を MIT のコードだけにしておくため）。
 *
 * <p>{@link JisRange#JDK_SJIS_0213} は、範囲が実行中の JDK の変換器で決まるため対象にしない。
 *
 * <h2>結果が変わったとき</h2>
 * <ul>
 *   <li>変わった字を確かめる: 変更の前後で {@code -Dmjshrink.results.dump=true} を付けて実行し、
 *       {@code mjshrink-core/target/results-fingerprint/} にできるファイルを diff で比べる</li>
 *   <li>変更が意図どおりなら、{@code -Dmjshrink.results.update=true} を付けて実行し、記録を書き換えてコミットする。
 *       「既定」が変わった場合はメジャーバージョンを上げる（1.0 より前はマイナー）。オプションの結果が変わった場合は Releases に書く</li>
 * </ul>
 */
class ResultsFingerprintTest {

    private static final String EXPECTED = "expected-results.properties";
    private static final Path EXPECTED_SOURCE = Path.of("src", "test", "resources", "site", "automanager", "mjshrink", EXPECTED);
    private static final Path DUMP_DIR = Path.of("target", "results-fingerprint");

    private static final boolean UPDATE = Boolean.getBoolean("mjshrink.results.update");
    private static final boolean DUMP = Boolean.getBoolean("mjshrink.results.dump");

    private static ShrinkData data;
    /** MJ文字情報一覧表のすべての文字（単独の文字と IVS・SVS のシーケンス）を、符号位置の順に並べたもの。 */
    private static List<String> mjTexts;

    @BeforeAll
    static void load() {
        data = ShrinkData.load(MjShrinker.class.getClassLoader());
        mjTexts = new ArrayList<>(data.mjByText.keySet());
        mjTexts.sort(Comparator.comparing((String s) -> s.codePoints().toArray(), java.util.Arrays::compare));
    }

    /** 記録の対象にする設定。名前は記録のキーと、ダンプのファイル名に使う。 */
    private static Map<String, MjShrinker> configurations() {
        MjShrinker d = MjShrinker.getDefault();
        Map<String, MjShrinker> m = new LinkedHashMap<>();
        m.put("default", d);
        m.put("kokuji582part2", d.withOptions(ShrinkOptions.builder().enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2).build()));
        m.put("dictionaryRelated", d.withOptions(ShrinkOptions.builder().enable(FallbackSource.DICTIONARY_RELATED).build()));
        m.put("readingShapeAnalogy", d.withOptions(ShrinkOptions.builder().enable(FallbackSource.READING_SHAPE_ANALOGY).build()));
        m.put("allSourcesFirstRank", d.withOptions(ShrinkOptions.builder()
                .enable(FallbackSource.values())
                .chooser(CandidateChooser.FIRST_RANK)
                .build()));
        m.put("ms932Symbols", d.withOptions(ShrinkOptions.builder().replaceMs932Symbols(true).build()));
        return m;
    }

    @Test
    void 全字の変換結果が記録と同じ() throws IOException {
        Map<String, String> actual = new TreeMap<>();
        for (Map.Entry<String, MjShrinker> c : configurations().entrySet()) {
            actual.putAll(fingerprint(c.getKey(), c.getValue(), DUMP ? DUMP_DIR.resolve(c.getKey() + ".tsv") : null));
        }

        if (UPDATE) {
            writeExpected(actual);
            return;
        }

        Map<String, String> expected = readExpected();
        if (expected.equals(actual)) {
            return;
        }
        // 違いがあれば、変わった字を確かめられるよう全設定のダンプを書き出す
        if (!DUMP) {
            for (Map.Entry<String, MjShrinker> c : configurations().entrySet()) {
                fingerprint(c.getKey(), c.getValue(), DUMP_DIR.resolve(c.getKey() + ".tsv"));
            }
        }
        StringBuilder msg = new StringBuilder("変換結果が記録（").append(EXPECTED).append("）と違います。\n");
        TreeMap<String, String> keys = new TreeMap<>(expected);
        keys.putAll(actual);
        for (String k : keys.keySet()) {
            String e = expected.get(k);
            String a = actual.get(k);
            if (e == null || !e.equals(a)) {
                msg.append("  ").append(k).append(": 記録 ").append(e).append(" → 今回 ").append(a).append('\n');
            }
        }
        boolean defaultChanged = keys.keySet().stream()
                .anyMatch(k -> k.startsWith("default.") && !String.valueOf(expected.get(k)).equals(actual.get(k)));
        msg.append(defaultChanged
                ? "既定（getDefault()）の変換結果が変わっています。意図した変更なら、メジャーバージョンを上げる必要があります（1.0 より前はマイナー）。\n"
                : "既定の変換結果は変わっていません（変わったのはオプションの結果だけです）。意図した変更なら、Releases に書いてください。\n");
        msg.append("今回の全結果を ").append(DUMP_DIR.toAbsolutePath()).append(" に書き出しました。")
                .append("変更前のコードで -Dmjshrink.results.dump=true を付けて実行したものと比べてください。\n")
                .append("意図した変更なら -Dmjshrink.results.update=true を付けて実行し、記録を書き換えてください。");
        fail(msg.toString());
    }

    @Test
    void 記録にすべての設定がある() throws IOException {
        // 記録を書き換えるときは、書き換える前の記録を確かめても意味がない
        assumeFalse(UPDATE);
        Map<String, String> expected = readExpected();
        for (String name : configurations().keySet()) {
            assertTrue(expected.containsKey(name + ".sha256"), name + " の記録がありません");
        }
    }

    /**
     * 1つの設定の結果を1行ずつの文字列にし、SHA-256 と件数を返す。{@code dump} が null でなければ、その文字列をファイルにも書く。
     */
    private static Map<String, String> fingerprint(String name, MjShrinker s, Path dump) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        Map<String, Integer> counts = new TreeMap<>();
        Writer w = null;
        if (dump != null) {
            Files.createDirectories(dump.getParent());
            w = Files.newBufferedWriter(dump, StandardCharsets.UTF_8);
        }
        try {
            StringBuilder line = new StringBuilder(128);
            long lines = 0;

            // 1. 全字の判定
            for (Decision d : s.decisions().values()) {
                line.setLength(0);
                line.append("D\t").append(d.mjName()).append('\t');
                if (d instanceof Decision.Convert c) {
                    line.append("C\t").append(c.basis().name()).append('\t');
                    hex(line, c.replacement()).append('\t').append(c.jisX0213());
                    counts.merge("decisions." + c.basis().name(), 1, Integer::sum);
                } else {
                    Decision.NoConversion n = (Decision.NoConversion) d;
                    line.append("N\t").append(n.reason().name());
                    for (Candidate cand : n.candidates()) {
                        line.append('\t');
                        hex(line, cand.replacement()).append('/').append(cand.jisX0213()).append('/').append(cand.source().name())
                                .append('/').append(cand.rank()).append('/').append(cand.kanjiPolicy()).append('/').append(cand.jisLevel());
                    }
                    counts.merge("decisions." + n.reason().name(), 1, Integer::sum);
                }
                lines++;
                emit(line, sha, w);
            }

            // 2. MJ文字情報一覧表のすべての文字
            for (String t : mjTexts) {
                line.setLength(0);
                line.append("M\t");
                hex(line, t);
                result(line, s.shrink(t), counts, "mjTexts.");
                lines++;
                emit(line, sha, w);
            }

            // 3. すべての符号位置。大部分を占める「そのまま残して報告しない（K）」「NOT_MJ_CHARACTER として報告するだけ（X）」は、
            //    連続する範囲を1行にまとめる
            int runStart = -1;
            char runKind = 0;
            for (int cp = 0; cp <= Character.MAX_CODE_POINT + 1; cp++) {
                char kind;
                ShrinkResult r = null;
                if (cp > Character.MAX_CODE_POINT) {
                    kind = 0;   // 最後の範囲を書き出すための番兵
                } else {
                    r = s.shrink(Character.toString(cp));
                    kind = simpleKind(r);
                }
                if (runKind != 0 && kind != runKind) {
                    line.setLength(0);
                    line.append("P\t");
                    hexCodePoint(line, runStart);
                    line.append('-');
                    hexCodePoint(line, cp - 1);
                    line.append('\t').append(runKind);
                    lines++;
                    emit(line, sha, w);
                    runKind = 0;
                }
                if (kind == 0 && r != null) {
                    line.setLength(0);
                    line.append("P\t");
                    hexCodePoint(line, cp);
                    result(line, r, counts, "codePoints.");
                    lines++;
                    emit(line, sha, w);
                } else if (kind != 0) {
                    if (runKind == 0) {
                        runStart = cp;
                        runKind = kind;
                    }
                    counts.merge(kind == 'K' ? "codePoints.KEEP" : "codePoints.U.NOT_MJ_CHARACTER", 1, Integer::sum);
                }
            }

            Map<String, String> out = new TreeMap<>();
            out.put(name + ".sha256", HexFormat.of().formatHex(sha.digest()));
            out.put(name + ".lines", Long.toString(lines));
            counts.forEach((k, v) -> out.put(name + "." + k, Integer.toString(v)));
            return out;
        } finally {
            if (w != null) {
                w.close();
            }
        }
    }

    /**
     * 1つの符号位置の結果が単純なら、その種類を返す。{@code 'K'}: そのまま残して報告しない。
     * {@code 'X'}: そのまま残して {@link UnconvertibleReason#NOT_MJ_CHARACTER} として報告する。それ以外は {@code 0}。
     */
    private static char simpleKind(ShrinkResult r) {
        if (!r.replacements().isEmpty()) {
            return 0;
        }
        if (r.unconvertibles().isEmpty()) {
            return 'K';
        }
        Unconvertible u = r.unconvertibles().get(0);
        return r.unconvertibles().size() == 1 && u.reason() == UnconvertibleReason.NOT_MJ_CHARACTER
                && u.mjName().isEmpty() && u.candidates().isEmpty() ? 'X' : 0;
    }

    /** 変換の結果（出力と、置き換え・変換不可の一覧）を行に足し、件数を数える。 */
    private static void result(StringBuilder line, ShrinkResult r, Map<String, Integer> counts, String prefix) {
        line.append('\t');
        hex(line, r.text());
        for (Replacement p : r.replacements()) {
            line.append("\tR:").append(p.start()).append('-').append(p.end()).append(':').append(p.mjName().orElse(""))
                    .append(':').append(p.basis().name()).append(':').append(p.jisX0213());
            counts.merge(prefix + "R." + p.basis().name(), 1, Integer::sum);
        }
        for (Unconvertible u : r.unconvertibles()) {
            line.append("\tU:").append(u.start()).append('-').append(u.end()).append(':').append(u.mjName().orElse(""))
                    .append(':').append(u.reason().name()).append(':').append(u.candidates().size());
            counts.merge(prefix + "U." + u.reason().name(), 1, Integer::sum);
        }
    }

    private static void emit(StringBuilder line, MessageDigest sha, Writer w) throws IOException {
        line.append('\n');
        // 文字は U+XXXX で書くので、OS や既定の文字コードによらず同じバイト列になる（候補の順位などは UTF-8 で書く）
        byte[] b = line.toString().getBytes(StandardCharsets.UTF_8);
        sha.update(b);
        if (w != null) {
            w.write(line.toString());
        }
    }

    private static StringBuilder hex(StringBuilder sb, String s) {
        boolean first = true;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (!first) {
                sb.append(' ');
            }
            hexCodePoint(sb, cp);
            first = false;
            i += Character.charCount(cp);
        }
        return sb;
    }

    private static void hexCodePoint(StringBuilder sb, int cp) {
        String h = Integer.toHexString(cp).toUpperCase(java.util.Locale.ROOT);
        sb.append("U+");
        for (int i = h.length(); i < 4; i++) {
            sb.append('0');
        }
        sb.append(h);
    }

    private static Map<String, String> readExpected() throws IOException {
        Properties p = new Properties();
        try (InputStream in = ResultsFingerprintTest.class.getResourceAsStream(EXPECTED)) {
            if (in == null) {
                fail(EXPECTED + " がありません。-Dmjshrink.results.update=true を付けて実行すると作れます");
            }
            p.load(in);
        }
        Map<String, String> m = new TreeMap<>();
        p.stringPropertyNames().forEach(k -> m.put(k, p.getProperty(k)));
        return m;
    }

    private static void writeExpected(Map<String, String> actual) throws IOException {
        Files.createDirectories(EXPECTED_SOURCE.getParent());
        try (BufferedWriter w = Files.newBufferedWriter(EXPECTED_SOURCE, StandardCharsets.UTF_8)) {
            w.write("# 全字の変換結果の記録（ResultsFingerprintTest が比べる）。手で書き換えず、\n");
            w.write("# -Dmjshrink.results.update=true を付けてテストを実行して作る。\n");
            w.write("# 値は結果の SHA-256 と、結果の種類ごとの件数だけで、変換結果そのものは含まない。\n");
            w.write("# default.* が変わったら、既定の変換結果が変わったということ（メジャーバージョンを上げる。1.0 より前はマイナー）。\n");
            for (Map.Entry<String, String> e : actual.entrySet()) {
                w.write(e.getKey() + "=" + e.getValue() + "\n");
            }
        }
    }
}
