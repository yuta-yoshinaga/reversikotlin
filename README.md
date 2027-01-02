# ReversiKotlin

[![CI](https://github.com/yuta-yoshinaga/reversikotlin/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/yuta-yoshinaga/reversikotlin/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/yuta-yoshinaga/reversikotlin)](https://github.com/yuta-yoshinaga/reversikotlin/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

ブラウザで遊べるリバーシです。ルールの判定と CPU の思考は、Kotlin と Ktor で書いたサーバーが行います。

**[遊んでみる](https://reversikotlin.onrender.com/)**（しばらくアクセスがないとサーバーが止まるため、最初の表示に時間がかかることがあります。サーバーが止まっても、同じブラウザなら続きから遊べます）

<img src="docs/images/board.png" alt="対局中の画面" width="480">

## できること

- CPU との対戦（弱い・普通・やや強い・強い、先手か後手を選択）と、1 台での二人対戦
- 6×6 から 16×16 までの盤
- 置ける場所と、裏返せる石の数の表示（アシストモード）
- 直前に置かれた石の印と、CPU の強さごとの戦績（最後まで打った対局だけを数えます）
- 待った（1 手戻す。CPU との対局では自分の番まで戻ります。使った対局は戦績に数えません）
- 棋譜の表示
- ゲームの速さの変更と、終了アニメーションの切り替え
- キーボードでの操作。盤の上では矢印キーで動き、Enter で石を置きます
- 石、マス、枠線の色と、17 種類のテーマの変更
- 対局の再開。同じブラウザならページを再読み込みしたり、サーバーが再起動したりしても続きから遊べます

設定と戦績はブラウザに保存されます。アシストモード、ゲームスピード、ゲーム終了アニメ、テーマ、色は、対局を続けたまま変えられます。ほかの設定を変えると、確認のあとで新しい対局が始まります。

## 動かし方

### Kotlin で動かす

JDK 25 と Maven が必要です。リポジトリの直下でパッケージを作り、サーバーを起動します。

```sh
mvn package -DskipTests
PORT=8080 java -jar target/reversikotlin.jar
```

<http://localhost:8080/> を開きます。`public/` を読み込むため、リポジトリの直下で実行してください。`PORT` を省略すると 80 番ポートを使います。

### Docker で動かす

```sh
docker build -t reversikotlin .
docker run --rm -p 8080:8080 reversikotlin
```

## 仕組み

ブラウザは、押されたマスの座標をサーバーに送ります。サーバーは石を置けるかを判定し、CPU の手まで進めて、描画の指示を JSON で返します。対局はメモリ上のセッションに保存します。セッションが失われたときは、Cookie に保存した対局から作り直します。セッションは最後の利用から 24 時間で期限切れになり、最大 10,000 件まで保持します。

サーバーは次のように構成しています。

| 場所 | 役割 |
|---|---|
| `src/main/kotlin/reversi/Main.kt` | 起動処理と HTTP サーバーの待ち受け |
| `src/main/kotlin/reversi/domain/` | リバーシのルール、CPU、対局の状態 |
| `src/main/kotlin/reversi/usecase/` | 対局操作のユースケース |
| `src/main/kotlin/reversi/adapter/` | リクエストの解釈と応答の組み立て |
| `src/main/kotlin/reversi/infrastructure/` | HTTP ルート、Cookie、セッション、静的ファイル |
| `public/` | 画面（HTML、CSS、JavaScript） |

コードの説明は [API ドキュメント](https://yuta-yoshinaga.github.io/reversikotlin/) で読めます。`develop` にマージするたびに更新されます。

画面の `public/` は reversigo v2.0.0 の複製です。違いは `index.html` の起動行と `og:image` の 2 か所です。画面を直すときは [reversigo](https://github.com/yuta-yoshinaga/reversigo) 側を直してください。画面とサーバーの契約は [page-server-contract.md](https://github.com/yuta-yoshinaga/reversigo/blob/develop/docs/page-server-contract.md) を参照してください。

### Go 版との一致

`src/test/resources/golden/` に Go 版との動作を照合する記録があります。`cpu_games.jsonl` には 102 局があり、GoldenTest が応答と Cookie を照合します。記録を作り直すには reversirust のリポジトリ直下で生成スクリプトを実行し、できたファイルをこのリポジトリへコピーします。

```sh
cd /path/to/reversirust
tests/golden/generate.sh <reversigo の場所> v1.9.3
cp tests/golden/cpu_games.jsonl /path/to/reversikotlin/src/test/resources/golden/
```

### Go 版との違い

- セッションの保存先がファイルではなくメモリです。最後の利用から 24 時間で期限切れになり、最大 10,000 件まで保持します
- 古い形式 1 の Cookie は読み込みません
- `/version` は環境変数 `RENDER_GIT_COMMIT` の値を返します
- 同時に進める対局の処理を CPU の数までに抑えます
- 接続の時間制限は、読み取りが進まないと 180 秒、書き込みが進まないと 60 秒、本文の受信は 30 秒までです
- `para` の項目名は大文字と小文字を区別し、値が `null` の項目は受け付けません

## ほかの版

同じリバーシを、ほかの言語でも作っています。

[Go](https://github.com/yuta-yoshinaga/reversigo) ／ [Rust](https://github.com/yuta-yoshinaga/reversirust) ／ [Zig](https://github.com/yuta-yoshinaga/reversizig) ／ [Swift](https://github.com/yuta-yoshinaga/reversiswift) ／ [Elixir](https://github.com/yuta-yoshinaga/reversielixir) ／ [Haskell](https://github.com/yuta-yoshinaga/reversihaskell) ／ [Ruby](https://github.com/yuta-yoshinaga/reversiruby) ／ [PHP](https://github.com/yuta-yoshinaga/reversiphp) ／ [Python](https://github.com/yuta-yoshinaga/ReversiPython) ／ [Java](https://github.com/yuta-yoshinaga/reversijava) ／ [Java（Spring Boot）](https://github.com/yuta-yoshinaga/reversispring) ／ [Node.js](https://github.com/yuta-yoshinaga/reversinodejs) ／ [ASP.NET Core](https://github.com/yuta-yoshinaga/ReversiAspDotNetCore) ／ [C](https://github.com/yuta-yoshinaga/reversic) ／ [C++](https://github.com/yuta-yoshinaga/reversicplusplus) ／ [D](https://github.com/yuta-yoshinaga/reversid) ／ [Objective-C](https://github.com/yuta-yoshinaga/reversiobjectivec) ／ [COBOL](https://github.com/yuta-yoshinaga/reversicobol)

黒、白、青、赤の 4 色で遊ぶ版もあります。

[4 色の Java](https://github.com/yuta-yoshinaga/reversi4colorjava) ／ [4 色の PHP](https://github.com/yuta-yoshinaga/reversi4colorphp)

PC に入れて遊ぶアプリもあります。

2 色: [Electron（Windows・Mac・Linux）](https://github.com/yuta-yoshinaga/electron_reversi) ／ [WPF（Windows）](https://github.com/yuta-yoshinaga/reversiwpf) ／ [Windows Forms（Windows）](https://github.com/yuta-yoshinaga/reversiform)

4 色: [Electron（Windows・Mac・Linux）](https://github.com/yuta-yoshinaga/electron_reversi4color) ／ [WPF（Windows）](https://github.com/yuta-yoshinaga/reversi4colorwpf) ／ [Windows Forms（Windows）](https://github.com/yuta-yoshinaga/reversi4colorform)

ブラウザで遊ぶ版と Electron 版は、共通の画面を使っています。

## 開発

| コマンド | 内容 |
|---|---|
| `mvn test` | テスト |
| `mvn package` | パッケージ作成 |
| `mvn verify` | 全試験とカバレッジの確認 |
| `scripts/ktlint.sh` | Kotlin の書式確認 |
| `scripts/ktlint.sh format` | Kotlin の書式整形 |
| `scripts/shared-page.sh check` | reversigo の指定版と `public/` が一致するか確認。ずれがあればファイル単位で差分を表示 |
| `scripts/hooks-test.sh` | エージェント用フックと補助スクリプトの試験 |
| `scripts/smoke-image.sh reversikotlin` | Docker イメージを確認 |
| `scripts/api-docs.sh` | API ドキュメントを `_site/` に作成 |
| `scripts/audit.sh` | Maven の依存脆弱性を検査 |

ほかのコマンドと開発の決まりは [CLAUDE.md](CLAUDE.md) にあります。変更は `develop` 向けの Pull Request で送ってください。

`master` にマージすると[本番環境](https://reversikotlin.onrender.com/)に反映され、[Release](https://github.com/yuta-yoshinaga/reversikotlin/releases) も作られます。

## コントリビューション

コントリビューション歓迎です！手順は [CONTRIBUTING.md](CONTRIBUTING.md) を参照してください。

1. Fork する
2. `develop` からブランチを作る (`git switch -c feat/amazing-feature`)
3. コミットする (`git commit -m 'feat: add amazing feature'`)
4. push する (`git push origin feat/amazing-feature`)
5. `develop` へ Pull Request を送る

## ライセンス

[MIT](LICENSE)
