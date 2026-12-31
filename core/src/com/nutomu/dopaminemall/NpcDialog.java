package com.nutomu.dopaminemall;

/**
 * NPC（カスタム屋・転売ヤー）の会話バー＋メニュー同時表示における
 * 選択段階ごとの台詞解決と完了時の一言表示タイマーを管理する（Issue #291）。
 * OpenGL 非依存・GWT 互換で、単体テストから直接検証できる。
 */
public final class NpcDialog {

    /** 完了時の一言台詞を完全不透明で保持する秒数（定数で調整可能）。 */
    public static final float DONE_HOLD_SECONDS = 1.6f;
    /** 情報・取引結果文を完全不透明で保持する秒数（定数で調整可能、Issue #794）。 */
    public static final float INFO_HOLD_SECONDS = 4.5f;
    /** 完了時の一言台詞がフェードアウトする秒数（定数で調整可能）。 */
    public static final float DONE_FADE_OUT_SECONDS = 0.25f;

    /** カスタム屋のスプラッシュアート画像パス（透過済み）。 */
    public static final String CUSTOM_SHOP_SPLASH_PATH = "splash/npc_custom_shop.png";
    /** 転売ヤーのスプラッシュアート画像パス（透過済み）。 */
    public static final String RESELLER_SPLASH_PATH = "splash/npc_reseller.png";
    /** 受付嬢のスプラッシュアート画像パス（透過済み）。 */
    public static final String RECEPTIONIST_SPLASH_PATH = "splash/npc_receptionist.png";

    /** NPC会話バーの台詞段階。 */
    public enum Stage {
        /** カスタム屋：入口メニュー（Issue #492）。 */
        CUSTOM_ENTRY("npc.dialog.custom_entry"),
        /** カスタム屋：修理画面（Issue #492）。 */
        CUSTOM_REPAIR("npc.dialog.custom_repair"),
        /** カスタム屋：ステップ1（ベース装備選択）。 */
        CUSTOM_BASE("npc.dialog.custom_base"),
        /** カスタム屋：ステップ1（素材選択）。 */
        CUSTOM_MATERIAL("npc.dialog.custom_material"),
        /** カスタム屋：ステップ3（合成効果選択、Issue #492）。 */
        CUSTOM_COMBO("npc.dialog.custom_combo"),
        /** カスタム屋：ステップ4（付与効果選択、Issue #492）。 */
        CUSTOM_EFFECTS("npc.dialog.custom_effects"),
        /** カスタム屋：確認画面（確定前プレビュー）。 */
        CUSTOM_PREVIEW("npc.dialog.custom_preview"),
        /** カスタム屋：カスタム完了時の一言（通常）。 */
        CUSTOM_DONE("npc.dialog.custom_done"),
        /** カスタム屋：カスタム完了時の一言（2〜4倍ボーナス、Issue #492）。 */
        CUSTOM_DONE_GOOD("npc.dialog.custom_done_good"),
        /** カスタム屋：カスタム完了時の一言（5倍ボーナス、Issue #492）。 */
        CUSTOM_DONE_GREAT("npc.dialog.custom_done_great"),
        /** カスタム屋：カスタム完了時の一言（10倍ボーナス、Issue #492）。 */
        CUSTOM_DONE_MIRACLE("npc.dialog.custom_done_miracle"),
        /** カスタム屋：修理完了時の一言。 */
        CUSTOM_REPAIR_DONE("npc.dialog.custom_repair_done"),
        /** 転売ヤー：預け入れ選択。 */
        TRADER_DEPOSIT("npc.dialog.trader_deposit"),
        /** 転売ヤー：預け入れ完了時の一言。 */
        TRADER_DEPOSIT_DONE("npc.dialog.trader_deposit_done"),
        /** 転売ヤー：受取確認。 */
        TRADER_CLAIM("npc.dialog.trader_claim"),
        /** 転売ヤー：受取完了時の一言。 */
        TRADER_CLAIM_DONE("npc.dialog.trader_claim_done"),
        /** 案内所受付嬢：入口メニュー（Issue #717）。 */
        RECEPTION_ENTRY("npc.dialog.reception_entry"),
        /** 案内所受付嬢：フロア情報案内後の一言（Issue #717）。 */
        RECEPTION_INFO("npc.dialog.reception_info"),
        /** 案内所受付嬢：館内放送実行後の一言（Issue #717）。 */
        RECEPTION_BROADCAST_DONE("npc.dialog.reception_broadcast_done"),
        /** 案内所受付嬢：閉じる時の一言（Issue #717）。 */
        RECEPTION_CLOSE("npc.dialog.reception_close");

        public final String textKey;

        Stage(String textKey) {
            this.textKey = textKey;
        }
    }

    private DepositNpc.NpcKind doneKind;
    private boolean doneReceptionist;
    private Stage doneStage;
    private String doneCustomText;
    private String[] donePages;
    private int donePageIndex;
    private float doneHoldSeconds = DONE_HOLD_SECONDS;
    private float doneElapsed;

    /**
     * 現在開いているNPCメニューの状態から、会話バーに表示する台詞段階を決定する。
     */
    public static Stage resolveMenuStage(DepositNpc.NpcKind kind, boolean returning,
                                         int customStep, boolean repairJustDone) {
        if (kind == DepositNpc.NpcKind.BLACKSMITH) {
            if (customStep == 2) {
                return Stage.CUSTOM_PREVIEW;
            }
            if (customStep == 1) {
                return Stage.CUSTOM_MATERIAL;
            }
            if (repairJustDone) {
                return Stage.CUSTOM_REPAIR_DONE;
            }
            return Stage.CUSTOM_BASE;
        }
        if (returning) {
            return Stage.TRADER_CLAIM;
        }
        return Stage.TRADER_DEPOSIT;
    }

    /** カスタム屋新UIの画面モードから会話バー台詞段階を解決する（Issue #492）。 */
    public static Stage resolveCustomShopStage(CustomShopSession.Screen screen, Stage lastDoneStage) {
        if (screen == null || screen == CustomShopSession.Screen.ENTRY) {
            return lastDoneStage != null ? lastDoneStage : Stage.CUSTOM_ENTRY;
        }
        if (screen == CustomShopSession.Screen.REPAIR) {
            return Stage.CUSTOM_REPAIR;
        }
        if (screen == CustomShopSession.Screen.STEP1_BASE) {
            return Stage.CUSTOM_BASE;
        }
        if (screen == CustomShopSession.Screen.STEP2_MATERIAL) {
            return Stage.CUSTOM_MATERIAL;
        }
        if (screen == CustomShopSession.Screen.STEP3_COMBO) {
            return Stage.CUSTOM_COMBO;
        }
        if (screen == CustomShopSession.Screen.STEP4_EFFECTS) {
            return Stage.CUSTOM_EFFECTS;
        }
        return Stage.CUSTOM_PREVIEW;
    }

    /** 魔改造の強化値係数ボーナス段階に対応する完了台詞段階を返す（Issue #492）。 */
    public static Stage stageForCustomDone(CustomShop.EnhanceBonusTier tier) {
        if (tier == CustomShop.EnhanceBonusTier.MIRACLE) {
            return Stage.CUSTOM_DONE_MIRACLE;
        }
        if (tier == CustomShop.EnhanceBonusTier.GREAT) {
            return Stage.CUSTOM_DONE_GREAT;
        }
        if (tier == CustomShop.EnhanceBonusTier.GOOD) {
            return Stage.CUSTOM_DONE_GOOD;
        }
        return Stage.CUSTOM_DONE;
    }

    /** 指定段階のローカライズキーを返す。 */
    public static String lineKeyFor(Stage stage) {
        return stage != null ? stage.textKey : Stage.CUSTOM_BASE.textKey;
    }

    /** 指定段階の台詞文字列（現在言語）を返す。 */
    public static String textFor(Stage stage) {
        return Localization.t(lineKeyFor(stage));
    }

    /**
     * 案内嬢のログ用メッセージ先頭にある話者プレフィックス（「受付嬢：」「Receptionist: 」）を
     * 会話バー表示用に除去する（Issue #794）。話者名は会話バー上部ラベルで表示するため二重表記を防ぐ。
     */
    public static String stripReceptionistPrefix(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text;
        if (trimmed.startsWith("受付嬢：")) {
            return trimmed.substring("受付嬢：".length());
        }
        if (trimmed.startsWith("受付嬢:")) {
            return trimmed.substring("受付嬢:".length()).trim();
        }
        if (trimmed.startsWith("Receptionist:")) {
            return trimmed.substring("Receptionist:".length()).trim();
        }
        return trimmed;
    }

    /** 改行区切りで複数ページに分割する（空行は除外）。 */
    private static String[] splitPages(String text) {
        if (text == null || text.isEmpty()) {
            return new String[]{""};
        }
        String[] raw = text.split("\\n");
        java.util.List<String> list = new java.util.ArrayList<String>(raw.length);
        for (int i = 0; i < raw.length; i++) {
            String line = raw[i] != null ? raw[i].trim() : "";
            if (!line.isEmpty()) {
                list.add(line);
            }
        }
        if (list.isEmpty()) {
            return new String[]{text};
        }
        return list.toArray(new String[list.size()]);
    }

    /** NPC種別に対応するスプラッシュアートのパスを返す（未定義種別は null）。 */
    public static String splashPathFor(DepositNpc.NpcKind kind) {
        if (kind == DepositNpc.NpcKind.BLACKSMITH) {
            return CUSTOM_SHOP_SPLASH_PATH;
        }
        if (kind == DepositNpc.NpcKind.TRADER) {
            return RESELLER_SPLASH_PATH;
        }
        return null;
    }

    /** 完了時の一言表示の総時間（保持＋フェードアウト）。 */
    public static float doneTotalDuration() {
        return DONE_HOLD_SECONDS + DONE_FADE_OUT_SECONDS;
    }

    /** 指定した保持時間に対する表示総時間（保持＋フェードアウト）。 */
    public static float totalDurationFor(float holdSeconds) {
        return Math.max(0f, holdSeconds) + DONE_FADE_OUT_SECONDS;
    }

    /** 経過時間に対する完了時一言のアルファ値（0..1）を計算する。 */
    public static float doneAlphaFor(float elapsedSeconds) {
        return doneAlphaFor(elapsedSeconds, DONE_HOLD_SECONDS);
    }

    /** 経過時間と保持時間に対するアルファ値（0..1）を計算する（Issue #794）。 */
    public static float doneAlphaFor(float elapsedSeconds, float holdSeconds) {
        float safeHold = Math.max(0f, holdSeconds);
        if (elapsedSeconds < 0f) {
            return 1f;
        }
        if (elapsedSeconds <= safeHold) {
            return 1f;
        }
        if (DONE_FADE_OUT_SECONDS <= 0f) {
            return 0f;
        }
        float fadeElapsed = elapsedSeconds - safeHold;
        if (fadeElapsed >= DONE_FADE_OUT_SECONDS) {
            return 0f;
        }
        return 1f - (fadeElapsed / DONE_FADE_OUT_SECONDS);
    }

    /** 完了時の一言台詞を開始する（メニューを閉じた直後に短時間表示する）。 */
    public void triggerDone(DepositNpc.NpcKind kind, Stage stage) {
        if (kind == null || stage == null) {
            clearDone();
            return;
        }
        this.doneKind = kind;
        this.doneReceptionist = false;
        this.doneStage = stage;
        this.doneCustomText = null;
        this.donePages = null;
        this.donePageIndex = 0;
        this.doneHoldSeconds = DONE_HOLD_SECONDS;
        this.doneElapsed = 0f;
    }

    /** 対面NPCの取引結果文など、ログ記録対象の本文を会話バーに長め保持で表示する（Issue #794）。 */
    public void triggerInfo(DepositNpc.NpcKind kind, Stage stage, String text) {
        if (kind == null || stage == null) {
            clearDone();
            return;
        }
        this.doneKind = kind;
        this.doneReceptionist = false;
        this.doneStage = stage;
        this.doneCustomText = (text != null && !text.trim().isEmpty()) ? text : null;
        this.donePages = this.doneCustomText != null ? splitPages(this.doneCustomText) : null;
        this.donePageIndex = 0;
        this.doneHoldSeconds = this.doneCustomText != null ? INFO_HOLD_SECONDS : DONE_HOLD_SECONDS;
        this.doneElapsed = 0f;
    }

    /** 案内所受付嬢の完了時の一言台詞を開始する（Issue #717）。 */
    public void triggerReceptionistDone(Stage stage) {
        if (stage == null) {
            clearDone();
            return;
        }
        this.doneKind = null;
        this.doneReceptionist = true;
        this.doneStage = stage;
        this.doneCustomText = null;
        this.donePages = null;
        this.donePageIndex = 0;
        this.doneHoldSeconds = DONE_HOLD_SECONDS;
        this.doneElapsed = 0f;
    }

    /** 案内所受付嬢のフロア情報本文を会話バーに長め保持で表示する（Issue #794）。 */
    public void triggerReceptionistInfo(Stage stage, String text) {
        if (stage == null) {
            clearDone();
            return;
        }
        this.doneKind = null;
        this.doneReceptionist = true;
        this.doneStage = stage;
        this.doneCustomText = (text != null && !text.trim().isEmpty()) ? text : null;
        this.donePages = this.doneCustomText != null ? splitPages(this.doneCustomText) : null;
        this.donePageIndex = 0;
        this.doneHoldSeconds = this.doneCustomText != null ? INFO_HOLD_SECONDS : DONE_HOLD_SECONDS;
        this.doneElapsed = 0f;
    }

    /** 完了時の一言・情報台詞タイマーを進める。次ページがある間は保持時間経過で自動ページ送りする。 */
    public void update(float delta) {
        if ((doneKind == null && !doneReceptionist) || doneStage == null) {
            return;
        }
        doneElapsed += Math.max(0f, delta);
        if (hasNextPage()) {
            if (doneElapsed >= doneHoldSeconds) {
                advancePage();
            }
            return;
        }
        if (doneElapsed >= totalDurationFor(doneHoldSeconds)) {
            clearDone();
        }
    }

    /** 複数ページの次ページが残っているか（Issue #794）。 */
    public boolean hasNextPage() {
        return donePages != null && donePageIndex + 1 < donePages.length;
    }

    /** 次ページへ進める（進めたら true）。最終ページなら false を返す。 */
    public boolean advancePage() {
        if (!hasNextPage()) {
            return false;
        }
        donePageIndex++;
        doneElapsed = 0f;
        return true;
    }

    /** 完了時の一言台詞を即時消去する。 */
    public void clearDone() {
        doneKind = null;
        doneReceptionist = false;
        doneStage = null;
        doneCustomText = null;
        donePages = null;
        donePageIndex = 0;
        doneHoldSeconds = DONE_HOLD_SECONDS;
        doneElapsed = 0f;
    }

    /** 完了時の一言台詞を表示中かどうか。 */
    public boolean isDoneShowing() {
        return (doneKind != null || doneReceptionist) && doneStage != null && doneAlpha() > 0f;
    }

    /** 情報・取引結果本文を表示中かどうか（Issue #794）。 */
    public boolean isInfoShowing() {
        return isDoneShowing() && doneCustomText != null;
    }

    public DepositNpc.NpcKind doneKind() {
        return doneKind;
    }

    public boolean isDoneReceptionist() {
        return doneReceptionist;
    }

    public Stage doneStage() {
        return doneStage;
    }

    /** 表示中の本文（カスタム本文があれば現在ページ、無ければ null で Stage の台詞を使う）。 */
    public String doneTextOverride() {
        if (donePages != null && donePageIndex >= 0 && donePageIndex < donePages.length) {
            return donePages[donePageIndex];
        }
        return doneCustomText;
    }

    public float doneAlpha() {
        if ((doneKind == null && !doneReceptionist) || doneStage == null) {
            return 0f;
        }
        if (hasNextPage()) {
            return 1f;
        }
        return doneAlphaFor(doneElapsed, doneHoldSeconds);
    }
}
