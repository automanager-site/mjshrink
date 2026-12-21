# 開発の手引き

mjshrink 自体を変更する人向けの説明です。使い方は [README](../README.md) を参照してください。
コマンドはリポジトリのルートで実行します。公開の手順は [RELEASING.md](RELEASING.md) にあります。

## ビルド

Maven のインストールは不要です。Maven Wrapper（`mvnw` / `mvnw.cmd`）が Maven 3.9.16 を取得して使います。JDK 17 以降が必要です（README の[使い始める](../README.md#使い始める)）。

```powershell
.\mvnw.cmd verify      # ビルドとテスト
.\mvnw.cmd install     # ローカルのMavenリポジトリにインストール
```

macOS・Linux では `./mvnw` を使います。

### 変換結果と公開APIの確認

`verify` では、README の[変換結果の互換性とバージョンの付け方](../README.md#変換結果の互換性とバージョンの付け方)を守れているかを、次の2つで確かめます。

**全字の変換結果（`ResultsFingerprintTest`）**

既定と5つのオプションの設定それぞれで、次の結果を1行ずつの文字列にし、その SHA-256 と結果の種類ごとの件数を
[`expected-results.properties`](../mjshrink-core/src/test/resources/site/automanager/mjshrink/expected-results.properties) の記録と比べます。

- `decisions()`: MJ縮退マップの全58,862字の判定
- `shrink()`: MJ文字情報一覧表のすべての文字（IVS・SVS を含む）を1文字ずつ変換した結果
- `shrink()`: U+0000〜U+10FFFF のすべての符号位置を1つずつ変換した結果

記録には SHA-256 と件数だけを置き、変換結果そのもの（縮退マップ由来のデータ）は置きません。
`JisRange.JDK_SJIS_0213` は範囲が実行中の JDK で決まるため、対象にしていません。

記録と違うとテストが失敗し、`default.*` が変わったか（既定の変換結果が変わった）、オプションの結果だけが変わったかを表示します。
全結果は `mjshrink-core/target/results-fingerprint/` に書き出されるので、変更前のコードでも書き出して比べると、変わった字が分かります。

```powershell
# 変更前のコード（main など）で、全結果を書き出す。書き出したフォルダは別の場所に移しておく
.\mvnw.cmd -pl mjshrink-core -am test "-Dtest=ResultsFingerprintTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dmjshrink.results.dump=true"
```

変更が意図どおりなら、記録を書き換えてコミットします。既定の変換結果が変わった場合はメジャーバージョンを上げ（1.0 より前はマイナー）、
オプションの結果だけが変わった場合も Releases に書きます。

```powershell
.\mvnw.cmd -pl mjshrink-core -am test "-Dtest=ResultsFingerprintTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dmjshrink.results.update=true"
```

**公開APIの互換性（japicmp）**

`mjshrink-core` の公開API（public・protected）を、Maven Central に公開した直前の版（親 POM の `mjshrink.api.baseline`）の jar と比べます。
バイナリまたはソースの互換性のない変更があるとビルドが止まり、`mjshrink-core/target/japicmp/` に差分の一覧が出ます。

- 互換性のない変更を意図して入れる場合は、同じ変更で親 POM の `mjshrink.api.breakOnIncompatible` を `false` にし、バージョンの付け方に従って番号を上げます。
  次の版を公開したら `true` に戻します。
- 比べる相手を Maven Central から取得するため、`main` のバージョンは公開した版と同じ番号にせず、次の版の `-SNAPSHOT` にしておきます
  （同じ番号だと、手元でビルドした jar と比べてしまい、確認になりません）。

### Javadoc

```powershell
.\mvnw.cmd install -DskipTests
.\mvnw.cmd -pl mjshrink-core,mjshrink-tools javadoc:javadoc
```

`mjshrink-core/target/reports/apidocs/index.html`（tools は `mjshrink-tools/target/reports/apidocs/`）に出力されます。
説明の抜けや誤りがあれば警告とし、警告が1つでもあれば失敗します。

### 既定の文字コードを変えたテスト

既定の文字コードは、Java 17 の日本語版 Windows では MS932、Java 18 以降は UTF-8 です。
入出力が既定の文字コードに依存していないことを確かめるため、変更したときは両方でテストを実行してください。

```powershell
.\mvnw.cmd clean verify "-DargLine=-Dfile.encoding=MS932"
.\mvnw.cmd clean verify "-DargLine=-Dfile.encoding=UTF-8"
```

既定の文字コードを使う誤りは、UTF-8 での実行では検出できず、MS932 での実行でだけ検出されます。

### 性能の計測

性能の目安を測るコマンド（`mjshrink-tools` の `Benchmark`）があります。通常のビルドには含めず、プロファイルで明示的に実行します。
Maven とは別の JVM（ヒープ 2GB）で実行し、結果を画面と `mjshrink-tools/target/benchmark.tsv` に出力します。数分かかります。

```powershell
.\mvnw.cmd -pl mjshrink-tools -am -P benchmark process-classes
```

| シナリオ | 内容 |
|---|---|
| `load` | データの読み込み（1回目と、2回目以降） |
| `short` | 短い文字列（8〜31字、MJ文字2%）100万件を1スレッドで変換 |
| `threads` | `short` と同じ100万件を、1つのインスタンスを共有して複数スレッドで変換 |
| `long` | 1つの長い文章（MJ文字1%）100万字・1,000万字を変換。結果が使うヒープも測る |
| `mj-replace`、`mj-unconvertible` | 置き換わる字だけ・変換不可の字だけの文章（100万字） |

- 文章は、漢字3割・かな5割・英数2割に MJ文字を混ぜて作ります。字の候補はデータから集め、乱数の種を固定しているので、毎回同じ文章になります。
- 各シナリオは、ウォームアップ（3回）のあとに5回測り、時間の中央値・最小・最大と処理量を出します。
- 次のプロパティで条件を変えられます。
  - `-Dmjshrink.bench.scenarios=short,long`（シナリオの指定）
  - `-Dmjshrink.bench.iterations=10`、`-Dmjshrink.bench.warmup=5`（回数）
  - `-Dmjshrink.bench.scale=0.1`（件数と長さの倍率）
  - `-Dmjshrink.bench.threads=8`（スレッド数。既定は CPU の数）
  - `-Dmjshrink.bench.heap=4g`（ヒープ）
- JMH のような厳密な計測ではありません。変更の前後で比べる場合は、同じPCで、ほかの処理を止めて測ってください。
- 通常のテストでは、このコマンドが壊れていないことだけを、ごく小さい量で確かめています（性能そのものは確かめません）。

### CI

GitHub Actions（[.github/workflows/ci.yml](../.github/workflows/ci.yml)）で、main へのプッシュとプルリクエストのたびに次を実行します。

- Windows と Linux で、既定の文字コードを MS932 と UTF-8 にしたテスト（Java 17）。テストが実際にその文字コードで動いたことも確かめます
- Java 21 でのテスト
- Javadoc の生成（警告があれば失敗）

一意な変換表との突き合わせは、変換表をリポジトリに置かないため CI では実行しません。データを生成し直したときは、手元で実行してください。

## データの生成

データの生成は通常のビルドに含めていません。`mjshrink-tools` を手動で実行して生成し、生成物をコミットします。
生成物は、ライセンスごとに次の2か所に出力されます。

| 出力先 | ファイル | ライセンス |
|---|---|---|
| `mjshrink-data/src/main/resources/site/automanager/mjshrink/data/` | `mjshrinkmap.tsv`、`mji.tsv`、`mjshrink-data.properties` | CC BY-SA 2.1 JP |
| `mjshrink-core/src/main/resources/site/automanager/mjshrink/` | `jisx0213.tsv`、`jisx0213.properties` | MIT |

同じ入力からは同じ出力になります。

1. 作業用フォルダ `work/`（Gitの管理外）に、次の3ファイルを置きます。

   | ファイル | 取得元 | SHA-256 |
   |---|---|---|
   | `MJShrinkMap.1.2.0.json` | <https://moji.or.jp/wp-content/mojikiban/oscdl/MJShrinkMap.1.2.0.json> | `275b57ecd5929edb822c05a7e4326980b7028466384afe323ed7209f48acd8cd` |
   | `mji.00602.xlsx` | <https://moji.or.jp/wp-content/uploads/2024/01/mji.00602.xlsx> | `f79075bf006b66c5e57a6df60503c5a01679cabbcea2f124eb3758593cf6fd3f` |
   | `JISX0213_UCS.json` | <https://raw.githubusercontent.com/mandel59/mj2jisx0213/16fe410c1a31e436c1d0e2eb7047e7871b34ef4d/JISX0213_UCS.json> | `78c3e822083f03b6a8fb9482229b49884ff55d2bbb0f1252e5d159c3a3b248e5` |

   ```powershell
   New-Item -ItemType Directory -Force work | Out-Null
   Invoke-WebRequest https://moji.or.jp/wp-content/mojikiban/oscdl/MJShrinkMap.1.2.0.json -OutFile work\MJShrinkMap.1.2.0.json
   Invoke-WebRequest https://moji.or.jp/wp-content/uploads/2024/01/mji.00602.xlsx -OutFile work\mji.00602.xlsx
   Invoke-WebRequest https://raw.githubusercontent.com/mandel59/mj2jisx0213/16fe410c1a31e436c1d0e2eb7047e7871b34ef4d/JISX0213_UCS.json -OutFile work\JISX0213_UCS.json
   Get-FileHash work\* -Algorithm SHA256
   ```

2. 生成します。

   ```powershell
   .\mvnw.cmd -pl mjshrink-tools -am -P generate-data -DskipTests process-classes
   ```

   入力の場所は `-Dmjshrink.shrinkMap=...`、`-Dmjshrink.mji=...`、`-Dmjshrink.jisx0213=...`、出力先は `-Dmjshrink.dataOut=...`（mjshrink-data）と `-Dmjshrink.coreOut=...`（mjshrink-core）で変えられます。
   入力のSHA-256が上の表と異なる場合は警告を出します。縮退マップに未知のキーや想定外の値があれば、黙って読み飛ばさずに止まります。
   生成元の版とSHA-256は `mjshrink-data.properties` と `jisx0213.properties` に記録されます。

3. テストを実行し（`.\mvnw.cmd clean verify`）、差分を確認してコミットします。
   出力するファイルを増やしたり移したりしたときは、`clean` を付けないと前のビルドのファイルが `target/` に残り、jar に入ってしまいます。

## 一意な変換表との突き合わせ

IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と、全字の変換先（UCS・JIS X 0213）と備考を突き合わせます。
通常のテストとは分けてあり、プロファイルで明示的に実行します。変換表のファイルはコミットしません。

```powershell
Invoke-WebRequest https://moji.or.jp/wp-content/mojikiban/lab/xb657/MJSU.1.2.0.json -OutFile work\MJSU.1.2.0.json
.\mvnw.cmd -P verify-unique-map verify
```

一致しない字は、テストの失敗メッセージと `mjshrink-tools/target/unique-map-mismatches.tsv` に一覧で出力されます。
0.3.0 時点の結果は **58,862字中 58,862字一致（不一致 0件）** です（既定ポリシー。オプションは突き合わせの対象外）。
mjshrink で変換不可の字は、参照プログラムの表記（変換先「＿」U+FF3F・1-01-18、備考「候補なし」または「別紙参照」）に読み替えて比べます。

## Java の外で使う変換表の書き出し

ブラウザなど Java の外で同じ変換をするための変換表と、その確認用の正解データを書き出します（`mjshrink-tools` の `WebTableExporter`）。
通常のビルドには含めず、プロファイルで明示的に実行します。書き出したファイルはこのリポジトリにはコミットしません。

```powershell
.\mvnw.cmd -pl mjshrink-tools -am -P web-table -DskipTests process-classes
```

`mjshrink-tools/target/web-table/` に次の2つが出力されます。出力先は `-Dmjshrink.webTable.out=...` で変えられます。

| ファイル | 内容 | ライセンス |
|---|---|---|
| `mjshrink-table.tsv` | MJ文字情報一覧表のすべての文字（IVS・SVS を含む）を既定の設定で1字ずつ変換した結果と、そのまま残る符号位置の範囲 | CC BY-SA 2.1 JP（MJ縮退マップと MJ文字情報一覧表を加工したデータ） |
| `mjshrink-golden.tsv` | いろいろな文字列を変換した結果（正解データ） | CC BY-SA 2.1 JP（変換結果に縮退マップ由来の値を含むため） |

`shrink()` は入力を「1字＋続く異体字セレクタ」の単位に分け、単位ごとに表を引くだけで、前後の字は結果に影響しません。
そのため、表を引く処理（サロゲートと異体字セレクタの扱いを含む）を別の言語で書けば、同じ結果になります。
正解データで、その処理が mjshrink と同じ結果になることを確かめてください。
オプション（`ShrinkOptions`）の結果は書き出しません。

使う側では、ファイルの冒頭の注記（原著作物とライセンス）を残し、IPAの著作物であることとライセンスを表示してください。
