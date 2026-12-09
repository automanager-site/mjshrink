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

## 0.3 の予定

### オプションの実装

[options-design.md](options-design.md) の確認事項を検討したうえで実装する。

### Maven Central への公開

0.1 系では公開しない。0.3 で公開する。

### 公開用のワークフローの検討

今の CI（[.github/workflows/ci.yml](../.github/workflows/ci.yml)）は、テストと Javadoc の生成だけを行い、リリース用の成果物は作らない。
Maven Central への公開に合わせて、タグを付けたときに成果物を作って公開するワークフローが必要かを検討する。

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

### 公開時に決めること

- **まとめ用の artifact を jar 形式にするか pom 形式にするか。**
  - pom 形式（中身のない、依存関係だけの artifact）にすると、Maven の利用者は依存関係の指定に `<type>pom</type>` が必要になる。
  - jar 形式（中身のほとんどない jar）にすると、この手間はなくなる。ただし Maven Central への公開時に、ソースと Javadoc の jar も添付する必要がある（中身はほぼ空でよい、という理解。公開時に要件を確認する）。
  - jar 形式にする場合は、`META-INF` に `LICENSE`・`LICENSE-DATA`・`NOTICE` を入れる。

### 未判断のこと

- **利用者が `mjshrink-data` をアプリケーションに組み込んで配布したときに、CC BY-SA 2.1 JP の継承がアプリケーションのどこまで及ぶか。**
  ライセンスの解釈の問題のため、判断していない。README などで利用者に向けて断定的に説明しない。
  必要になった場合は専門家に確認する。
- データだけを差し替えたい利用者が実際にいるかどうか。いれば、データの読み込み口を ServiceLoader で差し替えられる仕組みにすることも検討する。
