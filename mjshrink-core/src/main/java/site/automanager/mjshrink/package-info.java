/*
 * Copyright (c) 2026 automanager-site
 * SPDX-License-Identifier: MIT
 */

/**
 * MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤（MJ）の文字を JIS X 0213 に縮退する。
 *
 * <h2>入口</h2>
 * <p>{@link site.automanager.mjshrink.MjShrinker} から使う。実行時には、このモジュール（mjshrink-core）に加えて
 * データのモジュール mjshrink-data がクラスパスに必要（ライセンスが異なるため、依存関係には含めていない）。
 *
 * <pre>{@code
 * MjShrinker shrinker = MjShrinker.getDefault();
 * ShrinkResult r = shrinker.shrink("髙橋" + Character.toString(0x24CBD));
 * r.text();                 // "高橋校"
 * r.isFullyConverted();     // true（変換不可の文字がない）
 * }</pre>
 *
 * <h2>主な型</h2>
 * <ul>
 *   <li>{@link site.automanager.mjshrink.MjShrinker}: 変換を行う。不変で、スレッドセーフ</li>
 *   <li>{@link site.automanager.mjshrink.ShrinkResult}: 変換の結果（置き換え後の文字列、置き換えの一覧、変換不可の一覧）</li>
 *   <li>{@link site.automanager.mjshrink.Replacement}: 置き換えた1文字（位置・元の字・MJ文字図形名・置き換え先・根拠）</li>
 *   <li>{@link site.automanager.mjshrink.Unconvertible}: 置き換えなかった1文字（位置・元の字・理由）</li>
 *   <li>{@link site.automanager.mjshrink.Basis}: 置き換え先を決めた根拠の種類</li>
 *   <li>{@link site.automanager.mjshrink.UnconvertibleReason}: 置き換えなかった理由</li>
 *   <li>{@link site.automanager.mjshrink.Decision}: MJ文字図形名ごとの判定</li>
 * </ul>
 *
 * <h2>データの出典</h2>
 * <p>mjshrink-data は、IPA（独立行政法人情報処理推進機構）の「MJ縮退マップ」Ver.1.2.0 と「MJ文字情報一覧表」Ver.006.02
 * を加工したもので、CC BY-SA 2.1 JP で提供される。候補の選び方は、IPAの参照プログラム MJ2JISX0213（MIT License）の
 * 「一意な変換」を Java に移したもの。選択と JIS X 0213 の範囲の判定に使う JIS X 0213 の表は、同じ参照プログラムに
 * 同梱の JISX0213_UCS.json（MIT License）に由来し、mjshrink-core に含まれる。
 */
package site.automanager.mjshrink;
