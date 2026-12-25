# Dopamine Mall UI デザインガイドライン（Issue #453）

ゲーム全体（HUD・メニュー・一覧・図鑑・称号・ダイアログ・ショップ・設定・タイトル等）で統一感のある見た目と操作性を保つためのデザインルールです。
コード上の単一ソースは `core/src/com/nutomu/dopaminemall/UiTheme.java` に集約します。

---

## 1. 基本テイストとパネル方針

- **基本テイスト**: **モールの案内表示**（整理された階層・ピルバッジ・細い区切り線）× **レトロゲームの明快なコントラスト**
- **パネル背景**: 全画面で **半透明の暗色**（`UiTheme.PANEL_BG` / `PANEL_BG_OVERLAY`）を基本とする。
  - 明るい下層（1〜50F）・暗い中上層（51F〜）・停電フロアのいずれの上でも文字コントラストを一定に保つ。
- **パネル構造**: 半透明暗色塗り＋上端のほのかな光沢（`PANEL_SHEEN`, 2px）＋4辺の統一ヘアライン枠（`BORDER_SUBTLE`, 1.5px）。
- **描画コスト配慮**: 毎フレームの `new Color()` 等のオブジェクト生成を避け、`UiTheme` の `static final` 定数および `whitePixel` / `ShapeRenderer` 共通ヘルパーを使う。

---

## 2. フォントと文字階層（3段階固定）

既存の `Fonts.java` の3段階を維持し、ビットマップフォントを縮小して潰さない方針を守ります。

| ロール (`UiTheme.FontRole`) | フォント | サイズ | 主な用途 |
|---|---|---|---|
| `HEADING` | `Fonts.font` | 32px（英 `scale=2.0`） | タイトル、ゲームオーバー、中央大バナー |
| `BODY` | `Fonts.hudFont` | 24px（英 `scale=1.5`） | パネル見出し、タブ、一覧・メニュー項目 |
| `SUB` | `Fonts.hudSmallFont` | 16px（英 `scale=1.0`） | HUD補助、テーブル詳細列、フッター、バッジ、操作ガイド |

- **漢字不足時のルール**: 表示に必要な漢字がプリベイクフォントにない場合は、ひらがな化で回避せず `tools/subset_font.py` と `GenBitmapFont` でフォントへ追加する。
- **日英の幅差対策**: 固定幅列や狭いセルでは必ず `MallOverlayRenderer.truncateToWidth(...)`（`GlyphLayout` 実測ベース）を通して日英どちらでも隣列へはみ出さないようにする。

---

## 3. セマンティック配色（`UiTheme` トークン）

画面ごとの任意RGBを増やさず、用途に応じたトークンを使う。

| 用途 | 定数名 | 意味・ルール |
|---|---|---|
| パネル背景 | `PANEL_BG` / `PANEL_BG_OVERLAY` | 半透明暗色（alpha 0.90〜0.92） |
| 枠・区切り線 | `BORDER_SUBTLE` / `DIVIDER` | 青みがかった細線（1.5px） |
| 主要本文 | `TEXT_PRIMARY` | 白。通常項目・重要数値 |
| 副本文・効果 | `TEXT_SECONDARY` | 淡い青白。効果説明・補助本文 |
| ヘッダー補助 | `TEXT_HEADER_INFO` | 現在装備サマリなど |
| 控えめ・メタ | `TEXT_MUTED` / `TEXT_META` | 非選択タブ・カテゴリ・ヒント |
| 無効・未遭遇 | `TEXT_DISABLED` | 選択不可・未遭遇項目 |
| 選択行背景＋枠 | `SELECT_BG` / `SELECT_ACCENT` | 半透明黄背景＋左端3px黄アクセントバー |
| 選択文字 | `SELECT_TEXT` / `SELECT_SUB_TEXT` | 黄色（副列は淡黄） |
| 装備中 | `EQUIPPED_TEXT` / `EQUIPPED_BADGE_*` | シアン。選択色（黄）と分離して同時判別可能にする |
| 警告・注記 | `WARNING_TEXT` | ゴールド（次ラン反映注記・注意） |
| 危険・マイナス | `DANGER_TEXT` | サーモン赤（呪い・マイナス強化・危険） |
| 回復 | `HEAL_TEXT` | 緑 |
| 所持金 | `GOLD_TEXT` | アンバーゴールド |

---

## 4. 一覧・選択状態・装備中表示

- **選択状態の共通標準**:
  1. 選択行の半透明ハイライト背景（`UiTheme.drawSelectionRow`：背景＋左端3pxアクセントバー）
  2. 左端の選択カーソル記号（`drawSelectionCursor`）
  3. 選択行テキストの黄色強調（`SELECT_TEXT`）
- **選択中と装備中の両立**:
  - 称号一覧のようなテーブル画面では、装備状態を固定列のシアン系ピルバッジ（`UiTheme.drawEquippedBadge`）で分離し、カーソル選択中の黄色と衝突させない。
  - 持ち物一覧など単一テキスト行の優先順位は `UiTheme.rowTextColor(...)`（選択中 > 危険 > 装備中 > 無効 > 通常）に統一する。
- **アイコン・ボタン表示**:
  - 説明のない伝統的記号は使わない。
  - ゲームパッドボタン表示は物理配置および設定（Xbox / Nintendo）と一致させる。

---

## 5. 余白・ボーダー基本単位

基本単位は **8px**（半刻み **4px**）とする。

- `SPACE_XS = 4px` / `SPACE_SM = 8px` / `SPACE_MD = 16px` / `SPACE_LG = 24px`
- パネル左右余白: `PANEL_PAD_X = 20px`、上下基準: `PANEL_PAD_Y = 16px`
- ボーダー太さ: パネル・区切り線 `1.5px`（`BORDER_HAIRLINE`）、バッジ細枠 `1.2px`（`BORDER_THIN`）、タブ／選択アクセント `3px`

---

## 6. 段階的適用ロードマップ

1. **第1段階（本PR）**: `UiTheme.java`・`docs/UI_DESIGN.md` の新設と、代表一覧画面（**図鑑・称号一覧** `#446` および **持ち物一覧**）への適用。
2. **第2段階**: HUDステータス改善（`#449` / PR #457）マージ後の `MallHudRenderer` 統合、およびショップ・確認ダイアログ・設定・スキル画面への適用。
3. **第3段階**: タイトル・ゲームオーバー・カスタム屋・NPC・ヘルプ・ログ履歴など残りの画面へ横展開し、画面ごとの任意RGB・余白定数を解消。
