/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JIS X 0213 の表（jisx0213.tsv、MIT）が mjshrink-core に含まれ、mjshrink-data（CC BY-SA）がなくても読めることを確かめる。
 *
 * <p>テストのクラスパスには mjshrink-data もあるため、mjshrink-core のクラスとリソースだけを見る
 * クラスローダーを別に作り、その中で読み込む。
 */
class JisTableInCoreTest {

    /** mjshrink-core のクラスとリソースだけを見るクラスローダー（親はプラットフォームのクラスローダー）。 */
    private static URLClassLoader coreOnlyLoader() {
        URL coreClasses = ShrinkData.class.getProtectionDomain().getCodeSource().getLocation();
        return new URLClassLoader(new URL[] {coreClasses}, ClassLoader.getPlatformClassLoader());
    }

    @Test
    void dataがないクラスローダーでもJIS_X_0213の表を読める() throws Exception {
        try (URLClassLoader loader = coreOnlyLoader()) {
            // 前提: このクラスローダーからは mjshrink-data が見えない
            assertNull(loader.getResource(ShrinkData.SHRINK_MAP));
            assertNull(loader.getResource(ShrinkData.DATA_PROPERTIES));

            Class<?> shrinkData = Class.forName(ShrinkData.class.getName(), true, loader);
            assertFalse(shrinkData == ShrinkData.class, "別のクラスローダーで読み込んだクラスで確かめる");
            Method m = shrinkData.getDeclaredMethod("loadJisTable");
            m.setAccessible(true);
            Object table = m.invoke(null);

            assertEquals(11233, component(table, "rows"));
            Set<?> codePoints = assertInstanceOf(Set.class, component(table, "codePoints"));
            assertTrue(codePoints.contains((int) '校'), "校 U+6821（1-25-27）");
            assertTrue(codePoints.contains(0xFA11), "﨑 U+FA11（1-47-82）");
            assertFalse(codePoints.contains(0x9AD9), "髙 U+9AD9 は JIS X 0213 にない");
            Map<?, ?> props = assertInstanceOf(Map.class, component(table, "properties"));
            assertEquals("JISX0213_UCS.json", props.get("jisx0213.file"));
            assertEquals("11233", props.get("jisx0213.entries"));
        }
    }

    @Test
    void dataがないときのエラーは縮退マップがないことを示す() throws Exception {
        // JIS X 0213 の表は core から読めるので、最初に見つからないのは mjshrink-data の縮退マップ
        try (URLClassLoader loader = coreOnlyLoader()) {
            Class<?> shrinker = Class.forName(MjShrinker.class.getName(), true, loader);
            Method load = shrinker.getMethod("load", ClassLoader.class);
            InvocationTargetException e = assertThrows(
                    InvocationTargetException.class, () -> load.invoke(null, loader));
            Throwable cause = e.getCause();
            assertInstanceOf(IllegalStateException.class, cause);
            assertTrue(cause.getMessage().contains(ShrinkData.SHRINK_MAP), cause.getMessage());
            assertTrue(cause.getMessage().contains("mjshrink-data"), cause.getMessage());
        }
    }

    @Test
    void JIS_X_0213の表はmjshrink_dataに含まれない() {
        ClassLoader loader = JisTableInCoreTest.class.getClassLoader();
        assertNull(loader.getResource(ShrinkData.DATA_DIR + "jisx0213.tsv"));
        assertNotNull(loader.getResource(ShrinkData.JISX0213));
        assertNotNull(loader.getResource(ShrinkData.JISX0213_PROPERTIES));
    }

    @Test
    void データの生成元にはdataとcoreの両方の記録が入る() {
        Map<String, String> p = MjShrinker.getDefault().dataProperties();
        assertEquals("1.2.0", p.get("shrinkMap.version"));
        assertEquals("006.02", p.get("mji.version"));
        assertEquals("JISX0213_UCS.json", p.get("jisx0213.file"));
        assertEquals("78c3e822083f03b6a8fb9482229b49884ff55d2bbb0f1252e5d159c3a3b248e5", p.get("jisx0213.sha256"));
        assertEquals("11233", p.get("jisx0213.entries"));
    }

    private static Object component(Object record, String name) throws ReflectiveOperationException {
        for (RecordComponent c : record.getClass().getRecordComponents()) {
            if (c.getName().equals(name)) {
                Method accessor = c.getAccessor();
                accessor.setAccessible(true);
                return accessor.invoke(record);
            }
        }
        throw new NoSuchFieldException(name);
    }
}
