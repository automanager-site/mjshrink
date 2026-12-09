/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 生成ツールの変換を、小さな入力で確かめる。 */
class ConvertersTest {

    @TempDir
    Path dir;

    private static List<String> dataLines(String tsv) {
        return tsv.lines().filter(l -> !l.startsWith("#")).toList();
    }

    @Test
    void 縮退マップJSONを候補1件1行に展開する() throws IOException {
        Path json = dir.resolve("map.json");
        Files.writeString(json, """
                {"meta": {"owl:versionInfo": "1.2.0", "dct:issued": "2018-01-26"},
                 "content": [
                  {"MJ文字図形名": "MJ031883",
                   "法務省告示582号別表第四": [{"表": "一", "順位": "第1順位", "JIS X 0213": "1-24-22", "UCS": "U+539F"}],
                   "参考情報": "地名外字",
                   "法務省戸籍法関連通達・通知": [{"種別": "戸籍統一文字情報 親字・正字", "ホップ数": 1, "JIS X 0213": "1-24-22", "UCS": "U+539F"}]},
                  {"MJ文字図形名": "MJ007582"}
                 ]}
                """, StandardCharsets.UTF_8);
        StringWriter out = new StringWriter();
        ShrinkMapConverter.Summary s = ShrinkMapConverter.convert(json, out);
        assertEquals(new ShrinkMapConverter.Summary("1.2.0", "2018-01-26", 2, 2, 1), s);
        assertEquals(List.of(
                "MJ031883\t法務省告示582号別表第四\t1-24-22\tU+539F\t\t\t\t一\t第1順位\t",
                "MJ031883\t参考情報\t\t\t\t\t\t\t\t地名外字",
                "MJ031883\t法務省戸籍法関連通達・通知\t1-24-22\tU+539F\t戸籍統一文字情報 親字・正字\t\t1\t\t\t",
                "MJ007582\t\t\t\t\t\t\t\t\t"), dataLines(out.toString()));
    }

    @Test
    void 縮退マップに未知のキーがあれば止まる() throws IOException {
        Path json = dir.resolve("map.json");
        Files.writeString(json, """
                {"meta": {"owl:versionInfo": "9.9.9", "dct:issued": "2030-01-01"},
                 "content": [{"MJ文字図形名": "MJ000001", "新しい情報源": [{"JIS X 0213": "1-01-25", "UCS": "U+3005"}]}]}
                """, StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> ShrinkMapConverter.convert(json, new StringWriter()));
    }

    @Test
    void JISX0213_UCSを展開する() throws IOException {
        Path json = dir.resolve("jis.json");
        Files.writeString(json, "﻿" + """
                [{"JISX0213": "1-25-27", "UCS": "U+6821", "水準": 1, "漢字施策": "常用漢字"},
                 {"JISX0213": "1-04-87", "UCS": "<U+304B,U+309A>", "水準": ""}]
                """, StandardCharsets.UTF_8);
        StringWriter out = new StringWriter();
        assertEquals(new JisX0213Converter.Summary(2), JisX0213Converter.convert(json, out));
        assertEquals(List.of("1-25-27\tU+6821\t1\t常用漢字", "1-04-87\t<U+304B,U+309A>\t\t"), dataLines(out.toString()));
    }

    @Test
    void MJ文字情報一覧表のxlsxから符号位置の列を取り出す() throws IOException {
        Path xlsx = dir.resolve("mji.00602.xlsx");
        String ns = "http://purl.oclc.org/ooxml/spreadsheetml/main"; // Strict Open XML
        writeZip(xlsx,
                "xl/workbook.xml", "<workbook xmlns='" + ns + "' xmlns:r='http://purl.oclc.org/ooxml/officeDocument/relationships'>"
                        + "<sheets><sheet name='MJ' sheetId='1' r:id='rId1'/></sheets></workbook>",
                "xl/_rels/workbook.xml.rels", "<Relationships xmlns='http://schemas.openxmlformats.org/package/2006/relationships'>"
                        + "<Relationship Id='rId1' Target='worksheets/sheet1.xml'/></Relationships>",
                "xl/sharedStrings.xml", "<sst xmlns='" + ns + "'>"
                        + "<si><t>MJ文字図形名</t><rPh sb='0' eb='2'><t>ルビ</t></rPh></si>"
                        + "<si><t>実装したUCS</t></si>"
                        + "<si><r><t>実装した</t></r><r><t>Moji_JohoコレクションIVS</t></r></si>"
                        + "<si><t>実装したSVS</t></si>"
                        + "<si><t>MJ059399</t></si>"
                        + "<si><t>2B9E4_E0100;535A_E010A</t></si>"
                        + "</sst>",
                "xl/worksheets/sheet1.xml", "<worksheet xmlns='" + ns + "'><sheetData>"
                        + "<row r='1'><c r='C1' t='s'><v>0</v></c><c r='E1' t='s'><v>1</v></c>"
                        + "<c r='F1' t='s'><v>2</v></c><c r='G1' t='s'><v>3</v></c></row>"
                        + "<row r='2'><c r='C2' t='inlineStr'><is><t>MJ041450</t></is></c><c r='E2' t='str'><v>U+24CBD</v></c></row>"
                        + "<row r='3'><c r='C3' t='s'><v>4</v></c><c r='F3' t='s'><v>5</v></c></row>"
                        + "</sheetData></worksheet>");
        StringWriter out = new StringWriter();
        MjiConverter.Summary s = MjiConverter.convert(xlsx, "006.02", out);
        assertEquals(new MjiConverter.Summary(2, 1, 1, 0), s);
        assertEquals(List.of("MJ041450\tU+24CBD\t\t", "MJ059399\t\t2B9E4_E0100;535A_E010A\t"), dataLines(out.toString()));
        assertTrue(out.toString().contains("Ver.006.02"));
    }

    private static void writeZip(Path zip, String... nameAndContent) throws IOException {
        try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(os)) {
            for (int i = 0; i < nameAndContent.length; i += 2) {
                z.putNextEntry(new ZipEntry(nameAndContent[i]));
                z.write(nameAndContent[i + 1].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
    }
}
