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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * IPAの参照プログラム MJ2JISX0213 に同梱の {@code JISX0213_UCS.json}（JIS X 0213 と UCS の対応、
 * JIS水準、漢字施策）を、mjshrink-core の {@code jisx0213.tsv} に変換する。
 *
 * <p>参照プログラムは候補に「水準」「漢字施策」をこのファイルから付け加えて選択に使う。
 * 既定ポリシーを忠実に再現するため、内容は更新せずそのまま使う。
 */
public final class JisX0213Converter {

    static final List<String> FIELDS = List.of("JISX0213", "UCS", "水準", "漢字施策");

    private static final Pattern JIS = Pattern.compile("[12]-\\d{2}-\\d{2}");
    private static final Pattern UCS = Pattern.compile("U\\+[0-9A-F]{4,6}|<U\\+[0-9A-F]{4,6}(,U\\+[0-9A-F]{4,6})+>");

    /** 変換結果の概要。 */
    public record Summary(int rows) {
    }

    private JisX0213Converter() {
    }

    /**
     * {@code JISX0213_UCS.json} を読み、TSVを書き出す。
     *
     * @param json {@code JISX0213_UCS.json} のパス（UTF-8。先頭の BOM は無視する）
     * @param out  TSVの書き出し先
     * @return 変換結果の概要
     * @throws IOException 読み込み・書き込みに失敗した場合
     * @throws IllegalArgumentException 想定外のキー・値・重複がある場合
     */
    public static Summary convert(Path json, Writer out) throws IOException {
        JsonNode root = new ObjectMapper().readTree(Files.readString(json, StandardCharsets.UTF_8).replaceFirst("^﻿", ""));
        if (!root.isArray()) {
            throw new IllegalArgumentException("JISX0213_UCS.json が配列ではありません");
        }
        out.write("# mjshrink-core: JIS X 0213 と UCS の対応、JIS水準、漢字施策\n");
        out.write("# 出典: IPAの参照プログラム「MJ縮退マップから一意な選択」（MJ2JISX0213）同梱の JISX0213_UCS.json\n");
        out.write("# https://github.com/mandel59/mj2jisx0213\n");
        out.write("# Copyright (c) 2015 Information-technology Promotion Agency, Japan  MIT License\n");
        out.write("# （ライセンス全文は META-INF/third_party/mj2jisx0213/LICENSE）\n");
        out.write("# 加工内容: JSONをTSVに展開した（値は変更していない）。\n");
        out.write("# 列: JIS X 0213, UCS, 水準, 漢字施策\n");

        Set<String> jisSeen = new HashSet<>();
        Set<String> ucsSeen = new HashSet<>();
        int n = 0;
        for (JsonNode e : root) {
            Iterator<String> names = e.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (!FIELDS.contains(name)) {
                    throw new IllegalArgumentException("未知のフィールドがあります: " + name);
                }
            }
            String jis = text(e, "JISX0213");
            String ucs = text(e, "UCS");
            if (!JIS.matcher(jis).matches() || !UCS.matcher(ucs).matches()) {
                throw new IllegalArgumentException("形式が不正です: " + e);
            }
            if (!jisSeen.add(jis) || !ucsSeen.add(ucs)) {
                throw new IllegalArgumentException("重複があります: " + e);
            }
            JsonNode level = e.get("水準");
            String levelText;
            if (level == null || level.isNull()) {
                levelText = "";
            } else if (level.isIntegralNumber()) {
                levelText = Integer.toString(level.intValue());
            } else if (level.isTextual() && level.asText().isEmpty()) {
                levelText = "";
            } else {
                throw new IllegalArgumentException("水準の値が想定外です: " + e);
            }
            JsonNode policy = e.get("漢字施策");
            String policyText = policy == null || policy.isNull() ? "" : policy.asText();
            if (!policyText.isEmpty() && !policyText.equals("常用漢字") && !policyText.equals("人名用漢字")) {
                throw new IllegalArgumentException("漢字施策の値が想定外です: " + e);
            }
            Tsv.writeRow(out, List.of(jis, ucs, levelText, policyText));
            n++;
        }
        return new Summary(n);
    }

    private static String text(JsonNode e, String name) {
        JsonNode v = e.get(name);
        if (v == null || !v.isTextual()) {
            throw new IllegalArgumentException(name + " がありません: " + e);
        }
        return v.asText();
    }

    static Summary convert(Path json, Path tsv) throws IOException {
        try (Writer w = Files.newBufferedWriter(tsv, StandardCharsets.UTF_8)) {
            return convert(json, w);
        }
    }
}
