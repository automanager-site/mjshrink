/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * MJ縮退マップの1字分。
 *
 * @param mjName        MJ文字図形名
 * @param candidates    情報源ごとの候補（縮退マップでの順序のまま）。情報源がない場合はキーがない
 * @param referenceNote 参考情報（なければ空文字列）
 */
record ShrinkMapEntry(String mjName, Map<Candidate.Source, List<Candidate>> candidates, String referenceNote) {

    ShrinkMapEntry {
        EnumMap<Candidate.Source, List<Candidate>> copy = new EnumMap<>(Candidate.Source.class);
        candidates.forEach((k, v) -> copy.put(k, List.copyOf(v)));
        candidates = copy;
    }

    /** 情報源の候補。情報源がない場合は空のリスト。 */
    List<Candidate> get(Candidate.Source source) {
        return candidates.getOrDefault(source, List.of());
    }
}
