# ロードマップと決定事項

mjshrink の今後の予定と、それに関わる決定事項を記録します。
オプションの設計の検討は [options-design.md](options-design.md) にあります。

## 0.1.1（済み）

- JIS X 0213 の表（`jisx0213.tsv`。IPAの参照プログラム MJ2JISX0213 同梱の `JISX0213_UCS.json` に由来し、MIT License）を、
  `mjshrink-data` から `mjshrink-core` に移した。
  - この表は実行時に、候補の選択（JIS水準・漢字施策）と、JIS X 0213 の範囲の判定に使う。そのため `mjshrink-tools` ではなく `mjshrink-core` に置く。
  - 生成元の記録（`jisx0213.*`）は、`mjshrink-core` の `jisx0213.properties` に移した。`dataProperties()` は従来どおり、両方をまとめて返す。
  - これにより、`mjshrink-data` の jar には CC BY-SA 2.1 JP のデータだけが、`mjshrink-core` の jar には MIT のコードとデータだけが入る。
- 変換結果は 0.1.0 と同じ（一意な変換表との突き合わせで 58,862字中 58,862字一致）。

## 0.3.0（済み。2026-12-14 に Maven Central に公開）

- タグ `v0.3.0`（コミット `07af756`）から、GitHub Actions の Release ワークフローで署名・アップロードし、
  2026-12-14 に Central Portal で Publish した。
- 公開した artifact: `site.automanager:mjshrink-parent`・`mjshrink-core`・`mjshrink-data`・`mjshrink`（いずれも 0.3.0）。
  `mjshrink-tools` は公開していない。
- 署名の GPG 鍵: ed25519、フィンガープリント `A6ECB37044B9B9C0B7981E8E80DA36C1A408A46E`（keyserver.ubuntu.com に登録）。

### オプションの実装

[options-design.md](options-design.md) の確認事項を決定し、実装した（決定事項は同ファイルの各節）。
`MjShrinker#withOptions(ShrinkOptions)` で、既定で使わない情報源（告示582号その二・辞書類等による関連字・読み・字形による類推）、
MS932 系の記号の置き換え、JIS X 0213 の範囲の判定表を指定できる。既定（`getDefault()`）の結果は 0.1 系と同じ。

公開APIの変更（互換性がない点）:

- `Replacement.mjName()` を `Optional<String>` にした（MS932 系の記号の置き換えには MJ文字図形名がないため）。
- `Unconvertible`・`Decision.NoConversion` に候補の一覧（`candidates()`）を加えた。
- `UnconvertibleReason.AMBIGUOUS_FALLBACK`、`Basis` の `FALLBACK_…`・`MS932_SYMBOL` を加えた。

### Maven Central への公開の準備

- 名前空間は `site.automanager` のまま（`automanager.site` の DNS の TXT レコードで確認する）。
- 親 POM に `developers`・`scm` などの情報と、`release` プロファイル（ソース・Javadoc の jar、GPG 署名、central-publishing-maven-plugin）を加えた。
- `mjshrink-tools` は公開しない（`mjshrink.skipPublishing`）。
- Java のソースがない `mjshrink-data`・`mjshrink` の Javadoc の jar は、説明だけを入れたもの（`release/javadoc-placeholder`）にする。
- 公開（Publish）は自動にせず、Central Portal の画面で確かめてから行う。

### 公開用のワークフロー

`v` で始まるタグのプッシュで動く [.github/workflows/release.yml](../.github/workflows/release.yml) を加えた。
タグとプロジェクトのバージョンの一致を確かめ、テスト・署名・アップロードを行う。
Central Portal のアカウント・トークン・GPG 鍵・Secrets の登録は、リポジトリの管理者が行う（[RELEASING.md](RELEASING.md)）。

### まとめ用の artifact

下の決定事項（案C）に従い、jar 形式の `mjshrink` を加えた。

## 0.4.0（済み。2026-12-21 に Maven Central に公開）

- タグ `v0.4.0`（コミット `7adc2e9`）から、GitHub Actions の Release ワークフローで署名・アップロードし、
  2026-12-21 に Central Portal で Publish した。
- 公開した artifact: `site.automanager:mjshrink-parent`・`mjshrink-core`・`mjshrink-data`・`mjshrink`（いずれも 0.4.0）。


### 置き換え先が範囲外の字を「置き換え済み」と報告していた不具合の修正

- `JisRange.custom` で範囲を狭めると（例: MS932 で書き出せる字だけ）、置き換え先が範囲外の字（𩸽・俱・鷗 など）も
  置き換え済みとして報告され、`isFullyConverted()` が `true` になっていた。出力はその範囲で表せなかった。
- 置き換え先が範囲外なら置き換えず、`UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE` として報告するようにした。
  `decide`・`decisions` も同じ判定を返す。MS932 系の記号の置き換え（`replaceMs932Symbols`）も同じ扱い。
- 既定（`getDefault()`）と `IPA_JISX0213_UCS`・`JDK_SJIS_0213` の範囲では、変換結果は 0.3.0 と変わらない
  （置き換え先がすべて範囲内のため。全字の判定と、全符号位置・全MJ文字の `shrink` の結果を 0.3.0 と比べて確認した）。
- 変わるのは、`JisRange.custom` で範囲を狭めた場合だけ。MS932 の範囲では、既定ポリシーで置き換える 27,584字のうち 6,989字が変換不可になる。

公開APIの変更（互換性がない点）:

- `UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE` を加えた（列挙の最後）。`UnconvertibleReason` のすべての値を
  `default` なしの `switch` 式で扱っている利用者のコードは、再コンパイルでエラーになる。リリースノート（Releases）に書く。

## 0.5.0（未公開）

### 対になっていないサロゲートを、専用の理由で報告する

- 片方だけのサロゲート（U+D800〜U+DFFF）は、これまで `NOT_MJ_CHARACTER` として報告していた。
  対処の目安が「受け取る側のシステムで扱えるか確かめる」になり、入力のデータが壊れていることに気づきにくかった。
- `UnconvertibleReason.UNPAIRED_SURROGATE` として報告するようにした。範囲の判定より先に判定する
  （`JisRange.custom` の範囲がサロゲートを含んでいても報告する）。後ろの異体字セレクタは、これまでどおり1文字にまとめる。
- 出力の文字列（`text()`）は変わらない。変わるのは報告の理由だけで、全符号位置を1つずつ変換した場合の 2,048 個
  （`ResultsFingerprintTest` の記録を書き直した。`decisions()` と MJ文字の `shrink()` の結果は変わらない）。

公開APIの変更（互換性がない点）:

- `UnconvertibleReason.UNPAIRED_SURROGATE` を加えた（列挙の最後）。`UnconvertibleReason` のすべての値を
  `default` なしの `switch` 式で扱っている利用者のコードは、再コンパイルでエラーになる。リリースノート（Releases）に書く。
- 既定の変換結果のうち報告の理由が変わるため、バージョンの付け方（下の決定事項）では、1.0 より前なのでマイナーを上げる（0.5.0）。

### 出力での位置を求めるメソッド

- `Replacement`・`Unconvertible` の `start`・`end` は入力での位置だけで、`text()` での位置は利用者が置き換えの一覧から計算する必要があった。
- `ShrinkResult#outputIndexOf(int)` を加えた。入力での位置を `text()` での位置に変える。置き換えた字の途中の位置は
  `IllegalArgumentException`、負の値や出力の長さを超える位置は `IndexOutOfBoundsException` にする。
- record に項目（`outputStart` など）を足す案は、公開コンストラクタが変わり互換性がなくなるため採らなかった。
  record はほかのフィールドを持てないため、呼び出しごとに置き換えの一覧を前から読む（置き換えの数に比例した時間）。
- 公開APIへの追加だけで、既存のAPIと変換結果は変わらない。

## 決定事項: 利用者が `mjshrink-core` と `mjshrink-data` の両方を追加する手間への対応

**決定**: まとめ用の artifact `mjshrink`（`mjshrink-core` と `mjshrink-data` に依存し、自身のコードは持たない）を用意する。
`mjshrink-core` と `mjshrink-data` は今のまま分けておき、`mjshrink-core` から `mjshrink-data` への依存は張らない。
**実装は 0.3（Maven Central への公開時）に行う。** 0.1 系では、README で両方の追加を案内する現状のままとする。

### 比較した案

| 案 | ライセンスの伝わり方 | 利用者の手間 | データだけ差し替えたい人への影響 |
|---|---|---|---|
| A. 現状のまま（README で両方の追加を案内） | 自分で data を追加するので気づける | 2つ追加する。忘れると実行時エラー | data を追加しないだけ |
| B. `mjshrink-core` から `mjshrink-data` への依存を張る | 間接的な依存になり気づきにくい | 1つでよい | 依存の除外（`<exclusions>`）が必要 |
| **C. まとめ用の `mjshrink` を作る（採用）** | 利用者が追加する artifact の POM に両方のライセンスを書ける | 1つでよい | `mjshrink-core` に直接依存すればよい |
| D. `mjshrink-data` から `mjshrink-core` への依存を張る | CC BY-SA の artifact を自分で選んで追加する | 1つでよい | `mjshrink-core` だけに依存する |
| E. BOM を作る | A と同じ | 2つ書くのは変わらない | A と同じ |
| F. 1つの jar にまとめる | 一つの jar に MIT と CC BY-SA が混在する | 1つでよい | 差し替えられない |

### 採用した理由

- 利用者が最初に目にして追加する artifact の POM に、MIT と CC BY-SA 2.1 JP の両方を書ける。
  CC BY-SA のデータが間接的な依存に隠れる B より、データのライセンスが伝わりやすい。
- 利用者の手間は、追加する artifact が1つになる。
- データだけを差し替えたい人は、まとめ用を使わず `mjshrink-core` に直接依存すればよく、今と同じように使える。
- D でも目的は果たせるが、「データを追加するとエンジンが付いてくる」という依存の向きは名前から想像しにくい。

### 公開時に決めること（0.3.0 で決定）

- **jar 形式にした**（Maven の利用者が `<type>pom</type>` を書かずに済むため）。
- **まとめ用の artifact を jar 形式にするか pom 形式にするか。**
  - pom 形式（中身のない、依存関係だけの artifact）にすると、Maven の利用者は依存関係の指定に `<type>pom</type>` が必要になる。
  - jar 形式（中身のほとんどない jar）にすると、この手間はなくなる。ただし Maven Central への公開時に、ソースと Javadoc の jar も添付する必要がある（中身はほぼ空でよい、という理解。公開時に要件を確認する）。
  - jar 形式にする場合は、`META-INF` に `LICENSE`・`LICENSE-DATA`・`NOTICE` を入れる。

### 未判断のこと

- **利用者が `mjshrink-data` をアプリケーションに組み込んで配布したときに、CC BY-SA 2.1 JP の継承がアプリケーションのどこまで及ぶか。**
  ライセンスの解釈の問題のため、判断していない。README などで利用者に向けて断定的に説明しない。
  必要になった場合は専門家に確認する。
- データだけを差し替えたい利用者が実際にいるかどうか。いれば、データの読み込み口を ServiceLoader で差し替えられる仕組みにすることも検討する。

## 決定事項: 変換結果の互換性とバージョンの付け方（2026-12-14）

**1.0 にする条件の1つとして、次の方針を定めた。** 1.0 以降はこの方針に従ってバージョンを付ける。
利用者向けの説明は README の「変換結果の互換性とバージョンの付け方」にある。

- 既定（`MjShrinker.getDefault()`）の変換結果が変わる変更は、メジャーバージョンを上げる。
- 縮退マップ・MJ文字情報一覧表・JIS X 0213 の表など、データの版を上げて既定の変換結果が変わる場合も、同じくメジャーバージョンを上げる。
- 公開APIの互換性のない変更は、メジャーバージョンを上げる。
- 既定の変換結果を変えない追加（新しいオプション、新しいメソッドなど）は、マイナーバージョンを上げる。
- 既定の変換結果を変えないバグ修正・文書の修正は、パッチバージョンを上げる。
- 1.0 より前（0.x）は、マイナーバージョンでも互換性のない変更がありうる（例: 0.3.0 で `Replacement.mjName()` を `Optional<String>` にした）。

### 理由

名寄せに使う利用者は、変換結果を保存して突き合わせる。API が同じでも変換結果が変わると、既存のデータとの突き合わせが壊れる。
そのため、API の互換性だけでなく、既定の変換結果が変わるかどうかを、利用者が採用やバージョンアップを判断できる形で示す。

### 未判断のこと

- オプションを指定したときの変換結果の変更を、バージョン番号にどう反映するか。現時点では、既定の変換結果には含めず、Releases に書くことにしている。
- ~~既定の変換結果が変わっていないことを、リリースのたびにどう確かめるか~~ → 次の「決定事項: 変換結果と公開APIの自動確認」で決めた。

## 決定事項: 変換結果と公開APIの自動確認（2026-12-20）

**決定**: 上のバージョンの付け方を守れているかを、`verify`（CI と Release ワークフローを含む）で次の2つで確かめる。

- **全字の変換結果**: `ResultsFingerprintTest` が、既定と5つのオプションの設定それぞれで、全字の判定（`decisions()`）、
  MJ文字情報一覧表のすべての文字の `shrink()`、U+0000〜U+10FFFF のすべての符号位置の `shrink()` の結果を1行ずつの文字列にし、
  その SHA-256 と件数を `expected-results.properties` の記録と比べる。
  記録は 0.3.0 のコードでも同じ値になることを確かめた（6つの設定すべて）。
- **公開APIの互換性**: japicmp で、`mjshrink-core` を Maven Central の直前の版（`mjshrink.api.baseline`、今は 0.4.0）と比べる。
  バイナリ・ソースの互換性のない変更があればビルドを止める。

### 理由

- 変換結果は一意な変換表との突き合わせ（既定ポリシーだけ、手元で実行）でしか確かめておらず、オプションの結果や、
  縮退マップに載らない字（範囲の判定、MS932 系の記号）の結果は、変わっても気づけなかった。
- 記録を SHA-256 と件数だけにしたのは、縮退マップ由来の変換結果そのものを `mjshrink-core`（MIT）に置かないため。
  変わった字は、テストが書き出す全結果を変更の前後で比べて確かめる。
- 比べる相手を Maven Central から取得するため、`main` のバージョンを次の版の `-SNAPSHOT`（今は 0.5.0-SNAPSHOT）にした。
  公開した版と同じ番号のままだと、手元でビルドした jar と比べてしまう。この次の版は 0.5.0 として公開する。

### 未判断のこと

- `JisRange.JDK_SJIS_0213` の結果は、JDK の変換器で範囲が決まるため記録していない。JDK のバージョンで結果が変わりうるかは確かめていない。
- japicmp は、列挙に値を足す変更（例: `UnconvertibleReason.REPLACEMENT_OUT_OF_RANGE`）を互換性ありと判定する。
  `switch` で列挙のすべての値を扱っている利用者には影響があるため、この種の変更は引き続き Releases に書く。
