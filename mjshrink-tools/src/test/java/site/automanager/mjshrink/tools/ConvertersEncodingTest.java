/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生成ツールのファイル入出力が、既定の文字コード（Java 17 の Windows では MS932、Java 18 以降は UTF-8）に
 * 依存しないことを確かめる。{@code -Dfile.encoding=MS932} と {@code -Dfile.encoding=UTF-8} の両方で実行する。
 *
 * <p>入力ファイルはテストで UTF-8 のバイト列として書き、出力ファイルはバイト列を厳密に UTF-8 として読む。
 * どこかで既定の文字コードを使っていれば、MS932 での実行時に「?」への化けや不正なバイト列として現れる。
 */
class ConvertersEncodingTest {

    /**
     * MS932 と UTF-8 の違いで化けやすい文字を集めたもの。
     * 波ダッシュと全角チルダ、全角マイナス、水平線、2バイト目が0x5Cの字、NEC特殊文字、IBM拡張漢字、
     * MS932 にない JIS X 0213 の字、サロゲートペア、IVS付きの字。
     */
    private static final String PITFALLS = "〜～－―ソ表能十①㈱髙﨑鷗彅"
            + new String(new int[] {0x20BB7, 0x2D6DD, 0xE0101}, 0, 3);

    private static final Charset MS932 = Charset.forName("windows-31j");

    @TempDir
    Path dir;

    /** バイト列を UTF-8 として厳密に読む（不正なバイト列があれば例外にする）。 */
    private static String decodeUtf8Strictly(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }

    private static String readOutput(Path tsv) throws IOException {
        byte[] bytes = Files.readAllBytes(tsv);
        assertFalse(bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF,
                "出力に BOM を付けない");
        return decodeUtf8Strictly(bytes);
    }

    private static List<String> dataLines(String tsv) {
        return tsv.lines().filter(l -> !l.startsWith("#")).toList();
    }

    private static String shrinkMapJson() {
        return """
                {"meta": {"owl:versionInfo": "1.2.0", "dct:issued": "2018-01-26"},
                 "content": [
                  {"MJ文字図形名": "MJ032129",
                   "JIS包摂規準・UCS統合規則": [{"JIS X 0213": "1-21-40", "UCS": "U+5409"}],
                   "参考情報": "%s"},
                  {"MJ文字図形名": "MJ041450",
                   "法務省戸籍法関連通達・通知": [{"種別": "戸籍統一文字情報 親字・正字", "ホップ数": 1, "JIS X 0213": "1-25-27", "UCS": "U+6821"}]}
                 ]}
                """.formatted(PITFALLS);
    }

    private static final List<String> EXPECTED_SHRINK_MAP_LINES = List.of(
            "MJ032129\tJIS包摂規準・UCS統合規則\t1-21-40\tU+5409\t\t\t\t\t\t",
            "MJ032129\t参考情報\t\t\t\t\t\t\t\t" + PITFALLS,
            "MJ041450\t法務省戸籍法関連通達・通知\t1-25-27\tU+6821\t戸籍統一文字情報 親字・正字\t\t1\t\t\t");

    @Test
    void テストの文字列はMS932では表せない() {
        // この前提が崩れると、既定の文字コードが MS932 のときに化けを検出できない
        assertNotEquals(PITFALLS, new String(PITFALLS.getBytes(MS932), MS932));
    }

    @Test
    void 縮退マップをファイルからファイルへUTF8のまま変換する() throws IOException {
        Path json = dir.resolve("map.json");
        Files.write(json, shrinkMapJson().getBytes(StandardCharsets.UTF_8));
        Path tsv = dir.resolve("mjshrinkmap.tsv");

        ShrinkMapConverter.convert(json, tsv);

        String out = readOutput(tsv);
        assertEquals(EXPECTED_SHRINK_MAP_LINES, dataLines(out));
        assertTrue(out.startsWith("# mjshrink-data: MJ縮退マップ Ver.1.2.0（2018-01-26）を加工したデータ\n"), out);
    }

    @Test
    void BOM付きの縮退マップも同じ結果になる() throws IOException {
        Path json = dir.resolve("map-bom.json");
        Files.write(json, ("﻿" + shrinkMapJson()).getBytes(StandardCharsets.UTF_8));
        Path tsv = dir.resolve("mjshrinkmap.tsv");

        ShrinkMapConverter.convert(json, tsv);

        assertEquals(EXPECTED_SHRINK_MAP_LINES, dataLines(readOutput(tsv)));
    }

    @Test
    void JISX0213_UCSをファイルからファイルへUTF8のまま変換する() throws IOException {
        Path json = dir.resolve("jis.json");
        Files.write(json, """
                [{"JISX0213": "1-94-69", "UCS": "U+9DD7", "水準": 4, "漢字施策": "人名用漢字"},
                 {"JISX0213": "1-01-33", "UCS": "U+301C", "水準": ""}]
                """.getBytes(StandardCharsets.UTF_8));
        Path tsv = dir.resolve("jisx0213.tsv");

        JisX0213Converter.convert(json, tsv);

        assertEquals(List.of("1-94-69\tU+9DD7\t4\t人名用漢字", "1-01-33\tU+301C\t\t"), dataLines(readOutput(tsv)));
    }
}
