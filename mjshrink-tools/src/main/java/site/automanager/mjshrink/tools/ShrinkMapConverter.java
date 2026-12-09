/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * MJ縮退マップJSONを、mjshrink-data の {@code mjshrinkmap.tsv} に変換する。
 *
 * <p>候補は情報源ごとに、JSONに現れた順のまま1行ずつ出力する（参照プログラムは
 * 「JIS包摂規準・UCS統合規則」の先頭要素や、告示582号別表第四の「表=一」の先頭要素を選ぶため、順序に意味がある）。
 * 想定外のキーや型があれば、黙って読み飛ばさずに例外を投げる。
 */
public final class ShrinkMapConverter {

    /** 候補の配列を持つ情報源（JSON 1.2.0 のキー名）。 */
    static final List<String> CANDIDATE_SOURCES = List.of(
            "JIS包摂規準・UCS統合規則",
            "法務省戸籍法関連通達・通知",
            "法務省告示582号別表第四",
            "辞書類等による関連字",
            "読み・字形による類推");

    /** 文字列値を持つキー。 */
    static final String REFERENCE_NOTE = "参考情報";

    /** 候補オブジェクトが持ちうるフィールド。TSVの列順でもある。 */
    static final List<String> CANDIDATE_FIELDS = List.of(
            "JIS X 0213", "UCS", "種別", "付記", "ホップ数", "表", "順位");

    private static final Pattern MJ_NAME = Pattern.compile("MJ\\d{6}");
    private static final Pattern UCS = Pattern.compile("U\\+[0-9A-F]{4,6}");
    private static final Pattern JIS = Pattern.compile("[12]-\\d{2}-\\d{2}");

    /** 変換結果の概要。 */
    public record Summary(String version, String issued, int entries, int candidateRows, int noteRows) {
    }

    private ShrinkMapConverter() {
    }

    /**
     * MJ縮退マップJSONを読み、TSVを書き出す。
     *
     * @param json MJ縮退マップJSONのパス（UTF-8。先頭の BOM は無視する）
     * @param out  TSVの書き出し先
     * @return 変換結果の概要
     * @throws IOException 読み込み・書き込みに失敗した場合
     * @throws IllegalArgumentException 想定外のキー・型・値がある場合
     */
    public static Summary convert(Path json, Writer out) throws IOException {
        JsonNode root = new ObjectMapper().readTree(Files.readString(json, StandardCharsets.UTF_8).replaceFirst("^﻿", ""));
        JsonNode meta = require(root, "meta");
        String version = require(meta, "owl:versionInfo").asText();
        String issued = require(meta, "dct:issued").asText();
        JsonNode content = require(root, "content");
        if (!content.isArray()) {
            throw new IllegalArgumentException("content が配列ではありません");
        }

        out.write("# mjshrink-data: MJ縮退マップ Ver." + version + "（" + issued + "）を加工したデータ\n");
        out.write("# 原著作物: MJ縮退マップ 独立行政法人情報処理推進機構（IPA） CC BY-SA 2.1 JP\n");
        out.write("# https://moji.or.jp/mojikiban/map/  https://creativecommons.org/licenses/by-sa/2.1/jp/\n");
        out.write("# 加工内容: JSONを、候補1件を1行とするTSVに展開した（値は変更していない）。\n");
        out.write("# 列: MJ文字図形名, 情報源, " + String.join(", ", CANDIDATE_FIELDS) + ", 参考情報\n");
        out.write("# 情報源が空の行は、縮退マップに情報が何もない字を表す。\n");

        Set<String> seen = new HashSet<>();
        int candidateRows = 0;
        int noteRows = 0;
        for (JsonNode entry : content) {
            String mj = require(entry, "MJ文字図形名").asText();
            if (!MJ_NAME.matcher(mj).matches()) {
                throw new IllegalArgumentException("MJ文字図形名の形式が不正です: " + mj);
            }
            if (!seen.add(mj)) {
                throw new IllegalArgumentException("MJ文字図形名が重複しています: " + mj);
            }
            if (entry.size() == 1) {
                // 情報が何もない字も、縮退マップに載っていることが分かるように1行出す（情報源は空）
                List<String> row = new ArrayList<>();
                row.add(mj);
                for (int i = 0; i < CANDIDATE_FIELDS.size() + 2; i++) {
                    row.add("");
                }
                Tsv.writeRow(out, row);
                continue;
            }
            for (Map.Entry<String, JsonNode> f : entry.properties()) {
                String key = f.getKey();
                JsonNode value = f.getValue();
                if (key.equals("MJ文字図形名")) {
                    continue;
                }
                if (key.equals(REFERENCE_NOTE)) {
                    if (!value.isTextual()) {
                        throw new IllegalArgumentException(mj + " の参考情報が文字列ではありません");
                    }
                    List<String> row = new ArrayList<>();
                    row.add(mj);
                    row.add(REFERENCE_NOTE);
                    for (int i = 0; i < CANDIDATE_FIELDS.size(); i++) {
                        row.add("");
                    }
                    row.add(value.asText());
                    Tsv.writeRow(out, row);
                    noteRows++;
                    continue;
                }
                if (!CANDIDATE_SOURCES.contains(key)) {
                    throw new IllegalArgumentException(mj + " に未知のキーがあります: " + key);
                }
                if (!value.isArray() || value.isEmpty()) {
                    throw new IllegalArgumentException(mj + " の " + key + " が空でない配列ではありません");
                }
                for (JsonNode candidate : value) {
                    Tsv.writeRow(out, candidateRow(mj, key, candidate));
                    candidateRows++;
                }
            }
        }
        return new Summary(version, issued, seen.size(), candidateRows, noteRows);
    }

    private static List<String> candidateRow(String mj, String source, JsonNode candidate) {
        if (!candidate.isObject()) {
            throw new IllegalArgumentException(mj + " の " + source + " の候補がオブジェクトではありません");
        }
        Iterator<String> names = candidate.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!CANDIDATE_FIELDS.contains(name)) {
                throw new IllegalArgumentException(mj + " の " + source + " に未知のフィールドがあります: " + name);
            }
        }
        List<String> row = new ArrayList<>();
        row.add(mj);
        row.add(source);
        for (String name : CANDIDATE_FIELDS) {
            JsonNode v = candidate.get(name);
            if (v == null || v.isNull()) {
                row.add("");
            } else if (name.equals("ホップ数")) {
                if (!v.isIntegralNumber()) {
                    throw new IllegalArgumentException(mj + " のホップ数が整数ではありません: " + v);
                }
                row.add(Integer.toString(v.intValue()));
            } else {
                if (!v.isTextual()) {
                    throw new IllegalArgumentException(mj + " の " + name + " が文字列ではありません: " + v);
                }
                row.add(v.asText());
            }
        }
        if (!UCS.matcher(row.get(3)).matches()) {
            throw new IllegalArgumentException(mj + " の候補のUCSの形式が不正です: " + row.get(3));
        }
        if (!JIS.matcher(row.get(2)).matches()) {
            throw new IllegalArgumentException(mj + " の候補のJIS X 0213の形式が不正です: " + row.get(2));
        }
        row.add("");
        return row;
    }

    private static JsonNode require(JsonNode node, String key) {
        JsonNode v = node.get(key);
        if (v == null || v.isNull()) {
            throw new IllegalArgumentException("必須のキーがありません: " + key);
        }
        return v;
    }

    static Summary convert(Path json, Path tsv) throws IOException {
        try (Writer w = Files.newBufferedWriter(tsv, StandardCharsets.UTF_8)) {
            return convert(json, w);
        }
    }
}
