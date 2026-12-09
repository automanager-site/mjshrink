/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import java.io.IOException;
import java.io.Writer;
import java.util.List;

/** mjshrink-data のTSV（UTF-8、LF、タブ区切り、{@code #} で始まる行は注記）を書き出す。 */
final class Tsv {

    private Tsv() {
    }

    static void writeRow(Writer out, List<String> values) throws IOException {
        for (int i = 0; i < values.size(); i++) {
            String v = values.get(i);
            if (v.indexOf('\t') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("TSVに書けない文字（タブ・改行）を含む値です: " + v);
            }
            if (i == 0 && v.startsWith("#")) {
                throw new IllegalArgumentException("先頭の列が # で始まる値は書けません: " + v);
            }
            if (i > 0) {
                out.write('\t');
            }
            out.write(v);
        }
        out.write('\n');
    }
}
