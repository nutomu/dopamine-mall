# アセット管理ページ（GitHub Pages 自動生成）

表示先: https://nutomu.github.io/dopamine-mall/dashboard/

## 位置づけ

- このページは**表示用のビュー**で、正本ではない。直接編集しても次回生成で上書きされる。
- 正本は次のとおり一元化する。
  - 敵・スキル: `core/src/com/nutomu/dopaminemall/Enemy.java` / `EnemySkill.java`
  - アイテム: `Item.java`、施設: `Facility.java`
  - スプライト割り当て: `Sprites.java` と `android/assets/sprites2d/*.atlas`
  - SE: `SoundEffects.java`、BGM: `MusicManager.java`
  - 採用済みだが未組み込みの完成品・原案、確定ラインアップ: `docs/ADOPTED_ASSETS.md`
- **未採用候補・試用課題・作業中ファイルは載せない。** 候補はダッシュボード／ローカルで管理し、
  採用が決まったら実ファイルのコミットと合わせて採用台帳へ追記する。
- ページは公開 Pages 上にあるため、検索避け（`noindex`）は付けているが閲覧制限ではない。
  個人情報や未採用候補を正本側へ書かないこと。

## 生成の仕組み

- 生成器: `tools/generate_asset_dashboard.py`（標準ライブラリのみ）
- ゲーム本体と同じ Pages 成果物（`html/build/dist/dashboard/`）へ生成する。
  別ワークフローで Pages をデプロイするとゲーム本体を上書きしてしまうため分けない。
- 画像・音声は複製せず、ゲーム側アセット（`../assets/...`）を参照する。
  スプライトはアトラスの切り出し位置を CSS で表示する。
  GWT の Preloader が配信ファイル名へ内容ハッシュを付ける
  （例: `splash/hero-<hash>.png`）ため、CI では dist の
  `assets/assets.txt` を `--assets-txt` で渡して実名へ解決する。
  論理名のまま参照すると全画像・音声が 404 になる（2026-12-24 実測）。
  参照アセットが dist に無い場合は生成チェックが失敗する。
- 再生成は、正本ファイル群のハッシュが変わったときだけ行う
  （`.github/workflows/daily-apk.yml` のキャッシュキー参照）。
  無関係な push ではキャッシュ済みページをそのまま成果物へ入れる。
  キャッシュが消えた場合は自動で再生成される。
- 「不足・要確認」タブは正本同士の差分を自動で出す
  （確定ラインアップ未実装、専用歩行なし、スプラッシュ未組み込み、
  アイコン流用、未使用音楽ファイルなど）。意図して残しているものも含む。

## ローカル確認

```sh
python3 -m unittest tools.test_generate_asset_dashboard
python3 tools/generate_asset_dashboard.py --output /tmp/asset-dashboard --check
```

表示の調整は生成器の CSS / カード構成を直す。数値や割り当てが違うときは
生成器ではなく正本（Java / 台帳）を直す。
