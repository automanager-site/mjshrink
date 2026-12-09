MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤の文字を JIS X 0213 に縮退するJavaライブラリ

# mjshrink

文字情報基盤（MJ）の文字を含む文字列を、IPAの「MJ縮退マップ」に基づいて JIS X 0213 の範囲の文字に置き換えます。

- 置き換えた文字ごとに、位置・元の字・MJ文字図形名・置き換え先・根拠の種類を返します。
- 置き換えられない文字は勝手に変えず、理由とともに報告します。
- 異体字セレクタ（IVS・SVS）付きの文字は、セレクタまで含めて1文字として扱います。セレクタだけがちぎれることはありません。
- 候補の選び方（既定ポリシー）は、IPAの参照プログラム MJ2JISX0213 の「一意な変換」を忠実に再現しています。
  IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と全58,862字で一致することを確認しています（[突き合わせ](#一意な変換表との突き合わせ)）。

バージョン 0.1.0。Java 17 以降。Maven Central には公開していません。

## モジュール

| artifactId | 内容 | ライセンス |
|---|---|---|
| `mjshrink-core` | 変換エンジン。外部ライブラリへの依存なし | MIT |
| `mjshrink-data` | MJ縮退マップ・MJ文字情報一覧表を加工したデータ | CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)） |
| `mjshrink-tools` | データの生成ツールと、一意な変換表との突き合わせツール | MIT |

`mjshrink-core` は実行時に `mjshrink-data` を必要としますが、ライセンスが異なるため依存関係には含めていません。
利用する側で両方を追加してください。

## 使い方

Maven Central に公開していないため、まずローカルのMavenリポジトリにインストールします。

```powershell
.\mvnw.cmd install
```

```xml
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-core</artifactId>
  <version>0.1.0</version>
</dependency>
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-data</artifactId>
  <version>0.1.0</version>
</dependency>
```

```java
import site.automanager.mjshrink.*;

MjShrinker shrinker = MjShrinker.getDefault();   // データを1度だけ読み込む。スレッドセーフ

ShrinkResult r = shrinker.shrink("髙橋" + Character.toString(0x24CBD));
r.text();             // "高橋校"
for (Replacement rep : r.replacements()) {
    // rep.start(), rep.end()   … 入力でのUTF-16の位置（String#substring と同じ数え方）
    // rep.original()           … 元の字（異体字セレクタ付きならセレクタも含む）
    // rep.mjName()             … MJ文字図形名（例: MJ041450）
    // rep.replacement()        … 置き換え先（例: 校）
    // rep.jisX0213()           … 置き換え先の面区点番号（例: 1-25-27）
    // rep.basis()              … 根拠の種類（例: Basis.KOSEKI_TOITSU_PARENT）。label() で日本語名
}
for (Unconvertible u : r.unconvertibles()) {
    // u.start(), u.end(), u.original(), u.mjName()（MJ文字でなければ空）, u.reason()
}

shrinker.decide("MJ031883");          // MJ文字図形名ごとの判定（Decision.Convert / Decision.NoConversion）
shrinker.mjNameOf("髙");              // 文字 → MJ文字図形名
shrinker.dataProperties();            // データの版（縮退マップ 1.2.0、MJ文字情報一覧表 006.02 など）
```

### 文字の扱い

文字列は「基底の文字＋それに続く異体字セレクタ（U+FE00〜U+FE0F、U+E0100〜U+E01EF）」を1文字として扱います。

| 入力の文字 | 結果 |
|---|---|
| セレクタなしの ASCII（U+0000〜U+007F） | そのまま。報告しない |
| セレクタなしの JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F） | そのまま。報告しない |
| セレクタなしで JIS X 0213 に含まれる文字 | そのまま。報告しない |
| MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」に一致する文字 | 既定ポリシーで判定し、置き換える（`replacements`）か、そのまま残して報告する（`unconvertibles`） |
| セレクタ付きで、その組み合わせが一覧表にない文字 | そのまま残して報告する（`UNKNOWN_VARIATION_SEQUENCE`） |
| 上のいずれでもない文字（絵文字、ハングルなど） | そのまま残して報告する（`NOT_MJ_CHARACTER`） |

- ASCII と JIS X 0201 の半角カタカナは JIS X 0213 に含まれませんが、JIS X 0213 を扱うシステムの多くは JIS X 0201 も一緒に扱えるため、
  対象外としてそのまま残し、報告しません。
- JIS X 0213 の範囲は、参照プログラム同梱の `JISX0213_UCS.json`（11,233字）で判定します。
  結合文字列（例: か゚ = U+304B U+309A）は、構成する符号位置をそれぞれ範囲内として扱います。
- セレクタ付きの字が一覧表に登録されていれば、基底の文字が JIS X 0213 の範囲内でも縮退マップに従います。
  たとえば MJ006457（U+4E9F U+E0102）は、例外リストにより「丞」に置き換わります（セレクタは外れます）。
- MJ文字情報一覧表の「対応する互換漢字」は、入力の照合に使っていません。Ver.006.02 ではこの列の値101件のうち7件
  （U+FA10 など）が複数のMJ文字図形名に割り当てられており、文字から MJ文字図形名を一意に引けないためです。
  互換漢字は、「実装したUCS」として登録されている場合だけ MJ文字として扱います。
- Unicode の正規化（NFC など）は行いません。CJK互換漢字は正規化で別の字に変わるため、必要なら呼び出す側で扱ってください。

### 変換不可の理由（`UnconvertibleReason`）

| 値 | 意味 |
|---|---|
| `NO_CANDIDATE` | MJ文字だが、既定ポリシーで使う情報源に候補がない（参照プログラムの「候補なし」） |
| `EXCLUDED_BY_EXCEPTION_LIST` | 参照プログラムの例外リストで、変換先「＿」（U+FF3F）とされている。「＿」には置き換えない |
| `UNDETERMINED` | 参照プログラムの手順では変換先が定まらない（Ver.1.2.0 のデータでは該当なし） |
| `UNKNOWN_VARIATION_SEQUENCE` | セレクタ付きの組み合わせが、MJ文字情報一覧表にない |
| `NOT_MJ_CHARACTER` | MJ文字でも JIS X 0213 の文字でもない（ASCII と JIS X 0201 の半角カタカナは報告しない） |

## 既定ポリシー

IPAの参照プログラム「MJ縮退マップから一意な選択」[MJ2JISX0213.es](https://github.com/mandel59/mj2jisx0213) Ver.0.2.1
（MIT License、著作権者 IPA）の関数「一意な変換」を Java に移したものです（`UniqueSelection`）。
実装はソースコードを正としており、要点は次のとおりです。

0. **例外リスト**（`exceptions.js` の19字、`mjshrink-core` の `exceptions.tsv`）を最優先で適用する。
   6字は指定の字に置き換え、13字は変換先なし（「＿」）として変換不可にする。
1. **JIS包摂規準・UCS統合規則**があれば、その先頭の候補。
2. **法務省戸籍法関連通達・通知**があれば:
   1. 「付記: 別字」とされたUCSを、戸籍・告示582号の候補から除く（除いて候補がなくなれば 3. へ）。
   2. 候補が1つなら、それ（根拠はその候補の種別）。
   3. 2つ以上で、民二5202号通知別表の候補が1つだけなら、それ。
   4. 戸籍統一文字情報 親字・正字のうち、ホップ数が最小のもの。1つならそれ。
   5. 最小のものが複数なら、民一2842号通達別表の「無印」と合わせて、ちょうど2回現れるUCSが1つならそれ。
   6. 決まらなければ、常用漢字 → 人名用漢字 → JIS水準（小さいもの）の順で決める。
      親字・正字がない場合は、民一2842号通達別表の候補を同じ順で決める。
3. **法務省告示582号別表第四 その一**の先頭の候補（第1順位）。
4. いずれもなければ変換不可。

既定では「辞書類等による関連字」「読み・字形による類推」「法務省告示582号別表第四 その二」は使いません。
これらを利用者が明示的に有効にするオプションの設計案は [docs/options-design.md](docs/options-design.md) にあります（0.1版では未実装）。

根拠の種類（`Basis`）の `label()` は、一意な変換表の「備考」と同じ文字列です。

| `Basis` | label（備考） | 字数 |
|---|---|---:|
| `EXCEPTION_LIST` | 別紙参照 | 6 |
| `JIS_UNIFICATION_RULE` | JIS包摂規準・UCS統合規則 | 14,508 |
| `KOSEKI_TOITSU_PARENT` | 戸籍統一文字情報 親字・正字 | 10,754 |
| `KOSEKI_TOITSU_PARENT_AND_MINICHI_2842` | 戸籍統一文字情報/民一2842号通達別表 誤字俗字・正字一覧表 | 5 |
| `MINICHI_2842` | 民一2842号通達別表 誤字俗字・正字一覧表 | 244 |
| `MINJI_5202` | 民二5202号通知別表 正字・俗字等対照表 | 108 |
| `KOKUJI_582_APPENDIX4_PART1` | 法務省告示582号別表第四 | 1,959 |
| （変換不可）候補なし／例外リストの「＿」 | 候補なし／別紙参照 | 31,265／13 |

参照プログラムは法務省戸籍法関連通達・通知を告示582号より先に見るため、たとえば MJ031883 は
告示582号別表第四 その一でも「原」ですが、根拠は「民二5202号通知別表」になります。

## 対象外

- **GJ文字**（行政事務標準文字のうちMJにない字）は扱いません。
- **デジタル庁の代替マップ**（行政事務標準文字の縮退・代替）との一致は保証しません。本ライブラリが再現するのは、IPAの参照プログラムによる「一意な変換」です。
- MJ縮退マップ Ver.1.2.0 の内容そのものの正しさは検証していません。

## データの出典と帰属表示

`mjshrink-data` のデータは、次のIPA（独立行政法人情報処理推進機構）の著作物を加工したものです。
いずれも [CC BY-SA 2.1 JP](https://creativecommons.org/licenses/by-sa/2.1/jp/) で提供されています。

- **MJ縮退マップ Ver.1.2.0**（2018-01-26）— IPA — <https://moji.or.jp/mojikiban/map/>
  → `mjshrinkmap.tsv`（JSONを、候補1件を1行とするTSVに展開。値は変更していない）
- **MJ文字情報一覧表 Ver.006.02** — IPA — <https://moji.or.jp/mojikiban/mjlist/>
  → `mji.tsv`（「MJ文字図形名」「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」の4列を取り出した。値は変更していない）

`jisx0213.tsv` は、IPAの参照プログラム MJ2JISX0213 同梱の `JISX0213_UCS.json`（MIT License、Copyright (c) 2015 IPA）をTSVに展開したものです。
参照プログラムが候補の選択に使う「JIS水準」「漢字施策」は縮退マップに含まれず、このファイルから付け加えています。
内容は参照プログラムの当時のまま（常用漢字2,135字・人名用漢字862字）で、更新していません。

**データを改変して配布する場合は、CC BY-SA が継承されます。** 改変後のデータにも同じ（または互換の）ライセンスを適用し、
IPAの著作物であること、加工したこと、ライセンスを表示してください。詳しくは [LICENSE-DATA](LICENSE-DATA) を参照してください。
`mjshrink-data` の jar の `META-INF` にも、同じ表示（`LICENSE-DATA`、`NOTICE`）を同梱しています。

IPAが公開している「MJ縮退マップ 一意な変換表」はリポジトリに同梱していません（突き合わせの際に手元に取得します）。

## データの生成

データの生成は通常のビルドに含めていません。`mjshrink-tools` を手動で実行して生成し、生成物
（`mjshrink-data/src/main/resources/site/automanager/mjshrink/data/` 以下）をコミットします。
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

   入力の場所は `-Dmjshrink.shrinkMap=...`、`-Dmjshrink.mji=...`、`-Dmjshrink.jisx0213=...`、出力先は `-Dmjshrink.dataOut=...` で変えられます。
   入力のSHA-256が上の表と異なる場合は警告を出します。縮退マップに未知のキーや想定外の値があれば、黙って読み飛ばさずに止まります。
   生成元の版とSHA-256は `mjshrink-data.properties` に記録されます。

3. テストを実行し（`.\mvnw.cmd verify`）、差分を確認してコミットします。

## 一意な変換表との突き合わせ

IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と、全字の変換先（UCS・JIS X 0213）と備考を突き合わせます。
通常のテストとは分けてあり、プロファイルで明示的に実行します。変換表のファイルはコミットしません。

```powershell
Invoke-WebRequest https://moji.or.jp/wp-content/mojikiban/lab/xb657/MJSU.1.2.0.json -OutFile work\MJSU.1.2.0.json
.\mvnw.cmd -P verify-unique-map verify
```

一致しない字は、テストの失敗メッセージと `mjshrink-tools/target/unique-map-mismatches.tsv` に一覧で出力されます。
0.1.0 時点の結果は **58,862字中 58,862字一致（不一致 0件）** です。
mjshrink で変換不可の字は、参照プログラムの表記（変換先「＿」U+FF3F・1-01-18、備考「候補なし」または「別紙参照」）に読み替えて比べます。

## ビルド

Maven のインストールは不要です。Maven Wrapper（`mvnw` / `mvnw.cmd`）が Maven 3.9.16 を取得して使います。JDK 17 以降と、正しい `JAVA_HOME` が必要です。

```powershell
.\mvnw.cmd verify      # ビルドとテスト
.\mvnw.cmd install     # ローカルのMavenリポジトリにインストール
```

macOS・Linux では `./mvnw` を使います。

## ライセンス

- `mjshrink-core`、`mjshrink-tools`、およびデータ以外の部分: MIT License（[LICENSE](LICENSE)、Copyright (c) 2026 automanager-site）
- `mjshrink-data`: CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)）
- 次の部分は IPA の参照プログラム MJ2JISX0213（MIT License、Copyright (c) 2015 Information-technology Promotion Agency, Japan）に由来します。
  ライセンス全文は [third_party/mj2jisx0213/LICENSE](third_party/mj2jisx0213/LICENSE) にあり、各 jar の `META-INF/third_party/mj2jisx0213/LICENSE` にも同梱しています。
  - `UniqueSelection`（選択アルゴリズムの移植）
  - `exceptions.tsv`（例外リスト）
  - `jisx0213.tsv`（JIS X 0213 と UCS の対応・JIS水準・漢字施策）

詳しくは [NOTICE](NOTICE) を参照してください。
