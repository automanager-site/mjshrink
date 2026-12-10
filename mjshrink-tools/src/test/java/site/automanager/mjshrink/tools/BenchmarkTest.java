/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.ShrinkResult;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 性能の計測コマンドが壊れていないことを、ごく小さい量で確かめる（性能そのものは確かめない）。 */
class BenchmarkTest {

    private static final MjShrinker SHRINKER = MjShrinker.getDefault();

    @Test
    void 小さい量で全シナリオが動き_TSVを書き出せる(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("bench/benchmark.tsv");
        Benchmark.Options o = Benchmark.parse(new String[] {
                "--iterations", "1", "--warmup", "0", "--scale", "0.001", "--threads", "2", "--out", out.toString()});
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        List<Benchmark.Row> rows = Benchmark.run(o, new PrintStream(buf, true, StandardCharsets.UTF_8));
        Benchmark.writeTsv(rows, out);

        List<String> names = rows.stream().map(Benchmark.Row::scenario).toList();
        assertEquals(List.of("load(first)", "load(again)", "short", "threads(2)", "long", "long",
                "mj-replace", "mj-unconvertible"), names);
        for (Benchmark.Row r : rows) {
            assertTrue(r.median() >= 0 && r.throughput() > 0, r.toString());
        }
        // 置き換わる字だけ・変換不可の字だけの文章では、字数（サロゲートペアは2）に見合う件数の結果が出る
        Benchmark.Row replace = rows.get(6);
        assertTrue(replace.results() * 2 >= replace.units(), replace.toString());

        List<String> lines = Files.readAllLines(out, StandardCharsets.UTF_8);
        assertEquals("scenario\tsize\tmedian_s\tmin_s\tmax_s\tthroughput\tunit\tresults\theap_mb", lines.get(2));
        assertEquals(3 + rows.size(), lines.size());
        assertTrue(buf.toString(StandardCharsets.UTF_8).contains("char pools:"));
    }

    @Test
    void 文章はMJ文字を混ぜた割合のとおりで_同じ種なら同じになる() {
        Benchmark.Pools pools = Benchmark.Pools.collect(SHRINKER);
        // MJ文字を混ぜなければ、置き換えも変換不可も出ない（かな・英数・JIS X 0213 の漢字だけ）
        String plain = pools.text(new Random(1), 20_000, 0);
        ShrinkResult r = SHRINKER.shrink(plain);
        assertEquals(0, r.replacements().size() + r.unconvertibles().size());
        assertEquals(plain, r.text());

        String a = pools.text(new Random(7), 5_000, 0.1);
        String b = pools.text(new Random(7), 5_000, 0.1);
        assertEquals(a, b);
        ShrinkResult ra = SHRINKER.shrink(a);
        assertTrue(!ra.replacements().isEmpty() && !ra.unconvertibles().isEmpty());
    }

    @Test
    void 不正な引数は止める() {
        assertThrows(IllegalArgumentException.class, () -> Benchmark.parse(new String[] {"--scenarios", "nope"}));
        assertThrows(IllegalArgumentException.class, () -> Benchmark.parse(new String[] {"--unknown", "1"}));
        assertThrows(IllegalArgumentException.class, () -> Benchmark.parse(new String[] {"--iterations", "0"}));
        assertThrows(IllegalArgumentException.class, () -> Benchmark.parse(new String[] {"--scale"}));
    }
}
