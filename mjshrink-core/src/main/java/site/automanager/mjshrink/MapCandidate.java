/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * MJ縮退マップの縮退候補1件。値は縮退マップの表記のまま持つ。
 *
 * @param source   情報源
 * @param jisX0213 JIS X 0213 の面区点番号
 * @param ucs      {@code U+XXXX} 形式のUCS
 * @param kind     種別（法務省戸籍法関連通達・通知のみ。なければ空文字列）
 * @param note     付記（無印・俗字・別字。なければ空文字列）
 * @param hops     ホップ数（戸籍統一文字情報 親字・正字のみ。なければ {@code null}）
 * @param table    表（法務省告示582号別表第四の「一」「二」。なければ空文字列）
 * @param rank     順位（法務省告示582号別表第四の「第1順位」「第2順位」。なければ空文字列）
 * @param level    JIS水準（JISX0213_UCS.json から付加。空文字列は参照プログラムと同じく 0 として比較する）
 * @param policy   漢字施策（常用漢字・人名用漢字。なければ空文字列）
 */
record MapCandidate(Source source, String jisX0213, String ucs, String kind, String note, Integer hops,
                 String table, String rank, String level, String policy) {

    /** 縮退候補の情報源（MJ縮退マップ JSON のキー）。 */
    enum Source {
        JIS_UNIFICATION_RULE("JIS包摂規準・UCS統合規則"),
        KOSEKI("法務省戸籍法関連通達・通知"),
        KOKUJI_582_APPENDIX4("法務省告示582号別表第四"),
        DICTIONARY("辞書類等による関連字"),
        READING_SHAPE("読み・字形による類推");

        final String label;

        Source(String label) {
            this.label = label;
        }

        static Source of(String label) {
            for (Source s : values()) {
                if (s.label.equals(label)) {
                    return s;
                }
            }
            throw new IllegalArgumentException("未知の情報源です: " + label);
        }
    }

    /**
     * 参照プログラムの {@code us.min(人名用漢字, 候補 => 候補.水準)} と同じ比較に使う値。
     * 水準がない場合（JavaScript の {@code undefined}）は比較対象にならないため {@code null}。
     */
    Double levelForComparison() {
        if (level == null) {
            return null;
        }
        return level.isEmpty() ? 0.0 : Double.valueOf(level);
    }
}
