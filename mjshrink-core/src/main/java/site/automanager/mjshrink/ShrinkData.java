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

/** mjshrink-data のTSVと、mjshrink-core の例外リストを読み込む。 */
final class ShrinkData {

    static final String DATA_DIR = "site/automanager/mjshrink/data/";
    static final String SHRINK_MAP = DATA_DIR + "mjshrinkmap.tsv";
    static final String MJI = DATA_DIR + "mji.tsv";
    static final String JISX0213 = DATA_DIR + "jisx0213.tsv";
    static final String DATA_PROPERTIES = DATA_DIR + "mjshrink-data.properties";
    static final String EXCEPTIONS = "site/automanager/mjshrink/exceptions.tsv";

    /** JIS X 0213 の1字の属性。 */
    record JisInfo(String jisX0213, String level, String policy) {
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

    static ShrinkData load(ClassLoader loader) {
        try {
            Map<String, JisInfo> jisByUcs = new HashMap<>();
            Set<Integer> jisCodePoints = new HashSet<>();
            for (String[] r : readTsv(loader, JISX0213, 4)) {
                if (r[1].startsWith("U+")) {
                    jisByUcs.put(r[1], new JisInfo(r[0], r[2], r[3]));
                }
                CodePoints.parseJisUcs(r[1]).codePoints().forEach(jisCodePoints::add);
            }

            Map<String, Map<Candidate.Source, List<Candidate>>> candidates = new LinkedHashMap<>();
            Map<String, String> notes = new HashMap<>();
            for (String[] r : readTsv(loader, SHRINK_MAP, 10)) {
                String mj = r[0];
                Map<Candidate.Source, List<Candidate>> bySource =
                        candidates.computeIfAbsent(mj, k -> new EnumMap<>(Candidate.Source.class));
                if (r[1].isEmpty()) {
                    continue;
                }
                if (r[1].equals("参考情報")) {
                    notes.put(mj, r[9]);
                    continue;
                }
                Candidate.Source source = Candidate.Source.of(r[1]);
                JisInfo info = jisByUcs.get(r[3]);
                if (info == null) {
                    // 参照プログラムはここで異常終了する。データの組み合わせが想定と違うため読み込みを止める
                    throw new IllegalStateException(mj + " の候補 " + r[3] + " が jisx0213.tsv にありません");
                }
                Candidate c = new Candidate(source, r[2], r[3], r[4], r[5],
                        r[6].isEmpty() ? null : Integer.valueOf(r[6]), r[7], r[8], info.level(), info.policy());
                bySource.computeIfAbsent(source, k -> new ArrayList<>()).add(c);
            }
            Map<String, ShrinkMapEntry> entries = new LinkedHashMap<>();
            candidates.forEach((mj, m) -> entries.put(mj, new ShrinkMapEntry(mj, m, notes.getOrDefault(mj, ""))));

            Map<String, String> mjByText = new HashMap<>();
            for (String[] r : readTsv(loader, MJI, 4)) {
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
            for (String[] r : readTsv(loader, EXCEPTIONS, 3)) {
                exceptions.put(r[0], new UniqueSelection.ExceptionEntry(r[0], r[1], r[2]));
            }

            Map<String, String> props = new LinkedHashMap<>();
            try (InputStream in = open(loader, DATA_PROPERTIES)) {
                Properties p = new Properties();
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                p.stringPropertyNames().stream().sorted().forEach(k -> props.put(k, p.getProperty(k)));
            }

            return new ShrinkData(Collections.unmodifiableMap(entries), Collections.unmodifiableMap(mjByText),
                    Collections.unmodifiableSet(jisCodePoints), Collections.unmodifiableMap(exceptions),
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

    private static InputStream open(ClassLoader loader, String name) {
        InputStream in = loader.getResourceAsStream(name);
        if (in == null) {
            throw new IllegalStateException(name + " がクラスパスにありません。"
                    + "mjshrink-core と一緒に mjshrink-data を依存関係に追加してください。");
        }
        return in;
    }

    private static List<String[]> readTsv(ClassLoader loader, String name, int columns) throws IOException {
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(open(loader, name), StandardCharsets.UTF_8))) {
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
