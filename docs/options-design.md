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
