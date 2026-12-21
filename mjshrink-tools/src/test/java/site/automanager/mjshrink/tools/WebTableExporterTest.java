/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.ShrinkResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 変換表と正解データの書き出しが、mjshrink の変換結果と食い違わないことを確かめる。 */
class WebTableExporterTest {

    private static final MjShrinker SHRINKER = MjShrinker.getDefault();

    @Test
    void 表と正解データを書き出せて_表を引くだけで正解データと同じ結果になる(@TempDir Path dir) throws Exception {
        WebTableExporter.main(new String[] {"--out", dir.toString(), "--version", "test"});
        List<String> table = Files.readAllLines(dir.resolve(WebTableExporter.TABLE), StandardCharsets.UTF_8);
        List<String> golden = Files.readAllLines(dir.resolve(WebTableExporter.GOLDEN), StandardCharsets.UTF_8);

        TableShrinker t = new TableShrinker(table);
        assertTrue(t.rows.containsKey("髙"), "置き換わる字が表にある");
        assertEquals("高", t.rows.get("髙")[3]);
        assertTrue(t.isKept('亜') && t.isKept('A') && t.isKept(0xFF71), "範囲内の字は範囲の一覧にある");
        assertFalse(t.isKept(0x1F600) || t.isKept('髙'), "範囲外の字は範囲の一覧にない");

        int cases = 0;
        for (String line : golden) {
            if (line.startsWith("#")) {
                continue;
            }
            String[] f = line.split("\t", -1);
            String in = unhex(f[0]);
            assertEquals(f[1] + "\t" + f[2], t.shrink(in), "入力 " + f[0]);
            ShrinkResult r = SHRINKER.shrink(in);
            assertEquals(f[1], WebTableExporter.hex(r.text()), "入力 " + f[0]);
            cases++;
        }
        assertEquals(WebTableExporter.EDGE_CASES.size() + 3000, cases);
    }

    @Test
    void 同じ版からは同じ内容になる(@TempDir Path dir) throws Exception {
        WebTableExporter.main(new String[] {"--out", dir.resolve("a").toString(), "--version", "test"});
        WebTableExporter.main(new String[] {"--out", dir.resolve("b").toString(), "--version", "test"});
        for (String name : List.of(WebTableExporter.TABLE, WebTableExporter.GOLDEN)) {
            assertEquals(-1L, Files.mismatch(dir.resolve("a").resolve(name), dir.resolve("b").resolve(name)), name);
        }
    }

    private static String unhex(String s) {
        if (s.equals("-")) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String u : s.split("\\.")) {
            sb.append((char) Integer.parseInt(u, 16));
        }
        return sb.toString();
    }

    /** 表だけを使って変換する（ブラウザ側の実装と同じ手順）。結果は正解データの「出力」「結果」の列の形で返す。 */
    private static final class TableShrinker {
        final Map<String, String[]> rows = new HashMap<>();
        private final List<int[]> ranges = new ArrayList<>();

        TableShrinker(List<String> lines) {
            for (String line : lines) {
                String[] f = line.split("\t", -1);
                switch (f[0]) {
                    case "R", "U" -> rows.put(f[1], f);
                    case "@range" -> {
                        for (String r : f[1].split(",")) {
                            String[] p = r.split("-");
                            int a = Integer.parseInt(p[0], 16);
                            ranges.add(new int[] {a, p.length > 1 ? Integer.parseInt(p[1], 16) : a});
                        }
                    }
                    default -> {
                    }
                }
            }
        }

        boolean isKept(int cp) {
            for (int[] r : ranges) {
                if (cp >= r[0] && cp <= r[1]) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isSelector(int cp) {
            return (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0xE0100 && cp <= 0xE01EF);
        }

        String shrink(String s) {
            StringBuilder out = new StringBuilder();
            List<String> rep = new ArrayList<>();
            List<String> unc = new ArrayList<>();
            int i = 0;
            while (i < s.length()) {
                int start = i;
                int cp = s.codePointAt(i);
                i += Character.charCount(cp);
                while (i < s.length() && isSelector(s.codePointAt(i))) {
                    i += Character.charCount(s.codePointAt(i));
                }
                String el = s.substring(start, i);
                boolean hasSelector = i - start > Character.charCount(cp) || isSelector(cp);
                if (cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE) {
                    unc.add(WebTableExporter.event("U", start, i, "", "UNPAIRED_SURROGATE"));
                    out.append(el);
                } else if (!hasSelector && isKept(cp)) {
                    out.append(el);
                } else if (rows.containsKey(el)) {
                    String[] f = rows.get(el);
                    if (f[0].equals("R")) {
                        rep.add(WebTableExporter.event("R", start, i, f[2], f[5]));
                        out.append(f[3]);
                    } else {
                        unc.add(WebTableExporter.event("U", start, i, f[2], f[3]));
                        out.append(el);
                    }
                } else {
                    unc.add(WebTableExporter.event("U", start, i, "",
                            hasSelector ? "UNKNOWN_VARIATION_SEQUENCE" : "NOT_MJ_CHARACTER"));
                    out.append(el);
                }
            }
            rep.addAll(unc);
            return WebTableExporter.hex(out.toString()) + "\t" + String.join(";", rep);
        }
    }
}
