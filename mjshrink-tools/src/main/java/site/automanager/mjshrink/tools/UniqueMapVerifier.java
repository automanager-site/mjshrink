/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import site.automanager.mjshrink.Decision;
import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.UnconvertibleReason;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * mjshrink の既定ポリシーの結果を、IPAの「MJ縮退マップ 一意な変換表」（MJSU.1.2.0.json）と全件突き合わせる。
 *
 * <p>比べるのは、MJ文字図形名ごとの変換先のUCS・JIS X 0213・備考。mjshrink で変換不可となる字は、
 * 参照プログラムの表記（変換先「＿」U+FF3F 1-01-18、備考「候補なし」または例外リストの「別紙参照」）に読み替えて比べる。
 *
 * <pre>
 * UniqueMapVerifier work/MJSU.1.2.0.json [不一致の一覧を書き出すTSV]
 * </pre>
 */
public final class UniqueMapVerifier {

    /** 突き合わせの1件分の値。 */
    public record Row(String ucs, String jisX0213, String note) {
    }

    /** 一致しなかった字。{@code expected} または {@code actual} は、片方にしかない場合 {@code null}。 */
    public record Mismatch(String mjName, Row expected, Row actual) {
    }

    /** 突き合わせの結果。 */
    public record Result(int compared, List<Mismatch> mismatches) {
        /**
         * 全件が一致したかを返す。
         *
         * @return 一致しない字がなければ {@code true}
         */
        public boolean ok() {
            return mismatches.isEmpty();
        }
    }

    private UniqueMapVerifier() {
    }

    /**
     * 一意な変換表と、{@code shrinker} の判定（{@link MjShrinker#decisions()}）を全件突き合わせる。
     *
     * @param uniqueMapJson 一意な変換表（{@code MJSU.1.2.0.json}）のパス
     * @param shrinker      突き合わせる対象
     * @return 突き合わせの結果。片方にしかない字も不一致に含める
     * @throws IOException 読み込みに失敗した場合
     * @throws IllegalArgumentException 一意な変換表の形式が想定と違う場合
     */
    public static Result verify(Path uniqueMapJson, MjShrinker shrinker) throws IOException {
        JsonNode root = new ObjectMapper().readTree(Files.readString(uniqueMapJson, StandardCharsets.UTF_8).replaceFirst("^﻿", ""));
        JsonNode content = root.get("content");
        if (content == null || !content.isArray()) {
            throw new IllegalArgumentException("一意な変換表の content が配列ではありません: " + uniqueMapJson);
        }
        Map<String, Decision> decisions = shrinker.decisions();
        List<Mismatch> mismatches = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode e : content) {
            String mj = e.path("MJ文字図形名").asText();
            seen.add(mj);
            JsonNode to = e.path("変換先");
            Row expected = new Row(to.path("UCS").asText(), to.path("JIS X 0213").asText(), e.path("備考").asText());
            Decision d = decisions.get(mj);
            Row actual = d == null ? null : toRow(d);
            if (!expected.equals(actual)) {
                mismatches.add(new Mismatch(mj, expected, actual));
            }
        }
        for (Map.Entry<String, Decision> d : decisions.entrySet()) {
            if (!seen.contains(d.getKey())) {
                mismatches.add(new Mismatch(d.getKey(), null, toRow(d.getValue())));
            }
        }
        return new Result(seen.size(), mismatches);
    }

    static Row toRow(Decision d) {
        if (d instanceof Decision.Convert c) {
            return new Row(String.format("U+%04X", c.replacement().codePointAt(0)), c.jisX0213(), c.basis().label());
        }
        UnconvertibleReason reason = ((Decision.NoConversion) d).reason();
        switch (reason) {
            case NO_CANDIDATE:
                return new Row("U+FF3F", "1-01-18", "候補なし");
            case EXCLUDED_BY_EXCEPTION_LIST:
                return new Row("U+FF3F", "1-01-18", "別紙参照");
            default:
                return new Row("", "", reason.label());
        }
    }

    /**
     * 一致しなかった字の一覧をTSV（UTF-8）に書き出す。親フォルダがなければ作る。
     *
     * @param result 突き合わせの結果
     * @param tsv    書き出し先
     * @throws IOException 書き込みに失敗した場合
     */
    public static void writeReport(Result result, Path tsv) throws IOException {
        Files.createDirectories(tsv.toAbsolutePath().getParent());
        try (Writer w = Files.newBufferedWriter(tsv, StandardCharsets.UTF_8)) {
            w.write("# 一意な変換表との突き合わせで一致しなかった字（" + result.mismatches().size() + "件 / "
                    + result.compared() + "件）\n");
            w.write("# 列: MJ文字図形名, 表のUCS, 表のJIS X 0213, 表の備考, mjshrinkのUCS, mjshrinkのJIS X 0213, mjshrinkの根拠\n");
            for (Mismatch m : result.mismatches()) {
                Row e = m.expected() == null ? new Row("（表になし）", "", "") : m.expected();
                Row a = m.actual() == null ? new Row("（mjshrinkになし）", "", "") : m.actual();
                Tsv.writeRow(w, List.of(m.mjName(), e.ucs(), e.jisX0213(), e.note(), a.ucs(), a.jisX0213(), a.note()));
            }
        }
    }

    /**
     * コマンドラインから実行する。すべて一致すれば終了コード0、不一致があれば1、引数の誤りは2で終わる。
     *
     * @param args 一意な変換表のパスと、省略可能な不一致の一覧の書き出し先
     * @throws IOException 読み込み・書き込みに失敗した場合
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length > 2) {
            System.err.println("使い方: UniqueMapVerifier <MJSU.1.2.0.json> [不一致の一覧を書き出すTSV]");
            System.exit(2);
        }
        Result r = verify(Path.of(args[0]), MjShrinker.getDefault());
        System.out.printf("突き合わせ: %d件、不一致: %d件%n", r.compared(), r.mismatches().size());
        for (Mismatch m : r.mismatches()) {
            System.out.printf("  %s 表=%s mjshrink=%s%n", m.mjName(), m.expected(), m.actual());
        }
        if (args.length == 2) {
            writeReport(r, Path.of(args[1]));
        }
        System.exit(r.ok() ? 0 : 1);
    }
}
