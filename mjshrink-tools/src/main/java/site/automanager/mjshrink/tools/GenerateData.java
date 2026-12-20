/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * mjshrink-data と mjshrink-core のデータを生成するコマンド。
 *
 * <pre>
 * GenerateData --shrink-map work/MJShrinkMap.1.2.0.json
 *              --mji work/mji.00602.xlsx
 *              --jisx0213 work/JISX0213_UCS.json
 *              --out mjshrink-data/src/main/resources/site/automanager/mjshrink/data
 *              --core-out mjshrink-core/src/main/resources/site/automanager/mjshrink
 *              [--mji-version 006.02]
 * </pre>
 *
 * <p>出力:
 * <ul>
 *   <li>{@code --out}（mjshrink-data、CC BY-SA 2.1 JP）: {@code mjshrinkmap.tsv}、{@code mji.tsv}、{@code mjshrink-data.properties}</li>
 *   <li>{@code --core-out}（mjshrink-core、MIT）: {@code jisx0213.tsv}、{@code jisx0213.properties}</li>
 * </ul>
 * 同じ入力からは同じ出力になる（日時などは書き込まない）。
 */
public final class GenerateData {

    /** docs/CONTRIBUTING.md に記載している入力ファイルのSHA-256。異なる場合は警告する。 */
    static final Map<String, String> KNOWN_SHA256 = Map.of(
            "MJShrinkMap.1.2.0.json", "275b57ecd5929edb822c05a7e4326980b7028466384afe323ed7209f48acd8cd",
            "mji.00602.xlsx", "f79075bf006b66c5e57a6df60503c5a01679cabbcea2f124eb3758593cf6fd3f",
            "JISX0213_UCS.json", "78c3e822083f03b6a8fb9482229b49884ff55d2bbb0f1252e5d159c3a3b248e5");

    private static final Pattern MJI_FILE = Pattern.compile("mji\\.(\\d{3})(\\d{2})\\.xlsx");

    private GenerateData() {
    }

    /**
     * コマンドラインから実行する。引数はクラスの説明を参照。
     *
     * @param args コマンドライン引数
     * @throws IOException 入力の読み込み、または出力の書き込みに失敗した場合
     * @throws IllegalArgumentException 必須の引数がない場合や、入力の内容が想定と違う場合
     */
    public static void main(String[] args) throws IOException {
        Map<String, String> opts = parse(args);
        Path shrinkMap = Path.of(require(opts, "--shrink-map"));
        Path mji = Path.of(require(opts, "--mji"));
        Path jis = Path.of(require(opts, "--jisx0213"));
        Path out = Path.of(require(opts, "--out"));
        Path coreOut = Path.of(require(opts, "--core-out"));
        String mjiVersion = opts.get("--mji-version");
        if (mjiVersion == null) {
            Matcher m = MJI_FILE.matcher(mji.getFileName().toString());
            if (!m.matches()) {
                throw new IllegalArgumentException("--mji のファイル名から版を判定できません。--mji-version を指定してください");
            }
            mjiVersion = m.group(1) + "." + m.group(2);
        }
        for (Path p : new Path[] {shrinkMap, mji, jis}) {
            if (!Files.isRegularFile(p)) {
                throw new IllegalArgumentException("入力ファイルがありません: " + p.toAbsolutePath()
                        + "（取得手順は docs/CONTRIBUTING.md の「データの生成」を参照）");
            }
        }
        Files.createDirectories(out);
        Files.createDirectories(coreOut);

        String shaMap = sha256(shrinkMap);
        String shaMji = sha256(mji);
        String shaJis = sha256(jis);
        checkKnown(shrinkMap, shaMap);
        checkKnown(mji, shaMji);
        checkKnown(jis, shaJis);

        ShrinkMapConverter.Summary s1 = ShrinkMapConverter.convert(shrinkMap, out.resolve("mjshrinkmap.tsv"));
        System.out.printf("mjshrinkmap.tsv: Ver.%s %d字、候補 %d行、参考情報 %d行%n",
                s1.version(), s1.entries(), s1.candidateRows(), s1.noteRows());
        MjiConverter.Summary s2 = MjiConverter.convert(mji, mjiVersion, out.resolve("mji.tsv"));
        System.out.printf("mji.tsv: Ver.%s %d字（実装したUCS %d、IVS %d、SVS %d）%n",
                mjiVersion, s2.rows(), s2.ucs(), s2.ivs(), s2.svs());
        JisX0213Converter.Summary s3 = JisX0213Converter.convert(jis, coreOut.resolve("jisx0213.tsv"));
        System.out.printf("jisx0213.tsv: %d字%n", s3.rows());

        try (Writer w = Files.newBufferedWriter(out.resolve("mjshrink-data.properties"), StandardCharsets.UTF_8)) {
            w.write("# mjshrink-data の生成元（mjshrink-tools の GenerateData が出力）\n");
            w.write("shrinkMap.version=" + s1.version() + "\n");
            w.write("shrinkMap.issued=" + s1.issued() + "\n");
            w.write("shrinkMap.file=" + shrinkMap.getFileName() + "\n");
            w.write("shrinkMap.sha256=" + shaMap + "\n");
            w.write("shrinkMap.entries=" + s1.entries() + "\n");
            w.write("mji.version=" + mjiVersion + "\n");
            w.write("mji.file=" + mji.getFileName() + "\n");
            w.write("mji.sha256=" + shaMji + "\n");
            w.write("mji.entries=" + s2.rows() + "\n");
        }
        try (Writer w = Files.newBufferedWriter(coreOut.resolve("jisx0213.properties"), StandardCharsets.UTF_8)) {
            w.write("# mjshrink-core に同梱の jisx0213.tsv の生成元（mjshrink-tools の GenerateData が出力）\n");
            w.write("jisx0213.file=" + jis.getFileName() + "\n");
            w.write("jisx0213.sha256=" + shaJis + "\n");
            w.write("jisx0213.entries=" + s3.rows() + "\n");
        }
        System.out.println("出力先（mjshrink-data）: " + out.toAbsolutePath());
        System.out.println("出力先（mjshrink-core）: " + coreOut.toAbsolutePath());
    }

    private static void checkKnown(Path p, String sha) {
        String known = KNOWN_SHA256.get(p.getFileName().toString());
        if (known != null && !known.isEmpty() && !known.equals(sha)) {
            System.err.printf("警告: %s のSHA-256が docs/CONTRIBUTING.md の記載と異なります（%s）%n", p.getFileName(), sha);
        }
    }

    static String sha256(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("引数が不正です: " + args[i]);
            }
            m.put(args[i], args[++i]);
        }
        return m;
    }

    private static String require(Map<String, String> m, String key) {
        String v = m.get(key);
        if (v == null) {
            throw new IllegalArgumentException(key + " を指定してください");
        }
        return v;
    }
}
