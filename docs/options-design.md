# 設計案: 既定で使わない情報源を有効にするオプション

状態: **設計案（0.1版では未実装）**

## 背景

既定ポリシーは、IPAの参照プログラム MJ2JISX0213 の「一意な変換」を忠実に再現します。
そのため、MJ縮退マップにある次の3つの情報源は使いません。

| 情報源 | JSON 1.2.0 のキー | 件数（字／候補） | 性質 |
|---|---|---|---|
| 辞書類等による関連字 | `辞書類等による関連字` | 12,335字／15,958候補 | 複数の候補が並ぶことが多い。別の字（例: MJ031883 の「源」）も含む |
| 読み・字形による類推 | `読み・字形による類推` | 413字／413候補 | 類推であり、根拠は弱い |
| 法務省告示582号別表第四 その二 | `法務省告示582号別表第四`（`表`=`二`） | 7,562候補 | 第1順位・第2順位がある |

既定ポリシーで変換不可（`NO_CANDIDATE`）となる 31,265字の中には、これらの情報源にだけ候補がある字があります
（例: MJ059589 は辞書類等による関連字に 衛・衞 の2候補だけを持つ）。
利用者がそれを承知で、より多くの字を置き換えたい場合のためのオプションを設けます。

## 方針

1. **既定の結果は変えない。** オプションは、既定ポリシーで `NO_CANDIDATE` になった字にだけ適用する。
   既定ポリシーで置き換えた字や、例外リストで変換先なしとされた字（`EXCLUDED_BY_EXCEPTION_LIST`）には適用しない。
2. **明示的に有効にしたものだけを使う。** 情報源ごとに有効・無効を選ぶ。既定はすべて無効。
3. **複数の候補から勝手に1つを選ばない。** 候補が1つに決まらない場合は、変換不可のまま「候補の一覧」を報告する。
   選び方を利用者が与えた場合だけ、それに従う。
4. **根拠を区別して報告する。** 既定ポリシーの根拠とは別の `Basis` を使い、どの情報源から選んだかが結果から分かるようにする。
5. **一意な変換表との突き合わせは、既定ポリシーについてだけ行う。** オプションを有効にした結果は、一意な変換表とは一致しない。

## API案

```java
ShrinkOptions options = ShrinkOptions.builder()
        .enable(FallbackSource.KOKUJI_582_APPENDIX4_PART2)  // 告示582号別表第四 その二
        .enable(FallbackSource.DICTIONARY_RELATED)          // 辞書類等による関連字
        .enable(FallbackSource.READING_SHAPE_ANALOGY)       // 読み・字形による類推
        .order(FallbackSource.KOKUJI_582_APPENDIX4_PART2,   // 試す順（省略時は上から順）
               FallbackSource.DICTIONARY_RELATED,
               FallbackSource.READING_SHAPE_ANALOGY)
        .chooser(CandidateChooser.SINGLE_ONLY)              // 候補が1つのときだけ置き換える（既定）
        .build();

MjShrinker shrinker = MjShrinker.getDefault().withOptions(options);  // 元のインスタンスは変わらない
```

### 追加する型

- `FallbackSource`（enum）: `KOKUJI_582_APPENDIX4_PART2`、`DICTIONARY_RELATED`、`READING_SHAPE_ANALOGY`
- `Basis` に追加: `FALLBACK_KOKUJI_582_APPENDIX4_PART2`、`FALLBACK_DICTIONARY_RELATED`、`FALLBACK_READING_SHAPE_ANALOGY`
  （`label()` は「（オプション）辞書類等による関連字」のように、既定ポリシーの根拠と区別できるものにする）
- `UnconvertibleReason` に追加: `AMBIGUOUS_FALLBACK`（オプションの情報源に候補が複数あり、選べなかった）
- `Unconvertible` に追加: `List<Candidate> candidates()`（`AMBIGUOUS_FALLBACK` のときの候補の一覧。それ以外は空）
- `CandidateChooser`（関数型インターフェース）:
  `Optional<Candidate> choose(String mjName, FallbackSource source, List<Candidate> candidates)`
  - `SINGLE_ONLY`（既定）: 候補が1つならそれ、2つ以上なら選ばない
  - `FIRST_RANK`（告示582号その二のみ意味を持つ）: 第1順位が1つならそれ
  - 利用者が独自の選び方を渡すこともできる（例: 常用漢字を優先する）

### 判定の手順

```
既定ポリシーの判定
  ├─ 置き換え / EXCLUDED_BY_EXCEPTION_LIST / UNDETERMINED → そのまま返す
  └─ NO_CANDIDATE
       └─ 有効な情報源を order の順に試す
            ├─ 候補なし → 次の情報源へ
            ├─ chooser が1つ選んだ → 置き換え（根拠 FALLBACK_*）
            └─ chooser が選ばなかった → AMBIGUOUS_FALLBACK（候補の一覧付き）で終了
       （すべての情報源で候補なし → NO_CANDIDATE のまま）
```

## 決めておく必要のある点（実装前に確認したい事項）

1. **別字の除外を適用するか。** 参照プログラムは、戸籍の「付記: 別字」とされたUCSを辞書類等による関連字からも除いている
   （既定ポリシーでは辞書類を使わないため影響しない）。オプションでも同じく除くのが自然だと考えるが、確認したい。
2. **JIS X 0213 の範囲外の候補の扱い。** 縮退マップの候補は JIS X 0213 の面区点番号を持つため範囲内と想定しているが、
   実装時に全候補を検査し、範囲外があれば候補から除く。
3. **候補が複数あるときに、候補の一覧をどこまで返すか。** MJ文字図形名ごとの判定（`decide`）でも返すかどうか。
4. **告示582号その二の第1順位・第2順位**: その二で第1順位が1つだけある場合に、`SINGLE_ONLY` でも選んでよいか（既定の `chooser` をどちらにするか）。
5. **オプション有効時の `decisions()` の扱い。** 既定ポリシーの判定だけを返すか、オプション込みの判定を返すか。

---

# 別の論点: MS932 系の記号と、JIS X 0213 の範囲を判定する変換表

状態: **検討事項（0.1版では未実装）**。上の「既定で使わない情報源」とは別のオプションとして、0.3版で検討する。

## 背景

Windows で入力・保存されたテキストを MS932（windows-31j）で読むと、一部の記号が JIS系とは別の符号位置（多くは全角形）になる。
0.1版では、これらは MJ文字でも JIS X 0213 の文字（`JISX0213_UCS.json` の範囲）でもないため、
勝手に置き換えずに `NOT_MJ_CHARACTER` として報告する（テスト: `EncodingPitfallsTest`）。
実務ではこれらがよく混ざるため、変換不可の報告の多くを占めるおそれがある。

| MS932 系 | JIS 系（JIS X 0213 の面区点番号） | 0.1版の結果 |
|---|---|---|
| ～ U+FF5E（全角チルダ） | 〜 U+301C（1-01-33） | `NOT_MJ_CHARACTER` |
| － U+FF0D（全角ハイフンマイナス） | − U+2212（1-01-61） | `NOT_MJ_CHARACTER` |
| ― U+2015（水平線） | — U+2014（1-01-29） | `NOT_MJ_CHARACTER` |
| ￠ U+FFE0 | ¢ U+00A2（1-01-81） | `NOT_MJ_CHARACTER` |
| ￡ U+FFE1 | £ U+00A3（1-01-82） | `NOT_MJ_CHARACTER` |
| ￢ U+FFE2 | ¬ U+00AC（1-02-44） | `NOT_MJ_CHARACTER` |
| ￤ U+FFE4 | ¦ U+00A6（1-09-05） | `NOT_MJ_CHARACTER` |
| ＼ U+FF3C | \ U+005C（1-01-32） | `NOT_MJ_CHARACTER` |

- MS932 の 0x8161 は ∥（U+2225）、JIS系の対応では ‖（U+2016）になる。どちらも JIS X 0213 にある
  （1-02-52 と 1-01-34）ため、0.1版ではどちらもそのまま残す。
- 置き換え後の JIS 系の記号（〜 − — など）は、MS932 では表せない（JDK の windows-31j で「?」になることを確認）。
  変換後のテキストを MS932 で扱う相手に渡す場合は、置き換えがかえって事故の原因になる。

### JDK の文字コードでの扱い（Temurin 17.0.21.1 で確認）

| 字 | Shift_JIS | windows-31j | EUC-JP | x-SJIS_0213 |
|---|---|---|---|---|
| 〜 U+301C | ○ | ✕ | ○ | ○ |
| ～ U+FF5E | ✕ | ○ | ○ | ○（1-02-18） |
| − U+2212 | ○ | ✕ | ○ | ○ |
| － U+FF0D | ✕ | ○ | ✕ | ○（1-02-17） |
| — U+2014 | ○ | ✕ | ○ | ○ |
| ― U+2015 | ✕ | ○ | ✕ | ✕ |

（○: 書き出して読み戻すと同じ字になる、✕: 「?」になる）

## 論点1: MS932 系の記号を JIS 系の記号に置き換えるオプション

上の表の左の列を右の列に置き換えるオプション。上の「方針」と同じく、次のようにする。

- 既定は無効。有効にした場合だけ置き換える。
- 根拠を区別して報告する（例: `Basis.MS932_SYMBOL`、`label()` は「（オプション）MS932 系の記号」）。
- 一意な変換表との突き合わせの対象にしない（MJ文字ではないため、もともと対象外）。

```java
ShrinkOptions options = ShrinkOptions.builder()
        .replaceMs932Symbols(true)   // ～→〜、－→−、―→— など
        .build();
```

## 論点2: JIS X 0213 の範囲を判定する変換表

JIS X 0213 の面区点番号と UCS の対応は、変換表によって違う。確認した範囲では、次の5つが違った。

| 面区点番号 | `JISX0213_UCS.json`（IPA、0.1版で使用） | JDK の x-SJIS_0213 |
|---|---|---|
| 1-01-32 | U+005C（\） | U+FF3C（＼）を書き出せる |
| 1-02-15 | U+0027（'） | U+FF07（＇） |
| 1-02-16 | U+0022（"） | U+FF02（＂） |
| 1-02-17 | U+002D（-） | U+FF0D（－） |
| 1-02-18 | U+007E（~） | U+FF5E（～） |

0.1版は IPA の表で判定するので、～ や － は範囲外として報告する。一方、JDK の x-SJIS_0213 で書き出す相手には、
これらはそのまま渡せる。どちらが正しいかは、変換後のテキストを受け取るシステムが使う変換表で決まる。

判定に使う表を選べるようにする案:

```java
ShrinkOptions options = ShrinkOptions.builder()
        .jisRange(JisRange.IPA_JISX0213_UCS)   // 既定（0.1版と同じ）
        // .jisRange(JisRange.JDK_SJIS_0213)   // JDK の x-SJIS_0213 で書き出せる字を範囲内とする
        // .jisRange(JisRange.custom(set))     // 利用者が範囲を与える
        .build();
```

## この節の確認事項

1. **置き換え表の範囲と出典。** 上の8字で足りるか（＇ U+FF07、＂ U+FF02 を含めるか）。
   対応の根拠に何を使うか（JIS X 0213 と MS932 の対応表など）と、その表のライセンス。
2. **`Replacement.mjName()` の扱い。** MS932 系の記号は MJ文字ではないため MJ文字図形名がない。
   `Optional` にするか、置き換えの種類を表す別の型を設けるか（公開APIの変更になる）。
3. **範囲を判定する表を選べるようにするか。** 選べる場合に、既定は IPA の表のままでよいか。
   また、IPA の表と JDK の x-SJIS_0213 の違いが上の5つだけかどうかを、実装時に全件で確認する。
4. **論点1と論点2の組み合わせ。** たとえば JDK の表を選んだ場合、～ は範囲内になるため置き換えは不要になる。
   両方を有効にしたときに、どちらを優先するか。
