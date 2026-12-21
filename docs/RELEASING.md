# Maven Central への公開

mjshrink を Maven Central に公開する人向けの手順です。ビルドとテストは [CONTRIBUTING.md](CONTRIBUTING.md) にあります。

`mjshrink-parent`・`mjshrink-core`・`mjshrink-data`・`mjshrink` を公開しています（`mjshrink-tools` は公開しません）。
0.4.0 を 2026-12-21 に公開しました（0.3.0 は 2026-12-14）。署名の GPG 鍵のフィンガープリントは `A6ECB37044B9B9C0B7981E8E80DA36C1A408A46E` です（keyserver.ubuntu.com）。
`v` で始まるタグをプッシュすると、GitHub Actions（[.github/workflows/release.yml](../.github/workflows/release.yml)）が
テスト・署名を行って Central Portal にアップロードします。**公開（Publish）は自動では行いません。** Central Portal の画面で確かめてから公開します。

## 最初に1回だけ行う準備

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

## 公開のたびに行うこと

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
