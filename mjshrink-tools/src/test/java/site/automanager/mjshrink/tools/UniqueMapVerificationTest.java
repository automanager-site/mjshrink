/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import site.automanager.mjshrink.MjShrinker;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 との全件突き合わせ。
 *
 * <p>通常のテストでは実行しない。変換表を work/MJSU.1.2.0.json に置き、
 * {@code ./mvnw -P verify-unique-map verify} で実行する。
 * 不一致の一覧は mjshrink-tools/target/unique-map-mismatches.tsv に書き出す。
 */
@Tag("unique-map")
class UniqueMapVerificationTest {

    @Test
    void 一意な変換表と全件一致する() throws Exception {
        String workDir = System.getProperty("mjshrink.workDir", "../work");
        Path table = Path.of(System.getProperty("mjshrink.uniqueMap", workDir + "/MJSU.1.2.0.json"));
        if (!Files.isRegularFile(table)) {
            fail("一意な変換表がありません: " + table.toAbsolutePath()
                    + "（docs/CONTRIBUTING.md の「一意な変換表との突き合わせ」を参照）");
        }
        UniqueMapVerifier.Result r = UniqueMapVerifier.verify(table, MjShrinker.getDefault());
        Path report = Path.of("target", "unique-map-mismatches.tsv");
        UniqueMapVerifier.writeReport(r, report);
        System.out.printf("一意な変換表との突き合わせ: %d件、不一致 %d件（一覧: %s）%n",
                r.compared(), r.mismatches().size(), report.toAbsolutePath());

        assertEquals(58862, r.compared());
        assertTrue(r.ok(), () -> "一致しない字が " + r.mismatches().size() + " 件あります:\n"
                + r.mismatches().stream().map(Object::toString).collect(Collectors.joining("\n")));
    }
}
