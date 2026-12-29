package com.nutomu.dopaminemall;

/**
 * NPC（カスタム屋・転売ヤー）の会話バー＋メニュー同時表示における
 * 選択段階ごとの台詞解決と完了時の一言表示タイマーを管理する（Issue #291）。
 * OpenGL 非依存・GWT 互換で、単体テストから直接検証できる。
 */
public final class NpcDialog {

    /** 完了時の一言台詞を完全不透明で保持する秒数（定数で調整可能）。 */
    public static final float DONE_HOLD_SECONDS = 1.6f;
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

    /** 経過時間に対する完了時一言のアルファ値（0..1）を計算する。 */
    public static float doneAlphaFor(float elapsedSeconds) {
        if (elapsedSeconds < 0f) {
            return 1f;
        }
        if (elapsedSeconds <= DONE_HOLD_SECONDS) {
            return 1f;
        }
        if (DONE_FADE_OUT_SECONDS <= 0f) {
            return 0f;
        }
        float fadeElapsed = elapsedSeconds - DONE_HOLD_SECONDS;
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
        this.doneElapsed = 0f;
    }

    /** 完了時の一言台詞タイマーを進める。 */
    public void update(float delta) {
        if ((doneKind == null && !doneReceptionist) || doneStage == null) {
            return;
        }
        doneElapsed += Math.max(0f, delta);
        if (doneElapsed >= doneTotalDuration()) {
            clearDone();
        }
    }

    /** 完了時の一言台詞を即時消去する。 */
    public void clearDone() {
        doneKind = null;
        doneReceptionist = false;
        doneStage = null;
        doneElapsed = 0f;
    }

    /** 完了時の一言台詞を表示中かどうか。 */
    public boolean isDoneShowing() {
        return (doneKind != null || doneReceptionist) && doneStage != null && doneAlpha() > 0f;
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

    public float doneAlpha() {
        if ((doneKind == null && !doneReceptionist) || doneStage == null) {
            return 0f;
        }
        return doneAlphaFor(doneElapsed);
    }
}
