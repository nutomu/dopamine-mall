package com.nutomu.dopaminemall;

/**
 * テスト／デバッグ用の操作（デバッグメニューと window.__gameDebug の共通コア）。
 * 入り口は2つあるが、ゲーム状態を変える処理はすべてここに集約し、重複させない。
 * - ゲーム内のデバッグメニュー（G キー／タイトルメニューから開く。MallScreen）
 * - window.__gameDebug（Web 版のみ。html モジュールの GwtGameDebugBridge から呼ぶ）
 * 状態を変える操作は lastAction に "debug:..." 付きで記録する（accepted 付き）。
 * recentEvents には追加しない（出来事ではなくデバッグ操作のため）。
 * デバッグメニューの開閉自体は状態を変えないので記録しない。
 * 攻撃力・防御力の上書きは restart() で解除される。
 */
public class DebugActions {
    /** 階数の範囲（デバッグメニュー・JS API 共通）。 */
    public static final int MIN_FLOOR = 1;
    public static final int MAX_FLOOR = 99;
    /** HP・攻撃力・防御力の設定範囲。 */
    public static final int MAX_STAT = 99;

    private final MallScreen screen;

    public DebugActions(MallScreen screen) {
        this.screen = screen;
    }

    /** 階を指定してフロアを作り直す（シードはランダム）。
     * 階段で上がるのと同じ loadFloor を使う。ターンはリセットしない（階段と同じ）。
     * ゲームオーバー中なら解除して続ける。範囲外の階数は失敗する。 */
    public boolean setFloor(int floorNumber) {
        return setFloorSeeded(floorNumber, null);
    }

    /** 階とシードを指定してフロアを作り直す（同じシードなら同じフロアが再現される）。
     * シードは __gameState の seed（文字列）と同じものが使える。範囲外の階数は失敗する。 */
    public boolean setFloor(int floorNumber, long seed) {
        return setFloorSeeded(floorNumber, Long.valueOf(seed));
    }

    private boolean setFloorSeeded(int floorNumber, Long seed) {
        if (floorNumber < MIN_FLOOR || floorNumber > MAX_FLOOR) {
            screen.recordLastAction("debug:set_floor", false);
            return false;
        }
        screen.floorNumber = floorNumber;
        if (screen.gameOver) {
            screen.gameOver = false;
            screen.message = "";
        }
        screen.loadFloorWithSeed(seed);
        screen.recordLastAction("debug:set_floor", true);
        return true;
    }

    /** 指定した種類のアイテムを1つ持ち物に追加する。種類名は Item.Kind の名前
     * （"DRINK"、"UMBRELLA" など）。持ち物がいっぱいなら失敗する。
     * 拾うのと同じメッセージを出し、持ち物の上限チェックも同じにする。 */
    public boolean giveItem(String kindName) {
        if (kindName == null) {
            screen.recordLastAction("debug:give_item", false);
            return false;
        }
        Item.Kind kind;
        try {
            kind = Item.Kind.valueOf(kindName);
        } catch (IllegalArgumentException e) {
            screen.recordLastAction("debug:give_item", false);
            return false;
        }
        if (screen.inventory.size() >= MallScreen.MAX_INVENTORY) {
            screen.message = Localization.t("msg.inv_full_pickup", kind.label());
            screen.recordLastAction("debug:give_item", false);
            return false;
        }
        screen.inventory.add(new Item(kind, 0, 0));
        screen.message = Localization.t("msg.picked_up", kind.label());
        screen.recordLastAction("debug:give_item", true);
        return true;
    }

    /** HP を設定する（0..最大HP に丸める）。0 にするとゲームオーバーになる。
     * 0 より大きい値を入れてゲームオーバー中なら解除する（復活）。 */
    public boolean setHp(int hp) {
        int clamped = Math.max(0, Math.min(MallScreen.PLAYER_MAX_HP, hp));
        screen.playerHp = clamped;
        if (clamped == 0) {
            screen.gameOver = true;
            screen.message = Localization.t("msg.game_over");
        } else if (screen.gameOver) {
            screen.gameOver = false;
            screen.message = "";
        }
        screen.recordLastAction("debug:set_hp", true);
        return true;
    }

    /** 攻撃力を直接設定する（0..99 に丸める）。攻撃力は基本値＋装備で計算される
     * ため、装備の影響を受けない上書きとして保持する。装備を変えてもこの値のまま。
     * 解除は resetDebug（デバッグメニューの「Reset」行か __gameDebug.resetDebug）。 */
    public boolean setAttack(int attack) {
        int clamped = Math.max(0, Math.min(MAX_STAT, attack));
        screen.debugAttackOverride = Integer.valueOf(clamped);
        screen.recordLastAction("debug:set_attack", true);
        return true;
    }

    /** 防御力を直接設定する（0..99 に丸める）。攻撃力と同じく上書きとして保持する。 */
    public boolean setDefense(int defense) {
        int clamped = Math.max(0, Math.min(MAX_STAT, defense));
        screen.debugDefenseOverride = Integer.valueOf(clamped);
        screen.recordLastAction("debug:set_defense", true);
        return true;
    }

    /** 攻撃力・防御力のデバッグ用上書きを解除する（装備からの計算に戻る）。 */
    public void resetDebug() {
        screen.debugAttackOverride = null;
        screen.debugDefenseOverride = null;
        screen.recordLastAction("debug:reset", true);
    }
}
