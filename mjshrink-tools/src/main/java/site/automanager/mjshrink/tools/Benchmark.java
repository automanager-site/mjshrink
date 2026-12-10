/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink.tools;

import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.ShrinkResult;

import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * mjshrink-core の性能を測るコマンド（目安を得るためのもの。通常のビルドには含めない）。
 *
 * <pre>
 * Benchmark [--scenarios load,short,long,mj-replace,mj-unconvertible,threads]
 *           [--iterations 5] [--warmup 3] [--scale 1.0] [--threads 0] [--seed 1] [--out benchmark.tsv]
 * </pre>
 *
 * <p>シナリオ:
 * <ul>
 *   <li>{@code load}: データの読み込み（{@link MjShrinker#load(ClassLoader)}）。1回目と、2回目以降の中央値</li>
 *   <li>{@code short}: 短い文字列（8〜31字、MJ文字2%）を100万件、1スレッドで変換</li>
 *   <li>{@code long}: 1つの長い文章（MJ文字1%）を100万字・1,000万字で変換。結果が使うヒープも測る</li>
 *   <li>{@code mj-replace}: 置き換わる字だけの文章（100万字）</li>
 *   <li>{@code mj-unconvertible}: 変換不可の字だけの文章（100万字）</li>
 *   <li>{@code threads}: {@code short} と同じ100万件を、1つのインスタンスを共有して複数スレッドで分担</li>
 * </ul>
 *
 * <p>文章は、漢字3割・かな5割・英数2割に、MJ文字（置き換わる字と変換不可の字を半分ずつ）を混ぜて作る。
 * 字の候補は読み込んだデータから集め、乱数の種を固定するので、同じデータ・同じ引数なら同じ文章になる。
 * 件数と長さは {@code --scale} 倍にする。
 *
 * <p>各シナリオは、ウォームアップ（{@code --warmup} 回）のあとに {@code --iterations} 回測り、
 * 時間の中央値・最小・最大と、中央値から求めた処理量を出力する。JMH ではないため、値は目安として扱う。
 * 出力の見出しは、コンソールの文字コードに左右されないよう ASCII にしている。
 */
public final class Benchmark {

    static final List<String> ALL_SCENARIOS =
            List.of("load", "short", "long", "mj-replace", "mj-unconvertible", "threads");

    private static final String ASCII = "abcdefghijklmnopqrstuvwxyz0123456789 ";
    private static final String KANA =
            "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん。、";

    /** 結果を捨てずに足し込み、JIT に計算を省かれないようにする。 */
    private static volatile long sink;

    private Benchmark() {
    }

    /** 引数。 */
    record Options(Set<String> scenarios, int iterations, int warmup, double scale, int threads, long seed, Path out) {
    }

    /**
     * 1つのシナリオの結果。
     *
     * @param scenario シナリオ名
     * @param size     1回あたりの量の説明（例: {@code 1000000 chars}）
     * @param seconds  測った時間（秒）。回数分
     * @param units    1回あたりの処理量（件数または字数。読み込みは 1）
     * @param unit     処理量の単位（{@code items}、{@code chars}、{@code loads}）
     * @param results  1回あたりの置き換えと変換不可の件数の合計
     * @param heapMb   結果が使うヒープの目安（MB）。測っていなければ負
     */
    record Row(String scenario, String size, double[] seconds, long units, String unit, long results, long heapMb) {
        double median() {
            double[] s = seconds.clone();
            Arrays.sort(s);
            return s.length % 2 == 1 ? s[s.length / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2;
        }

        double min() {
            return Arrays.stream(seconds).min().orElse(Double.NaN);
        }

        double max() {
            return Arrays.stream(seconds).max().orElse(Double.NaN);
        }

        double throughput() {
            return units / median();
        }
    }

    /**
     * コマンドラインから実行する。引数はクラスの説明を参照。
     *
     * @param args コマンドライン引数
     * @throws Exception 計測中の例外（スレッドで起きた例外を含む）、または結果を書き出せない場合
     */
    public static void main(String[] args) throws Exception {
        Options o = parse(args);
        List<Row> rows = run(o, System.out);
        if (o.out() != null) {
            writeTsv(rows, o.out());
            System.out.println("written: " + o.out().toAbsolutePath());
        }
    }

    static Options parse(String[] args) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("引数の形式が不正です: " + args[i]);
            }
            m.put(args[i], args[++i]);
        }
        Set<String> known = Set.of("--scenarios", "--iterations", "--warmup", "--scale", "--threads", "--seed", "--out");
        for (String k : m.keySet()) {
            if (!known.contains(k)) {
                throw new IllegalArgumentException("未知の引数です: " + k);
            }
        }
        Set<String> scenarios = new LinkedHashSet<>();
        String s = m.getOrDefault("--scenarios", "all");
        if (s.equals("all")) {
            scenarios.addAll(ALL_SCENARIOS);
        } else {
            for (String x : s.split(",")) {
                if (!ALL_SCENARIOS.contains(x.trim())) {
                    throw new IllegalArgumentException("未知のシナリオです: " + x + "（" + ALL_SCENARIOS + "）");
                }
                scenarios.add(x.trim());
            }
        }
        int iterations = Integer.parseInt(m.getOrDefault("--iterations", "5"));
        int warmup = Integer.parseInt(m.getOrDefault("--warmup", "3"));
        double scale = Double.parseDouble(m.getOrDefault("--scale", "1"));
        int threads = Integer.parseInt(m.getOrDefault("--threads", "0"));
        if (iterations < 1 || warmup < 0 || !(scale > 0) || threads < 0) {
            throw new IllegalArgumentException("--iterations は1以上、--warmup・--threads は0以上、--scale は正の数にしてください");
        }
        if (threads == 0) {
            threads = Runtime.getRuntime().availableProcessors();
        }
        long seed = Long.parseLong(m.getOrDefault("--seed", "1"));
        Path out = m.containsKey("--out") ? Path.of(m.get("--out")) : null;
        return new Options(scenarios, iterations, warmup, scale, threads, seed, out);
    }

    static List<Row> run(Options o, PrintStream log) throws Exception {
        log.printf(Locale.ROOT, "java %s (%s), %s %s, processors %d, max heap %d MB%n",
                System.getProperty("java.version"), System.getProperty("java.vm.name"),
                System.getProperty("os.name"), System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory() >> 20);
        log.printf(Locale.ROOT, "iterations %d, warmup %d, scale %s, threads %d, seed %d%n",
                o.iterations(), o.warmup(), o.scale(), o.threads(), o.seed());

        List<Row> rows = new ArrayList<>();
        if (o.scenarios().contains("load")) {
            rows.addAll(load(o, log));
        }
        MjShrinker shrinker = MjShrinker.getDefault();
        Pools pools = Pools.collect(shrinker);
        log.printf(Locale.ROOT, "char pools: keep %d, replace %d, unconvertible %d%n",
                pools.keep.size(), pools.replace.size(), pools.unconvertible.size());
        Random rnd = new Random(o.seed());

        if (o.scenarios().contains("short") || o.scenarios().contains("threads")) {
            int n = scaled(1_000_000, o.scale());
            List<String> items = new ArrayList<>(n);
            long chars = 0;
            for (int i = 0; i < n; i++) {
                String x = pools.text(rnd, 8 + rnd.nextInt(24), 0.02);
                items.add(x);
                chars += x.length();
            }
            String size = n + " items (" + chars + " chars)";
            if (o.scenarios().contains("short")) {
                rows.add(print(log, measure(o, "short", size, n, "items", () -> shrinkAll(shrinker, items))));
            }
            if (o.scenarios().contains("threads")) {
                ExecutorService ex = Executors.newFixedThreadPool(o.threads());
                try {
                    rows.add(print(log, measure(o, "threads(" + o.threads() + ")", size, n, "items",
                            () -> shrinkParallel(shrinker, items, ex, o.threads()))));
                } finally {
                    ex.shutdown();
                }
            }
        }
        if (o.scenarios().contains("long")) {
            for (int len : new int[] {1_000_000, 10_000_000}) {
                String x = pools.text(rnd, scaled(len, o.scale()), 0.01);
                Row r = measure(o, "long", x.length() + " chars", x.length(), "chars", () -> count(shrinker.shrink(x)));
                rows.add(print(log, withHeap(r, resultHeapMb(shrinker, x))));
            }
        }
        for (String kind : new String[] {"mj-replace", "mj-unconvertible"}) {
            if (o.scenarios().contains(kind)) {
                List<String> pool = kind.equals("mj-replace") ? pools.replace : pools.unconvertible;
                StringBuilder b = new StringBuilder();
                int len = scaled(1_000_000, o.scale());
                while (b.length() < len) {
                    b.append(pool.get(rnd.nextInt(pool.size())));
                }
                String x = b.toString();
                Row r = measure(o, kind, x.length() + " chars", x.length(), "chars", () -> count(shrinker.shrink(x)));
                rows.add(print(log, withHeap(r, resultHeapMb(shrinker, x))));
            }
        }
        return rows;
    }

    private static List<Row> load(Options o, PrintStream log) {
        ClassLoader loader = Benchmark.class.getClassLoader();
        int n = o.iterations() + 1;
        double[] all = new double[n];
        for (int i = 0; i < n; i++) {
            long t = System.nanoTime();
            MjShrinker s = MjShrinker.load(loader);
            all[i] = (System.nanoTime() - t) / 1e9;
            sink += s.decisions().size();
        }
        List<Row> rows = new ArrayList<>();
        rows.add(print(log, new Row("load(first)", "58862 entries", new double[] {all[0]}, 1, "loads", 0,
                heapOfLoadMb(loader))));
        rows.add(print(log, new Row("load(again)", "58862 entries", Arrays.copyOfRange(all, 1, n), 1, "loads", 0, -1)));
        return rows;
    }

    /** 読み込んだデータ（インスタンス1つ）が使うヒープの目安。 */
    private static long heapOfLoadMb(ClassLoader loader) {
        long before = usedHeap();
        MjShrinker s = MjShrinker.load(loader);
        long after = usedHeap();
        sink += s.decisions().size();
        return Math.max(0, (after - before) >> 20);
    }

    /** 変換結果（{@link ShrinkResult}）が使うヒープの目安。入力の文字列は含めない。 */
    private static long resultHeapMb(MjShrinker shrinker, String input) {
        long before = usedHeap();
        ShrinkResult r = shrinker.shrink(input);
        long after = usedHeap();
        sink += count(r);
        return Math.max(0, (after - before) >> 20);
    }

    private static long usedHeap() {
        Runtime rt = Runtime.getRuntime();
        long used = Long.MAX_VALUE;
        for (int i = 0; i < 5; i++) {
            System.gc();
            used = Math.min(used, rt.totalMemory() - rt.freeMemory());
        }
        return used;
    }

    @FunctionalInterface
    private interface Task {
        long run() throws Exception;
    }

    private static Row measure(Options o, String name, String size, long units, String unit, Task task) throws Exception {
        long results = 0;
        for (int i = 0; i < o.warmup(); i++) {
            sink += task.run();
        }
        double[] sec = new double[o.iterations()];
        for (int i = 0; i < o.iterations(); i++) {
            long t = System.nanoTime();
            results = task.run();
            sec[i] = (System.nanoTime() - t) / 1e9;
            sink += results;
        }
        return new Row(name, size, sec, units, unit, results, -1);
    }

    private static Row withHeap(Row r, long heapMb) {
        return new Row(r.scenario(), r.size(), r.seconds(), r.units(), r.unit(), r.results(), heapMb);
    }

    private static long count(ShrinkResult r) {
        return r.replacements().size() + r.unconvertibles().size();
    }

    private static long shrinkAll(MjShrinker s, List<String> items) {
        long n = 0;
        for (String x : items) {
            n += count(s.shrink(x));
        }
        return n;
    }

    private static long shrinkParallel(MjShrinker s, List<String> items, ExecutorService ex, int threads)
            throws Exception {
        List<Future<Long>> fs = new ArrayList<>();
        int chunk = (items.size() + threads - 1) / threads;
        for (int from = 0; from < items.size(); from += chunk) {
            List<String> part = items.subList(from, Math.min(items.size(), from + chunk));
            fs.add(ex.submit(() -> shrinkAll(s, part)));
        }
        long n = 0;
        for (Future<Long> f : fs) {
            n += f.get();
        }
        return n;
    }

    private static int scaled(int n, double scale) {
        return (int) Math.max(1, Math.round(n * scale));
    }

    private static Row print(PrintStream log, Row r) {
        log.printf(Locale.ROOT, "%-18s %-32s median %8.3f s (min %.3f, max %.3f)  %,14.0f %s/s  results %,d%s%n",
                r.scenario(), r.size(), r.median(), r.min(), r.max(), r.throughput(), r.unit(), r.results(),
                r.heapMb() >= 0 ? "  heap " + r.heapMb() + " MB" : "");
        return r;
    }

    static void writeTsv(List<Row> rows, Path out) throws IOException {
        Path parent = out.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (Writer w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            w.write("# mjshrink の性能の目安（mjshrink-tools の Benchmark が出力）\n");
            w.write("# java " + System.getProperty("java.version") + ", " + System.getProperty("os.name")
                    + ", processors " + Runtime.getRuntime().availableProcessors() + "\n");
            w.write("scenario\tsize\tmedian_s\tmin_s\tmax_s\tthroughput\tunit\tresults\theap_mb\n");
            for (Row r : rows) {
                w.write(String.join("\t", r.scenario(), r.size(),
                        String.format(Locale.ROOT, "%.4f", r.median()), String.format(Locale.ROOT, "%.4f", r.min()),
                        String.format(Locale.ROOT, "%.4f", r.max()), String.format(Locale.ROOT, "%.0f", r.throughput()),
                        r.unit() + "/s", Long.toString(r.results()), r.heapMb() >= 0 ? Long.toString(r.heapMb()) : ""));
                w.write("\n");
            }
        }
    }

    /** 文章を作るための字の候補。 */
    static final class Pools {
        /** JIS X 0213 の漢字でそのまま残る字（U+4E00〜U+9FFF）。 */
        final List<String> keep = new ArrayList<>();
        /** 置き換わる字。 */
        final List<String> replace = new ArrayList<>();
        /** 変換不可として報告される字。 */
        final List<String> unconvertible = new ArrayList<>();

        static Pools collect(MjShrinker s) {
            Pools p = new Pools();
            for (int cp = 0x3400; cp <= 0x3134F; cp++) {
                if (!Character.isIdeographic(cp)) {
                    continue;
                }
                String c = new String(Character.toChars(cp));
                ShrinkResult r = s.shrink(c);
                if (!r.replacements().isEmpty()) {
                    p.replace.add(c);
                } else if (!r.unconvertibles().isEmpty()) {
                    p.unconvertible.add(c);
                } else if (cp >= 0x4E00 && cp <= 0x9FFF) {
                    p.keep.add(c);
                }
            }
            if (p.keep.isEmpty() || p.replace.isEmpty() || p.unconvertible.isEmpty()) {
                throw new IllegalStateException("字の候補を集められません（データが想定と違います）");
            }
            return p;
        }

        /** 漢字3割・かな5割・英数2割に、MJ文字を {@code mjRate} の割合で混ぜた、{@code length} 字以上の文章。 */
        String text(Random rnd, int length, double mjRate) {
            StringBuilder b = new StringBuilder(length + 2);
            while (b.length() < length) {
                double x = rnd.nextDouble();
                if (x < mjRate / 2) {
                    b.append(replace.get(rnd.nextInt(replace.size())));
                } else if (x < mjRate) {
                    b.append(unconvertible.get(rnd.nextInt(unconvertible.size())));
                } else if (x < 0.3) {
                    b.append(keep.get(rnd.nextInt(keep.size())));
                } else if (x < 0.8) {
                    b.append(KANA.charAt(rnd.nextInt(KANA.length())));
                } else {
                    b.append(ASCII.charAt(rnd.nextInt(ASCII.length())));
                }
            }
            return b.toString();
        }
    }
}
