MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤の文字を JIS X 0213 に縮退するJavaライブラリ

# mjshrink

[![Maven Central](https://img.shields.io/maven-central/v/site.automanager/mjshrink)](https://central.sonatype.com/artifact/site.automanager/mjshrink)
[![CI](https://github.com/automanager-site/mjshrink/actions/workflows/ci.yml/badge.svg)](https://github.com/automanager-site/mjshrink/actions/workflows/ci.yml)
[![Javadoc](https://img.shields.io/badge/javadoc-mjshrink--core-blue)](https://javadoc.io/doc/site.automanager/mjshrink-core)
[![License (code): MIT](https://img.shields.io/badge/code-MIT-blue)](LICENSE)
[![License (data): CC BY-SA 2.1 JP](https://img.shields.io/badge/data-CC%20BY--SA%202.1%20JP-lightgrey)](LICENSE-DATA)

外字・異体字（MJ文字）が混ざった氏名や住所などのデータを JIS X 0213 の範囲の字にそろえ、名寄せ・重複チェック・システム連携での照合をしやすくするためのライブラリです（例: [名寄せに使う](#名寄せに使う)）。
元の文字列はそのまま保存し、そろえた文字列は照合用に別に持つ使い方をおすすめします。

| 入力 | 変換後（`text()`） | 報告 |
|---|---|---|
| 髙橋 | 高橋 | `replacements`: 髙 → 高（MJ028902、JIS包摂規準・UCS統合規則） |
| 𠮷田 | 吉田 | `replacements`: 𠮷 → 吉（MJ032129、JIS包摂規準・UCS統合規則） |
| 葛󠄃飾区（葛 U+845B に異体字セレクタ U+E0103） | 葛飾区 | `replacements`: 葛󠄃 → 葛（MJ022336、JIS包摂規準・UCS統合規則。セレクタが外れる） |
| 㐖田 | 㐖田（そのまま） | `unconvertibles`: 㐖 U+3416（MJ000013、`NO_CANDIDATE`） |
| ＡＢＣ商事 | ＡＢＣ商事（そのまま） | `unconvertibles`: Ａ・Ｂ・Ｃ（`NOT_MJ_CHARACTER`） |

（0.3.0 の既定ポリシー `MjShrinker.getDefault()` での実行結果。変換不可の字は勝手に変えず、`isFullyConverted()` が `false` になります）

文字情報基盤（MJ）の文字を含む文字列を、IPAの「MJ縮退マップ」に基づいて JIS X 0213 の範囲の文字に置き換えます。

- 置き換えた文字ごとに、位置・元の字・MJ文字図形名・置き換え先・根拠の種類を返します。
- 置き換えられない文字は勝手に変えず、理由とともに報告します。
- 異体字セレクタ（IVS・SVS）付きの文字は、セレクタまで含めて1文字として扱います。セレクタだけがちぎれることはありません。
- 候補の選び方（既定ポリシー）は、IPAの参照プログラム MJ2JISX0213 の「一意な変換」を忠実に再現しています。
  IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と全58,862字で一致することを確認しています（[突き合わせ](#一意な変換表との突き合わせ)）。

バージョン 0.3.0。Java 17 以降。Maven Central で公開しています（`site.automanager:mjshrink:0.3.0`）。今後の予定は [docs/roadmap.md](docs/roadmap.md) にあります。

## モジュール

| artifactId | 内容 | ライセンス |
|---|---|---|
| `mjshrink-core` | 変換エンジンと、JIS X 0213 の表（IPAの参照プログラム由来）。外部ライブラリへの依存なし | MIT |
| `mjshrink-data` | MJ縮退マップ・MJ文字情報一覧表を加工したデータ | CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)） |
| `mjshrink` | `mjshrink-core` と `mjshrink-data` をまとめて取り込むための artifact（自身のコードは持たない） | MIT と CC BY-SA 2.1 JP |
| `mjshrink-tools` | データの生成ツールと、一意な変換表との突き合わせツール（公開しない） | MIT |

`mjshrink-core` は実行時に `mjshrink-data` を必要としますが、ライセンスが異なるため依存関係には含めていません。
`mjshrink` を1つ追加すれば両方が入ります。ライセンスを分けて管理したい場合は、`mjshrink-core` と `mjshrink-data` を個別に追加してください。

## 使い始める

### 必要なもの

- **JDK 17 以降**（Eclipse Temurin 17 で確認しています）。
- Maven または Gradle のプロジェクト（ビルドツールを使わない場合は [jar を直接使う](#jar-を直接使う) を参照）。
- 依存関係は Maven Central から取得します。

JDK を確かめます。まず、PATH 上の `java` が 17 以降かを見ます。

```powershell
java -version
```

次に `JAVA_HOME` を表示します。空なら、PATH 上の `java` が使われます。

```powershell
$env:JAVA_HOME
```

値が表示された場合は、そのフォルダの JDK も 17 以降であることを確かめます。

```powershell
& "$env:JAVA_HOME\bin\java" -version
```

違っていたら、`JAVA_HOME` を設定し直してください（Windows の「システムの詳細設定」→「環境変数」）。
**設定を変えたら、ターミナル（や IDE）を開き直します。** 開いたままのターミナルには、変更前の値が残ります。

### 1. 自分のプロジェクトに追加する

変換エンジン（`mjshrink-core`）とデータ（`mjshrink-data`）の**両方**が必要です（ライセンスが異なるため、core は data に依存していません）。
まとめて取り込む `mjshrink` を1つ追加するのが基本です。

**Maven**

```xml
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink</artifactId>
  <version>0.3.0</version>
</dependency>
```

**Gradle**

```groovy
repositories {
    mavenCentral()
}

dependencies {
    implementation 'site.automanager:mjshrink:0.3.0'
}

tasks.withType(JavaCompile).configureEach {
    options.encoding = 'UTF-8'   // 日本語を書いたソースを UTF-8 として読む（つまずきやすい点を参照）
}
```

**core と data を個別に追加する場合**（ライセンスを分けて管理したい場合など）

```xml
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-core</artifactId>
  <version>0.3.0</version>
</dependency>
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-data</artifactId>
  <version>0.3.0</version>
</dependency>
```

```groovy
dependencies {
    implementation 'site.automanager:mjshrink-core:0.3.0'
    runtimeOnly 'site.automanager:mjshrink-data:0.3.0'   // データだけでクラスを含まないため runtimeOnly で足りる
}
```

### 2. 動作を確かめる

「髙橋」が「高橋」になることを確かめます。

```java
import site.automanager.mjshrink.*;

public class Hello {
    public static void main(String[] args) {
        ShrinkResult r = MjShrinker.getDefault().shrink("髙橋");
        Replacement rep = r.replacements().get(0);
        System.out.println(r.text().equals("高橋") + " " + rep.mjName().orElse("-") + " " + rep.basis());
        // true MJ028902 JIS_UNIFICATION_RULE
    }
}
```

`true MJ028902 JIS_UNIFICATION_RULE` と表示されれば成功です。
`IllegalStateException: … mjshrinkmap.tsv がクラスパスにありません` になる場合は、`mjshrink-data` が入っていません（[つまずきやすい点](#つまずきやすい点)）。

### jar を直接使う

ビルドツールを使わない場合は、Maven Central から2つの jar（`mjshrink-core-0.3.0.jar`、`mjshrink-data-0.3.0.jar`）を取得してクラスパスに置きます
（`https://repo1.maven.org/maven2/site/automanager/mjshrink-core/0.3.0/` など）。
コンパイルには core だけ、実行には両方が必要です。

```powershell
javac -encoding UTF-8 -cp mjshrink-core-0.3.0.jar -d classes src\example\Hello.java
```

```powershell
java -cp "classes;mjshrink-core-0.3.0.jar;mjshrink-data-0.3.0.jar" example.Hello
```

**モジュールシステム（JPMS）**

jar に `module-info` はなく、自動モジュールとして次の名前を付けています。

| jar | モジュール名 |
|---|---|
| `mjshrink-core` | `site.automanager.mjshrink` |
| `mjshrink-data` | `site.automanager.mjshrink.data` |
| `mjshrink` | `site.automanager.mjshrink.bundle`（中身はライセンス表示だけ） |

`module-info.java` には core だけを書き、2つの jar をモジュールパスに置きます。
data を `requires` に書かなくても、モジュールパスにあれば読み込まれます（自動モジュールは、1つが使われると、モジュールパス上のほかの自動モジュールも一緒に読み込まれるため）。

```java
module example {
    requires site.automanager.mjshrink;
}
```

```powershell
javac -encoding UTF-8 --module-path mjshrink-core-0.3.0.jar -d classes src\module-info.java src\example\Hello.java
```

```powershell
java --module-path "classes;mjshrink-core-0.3.0.jar;mjshrink-data-0.3.0.jar" -m example/example.Hello
```

### ソースからビルドして使う

公開前の変更を試す場合などは、手元でビルドしてローカルのMavenリポジトリ（`%USERPROFILE%\.m2\repository`）に入れます。
Git と、初回だけネット接続が必要です（Maven Wrapper が Maven 3.9.16 の本体を取得します。Maven のインストールは不要です）。

```powershell
git clone https://github.com/automanager-site/mjshrink.git
```

```powershell
cd mjshrink
```

```powershell
.\mvnw.cmd install
```

- テストも実行されます。省く場合は `.\mvnw.cmd install -DskipTests` です。
- PowerShell では、`.\` を付けずに `mvnw.cmd` と打つと「認識されません」というエラーになります。
- Gradle で使う場合は、`repositories` に `mavenLocal()` を加えます。

インストールした jar で動作を確かめるには、jshell で次を実行します。

```powershell
$M = "$env:USERPROFILE\.m2\repository\site\automanager"
$V = "0.4.0-SNAPSHOT"   # pom.xml の <version>（main では次の版の -SNAPSHOT）
jshell --class-path "$M\mjshrink-core\$V\mjshrink-core-$V.jar;$M\mjshrink-data\$V\mjshrink-data-$V.jar" docs\check-install.jsh
```

`OK mjshrink MJ028902 -> U+9AD8, shrinkMap 1.2.0` と表示されれば成功です。
（[docs/check-install.jsh](docs/check-install.jsh) は、コンソールの文字コードに左右されないよう、ASCII の文字だけで書いています）

### つまずきやすい点

**`IllegalStateException: site/automanager/mjshrink/data/mjshrinkmap.tsv がクラスパスにありません。…`**
`mjshrink-data` がクラスパス（モジュールパス）にありません。依存関係に追加してください。

**`.\mvnw.cmd` が Java のバージョンのエラーで止まる**
ビルドの最初に JDK 17 以降かを確かめています（maven-enforcer-plugin の `requireJavaVersion`）。
`java -version` が 17 以降でも、`JAVA_HOME` が古い JDK を指していると止まります。上の「必要なもの」で確かめてください。

**ダウンロードに失敗する（社内のプロキシなど）**
Maven の本体の取得先は、環境変数 `MVNW_REPOURL` で社内のミラーに変えられます。
プラグインと依存ライブラリのプロキシは、`%USERPROFILE%\.m2\settings.xml` の `<proxies>` で設定します
（[Maven のプロキシの設定](https://maven.apache.org/guides/mini/guide-proxies.html)）。

**日本語を書いたソースがコンパイルできない（「エンコーディングwindows-31jにマップできません」）**
Java 17 の日本語版 Windows では、javac は既定でソースを MS932 として読みます。UTF-8 で書いたソースは、
`javac -encoding UTF-8` を付けるか、Maven なら `<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>` を設定してください。

**変換結果を表示すると「?」になる**
表示だけの問題で、変換は正しく行われています。Java 17 の日本語版 Windows では、標準出力をファイルやパイプに受けると MS932 で書き出されるため、
MS932 にない字（𠮷、鷗 など）は「?」になります。
結果を確かめるときは、`Files.writeString(path, r.text(), StandardCharsets.UTF_8)` のように UTF-8 を指定してファイルに書くか、
符号位置（`String.codePoints()`）で比べてください。Java 17 では `-Dfile.encoding=UTF-8` を付けると、標準出力も UTF-8 になります。

## 使い方

### 変換する

```java
import site.automanager.mjshrink.*;

MjShrinker shrinker = MjShrinker.getDefault();   // 1回目だけデータを読み込む。以降は同じインスタンス。スレッドセーフ

ShrinkResult r = shrinker.shrink("髙橋" + Character.toString(0x24CBD));
r.text();               // "高橋校"
r.isFullyConverted();   // true（変換不可の文字がない）

for (Replacement rep : r.replacements()) {
    rep.start();          // 0         … 入力でのUTF-16の位置（String#substring と同じ数え方）
    rep.end();            // 1         … 終わりの位置（この位置は含まない）
    rep.original();       // "髙"      … 元の字（異体字セレクタ付きならセレクタも含む）
    rep.mjName();         // Optional[MJ028902] … MJ文字図形名（MS932 系の記号の置き換えでは空）
    rep.replacement();    // "高"      … 置き換え先
    rep.jisX0213();       // "1-25-66" … 置き換え先の面区点番号
    rep.basis().label();  // "JIS包摂規準・UCS統合規則" … 根拠
}
for (Unconvertible u : r.unconvertibles()) {
    u.start(); u.end(); u.original();
    u.mjName();           // MJ文字図形名（MJ文字でなければ Optional.empty()）
    u.reason().label();   // 理由（例: "候補なし"）
}
```

ほかに、次のメソッドがあります。

```java
shrinker.decide("MJ031883");   // MJ文字図形名ごとの判定（Decision.Convert / Decision.NoConversion）
shrinker.mjNameOf("髙");       // 1文字 → MJ文字図形名（Optional[MJ028902]）
shrinker.decisions();          // 全58,862字の判定
shrinker.dataProperties();     // データの版（shrinkMap.version=1.2.0、mji.version=006.02 など）
```

詳しくは Javadoc を参照してください（[生成方法](#javadoc)）。

### 結果の使い方

**変換不可の文字は、置き換え後の文字列（`text()`）に入力のまま残ります。** JIS X 0213 の範囲に収まったかは、必ず `isFullyConverted()` で確かめてください。

```java
ShrinkResult r = shrinker.shrink(input);
if (r.isFullyConverted()) {
    save(r.text());   // JIS X 0213（と ASCII・半角カタカナ）の範囲に収まった
} else {
    // どの文字を、なぜ変換できなかったかを、人が確認できるように残す
    for (Unconvertible u : r.unconvertibles()) {
        log.warn("位置 {}: {} を変換できません（{}）", u.start(), u.original(), u.reason().label());
    }
}
```

- 変換不可の文字をどう扱うか（人が確認する、「〓」などの代替文字にする、そのまま通すなど）は、利用する側で決めてください。
  本ライブラリは、置き換え先を推測で補いません。
- 置き換えの記録を残す場合は、`Replacement` の内容に加えて `dataProperties()`（データの版）も残すと、後から根拠をたどれます。
- **位置（`start`・`end`）は入力の文字列での位置**で、`text()` での位置ではありません。置き換えで長さが変わることがあります
  （例: 𠮷 U+20BB7 は2単位、置き換え先の 吉 は1単位。異体字セレクタ付きの字は、セレクタの分だけ短くなります）。
- `original()` は、常に `input.substring(start, end)` と同じです。
- 変換した結果をもう一度変換しても、結果は変わりません（置き換え先はすべて JIS X 0213 の範囲の文字です）。

### 名寄せに使う

「髙橋」と「高橋」のように、異体字の違いを無視して2つの名前を突き合わせるには、両方を縮退してから比べます。

```java
import site.automanager.mjshrink.MjShrinker;
import site.automanager.mjshrink.ShrinkResult;

enum Match { SAME, DIFFERENT, NEEDS_REVIEW }

static Match compare(MjShrinker shrinker, String x, String y) {
    ShrinkResult a = shrinker.shrink(x);
    ShrinkResult b = shrinker.shrink(y);
    if (a.text().equals(b.text())) {
        return Match.SAME;           // 変換不可の字が残っていても、同じ字どうしなら一致
    }
    if (!a.isFullyConverted() || !b.isFullyConverted()) {
        return Match.NEEDS_REVIEW;   // 変換不可の字のせいで違うだけかもしれない
    }
    return Match.DIFFERENT;
}
```

| x | y | 結果 | 理由 |
|---|---|---|---|
| 髙橋 | 高橋 | `SAME` | 髙 が 高 に置き換わる |
| 𠮷田 | 吉田 | `SAME` | 𠮷 が 吉 に置き換わる |
| 斎藤 | 齋藤 | `DIFFERENT` | 斎・齋 はどちらも JIS X 0213 の字なので、そのまま残る |
| 㐖田 | 乱田 | `NEEDS_REVIEW` | 㐖（U+3416）は既定ポリシーでは候補なし（`NO_CANDIDATE`）で、そのまま残る |
| ＡＢＣ商事 | ABC商事 | `NEEDS_REVIEW` | 全角英字は対象外（`NOT_MJ_CHARACTER`） |
| たかはし | タカハシ | `DIFFERENT` | ひらがなとカタカナは揃えない |

この節の例の結果は、テスト（`MjShrinkerTest` の `READMEの名寄せの例`）で確かめています。

- **変換不可の字が残った場合**: `isFullyConverted()` が `false` の結果は、異体字が揃っていない可能性があります。
  上の例では、文字列が違えば `NEEDS_REVIEW` として、人が確かめる側に回しています。
  `unconvertibles()` の `reason()` を見て、たとえば `NO_CANDIDATE` の字は人が確かめる、
  `NOT_MJ_CHARACTER` の全角英数字は下の揃えを先に行う、のように扱いを分けられます。
  既定で使わない情報源を有効にすると（[オプション](#オプション)）、`NO_CANDIDATE` の字の一部も置き換わります。
- **既定ポリシーは、JIS X 0213 の範囲の字どうしを揃えません。** 斎・齋・齊、辺・邊・邉 などは、どれも範囲内なのでそのまま残ります。
  これらを同じものとして扱うかどうかは、利用する側で決めてください。
- **全角・半角、ひらがな・カタカナの揃えは、mjshrink の対象外です。** 必要なら、呼び出す側で縮退の前に行ってください。
  漢字に触れない変換なら、縮退の結果には影響しません。たとえば次のようにします（全角スペースや半角カタカナなどは、必要に応じて加えてください）。

  ```java
  // 全角英数字・記号（U+FF01〜U+FF5E）を ASCII に、ひらがな（U+3041〜U+3096）をカタカナにする。漢字には触れない
  static String fold(String s) {
      StringBuilder b = new StringBuilder(s.length());
      s.codePoints().forEach(c -> {
          if (c >= 0xFF01 && c <= 0xFF5E) {
              c -= 0xFEE0;
          } else if (c >= 0x3041 && c <= 0x3096) {
              c += 0x60;
          }
          b.appendCodePoint(c);
      });
      return b.toString();
  }

  compare(shrinker, fold("ＡＢＣ商事"), fold("ABC商事"));   // SAME
  compare(shrinker, fold("たかはし"), fold("タカハシ"));     // SAME
  ```

- **Unicode の正規化は行いません**（[文字の扱い](#文字の扱い)）。全角・半角を揃えるために NFKC を使うと、
  CJK互換漢字も統合漢字に変わり（例: U+FA12 晴 → U+6674 晴）、MJ文字図形名の判定が変わります。
  正規化を使う場合は、その影響を確かめたうえで行ってください。
- 変換結果を保存して後から突き合わせる場合は、[変換結果の互換性とバージョンの付け方](#変換結果の互換性とバージョンの付け方) も参照してください。

### 文字の扱い

文字列は「基底の文字＋それに続く異体字セレクタ（U+FE00〜U+FE0F、U+E0100〜U+E01EF）」を1文字として扱います。

| 入力の文字 | 結果 |
|---|---|
| セレクタなしの ASCII（U+0000〜U+007F） | そのまま。報告しない |
| セレクタなしの JIS X 0201 の半角カタカナ（U+FF61〜U+FF9F） | そのまま。報告しない |
| セレクタなしで JIS X 0213 に含まれる文字 | そのまま。報告しない |
| MJ文字情報一覧表の「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」に一致する文字 | 既定ポリシーで判定し、置き換える（`replacements`）か、そのまま残して報告する（`unconvertibles`） |
| セレクタ付きで、その組み合わせが一覧表にない文字 | そのまま残して報告する（`UNKNOWN_VARIATION_SEQUENCE`） |
| 上のいずれでもない文字（絵文字、ハングル、Windows の「～」など） | そのまま残して報告する（`NOT_MJ_CHARACTER`） |

- ASCII と JIS X 0201 の半角カタカナは JIS X 0213 に含まれませんが、JIS X 0213 を扱うシステムの多くは JIS X 0201 も一緒に扱えるため、
  対象外としてそのまま残し、報告しません。
- JIS X 0213 の範囲は、既定では参照プログラム同梱の `JISX0213_UCS.json`（11,233字）で判定します（[オプション](#オプション)で変えられます）。
- **全角の英数字・記号（Ａ、１、（、！ など）は、既定では `NOT_MJ_CHARACTER` として報告します。**
  `JISX0213_UCS.json` は、JIS X 0213 の1面1区・3区の全角の英数字・記号94字を ASCII（U+0021〜U+007E）に対応づけているため、
  全角の U+FF01〜U+FF5E は範囲外になります。Shift_JIS 系のシステムに渡すなら、`JisRange.JDK_SJIS_0213` を指定すると範囲内として残せます。
  結合文字列（例: か゚ = U+304B U+309A）は、構成する符号位置をそれぞれ範囲内として扱います。
- セレクタ付きの字が一覧表に登録されていれば、基底の文字が JIS X 0213 の範囲内でも縮退マップに従います。
  たとえば MJ006457（U+4E9F U+E0102）は、例外リストにより「丞」に置き換わります（セレクタは外れます）。
  置き換えなかった字は、セレクタも含めてそのまま残ります。
- MJ文字情報一覧表の「対応する互換漢字」は、入力の照合に使っていません。Ver.006.02 ではこの列の値101件のうち7件
  （U+FA10 など）が複数のMJ文字図形名に割り当てられており、文字から MJ文字図形名を一意に引けないためです。
  互換漢字は、「実装したUCS」として登録されている場合だけ MJ文字として扱います。
- 一覧表で符号位置を持たない19字は、文字列からは引けません（`decide` で判定は引けます）。
- Unicode の正規化（NFC など）は行いません。CJK互換漢字は正規化で別の字に変わるため、必要なら呼び出す側で扱ってください。

### 変換不可の理由（`UnconvertibleReason`）

| 値 | 意味 | MJ文字図形名 | 対処の目安 |
|---|---|---|---|
| `NO_CANDIDATE` | MJ文字だが、既定ポリシーで使う情報源に候補がない（参照プログラムの「候補なし」）。全58,862字のうち31,265字 | あり | 人が字形を確かめて決める。[オプション](#オプション)の情報源を有効にする |
| `AMBIGUOUS_FALLBACK` | オプションの情報源に候補があるが、選び方（`CandidateChooser`）が選ばなかった。`candidates()` に候補の一覧が入る | あり | 候補から人が選ぶ |
| `EXCLUDED_BY_EXCEPTION_LIST` | 参照プログラムの例外リストで、変換先「＿」（U+FF3F）とされている（13字）。「＿」には置き換えない | あり | 人が確かめて決める |
| `UNDETERMINED` | 参照プログラムの手順では変換先が定まらない（Ver.1.2.0 のデータでは該当なし） | あり | 人が確かめて決める |
| `UNKNOWN_VARIATION_SEQUENCE` | セレクタ付きの組み合わせが、MJ文字情報一覧表にない | なし | セレクタを外して扱ってよいかを判断する |
| `NOT_MJ_CHARACTER` | MJ文字でも JIS X 0213 の文字でもない（ASCII と JIS X 0201 の半角カタカナは報告しない） | なし | 受け取る側のシステムで扱えるかを確かめる（[よくある質問](#よくある質問)） |
| `REPLACEMENT_OUT_OF_RANGE` | 置き換え先が、選んだ範囲（`JisRange`）にない。`JisRange.custom` で範囲を狭めた場合だけ起きる（既定の範囲では起きない） | MJ文字ならあり（MS932 系の記号ならなし） | 人が確かめて決める。範囲を変えていないインスタンスの `decide` で置き換え先を確かめられる |

## よくある質問

**「校」や「﨑」が置き換わらないのはなぜですか。**
セレクタなしの「校」（U+6821）や「﨑」（U+FA11、JIS X 0213 の 1-47-82）は、もともと JIS X 0213 の範囲の文字なので、そのまま残します。
MJ文字でもありますが（`mjNameOf("校")` は MJ013846 を返します）、`shrink` では置き換えも報告もしません。
縮退マップでの判定を知りたい場合は、`decide("MJ013846")` を使ってください。

**「髙」は置き換わるのに「﨑」は置き換わらないのはなぜですか。**
「髙」（U+9AD9）は JIS X 0213 に含まれない（Windows の拡張文字）ため、MJ文字として「高」に置き換えます。「﨑」は JIS X 0213 に含まれます。

**Windows で入力した「～」「－」「―」が変換不可になります。**
Windows（MS932）で入力した全角チルダ「～」（U+FF5E）、全角ハイフンマイナス「－」（U+FF0D）、水平線「―」（U+2015）などは、
JIS系の「〜」（U+301C）、「−」（U+2212）、「—」（U+2014）とは別の文字です。MJ文字でもなく、判定に使う `JISX0213_UCS.json` にもないため、
勝手に置き換えずに `NOT_MJ_CHARACTER` として報告します。

- 受け取る側のシステムが MS932 で扱う場合は、むしろ JIS系の「〜」「−」「—」のほうが扱えません（Java の `windows-31j` では「?」になります）。
  どちらに寄せるべきかは、受け取る側のシステムで決まります。
- `ShrinkOptions.builder().replaceMs932Symbols(true)` で、10字を JIS系の字に置き換えられます（[オプション](#オプション)）。

**`NO_CANDIDATE` の字を何とか置き換えたいです。**
既定ポリシーは、IPAの参照プログラムと同じ情報源だけを使います。縮退マップには「辞書類等による関連字」などの候補がある字もありますが、
別の字を含むことがあるため、既定では使いません（例: MJ059589 の候補は 衛・衞 の2つで、どちらかに決められません）。
0.3 から、これらを明示的に有効にできます（[オプション](#オプション)）。

**異体字セレクタ付きの字は、どう扱われますか。**
セレクタまで含めて1文字として扱い、セレクタだけがちぎれることはありません。置き換えた場合はセレクタが外れ、
置き換えなかった場合はセレクタも含めてそのまま残ります。報告の `original()` にもセレクタが含まれます。

**出力は必ず JIS X 0213 の範囲になりますか。**
`isFullyConverted()` が `true` のときだけです。変換不可の文字は入力のまま残ります。

**どのくらい速いですか。メモリはどのくらい使いますか。**
開発者の手元の環境（2コア4スレッドのノートPC、Windows、Temurin 17）で [性能の計測](#性能の計測) を実行した目安は次のとおりです。
環境によって大きく変わるので、必要なら自分の環境で測ってください。

| 処理 | 目安 |
|---|---|
| 最初の `getDefault()` でのデータの読み込み | 約1秒、ヒープ約40MB（1回だけ） |
| 短い文字列（8〜31字、MJ文字2%）の変換 | 1スレッドで約55万件/秒、4スレッドで約157万件/秒 |
| 長い文章（MJ文字1%）の変換 | 約1,400万字/秒（1,000万字で約0.7秒） |
| MJ文字だけの文章の変換 | 置き換わる字だけで約200万字/秒、変換不可の字だけで約400万字/秒 |

- 処理時間は文章の長さにほぼ比例します。MJ文字が多いほど、1件ごとに結果を作るため遅くなります。
- 結果（`ShrinkResult`）は、変換後の文字列に加えて、置き換え・変換不可1件ごとにオブジェクトを持ちます。
  MJ文字だけの100万字の文章では、結果が約50MBのヒープを使います。非常に長い文章でMJ文字が多い場合は、分けて変換してください。
- `MjShrinker` は不変でスレッドセーフなので、1つのインスタンスを複数のスレッドで使い回してください。
  `load(ClassLoader)` は呼ぶたびにデータを読み込みます（2回目以降で約0.4秒）。

**`MjShrinker.load(ClassLoader)` はいつ使いますか。**
アプリケーションサーバーやプラグインの仕組みなどで、`mjshrink-core` と `mjshrink-data` が別のクラスローダーにある場合に使います。
通常は `getDefault()` で足ります。

**Unicode の正規化（NFC）をしてから渡すべきですか。**
本ライブラリは正規化を行いません。NFC は CJK互換漢字を統合漢字に変える（例: U+FA10 塚 → U+585A 塚）ため、
正規化すると、MJ文字図形名の判定や報告の位置が変わります。正規化が必要な場合は、その影響を確かめたうえで呼び出す側で行ってください。
「が」などが濁点と分かれている場合だけを直したいときは、次の質問の方法が使えます。

**「が」が「か」と濁点に分かれていて、濁点が変換不可になります。**
macOS で作ったファイル名などでは、「が」が「か」（U+304B）と結合用の濁点（U+3099）の2つに分かれていることがあります（NFD）。
本ライブラリは1つずつ判定するため、濁点 U+3099 は `NOT_MJ_CHARACTER` として報告します。
一方、半濁点 U+309A は「か゚」（JIS X 0213 の 1-04-87）などの結合文字列に使われるので範囲内として扱い、
分かれた「ぱ」（U+306F U+309A）は分かれたまま `isFullyConverted()` が `true` になります。

かなと濁点・半濁点の組だけを1文字に合成してから渡すと、どちらも1文字の「が」「ぱ」になります。
文字列全体を NFC にしないので、CJK互換漢字（塚 U+FA10 など）は変わりません。

```java
private static final Pattern KANA_WITH_MARK =
        Pattern.compile("[\\u3041-\\u3096\\u309D\\u30A1-\\u30FA\\u30FD][\\u3099\\u309A]");

/** かなと、それに続く結合用の濁点・半濁点の組だけを NFC で1文字にする。 */
static String composeKanaMarks(String s) {
    return KANA_WITH_MARK.matcher(s).replaceAll(
            m -> Matcher.quoteReplacement(Normalizer.normalize(m.group(), Normalizer.Form.NFC)));
}

MjShrinker.getDefault().shrink(composeKanaMarks(text));
```

- 1文字にできない組（「か゚」など）は、そのまま残ります。
- 合成すると文字列の長さが変わるため、報告の位置（`start`・`end`）は合成した後の文字列での位置になります。元の文字列はそのまま保存しておいてください。

## オプション

既定（`MjShrinker.getDefault()`）は、IPAの参照プログラムと同じ結果です。次のオプションは、`withOptions` で明示的に指定したときだけ働きます。
設計と決定事項は [docs/options-design.md](docs/options-design.md) にあります。

```java
MjShrinker s = MjShrinker.getDefault().withOptions(ShrinkOptions.builder()
        .enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2, FallbackSource.DICTIONARY_RELATED)
        .chooser(CandidateChooser.SINGLE_ONLY)     // 既定。置き換え先が1種類のときだけ選ぶ
        .replaceMs932Symbols(true)                 // ～ → 〜 など10字
        .jisRange(JisRange.IPA_JISX0213_UCS)       // 既定
        .build());
s.shrink(Character.toString(0x3B0C)).text();       // "景"（辞書類等による関連字）
```

- `withOptions` は新しいインスタンスを返します。元のインスタンスは変わりません。データは共有するので、作るのは速い（全部有効で約0.1秒）です。
  オプションは引き継がず、指定したものに置き換わります。
- `decide`・`decisions` も、オプションを含めた判定を返します。

### 既定で使わない情報源（`FallbackSource`）

既定ポリシーで `NO_CANDIDATE` になる字（31,265字）にだけ使います。ほかの字の結果は変わりません。指定した順に試します（`order` で変更）。

| 値 | 情報源 | 候補がある字 | 置き換える字（`SINGLE_ONLY`） |
|---|---|---|---|
| `KOKUJI_582_APPENDIX4_PART2` | 法務省告示582号別表第四 その二 | 6,173 | 4,828 |
| `DICTIONARY_RELATED` | 辞書類等による関連字 | 1,709 | 1,299 |
| `READING_SHAPE_ANALOGY` | 読み・字形による類推 | 406 | 406 |

- 全部を有効にすると、`NO_CANDIDATE` は 31,265字から 23,066字に減り、`AMBIGUOUS_FALLBACK` が 1,743字になります。
- 置き換えの根拠（`Basis`）は `FALLBACK_…` で、ラベルは「（オプション）…」で始まります（`Basis.isOption()`）。
- **戸籍の通達で「別字」とされた候補も除きません**（例: 㬌 → 景、褔 → 福）。システムで扱いやすい字に寄せることを優先した決定です。
  人名などで字の同一性が問題になる場合は、置き換えの記録（`Replacement`）を残し、人が確かめてください。
- 1つの情報源で選べなかった（`AMBIGUOUS_FALLBACK`）場合は、あとの情報源を試さず止めます。

**候補の選び方（`CandidateChooser`）**

| 値 | 選び方 |
|---|---|
| `SINGLE_ONLY`（既定） | 置き換え先が1種類のときだけ選ぶ |
| `FIRST_RANK` | その二では、第1順位の置き換え先が1種類のときだけ選ぶ（全部有効で 5,715字）。ほかの情報源では `SINGLE_ONLY` と同じ |

独自の選び方も渡せます。候補（`Candidate`）には、置き換え先・面区点番号・情報源・順位・漢字施策・JIS水準が入っています。

```java
CandidateChooser joyoFirst = (mjName, source, candidates) -> {
    List<Candidate> joyo = candidates.stream().filter(c -> c.kanjiPolicy().equals("常用漢字")).toList();
    return joyo.size() == 1 ? Optional.of(joyo.get(0)) : CandidateChooser.SINGLE_ONLY.choose(mjName, source, candidates);
};
```

### MS932 系の記号（`replaceMs932Symbols`）

Windows（MS932）で入力される次の10字を、JIS系の字に置き換えます。根拠は `Basis.MS932_SYMBOL`、`mjName()` は空です。

| 元の字 | 置き換え先 | 元の字 | 置き換え先 |
|---|---|---|---|
| ～ U+FF5E | 〜 U+301C | ￢ U+FFE2 | ¬ U+00AC |
| － U+FF0D | − U+2212 | ￤ U+FFE4 | ¦ U+00A6 |
| ― U+2015 | — U+2014 | ＼ U+FF3C | \ U+005C |
| ￠ U+FFE0 | ¢ U+00A2 | ＇ U+FF07 | ' U+0027 |
| ￡ U+FFE1 | £ U+00A3 | ＂ U+FF02 | " U+0022 |

置き換え先には MS932 で書き出せない字があります（〜 − など）。受け取る側が MS932 なら、有効にしないでください。

### JIS X 0213 の範囲（`JisRange`）

| 値 | 範囲 |
|---|---|
| `IPA_JISX0213_UCS`（既定） | 参照プログラム同梱の `JISX0213_UCS.json` と ASCII・半角カタカナ。全角英数字は範囲外 |
| `JDK_SJIS_0213` | JDK の `x-SJIS_0213` で往復できる字。全角英数字・～ などを範囲内として残す。‾ U+203E と ¥ U+00A5 は範囲外 |
| `JisRange.custom(名前, 判定)` | 利用者が与える |

- 範囲内の字は、記号の置き換えより優先してそのまま残します（`JDK_SJIS_0213` では ～ は置き換えず、― は置き換えます）。
- 異体字セレクタ付きの字は、範囲に関係なく縮退マップで判定します。
- 置き換え先が選んだ範囲にない場合は、置き換えずに `REPLACEMENT_OUT_OF_RANGE` として報告します。
  たとえば MS932 で書き出せる字だけを範囲にすると、「鷗」（U+9DD7）のように置き換え先が MS932 にない字は変換不可になります
  （既定ポリシーで置き換える 27,584字のうち 6,989字）。そのため `isFullyConverted()` が `true` なら、出力の字はすべて範囲内です。
  `IPA_JISX0213_UCS`・`JDK_SJIS_0213` では、置き換え先はすべて範囲内なので起きません。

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

## 変換結果の互換性とバージョンの付け方

名寄せなどで変換結果を保存して突き合わせる場合、API が同じでも変換結果が変わると、既存のデータと突き合わなくなります。
そのため、バージョン番号は公開APIの互換性に加えて、**既定（`MjShrinker.getDefault()`）の変換結果が変わるかどうか**で付けます。

| 変更の内容 | 上げる番号 |
|---|---|
| 既定の変換結果が変わる変更 | メジャー |
| 縮退マップ・MJ文字情報一覧表・JIS X 0213 の表などのデータの版を上げ、既定の変換結果が変わる場合 | メジャー |
| 公開APIの互換性のない変更 | メジャー |
| 既定の変換結果を変えない追加（新しいオプション、新しいメソッドなど） | マイナー |
| 既定の変換結果を変えないバグ修正、文書の修正 | パッチ |

- **1.0 より前（0.x）は、マイナーバージョンでも互換性のない変更をすることがあります。**
  たとえば 0.3.0 では、`Replacement.mjName()` の戻り値を `String` から `Optional<String>` に変えました。
  0.x を使う場合は、バージョンを固定し、上げるときは [GitHub の Releases](https://github.com/automanager-site/mjshrink/releases) で変更点を確かめてください。
- オプション（`withOptions`）を指定したときの結果は、上の「既定の変換結果」に含めません。
  ただし、オプションの結果を変える変更も Releases に書きます。
- この方針は、テストと CI で確かめています（[変換結果と公開APIの確認](#変換結果と公開apiの確認)）。
  全字の変換結果が記録と変わったとき、または公開APIに互換性のない変更があったときは、ビルドが止まります。
- 1.0 は、この方針を守れる状態になってから出します（[docs/roadmap.md](docs/roadmap.md)）。

### 使っている版を確かめる

変換結果を保存する場合は、どの版で変換したかも一緒に記録しておくと、後から突き合わせ直すときに役立ちます。
データの版は `dataProperties()` で、ライブラリのバージョンは jar に入っている `pom.properties` で確かめられます。

```java
MjShrinker shrinker = MjShrinker.getDefault();
Map<String, String> data = shrinker.dataProperties();
data.get("shrinkMap.version");   // "1.2.0"  … MJ縮退マップの版
data.get("mji.version");         // "006.02" … MJ文字情報一覧表の版
data.get("jisx0213.sha256");     // JIS X 0213 の表の元ファイルの SHA-256

Properties p = new Properties();
try (InputStream in = MjShrinker.class.getResourceAsStream(
        "/META-INF/maven/site.automanager/mjshrink-core/pom.properties")) {
    p.load(in);
}
p.getProperty("version");        // "0.3.0" … mjshrink-core のバージョン
```

`dataProperties()` のキーは、ほかに各ファイルの `*.file`・`*.sha256`・`*.entries` と `shrinkMap.issued` があります。

## データの出典と帰属表示

`mjshrink-data` のデータは、次のIPA（独立行政法人情報処理推進機構）の著作物を加工したものです。
いずれも [CC BY-SA 2.1 JP](https://creativecommons.org/licenses/by-sa/2.1/jp/) で提供されています。

- **MJ縮退マップ Ver.1.2.0**（2018-01-26）— IPA — <https://moji.or.jp/mojikiban/map/>
  → `mjshrinkmap.tsv`（JSONを、候補1件を1行とするTSVに展開。値は変更していない）
- **MJ文字情報一覧表 Ver.006.02** — IPA — <https://moji.or.jp/mojikiban/mjlist/>
  → `mji.tsv`（「MJ文字図形名」「実装したUCS」「実装したMoji_JohoコレクションIVS」「実装したSVS」の4列を取り出した。値は変更していない）

JIS X 0213 の表（`jisx0213.tsv`）は `mjshrink-data` ではなく `mjshrink-core` に含まれます（0.1.0 では `mjshrink-data` に入っていました）。
IPAの参照プログラム MJ2JISX0213 同梱の `JISX0213_UCS.json`（MIT License、Copyright (c) 2015 IPA）をTSVに展開したもので、
実行時に次の2つに使います。

- 候補の選択: 参照プログラムが使う「JIS水準」「漢字施策」は縮退マップに含まれないため、この表から候補に付け加えます。
- JIS X 0213 の範囲の判定: 異体字セレクタのない字がこの表にあれば、置き換えずにそのまま残します。

内容は参照プログラムの当時のまま（常用漢字2,135字・人名用漢字862字）で、更新していません。
`dataProperties()` は、`mjshrink-data` の生成元と、この表の生成元（`jisx0213.*`）をまとめて返します。

**データを改変して配布する場合は、CC BY-SA が継承されます。** 改変後のデータにも同じ（または互換の）ライセンスを適用し、
IPAの著作物であること、加工したこと、ライセンスを表示してください。詳しくは [LICENSE-DATA](LICENSE-DATA) を参照してください。
`mjshrink-data` の jar の `META-INF` にも、同じ表示（`LICENSE-DATA`、`NOTICE`）を同梱しています。
`mjshrink-data` の jar に入っているのは CC BY-SA 2.1 JP のデータだけです。

アプリケーションに組み込んで配布する場合は、jar の `META-INF` にある表示（`LICENSE`、`LICENSE-DATA`、`NOTICE`、
`third_party/mj2jisx0213/LICENSE`）が失われないようにしてください。依存ライブラリを1つの jar にまとめるツール
（maven-shade-plugin など）では、設定によって `META-INF` のファイルが落ちたり、同じ名前のファイルが上書きされたりします。

IPAが公開している「MJ縮退マップ 一意な変換表」はリポジトリに同梱していません（突き合わせの際に手元に取得します）。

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

## ビルド

Maven のインストールは不要です。Maven Wrapper（`mvnw` / `mvnw.cmd`）が Maven 3.9.16 を取得して使います。JDK 17 以降が必要です（[使い始める](#使い始める)）。

```powershell
.\mvnw.cmd verify      # ビルドとテスト
.\mvnw.cmd install     # ローカルのMavenリポジトリにインストール
```

macOS・Linux では `./mvnw` を使います。

### 変換結果と公開APIの確認

`verify` では、[変換結果の互換性とバージョンの付け方](#変換結果の互換性とバージョンの付け方)を守れているかを、次の2つで確かめます。

**全字の変換結果（`ResultsFingerprintTest`）**

既定と5つのオプションの設定それぞれで、次の結果を1行ずつの文字列にし、その SHA-256 と結果の種類ごとの件数を
[`expected-results.properties`](mjshrink-core/src/test/resources/site/automanager/mjshrink/expected-results.properties) の記録と比べます。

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

GitHub Actions（[.github/workflows/ci.yml](.github/workflows/ci.yml)）で、main へのプッシュとプルリクエストのたびに次を実行します。

- Windows と Linux で、既定の文字コードを MS932 と UTF-8 にしたテスト（Java 17）。テストが実際にその文字コードで動いたことも確かめます
- Java 21 でのテスト
- Javadoc の生成（警告があれば失敗）

一意な変換表との突き合わせは、変換表をリポジトリに置かないため CI では実行しません。データを生成し直したときは、手元で実行してください。

## Maven Central への公開

`mjshrink-parent`・`mjshrink-core`・`mjshrink-data`・`mjshrink` を公開しています（`mjshrink-tools` は公開しません）。
0.3.0 を 2026-12-14 に公開しました。署名の GPG 鍵のフィンガープリントは `A6ECB37044B9B9C0B7981E8E80DA36C1A408A46E` です（keyserver.ubuntu.com）。
`v` で始まるタグをプッシュすると、GitHub Actions（[.github/workflows/release.yml](.github/workflows/release.yml)）が
テスト・署名を行って Central Portal にアップロードします。**公開（Publish）は自動では行いません。** Central Portal の画面で確かめてから公開します。

### 最初に1回だけ行う準備

1. [Central Portal](https://central.sonatype.com/) にアカウントを作り、名前空間 `site.automanager` を登録する。
   表示された確認用の文字列を、`automanager.site` の DNS に TXT レコードとして追加し、確認（Verify）する。
2. Central Portal の「View Account」→「Generate User Token」で、トークン（ユーザー名とパスワード）を作る。
3. 署名用の GPG 鍵を作り、公開鍵を鍵サーバーに送る。

   ```powershell
   gpg --full-generate-key
   gpg --keyserver keyserver.ubuntu.com --send-keys <鍵ID>
   gpg --armor --export-secret-keys <鍵ID>    # Secrets に登録する秘密鍵
   ```

4. GitHub のリポジトリの Settings → Environments で `maven-central` を作り、次の Secrets を登録する。

   | 名前 | 値 |
   |---|---|
   | `MAVEN_CENTRAL_USERNAME` | トークンのユーザー名 |
   | `MAVEN_CENTRAL_PASSWORD` | トークンのパスワード |
   | `MAVEN_GPG_PRIVATE_KEY` | `gpg --armor --export-secret-keys` の出力（全体） |
   | `MAVEN_GPG_PASSPHRASE` | 秘密鍵のパスフレーズ |

### 公開のたびに行うこと

1. すべての POM のバージョンを公開するバージョンにし（`-SNAPSHOT` なし）、コミットする（例: `.\mvnw.cmd versions:set "-DnewVersion=0.4.0" "-DgenerateBackupPoms=false"`）。
2. `v` + バージョンのタグ（例: `v0.3.0`）を付けてプッシュする。タグとバージョンが違えばワークフローは止まります。
3. Central Portal の Deployments で、検証（Validated）が通ったことと中身を確かめ、「Publish」を押す。公開したバージョンは取り消せません。
4. 公開したら、すべての POM のバージョンを次の版の `-SNAPSHOT` にし、親 POM の `mjshrink.api.baseline` を公開したバージョンにする
   （`mjshrink.api.breakOnIncompatible` を `false` にしていた場合は `true` に戻す）。Maven Central に反映されてから（数十分）コミットする。

手元で公開用の束の中身だけを確かめる（署名・アップロードしない）場合:

```powershell
.\mvnw.cmd -P release deploy -Dgpg.skip "-Dmjshrink.central.skipUpload=true"
```

`target/central-publishing/central-bundle.zip` に出力されます。

## ライセンス

- `mjshrink-core`、`mjshrink-tools`、およびデータ以外の部分: MIT License（[LICENSE](LICENSE)、Copyright (c) 2026 automanager-site）
- `mjshrink-data`: CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)）
- `mjshrink`: 自身は MIT License。依存する `mjshrink-data` は CC BY-SA 2.1 JP のため、jar の `META-INF` に両方のライセンス表示を入れています
- 次の部分は IPA の参照プログラム MJ2JISX0213（MIT License、Copyright (c) 2015 Information-technology Promotion Agency, Japan）に由来します。
  ライセンス全文は [third_party/mj2jisx0213/LICENSE](third_party/mj2jisx0213/LICENSE) にあり、`mjshrink-core`・`mjshrink`・`mjshrink-tools` の jar の `META-INF/third_party/mj2jisx0213/LICENSE` にも同梱しています。
  いずれも `mjshrink-core` に含まれます。
  - `UniqueSelection`（選択アルゴリズムの移植）
  - `exceptions.tsv`（例外リスト）
  - `jisx0213.tsv`（JIS X 0213 と UCS の対応・JIS水準・漢字施策）

詳しくは [NOTICE](NOTICE) を参照してください。
