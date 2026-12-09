/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Javadoc と README に書いた公開APIの約束事のテスト。 */
class ApiContractTest {

    private static final MjShrinker SHRINKER = MjShrinker.getDefault();

    @Test
    void getDefaultは同じインスタンスを返す() {
        assertSame(SHRINKER, MjShrinker.getDefault());
    }

    @Test
    void データがないクラスローダーからはIllegalStateException() {
        ClassLoader empty = new ClassLoader(null) {
        };
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> MjShrinker.load(empty));
        assertTrue(e.getMessage().contains("mjshrink-data"), e.getMessage());
    }

    @Test
    void nullはNullPointerException() {
        assertThrows(NullPointerException.class, () -> MjShrinker.load(null));
        assertThrows(NullPointerException.class, () -> SHRINKER.shrink(null));
        assertThrows(NullPointerException.class, () -> SHRINKER.decide(null));
        assertThrows(NullPointerException.class, () -> SHRINKER.mjNameOf(null));
    }

    @Test
    void 置き換え先はすべて_もう一度変換しても変わらない() {
        int converted = 0;
        for (Decision d : SHRINKER.decisions().values()) {
            if (d instanceof Decision.Convert c) {
                converted++;
                ShrinkResult r = SHRINKER.shrink(c.replacement());
                assertEquals(c.replacement(), r.text(), c::toString);
                assertTrue(r.replacements().isEmpty() && r.unconvertibles().isEmpty(), () -> c + " → " + r);
            }
        }
        assertEquals(27_584, converted);
    }

    @Test
    void originalは入力のstartからendまでと等しい() {
        String in = "〜" + Character.toString(0x20BB7) + "～髙" + Character.toString(0x4E9F) + Character.toString(0xE0102)
                + Character.toString(0x2D6DD) + Character.toString(0xE0101) + "校";
        ShrinkResult r = SHRINKER.shrink(in);
        for (Replacement x : r.replacements()) {
            assertEquals(in.substring(x.start(), x.end()), x.original(), x::toString);
        }
        for (Unconvertible x : r.unconvertibles()) {
            assertEquals(in.substring(x.start(), x.end()), x.original(), x::toString);
        }
        assertEquals(3, r.replacements().size(), () -> r.replacements().toString());   // 𠮷 髙 MJ006457
        assertEquals(2, r.unconvertibles().size(), () -> r.unconvertibles().toString()); // ～ MJ059589
        assertEquals("〜吉～高丞" + Character.toString(0x2D6DD) + Character.toString(0xE0101) + "校", r.text());
    }

    @Test
    void mjNameOfは1文字だけを引き_JIS_X_0213の字もMJ文字図形名を返す() {
        assertEquals(Optional.of("MJ028902"), SHRINKER.mjNameOf("髙"));
        // 「校」は MJ013846 だが、セレクタなしで JIS X 0213 に含まれるため shrink では置き換えも報告もしない
        assertEquals(Optional.of("MJ013846"), SHRINKER.mjNameOf("校"));
        ShrinkResult r = SHRINKER.shrink("校");
        assertTrue(r.replacements().isEmpty() && r.unconvertibles().isEmpty());
        assertEquals(Optional.empty(), SHRINKER.mjNameOf("校校"));
        assertEquals(Optional.empty(), SHRINKER.mjNameOf(""));
    }

    @Test
    void decideは縮退マップにない名前なら空() {
        assertEquals(Optional.empty(), SHRINKER.decide("MJ999999"));
        assertEquals(Optional.empty(), SHRINKER.decide("mj041450"));
        assertEquals(Optional.of(new Decision.NoConversion("MJ007582", UnconvertibleReason.NO_CANDIDATE)),
                SHRINKER.decide("MJ007582"));
    }

    @Test
    void 結果の一覧と判定とデータの生成元は変更できない() {
        ShrinkResult r = SHRINKER.shrink("髙～");
        assertThrows(UnsupportedOperationException.class, () -> r.replacements().clear());
        assertThrows(UnsupportedOperationException.class, () -> r.unconvertibles().clear());
        assertThrows(UnsupportedOperationException.class, () -> SHRINKER.decisions().clear());
        Map<String, String> p = SHRINKER.dataProperties();
        assertThrows(UnsupportedOperationException.class, () -> p.put("x", "y"));
        assertEquals("1.2.0", p.get("shrinkMap.version"));
        assertEquals("006.02", p.get("mji.version"));
    }
}
