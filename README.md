MJ縮退マップ（MJ Shrink Map）に基づき、文字情報基盤の文字を JIS X 0213 に縮退するJavaライブラリ

# mjshrink

文字情報基盤（MJ）の文字を含む文字列を、IPAの「MJ縮退マップ」に基づいて JIS X 0213 の範囲の文字に置き換えます。

- 置き換えた文字ごとに、位置・元の字・MJ文字図形名・置き換え先・根拠の種類を返します。
- 置き換えられない文字は勝手に変えず、理由とともに報告します。
- 異体字セレクタ（IVS・SVS）付きの文字は、セレクタまで含めて1文字として扱います。セレクタだけがちぎれることはありません。
- 候補の選び方（既定ポリシー）は、IPAの参照プログラム MJ2JISX0213 の「一意な変換」を忠実に再現しています。
  IPAの「MJ縮退マップ 一意な変換表」Ver.1.2.0 と全58,862字で一致することを確認しています（[突き合わせ](#一意な変換表との突き合わせ)）。

バージョン 0.1.1。Java 17 以降。Maven Central には公開していません。今後の予定は [docs/roadmap.md](docs/roadmap.md) にあります。

## モジュール

| artifactId | 内容 | ライセンス |
|---|---|---|
| `mjshrink-core` | 変換エンジンと、JIS X 0213 の表（IPAの参照プログラム由来）。外部ライブラリへの依存なし | MIT |
| `mjshrink-data` | MJ縮退マップ・MJ文字情報一覧表を加工したデータ | CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)） |
| `mjshrink-tools` | データの生成ツールと、一意な変換表との突き合わせツール | MIT |

`mjshrink-core` は実行時に `mjshrink-data` を必要としますが、ライセンスが異なるため依存関係には含めていません。
利用する側で両方を追加してください。

## 使い始める

### 必要なもの

- **JDK 17 以降**（Eclipse Temurin 17 で確認しています）。jshell・javac を含む JDK が必要です。
- **環境変数 `JAVA_HOME`** を設定する場合は、JDK 17 以降のフォルダを指していること。Maven は `JAVA_HOME` があればその JDK を、なければ PATH 上の `java` を使います。
- **Git**（ソースの取得に使います）。
- **初回だけネット接続**。Maven Wrapper が Maven 3.9.16 の本体を、Maven がプラグインと依存ライブラリをダウンロードします。
- Maven のインストールは不要です。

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

### 1. ソースを取得する

```powershell
git clone https://github.com/automanager-site/mjshrink.git
```

```powershell
cd mjshrink
```

### 2. ローカルのMavenリポジトリにインストールする

Maven Central に公開していないため、手元でビルドしてローカルのMavenリポジトリ（`%USERPROFILE%\.m2\repository`）に入れます。

```powershell
.\mvnw.cmd install
```

- 初回はダウンロードがあるため時間がかかります。Maven の本体は `%USERPROFILE%\.m2\wrapper\dists` に置かれます。
- テストも実行されます。省く場合は `.\mvnw.cmd install -DskipTests` です。
- PowerShell では、`.\` を付けずに `mvnw.cmd` と打つと「認識されません」というエラーになります。

### 3. 動作を確かめる

jshell で、インストールした2つの jar を読み込み、「髙橋」が「高橋」になることを確かめます。

```powershell
$M = "$env:USERPROFILE\.m2\repository\site\automanager"
jshell --class-path "$M\mjshrink-core\0.1.1\mjshrink-core-0.1.1.jar;$M\mjshrink-data\0.1.1\mjshrink-data-0.1.1.jar" docs\check-install.jsh
```

`OK mjshrink MJ028902 -> U+9AD8, shrinkMap 1.2.0` と表示されれば成功です。
（[docs/check-install.jsh](docs/check-install.jsh) は、コンソールの文字コードに左右されないよう、ASCII の文字だけで書いています）

### 4. 自分のプロジェクトに追加する

`mjshrink-core` と `mjshrink-data` の**両方**が必要です（ライセンスが異なるため、core は data に依存していません）。

**Maven**

```xml
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-core</artifactId>
  <version>0.1.1</version>
</dependency>
<dependency>
  <groupId>site.automanager</groupId>
  <artifactId>mjshrink-data</artifactId>
  <version>0.1.1</version>
</dependency>
```

**Gradle**（Gradle 8.7 で確認しています）

ローカルのMavenリポジトリから取り込むため、`repositories` に `mavenLocal()` を加えます。
`mjshrink-data` はデータだけでクラスを含まないため、`runtimeOnly` で足ります。

```groovy
repositories {
    mavenLocal()
    mavenCentral()   // ほかの依存ライブラリ用
}

dependencies {
    implementation 'site.automanager:mjshrink-core:0.1.1'
    runtimeOnly 'site.automanager:mjshrink-data:0.1.1'
}

tasks.withType(JavaCompile).configureEach {
    options.encoding = 'UTF-8'   // 日本語を書いたソースを UTF-8 として読む（つまずきやすい点を参照）
}
```

**jar を直接使う**（ビルドツールを使わない場合）

2つの jar（`mjshrink-core-0.1.1.jar`、`mjshrink-data-0.1.1.jar`）をクラスパスに置きます。
コンパイルには core だけ、実行には両方が必要です。

```powershell
javac -encoding UTF-8 -cp mjshrink-core-0.1.1.jar -d classes src\example\Hello.java
```

```powershell
java -cp "classes;mjshrink-core-0.1.1.jar;mjshrink-data-0.1.1.jar" example.Hello
```

**モジュールシステム（JPMS）**

jar に `module-info` はなく、自動モジュールとして次の名前を付けています。

| jar | モジュール名 |
|---|---|
| `mjshrink-core` | `site.automanager.mjshrink` |
| `mjshrink-data` | `site.automanager.mjshrink.data` |

`module-info.java` には core だけを書き、2つの jar をモジュールパスに置きます。
data を `requires` に書かなくても、モジュールパスにあれば読み込まれます（自動モジュールは、1つが使われると、モジュールパス上のほかの自動モジュールも一緒に読み込まれるため）。

```java
module example {
    requires site.automanager.mjshrink;
}
```

```powershell
javac -encoding UTF-8 --module-path mjshrink-core-0.1.1.jar -d classes src\module-info.java src\example\Hello.java
```

```powershell
java --module-path "classes;mjshrink-core-0.1.1.jar;mjshrink-data-0.1.1.jar" -m example/example.Hello
```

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
    rep.mjName();         // "MJ028902" … MJ文字図形名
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
- JIS X 0213 の範囲は、参照プログラム同梱の `JISX0213_UCS.json`（11,233字）で判定します。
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
| `NO_CANDIDATE` | MJ文字だが、既定ポリシーで使う情報源に候補がない（参照プログラムの「候補なし」）。全58,862字のうち31,265字 | あり | 人が字形を確かめて決める |
| `EXCLUDED_BY_EXCEPTION_LIST` | 参照プログラムの例外リストで、変換先「＿」（U+FF3F）とされている（13字）。「＿」には置き換えない | あり | 人が確かめて決める |
| `UNDETERMINED` | 参照プログラムの手順では変換先が定まらない（Ver.1.2.0 のデータでは該当なし） | あり | 人が確かめて決める |
| `UNKNOWN_VARIATION_SEQUENCE` | セレクタ付きの組み合わせが、MJ文字情報一覧表にない | なし | セレクタを外して扱ってよいかを判断する |
| `NOT_MJ_CHARACTER` | MJ文字でも JIS X 0213 の文字でもない（ASCII と JIS X 0201 の半角カタカナは報告しない） | なし | 受け取る側のシステムで扱えるかを確かめる（[よくある質問](#よくある質問)） |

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
- 置き換えるオプションは、0.3版で検討します（[docs/options-design.md](docs/options-design.md)）。

**`NO_CANDIDATE` の字を何とか置き換えたいです。**
既定ポリシーは、IPAの参照プログラムと同じ情報源だけを使います。縮退マップには「辞書類等による関連字」などの候補がある字もありますが、
別の字を含むことがあるため、既定では使いません（例: MJ059589 の候補は 衛・衞 の2つで、どちらかに決められません）。
これらを明示的に有効にするオプションの設計案は [docs/options-design.md](docs/options-design.md) にあります（0.1版では未実装）。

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
本ライブラリは正規化を行いません。NFC は CJK互換漢字を統合漢字に変える（例: U+FA12 晴 → U+6674 晴）ため、
正規化すると、MJ文字図形名の判定や報告の位置が変わります。正規化が必要な場合は、その影響を確かめたうえで呼び出す側で行ってください。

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
0.1.1 時点の結果は **58,862字中 58,862字一致（不一致 0件）** です。
mjshrink で変換不可の字は、参照プログラムの表記（変換先「＿」U+FF3F・1-01-18、備考「候補なし」または「別紙参照」）に読み替えて比べます。

## ビルド

Maven のインストールは不要です。Maven Wrapper（`mvnw` / `mvnw.cmd`）が Maven 3.9.16 を取得して使います。JDK 17 以降が必要です（[使い始める](#使い始める)）。

```powershell
.\mvnw.cmd verify      # ビルドとテスト
.\mvnw.cmd install     # ローカルのMavenリポジトリにインストール
```

macOS・Linux では `./mvnw` を使います。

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

## ライセンス

- `mjshrink-core`、`mjshrink-tools`、およびデータ以外の部分: MIT License（[LICENSE](LICENSE)、Copyright (c) 2026 automanager-site）
- `mjshrink-data`: CC BY-SA 2.1 JP（[LICENSE-DATA](LICENSE-DATA)）
- 次の部分は IPA の参照プログラム MJ2JISX0213（MIT License、Copyright (c) 2015 Information-technology Promotion Agency, Japan）に由来します。
  ライセンス全文は [third_party/mj2jisx0213/LICENSE](third_party/mj2jisx0213/LICENSE) にあり、`mjshrink-core`・`mjshrink-tools` の jar の `META-INF/third_party/mj2jisx0213/LICENSE` にも同梱しています。
  いずれも `mjshrink-core` に含まれます。
  - `UniqueSelection`（選択アルゴリズムの移植）
  - `exceptions.tsv`（例外リスト）
  - `jisx0213.tsv`（JIS X 0213 と UCS の対応・JIS水準・漢字施策）

詳しくは [NOTICE](NOTICE) を参照してください。
