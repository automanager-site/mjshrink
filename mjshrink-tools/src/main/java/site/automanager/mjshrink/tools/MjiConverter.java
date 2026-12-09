/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * MJ文字情報一覧表（xlsx）から、MJ文字図形名と符号位置（実装したUCS・IVS・SVS）の対応を取り出し、
 * mjshrink-data の {@code mji.tsv} に変換する。
 *
 * <p>外部ライブラリを使わず、xlsx（zip内のXML）を直接読む。Strict Open XML（Ver.006.02 の形式）と
 * Transitional の両方の名前空間を受け付けるため、要素は局所名で判定する。
 */
public final class MjiConverter {

    static final String COL_MJ = "MJ文字図形名";
    static final String COL_UCS = "実装したUCS";
    static final String COL_IVS = "実装したMoji_JohoコレクションIVS";
    static final String COL_SVS = "実装したSVS";
    static final List<String> COLUMNS = List.of(COL_MJ, COL_UCS, COL_IVS, COL_SVS);

    private static final Pattern MJ_NAME = Pattern.compile("MJ\\d{6}");
    private static final Pattern UCS = Pattern.compile("U\\+[0-9A-F]{4,6}");
    private static final Pattern IVS = Pattern.compile("[0-9A-F]{4,6}_E01[0-9A-E][0-9A-F]");
    private static final Pattern SVS = Pattern.compile("[0-9A-F]{4,6}_FE0[0-9A-F]");

    /** 変換結果の概要。 */
    public record Summary(int rows, int ucs, int ivs, int svs) {
    }

    private MjiConverter() {
    }

    /**
     * MJ文字情報一覧表（xlsx）の最初のシートを読み、TSVを書き出す。
     *
     * @param xlsx    MJ文字情報一覧表のパス（例: {@code mji.00602.xlsx}）
     * @param version TSVの見出しに書く一覧表の版（例: {@code 006.02}）
     * @param out     TSVの書き出し先
     * @return 変換結果の概要
     * @throws IOException 読み込み・書き込みに失敗した場合
     * @throws IllegalArgumentException 必要な列がない場合や、値の形式・重複が想定と違う場合
     */
    public static Summary convert(Path xlsx, String version, Writer out) throws IOException {
        List<Map<String, String>> rows = readFirstSheet(xlsx);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("シートが空です: " + xlsx);
        }
        Map<String, String> header = rows.get(0);
        Map<String, String> columnOf = new HashMap<>();
        for (Map.Entry<String, String> e : header.entrySet()) {
            if (COLUMNS.contains(e.getValue())) {
                if (columnOf.put(e.getValue(), e.getKey()) != null) {
                    throw new IllegalArgumentException("見出しが重複しています: " + e.getValue());
                }
            }
        }
        for (String c : COLUMNS) {
            if (!columnOf.containsKey(c)) {
                throw new IllegalArgumentException("見出しがありません: " + c);
            }
        }

        out.write("# mjshrink-data: MJ文字情報一覧表 Ver." + version + " を加工したデータ\n");
        out.write("# 原著作物: MJ文字情報一覧表 独立行政法人情報処理推進機構（IPA） CC BY-SA 2.1 JP\n");
        out.write("# https://moji.or.jp/mojikiban/mjlist/  https://creativecommons.org/licenses/by-sa/2.1/jp/\n");
        out.write("# 加工内容: 次の4列だけを取り出した（値は変更していない）。\n");
        out.write("# 列: " + String.join(", ", COLUMNS) + "\n");
        out.write("# 1字に複数の値がある場合は、一覧表のとおり「;」で区切られている。\n");

        Set<String> seenMj = new HashSet<>();
        Map<String, Set<String>> seenCodes = Map.of(COL_UCS, new HashSet<>(), COL_IVS, new HashSet<>(), COL_SVS, new HashSet<>());
        int nUcs = 0;
        int nIvs = 0;
        int nSvs = 0;
        for (int i = 1; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            String mj = value(row, columnOf.get(COL_MJ));
            if (mj.isEmpty()) {
                continue;
            }
            if (!MJ_NAME.matcher(mj).matches()) {
                throw new IllegalArgumentException((i + 1) + "行目: MJ文字図形名の形式が不正です: " + mj);
            }
            if (!seenMj.add(mj)) {
                throw new IllegalArgumentException("MJ文字図形名が重複しています: " + mj);
            }
            String ucs = check(row, columnOf.get(COL_UCS), UCS, COL_UCS, mj, seenCodes.get(COL_UCS));
            String ivs = check(row, columnOf.get(COL_IVS), IVS, COL_IVS, mj, seenCodes.get(COL_IVS));
            String svs = check(row, columnOf.get(COL_SVS), SVS, COL_SVS, mj, seenCodes.get(COL_SVS));
            nUcs += ucs.isEmpty() ? 0 : 1;
            nIvs += ivs.isEmpty() ? 0 : 1;
            nSvs += svs.isEmpty() ? 0 : 1;
            Tsv.writeRow(out, List.of(mj, ucs, ivs, svs));
        }
        return new Summary(seenMj.size(), nUcs, nIvs, nSvs);
    }

    private static String check(Map<String, String> row, String col, Pattern p, String name, String mj, Set<String> seen) {
        String v = value(row, col);
        if (v.isEmpty()) {
            return v;
        }
        // 1字に複数の値がある場合は「;」で区切られている
        // （Ver.006.02 では MJ059399・MJ059400 の IVS が、異なる基底文字の2つのIVSを持つ）
        for (String part : v.split(";", -1)) {
            if (!p.matcher(part).matches()) {
                throw new IllegalArgumentException(mj + " の " + name + " の形式が不正です: " + v);
            }
            // 符号位置からMJ文字図形名を一意に引けることを前提にしているため、重複があれば止める
            if (!seen.add(part)) {
                throw new IllegalArgumentException(name + " が複数のMJ文字図形名に割り当てられています: " + part);
            }
        }
        return v;
    }

    private static String value(Map<String, String> row, String col) {
        String v = row.get(col);
        return v == null ? "" : v.strip();
    }

    // ---- xlsx の読み取り ----

    /** 最初のシートを、行ごとに「列記号 → 値」の対応として読む。 */
    static List<Map<String, String>> readFirstSheet(Path xlsx) throws IOException {
        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            List<String> shared = readSharedStrings(zip);
            String sheetPath = firstSheetPath(zip);
            ZipEntry sheet = zip.getEntry(sheetPath);
            if (sheet == null) {
                throw new IOException("シートが見つかりません: " + sheetPath);
            }
            try (InputStream in = zip.getInputStream(sheet)) {
                return readSheet(in, shared);
            }
        } catch (XMLStreamException e) {
            throw new IOException("xlsx のXMLを読めません: " + xlsx, e);
        }
    }

    private static XMLStreamReader reader(InputStream in) throws XMLStreamException {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return f.createXMLStreamReader(in);
    }

    private static String firstSheetPath(ZipFile zip) throws IOException, XMLStreamException {
        String rid = null;
        try (InputStream in = zip.getInputStream(requireEntry(zip, "xl/workbook.xml"))) {
            XMLStreamReader r = reader(in);
            while (r.hasNext() && rid == null) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("sheet")) {
                    for (int i = 0; i < r.getAttributeCount(); i++) {
                        if (r.getAttributeLocalName(i).equals("id")) {
                            rid = r.getAttributeValue(i);
                        }
                    }
                }
            }
        }
        if (rid == null) {
            throw new IOException("workbook.xml にシートがありません");
        }
        try (InputStream in = zip.getInputStream(requireEntry(zip, "xl/_rels/workbook.xml.rels"))) {
            XMLStreamReader r = reader(in);
            while (r.hasNext()) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("Relationship")
                        && rid.equals(r.getAttributeValue(null, "Id"))) {
                    String target = r.getAttributeValue(null, "Target");
                    return target.startsWith("/") ? target.substring(1) : "xl/" + target;
                }
            }
        }
        throw new IOException("シートの参照先が見つかりません: " + rid);
    }

    private static ZipEntry requireEntry(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) {
            throw new IOException("xlsx に " + name + " がありません");
        }
        return e;
    }

    private static List<String> readSharedStrings(ZipFile zip) throws IOException, XMLStreamException {
        List<String> list = new ArrayList<>();
        ZipEntry e = zip.getEntry("xl/sharedStrings.xml");
        if (e == null) {
            return list;
        }
        try (InputStream in = zip.getInputStream(e)) {
            XMLStreamReader r = reader(in);
            StringBuilder sb = null;
            int phoneticDepth = 0;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String n = r.getLocalName();
                    if (n.equals("si")) {
                        sb = new StringBuilder();
                    } else if (n.equals("rPh")) {
                        phoneticDepth++; // ふりがな（ルビ）は値に含めない
                    } else if (n.equals("t") && sb != null && phoneticDepth == 0) {
                        sb.append(r.getElementText());
                    }
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String n = r.getLocalName();
                    if (n.equals("rPh")) {
                        phoneticDepth--;
                    } else if (n.equals("si")) {
                        list.add(sb.toString());
                        sb = null;
                    }
                }
            }
        }
        return list;
    }

    private static List<Map<String, String>> readSheet(InputStream in, List<String> shared) throws XMLStreamException {
        List<Map<String, String>> rows = new ArrayList<>();
        XMLStreamReader r = reader(in);
        Map<String, String> row = null;
        String col = null;
        String type = null;
        String value = null;
        StringBuilder inline = null;
        int phoneticDepth = 0;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                switch (r.getLocalName()) {
                    case "row" -> row = new HashMap<>();
                    case "c" -> {
                        String ref = r.getAttributeValue(null, "r");
                        col = ref == null ? null : ref.replaceAll("[0-9]", "");
                        type = r.getAttributeValue(null, "t");
                        value = null;
                        inline = null;
                    }
                    case "v" -> value = r.getElementText();
                    case "is" -> inline = new StringBuilder();
                    case "rPh" -> phoneticDepth++;
                    case "t" -> {
                        if (inline != null && phoneticDepth == 0) {
                            inline.append(r.getElementText());
                        }
                    }
                    default -> {
                    }
                }
            } else if (ev == XMLStreamConstants.END_ELEMENT) {
                switch (r.getLocalName()) {
                    case "rPh" -> phoneticDepth--;
                    case "c" -> {
                        if (row != null && col != null) {
                            String v;
                            if ("s".equals(type)) {
                                v = value == null ? null : shared.get(Integer.parseInt(value.strip()));
                            } else if ("inlineStr".equals(type)) {
                                v = inline == null ? null : inline.toString();
                            } else {
                                v = value;
                            }
                            if (v != null) {
                                row.put(col, v);
                            }
                        }
                        col = null;
                    }
                    case "row" -> {
                        rows.add(row);
                        row = null;
                    }
                    default -> {
                    }
                }
            }
        }
        return rows;
    }

    static Summary convert(Path xlsx, String version, Path tsv) throws IOException {
        try (Writer w = java.nio.file.Files.newBufferedWriter(tsv, StandardCharsets.UTF_8)) {
            return convert(xlsx, version, w);
        }
    }
}
