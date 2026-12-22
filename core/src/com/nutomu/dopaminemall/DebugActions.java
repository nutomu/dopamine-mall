package com.nutomu.dopaminemall;

/**
 * テスト／デバッグ用の操作（デバッグメニューと window.__gameDebug の共通コア）。
 * 入り口は2つあるが、ゲーム状態を変える処理はすべてここに集約し、重複させない。
 * - ゲーム内のデバッグメニュー（コナミコマンドで開く。MallScreen）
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
    /** 図鑑詳細度の一律設定範囲（0=未発見, 1=目撃, 2=撃破, 3=コンプ、Issue #292）。 */
    public static final int MIN_ENCYCLOPEDIA_STAGE = Encyclopedia.Stage.UNSEEN.code;
    public static final int MAX_ENCYCLOPEDIA_STAGE = Encyclopedia.Stage.MASTERED.code;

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

    /** マスターシードを指定して最初から開始する（同じ世界線の再現用）。
     * マップ生成・敵／アイテム配置・ボスの揺らぎがすべて同じになる。 */
    public boolean setMasterSeed(long seed) {
        screen.restartWithMasterSeed(seed);
        screen.recordLastAction("debug:set_master_seed", true);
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
        Item.AddResult res = Item.addToInventory(
                screen.inventory, new Item(kind, 0, 0), MallScreen.MAX_INVENTORY);
        if (res == Item.AddResult.FULL) {
            screen.message = Localization.t("msg.inv_full_pickup", kind.label());
            screen.recordLastAction("debug:give_item", false);
            return false;
        }
        if (res == Item.AddResult.MAX_CARRY) {
            screen.message = Localization.t("msg.inv_max_carry", kind.label());
            screen.recordLastAction("debug:give_item", false);
            return false;
        }
        screen.recordItemAcquired(kind);
        screen.message = Localization.t("msg.picked_up", kind.label());
        screen.recordLastAction("debug:give_item", true);
        return true;
    }

    /** HP を設定する（0..現在の最大HP に丸める。最大HP はレベルで変わる）。
     * 0 にするとゲームオーバーになる。
     * 0 より大きい値を入れてゲームオーバー中なら解除する（復活）。 */
    public boolean setHp(int hp) {
        int clamped = Math.max(0, Math.min(screen.playerMaxHp(), hp));
        screen.playerHp = clamped;
        if (clamped == 0) {
            screen.triggerGameOver();
        } else if (screen.gameOver) {
            screen.gameOver = false;
            screen.gameOverElapsed = 0f;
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

    /** レベルを設定する（1..99 に丸める）。経験値はそのレベルの累計に合わせる
     * （そのレベルにちょうど到達した状態）。レベルを下げたとき、HP が新しい
     * 最大HP を超えていたら最大HP に合わせる。 */
    public boolean setLevel(int level) {
        int clamped = Math.max(1, Math.min(MallScreen.MAX_LEVEL, level));
        screen.playerLevel = clamped;
        screen.playerExp = MallScreen.expForLevel(clamped);
        if (screen.playerHp > screen.playerMaxHp()) {
            screen.playerHp = screen.playerMaxHp();
        }
        screen.recordLastAction("debug:set_level", true);
        return true;
    }

    /** 経験値を設定する（0以上に丸める）。レベルは累計経験値から再計算する
     * （下がることもある）。レベルが下がって HP が新しい最大HP を超えたら
     * 最大HP に合わせる。 */
    public boolean setExp(int exp) {
        int clamped = Math.max(0, exp);
        screen.playerExp = clamped;
        int level = 1;
        while (level < MallScreen.MAX_LEVEL
                && clamped >= MallScreen.expForLevel(level + 1)) {
            level++;
        }
        screen.playerLevel = level;
        if (screen.playerHp > screen.playerMaxHp()) {
            screen.playerHp = screen.playerMaxHp();
        }
        screen.recordLastAction("debug:set_exp", true);
        return true;
    }

    /** 任意のステータスの敵をプレイヤーの隣に1体出現させる。
     * 戦闘システムの検討（手順1）で、任意のステータスの敵と戦えるようにする。
     * 種類名は Enemy.Kind の名前（"DOPAKID_MALE"、"GUARD_YOUNG" など）。
     * HP は 1..99、攻撃・防御は 0..99 に丸める。
     * 隣に空きがなければ失敗する。 */
    public boolean spawnEnemy(String kindName, int hp, int attack, int defense) {
        if (kindName == null) {
            screen.recordLastAction("debug:spawn_enemy", false);
            return false;
        }
        Enemy.Kind kind;
        try {
            kind = Enemy.Kind.valueOf(kindName);
        } catch (IllegalArgumentException e) {
            screen.recordLastAction("debug:spawn_enemy", false);
            return false;
        }
        int h = Math.max(1, Math.min(MAX_STAT, hp));
        int a = Math.max(0, Math.min(MAX_STAT, attack));
        int d = Math.max(0, Math.min(MAX_STAT, defense));
        boolean ok = screen.spawnDebugEnemy(kind, h, a, d);
        screen.recordLastAction("debug:spawn_enemy", ok);
        return ok;
    }

    /** 全敵の図鑑詳細度を一律設定し、永続記録（Preferences）へ即時保存する（Issue #292）。
     * 0=初期化（未発見）、1=目撃、2=撃破、3=コンプ（詳細解明）。範囲外は false。 */
    public boolean setEncyclopediaStage(int stage) {
        if (!Encyclopedia.isValidStageCode(stage)) {
            screen.recordLastAction("debug:set_encyclopedia_stage", false);
            return false;
        }
        boolean ok = screen.encyclopedia.setAllStages(stage);
        if (ok) {
            screen.encyclopedia.saveToPreferences();
            if (!screen.encyclopedia.isTitleUnlocked(screen.runTitle)) {
                screen.runTitle = screen.encyclopedia.selectedTitle();
            }
            screen.message = "DEBUG: Encyclopedia -> " + Encyclopedia.debugStageLabel(stage);
        }
        screen.recordLastAction("debug:set_encyclopedia_stage", ok);
        return ok;
    }

    /** 攻撃力・防御力のデバッグ用上書きを解除する（装備からの計算に戻る）。 */
    public void resetDebug() {
        screen.debugAttackOverride = null;
        screen.debugDefenseOverride = null;
        screen.recordLastAction("debug:reset", true);
    }

    /** デバッグ説明文の表示列（help() のメソッド名と説明文の区切り位置）。 */
    private static final int HELP_DESC_COL = 22;

    /** __gameDebug.help() の説明文。デバッグ操作の使い方を英語で返す。
     * コンソールで __gameDebug.help() と打つとこの文字列が返る。
     * ゲームの状態には触れないので static にしてある（画面がなくても呼べる）。
     * アイテムの種類名は Item.Kind から作る（直書きしないので食い違わない）。
     * 数値の範囲は定数から作る。GWT 互換のため String.format は使わない。 */
    public static String help() {
        StringBuilder sb = new StringBuilder();
        sb.append("__gameDebug - test/debug API (Web only)\n");
        sb.append("All methods return true/false, except resetDebug() and help().\n");
        appendHelpEntry(sb, "setFloor(n)",
                "Jump to floor n (" + MIN_FLOOR + "-" + MAX_FLOOR + "). Regenerates the floor",
                "like climbing stairs; turn is not reset.");
        appendHelpEntry(sb, "setFloor(n, seed)",
                "Jump to floor n with an exact seed (same seed =",
                "same floor). Seed may be a number or a string;",
                "the seed string from __gameState can be passed as-is.");
        appendHelpEntry(sb, "setMasterSeed(seed)",
                "Restart from floor 1 with the given master seed",
                "(same world: same maps, placements and boss",
                "fluctuation). Seed may be a number or a string;",
                "the masterSeed string from __gameState can be",
                "passed as-is. Web: ?seed=<value> also works.");
        appendHelpEntry(sb, "giveItem(kind)",
                "Give one item. kind must be an English",
                "Item.Kind name:",
                helpKindList(),
                "Japanese names (e.g. \"ドリンク\") do NOT work.",
                "False if the kind is invalid or the inventory",
                "is full (max " + MallScreen.MAX_INVENTORY + ").");
        appendHelpEntry(sb, "setHp(hp)",
                "Set HP, clamped to 0..current max HP (50 + 3",
                "per level). 0 = game over;",
                "a value above 0 revives from game over.");
        appendHelpEntry(sb, "setAttack(atk)",
                "Set attack directly (0.." + MAX_STAT + "). Debug override",
                "on top of base + equipment.");
        appendHelpEntry(sb, "setDefense(def)",
                "Set defense directly (0.." + MAX_STAT + "). Same as attack.");
        appendHelpEntry(sb, "setLevel(level)",
                "Set level (1.." + MallScreen.MAX_LEVEL + "). EXP is set",
                "to the cumulative EXP for that level.",
                "Max HP becomes 50 + 3 per level.");
        appendHelpEntry(sb, "setExp(exp)",
                "Set total EXP (0 or more). Level is recomputed",
                "from cumulative EXP (8 x level^2).");
        appendHelpEntry(sb, "spawnEnemy(kind, hp, atk, def)",
                "Spawn one enemy next to the player with custom",
                "stats. kind must be an Enemy.Kind name",
                "(e.g. \"GUARD_YOUNG\", \"DOPAKID_MALE\"). hp is 1.." + MAX_STAT + ",",
                "atk/def are 0.." + MAX_STAT + ". False if the kind is",
                "invalid or there is no free tile next to the player.");
        appendHelpEntry(sb, "setEncyclopediaStage(n)",
                "Set encyclopedia detail stage for all enemies",
                "(" + MIN_ENCYCLOPEDIA_STAGE + "=unseen, 1=seen, 2=defeated, "
                        + MAX_ENCYCLOPEDIA_STAGE + "=mastered) and save.");
        appendHelpEntry(sb, "resetDebug()",
                "Clear the attack/defense overrides.");
        appendHelpEntry(sb, "help()",
                "Show this text.");
        sb.append("Notes:\n");
        sb.append("  Debug actions that change state are recorded in lastAction\n");
        sb.append("  with a \"debug:\" prefix. Check __gameState or press O for\n");
        sb.append("  the on-screen overlay to see the result.\n");
        sb.append("  __gameState itself is read-only.\n");
        sb.append("Examples:\n");
        sb.append("  __gameDebug.setFloor(5)\n");
        sb.append("  __gameDebug.setFloor(3, \"12345\")\n");
        sb.append("  __gameDebug.giveItem(\"DRINK\")\n");
        sb.append("  __gameDebug.setHp(10)\n");
        sb.append("  __gameDebug.setEncyclopediaStage(3)\n");
        return sb.toString();
    }

    /** help() の1項目を追加する。メソッド名を HELP_DESC_COL まで空白で詰め、
     * 説明文の2行目以降も同じ列にそろえる。 */
    private static void appendHelpEntry(StringBuilder sb, String signature, String... lines) {
        sb.append("  ");
        sb.append(signature);
        if (signature.length() + 2 >= HELP_DESC_COL) {
            sb.append(' ');
        } else {
            for (int i = signature.length() + 2; i < HELP_DESC_COL; i++) {
                sb.append(' ');
            }
        }
        sb.append(lines[0]);
        sb.append('\n');
        for (int i = 1; i < lines.length; i++) {
            for (int j = 0; j < HELP_DESC_COL; j++) {
                sb.append(' ');
            }
            sb.append(lines[i]);
            sb.append('\n');
        }
    }

    /** help() 用のアイテム種類名の一覧。Item.Kind から作る。
     * 1行に3種類ずつ並べ、続きの行も説明文の列にそろえる。 */
    private static String helpKindList() {
        StringBuilder kinds = new StringBuilder();
        Item.Kind[] values = Item.Kind.values();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                if (i % 3 == 0) {
                    kinds.append(",\n");
                    for (int j = 0; j < HELP_DESC_COL; j++) {
                        kinds.append(' ');
                    }
                } else {
                    kinds.append(", ");
                }
            }
            kinds.append(values[i].name());
        }
        kinds.append('.');
        return kinds.toString();
    }
}
