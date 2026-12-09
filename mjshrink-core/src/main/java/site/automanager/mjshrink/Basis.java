/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

/**
 * 置き換え先を決めた根拠の種類。
 *
 * <p>既定ポリシーは、例外リスト → JIS包摂規準・UCS統合規則 → 法務省戸籍法関連通達・通知 → 法務省告示582号別表第四 その一
 * の順に見て、最初に決まったものを根拠とする。括弧内は MJ縮退マップ Ver.1.2.0 での字数。
 *
 * <p>{@link #label()} は、IPAの参照プログラム MJ2JISX0213 が「一意な変換表」の「備考」に書く文字列と同じ。
 */
public enum Basis {

    /** 参照プログラムの例外リスト（exceptions.js）による（6字）。 */
    EXCEPTION_LIST("別紙参照"),

    /** JIS包摂規準・UCS統合規則（14,508字）。例: 髙 → 高、𠮷 → 吉。 */
    JIS_UNIFICATION_RULE("JIS包摂規準・UCS統合規則"),

    /**
     * 法務省戸籍法関連通達・通知のうち、戸籍統一文字情報の親字・正字。
     * 候補が複数あり、漢字施策（常用漢字・人名用漢字）とJIS水準で決めた場合もこれになる（10,754字）。例: MJ041450 → 校。
     */
    KOSEKI_TOITSU_PARENT("戸籍統一文字情報 親字・正字"),

    /** 戸籍統一文字情報の親字・正字と、民一2842号通達別表（無印）の両方に現れる候補（5字）。 */
    KOSEKI_TOITSU_PARENT_AND_MINICHI_2842("戸籍統一文字情報/民一2842号通達別表 誤字俗字・正字一覧表"),

    /** 民一2842号通達別表 誤字俗字・正字一覧表（244字）。 */
    MINICHI_2842("民一2842号通達別表 誤字俗字・正字一覧表"),

    /** 民二5202号通知別表 正字・俗字等対照表（108字）。例: MJ031883 → 原。 */
    MINJI_5202("民二5202号通知別表 正字・俗字等対照表"),

    /**
     * 法務省告示582号別表第四 その一（1,959字）。例: MJ000131 → 仙。
     * 参照プログラムと同じく「その一」の先頭の候補を選ぶ。ふつうは第1順位で、第2順位しかない字（44字）では第2順位になる。
     */
    KOKUJI_582_APPENDIX4_PART1("法務省告示582号別表第四");

    private final String label;

    Basis(String label) {
        this.label = label;
    }

    /**
     * 日本語の名前を返す。参照プログラムの「一意な変換表」の「備考」と同じ文字列。
     *
     * @return 日本語の名前（例: 「JIS包摂規準・UCS統合規則」）
     */
    public String label() {
        return label;
    }

    static Basis ofKosekiKind(String kind) {
        switch (kind) {
            case "戸籍統一文字情報 親字・正字":
                return KOSEKI_TOITSU_PARENT;
            case "民一2842号通達別表 誤字俗字・正字一覧表":
                return MINICHI_2842;
            case "民二5202号通知別表 正字・俗字等対照表":
                return MINJI_5202;
            default:
                throw new IllegalArgumentException("未知の種別です: " + kind);
        }
    }
}
