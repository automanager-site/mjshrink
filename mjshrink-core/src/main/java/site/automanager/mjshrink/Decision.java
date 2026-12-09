/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */
package site.automanager.mjshrink;

import java.util.Objects;

/** 1つのMJ文字図形名に対する、既定ポリシーでの判定。 */
public sealed interface Decision permits Decision.Convert, Decision.NoConversion {

    /** MJ文字図形名（例: {@code MJ041450}）。 */
    String mjName();

    /**
     * 置き換える。
     *
     * @param mjName      MJ文字図形名
     * @param replacement 置き換え先の文字（JIS X 0213 の範囲の文字）
     * @param jisX0213    置き換え先の JIS X 0213 の面区点番号（例: {@code 1-25-27}）
     * @param basis       根拠の種類
     */
    record Convert(String mjName, String replacement, String jisX0213, Basis basis) implements Decision {
        public Convert {
            Objects.requireNonNull(mjName);
            Objects.requireNonNull(replacement);
            Objects.requireNonNull(jisX0213);
            Objects.requireNonNull(basis);
        }
    }

    /**
     * 置き換えない。
     *
     * @param mjName MJ文字図形名
     * @param reason 理由
     */
    record NoConversion(String mjName, UnconvertibleReason reason) implements Decision {
        public NoConversion {
            Objects.requireNonNull(mjName);
            Objects.requireNonNull(reason);
        }
    }
}
