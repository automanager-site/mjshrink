/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;

/**
 * データを読み込む。
 *
 * <ul>
 *   <li>mjshrink-data（CC BY-SA 2.1 JP）: 縮退マップ（mjshrinkmap.tsv）、MJ文字情報一覧表（mji.tsv）、その生成元。
 *       {@link #load(ClassLoader)} に渡したクラスローダーから読む</li>
 *   <li>mjshrink-core（MIT、IPAの参照プログラム MJ2JISX0213 由来）: JIS X 0213 の表（jisx0213.tsv）とその生成元、
 *       例外リスト（exceptions.tsv）。このクラス自身と同じところから読む</li>
 * </ul>
 */
final class ShrinkData {

    static final String DATA_DIR = "site/automanager/mjshrink/data/";
    static final String SHRINK_MAP = DATA_DIR + "mjshrinkmap.tsv";
    static final String MJI = DATA_DIR + "mji.tsv";
    static final String DATA_PROPERTIES = DATA_DIR + "mjshrink-data.properties";

    static final String CORE_DIR = "site/automanager/mjshrink/";
    static final String JISX0213 = CORE_DIR + "jisx0213.tsv";
    static final String JISX0213_PROPERTIES = CORE_DIR + "jisx0213.properties";
    static final String EXCEPTIONS = CORE_DIR + "exceptions.tsv";

    /** JIS X 0213 の1字の属性。 */
    record JisInfo(String jisX0213, String level, String policy) {
    }

    /**
     * mjshrink-core に同梱の JIS X 0213 の表。
     *
     * @param byUcs      UCS（{@code U+XXXX}）→ 属性。結合文字列の行は含まない
     * @param codePoints JIS X 0213 に含まれる符号位置（結合文字列の構成要素も含む）
     * @param rows       表の行数
     * @param properties 表の生成元（{@code jisx0213.file} など）
     */
    record JisTable(Map<String, JisInfo> byUcs, Set<Integer> codePoints, int rows, Map<String, String> properties) {
    }

    final Map<String, ShrinkMapEntry> entries;
    /** 文字列（単独の文字、またはIVS・SVSのシーケンス） → MJ文字図形名。 */
    final Map<String, String> mjByText;
    /** JIS X 0213 に含まれる符号位置（結合文字列の構成要素も含む）。 */
    final Set<Integer> jisCodePoints;
    final Map<String, UniqueSelection.ExceptionEntry> exceptions;
    final Map<String, String> dataProperties;

    private ShrinkData(Map<String, ShrinkMapEntry> entries, Map<String, String> mjByText, Set<Integer> jisCodePoints,
                       Map<String, UniqueSelection.ExceptionEntry> exceptions, Map<String, String> dataProperties) {
        this.entries = entries;
        this.mjByText = mjByText;
        this.jisCodePoints = jisCodePoints;
        this.exceptions = exceptions;
        this.dataProperties = dataProperties;
    }

    /**
     * mjshrink-core に同梱の JIS X 0213 の表を読む。mjshrink-data がなくても読める。
     *
     * @throws IllegalStateException 表が見つからない、または読めない場合（mjshrink-core の jar が壊れている）
     */
    static JisTable loadJisTable() {
        try {
            Map<String, JisInfo> byUcs = new HashMap<>();
            Set<Integer> codePoints = new HashSet<>();
            List<String[]> rows = readTsv(openCore(JISX0213), JISX0213, 4);
            for (String[] r : rows) {
                if (r[1].startsWith("U+")) {
                    byUcs.put(r[1], new JisInfo(r[0], r[2], r[3]));
                }
                CodePoints.parseJisUcs(r[1]).codePoints().forEach(codePoints::add);
            }
            Map<String, String> props = readProperties(openCore(JISX0213_PROPERTIES));
            return new JisTable(Collections.unmodifiableMap(byUcs), Collections.unmodifiableSet(codePoints),
                    rows.size(), Collections.unmodifiableMap(props));
        } catch (IOException e) {
            throw new IllegalStateException("mjshrink-core の " + JISX0213 + " を読み込めません: " + e.getMessage(), e);
        }
    }

    static ShrinkData load(ClassLoader loader) {
        JisTable jis = loadJisTable();
        Map<String, JisInfo> jisByUcs = jis.byUcs();
        try {
            Map<String, Map<MapCandidate.Source, List<MapCandidate>>> candidates = new LinkedHashMap<>();
            Map<String, String> notes = new HashMap<>();
            for (String[] r : readTsv(openData(loader, SHRINK_MAP), SHRINK_MAP, 10)) {
                String mj = r[0];
                Map<MapCandidate.Source, List<MapCandidate>> bySource =
                        candidates.computeIfAbsent(mj, k -> new EnumMap<>(MapCandidate.Source.class));
                if (r[1].isEmpty()) {
                    continue;
                }
                if (r[1].equals("参考情報")) {
                    notes.put(mj, r[9]);
                    continue;
                }
                MapCandidate.Source source = MapCandidate.Source.of(r[1]);
                JisInfo info = jisByUcs.get(r[3]);
                if (info == null) {
                    // 参照プログラムはここで異常終了する。データの組み合わせが想定と違うため読み込みを止める
                    throw new IllegalStateException(mj + " の候補 " + r[3] + " が jisx0213.tsv にありません");
                }
                MapCandidate c = new MapCandidate(source, r[2], r[3], r[4], r[5],
                        r[6].isEmpty() ? null : Integer.valueOf(r[6]), r[7], r[8], info.level(), info.policy());
                bySource.computeIfAbsent(source, k -> new ArrayList<>()).add(c);
            }
            Map<String, ShrinkMapEntry> entries = new LinkedHashMap<>();
            candidates.forEach((mj, m) -> entries.put(mj, new ShrinkMapEntry(mj, m, notes.getOrDefault(mj, ""))));

            Map<String, String> mjByText = new HashMap<>();
            for (String[] r : readTsv(openData(loader, MJI), MJI, 4)) {
                // 1字に複数の値がある場合は「;」で区切られている
                for (String v : values(r[1])) {
                    put(mjByText, CodePoints.parseUcs(v), r[0]);
                }
                for (String v : values(r[2])) {
                    put(mjByText, CodePoints.parseSequence(v), r[0]);
                }
                for (String v : values(r[3])) {
                    put(mjByText, CodePoints.parseSequence(v), r[0]);
                }
            }

            Map<String, UniqueSelection.ExceptionEntry> exceptions = new LinkedHashMap<>();
            for (String[] r : readTsv(openCore(EXCEPTIONS), EXCEPTIONS, 3)) {
                exceptions.put(r[0], new UniqueSelection.ExceptionEntry(r[0], r[1], r[2]));
            }

            // 生成元: mjshrink-data の分と、core に同梱の JIS X 0213 の表の分をまとめ、キーの順に並べる
            Map<String, String> merged = new TreeMap<>(readProperties(openData(loader, DATA_PROPERTIES)));
            merged.putAll(jis.properties());
            Map<String, String> props = new LinkedHashMap<>(merged);

            return new ShrinkData(Collections.unmodifiableMap(entries), Collections.unmodifiableMap(mjByText),
                    jis.codePoints(), Collections.unmodifiableMap(exceptions),
                    Collections.unmodifiableMap(props));
        } catch (IOException e) {
            throw new IllegalStateException("mjshrink-data を読み込めません: " + e.getMessage(), e);
        }
    }

    private static List<String> values(String cell) {
        return cell.isEmpty() ? List.of() : List.of(cell.split(";", -1));
    }

    private static void put(Map<String, String> map, String text, String mj) {
        String prev = map.put(text, mj);
        if (prev != null && !prev.equals(mj)) {
            throw new IllegalStateException(CodePoints.format(text) + " が " + prev + " と " + mj + " の両方に割り当てられています");
        }
    }

    /** mjshrink-data のファイルを、指定したクラスローダーから開く。 */
    private static InputStream openData(ClassLoader loader, String name) {
        InputStream in = loader.getResourceAsStream(name);
        if (in == null) {
            throw new IllegalStateException(name + " がクラスパスにありません。"
                    + "mjshrink-core と一緒に mjshrink-data を依存関係に追加してください。");
        }
        return in;
    }

    /** mjshrink-core に同梱のファイルを、このクラスと同じところから開く。 */
    private static InputStream openCore(String name) {
        InputStream in = ShrinkData.class.getResourceAsStream("/" + name);
        if (in == null) {
            throw new IllegalStateException(name + " が mjshrink-core にありません（jar が壊れている可能性があります）");
        }
        return in;
    }

    private static Map<String, String> readProperties(InputStream stream) throws IOException {
        Map<String, String> props = new LinkedHashMap<>();
        try (InputStream in = stream) {
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            p.stringPropertyNames().stream().sorted().forEach(k -> props.put(k, p.getProperty(k)));
        }
        return props;
    }

    private static List<String[]> readTsv(InputStream stream, String name, int columns) throws IOException {
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            int lineNo = 0;
            while ((line = r.readLine()) != null) {
                lineNo++;
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] cols = line.split("\t", -1);
                if (cols.length != columns) {
                    throw new IllegalStateException(name + " の " + lineNo + " 行目の列数が " + columns + " ではありません");
                }
                rows.add(cols);
            }
        }
        return rows;
    }
}
