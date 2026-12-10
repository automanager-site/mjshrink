/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import site.automanager.mjshrink.MapCandidate.Source;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * オプションの情報源（{@link FallbackSource}）による判定。既定ポリシーで候補なしになった字にだけ使う。
 *
 * <p>戸籍の通達で「別字」とされた候補も除かない（既定ポリシーとは違う。利用者の判断による）。
 */
final class FallbackSelection {

    static final String TABLE_PART2 = "二";

    private final List<FallbackSource> sources;
    private final CandidateChooser chooser;

    FallbackSelection(List<FallbackSource> sources, CandidateChooser chooser) {
        this.sources = List.copyOf(sources);
        this.chooser = Objects.requireNonNull(chooser);
    }

    /**
     * 有効な情報源を順に試す。
     *
     * @return 判定。どの情報源にも候補がなければ空
     */
    Optional<Decision> decide(ShrinkMapEntry entry) {
        String mj = entry.mjName();
        for (FallbackSource source : sources) {
            List<Candidate> candidates = candidates(entry, source);
            if (candidates.isEmpty()) {
                continue;
            }
            Optional<Candidate> chosen = chooser.choose(mj, source, candidates);
            if (chosen == null) {
                throw new IllegalStateException("CandidateChooser が null を返しました（" + mj + "）");
            }
            if (chosen.isEmpty()) {
                return Optional.of(new Decision.NoConversion(mj, UnconvertibleReason.AMBIGUOUS_FALLBACK, candidates));
            }
            Candidate c = chosen.get();
            if (!candidates.contains(c)) {
                throw new IllegalStateException("CandidateChooser が候補の一覧にない候補を返しました（" + mj + "）: " + c);
            }
            return Optional.of(new Decision.Convert(mj, c.replacement(), c.jisX0213(), source.basis()));
        }
        return Optional.empty();
    }

    /** 情報源の候補を、縮退マップでの順序のまま、同じ内容のものを1件にまとめて返す。 */
    static List<Candidate> candidates(ShrinkMapEntry entry, FallbackSource source) {
        List<MapCandidate> raw;
        switch (source) {
            case KOKUJI_582_APPENDIX4_PART2:
                raw = new ArrayList<>();
                for (MapCandidate c : entry.get(Source.KOKUJI_582_APPENDIX4)) {
                    if (TABLE_PART2.equals(c.table())) {
                        raw.add(c);
                    }
                }
                break;
            case DICTIONARY_RELATED:
                raw = entry.get(Source.DICTIONARY);
                break;
            case READING_SHAPE_ANALOGY:
                raw = entry.get(Source.READING_SHAPE);
                break;
            default:
                throw new AssertionError(source);
        }
        Set<Candidate> set = new LinkedHashSet<>();
        for (MapCandidate c : raw) {
            set.add(new Candidate(CodePoints.parseUcs(c.ucs()), c.jisX0213(), source, c.rank(),
                    Objects.toString(c.policy(), ""), Objects.toString(c.level(), "")));
        }
        return Collections.unmodifiableList(new ArrayList<>(set));
    }
}
