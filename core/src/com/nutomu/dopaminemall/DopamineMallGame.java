package com.nutomu.dopaminemall;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Screen;

/** ドパミン・モール：永遠に登れるショッピングモールがダンジョンのローグライクRPG。 */
public class DopamineMallGame extends Game {
    /** ゲーム状態スナップショットの公開先。Web版だけが登録する。未登録なら公開しない。 */
    private static GameStateBridge gameStateBridge;

    /** 起動時に指定されたマスターシード（Web版の URL パラメータ ?seed= 用）。
     * 未指定なら null で、プレイ開始時にランダムに決める（2026-12-13決定）。 */
    private static Long initialMasterSeed;

    public static void setInitialMasterSeed(Long seed) {
        initialMasterSeed = seed;
    }

    public static Long initialMasterSeed() {
        return initialMasterSeed;
    }

    public static void setGameStateBridge(GameStateBridge bridge) {
        gameStateBridge = bridge;
    }

    /** ゲーム状態の公開先（Web版ブリッジ）が登録されているかを返す。 */
    public static boolean hasGameStateBridge() {
        return gameStateBridge != null;
    }

    /** ゲーム状態の JSON スナップショットを公開する。橋が未登録なら何もしない。 */
    public static void publishGameState(String json) {
        if (gameStateBridge != null) {
            gameStateBridge.publish(json);
        }
    }

    /** デバッグ操作の共通コア。MallScreen が show() で登録する。
     * window.__gameDebug（Web版のみ）の入り口がここを経由して呼ぶ。
     * 未登録ならデバッグ操作はできない（false を返す／何もしない）。 */
    private static DebugActions debugActions;

    public static void setDebugActions(DebugActions actions) {
        debugActions = actions;
    }

    public static DebugActions getDebugActions() {
        return debugActions;
    }

    /** __gameDebug.setFloor(floor) から呼ぶ。未登録なら false。 */
    public static boolean debugSetFloor(int floorNumber) {
        return debugActions != null && debugActions.setFloor(floorNumber);
    }

    /** __gameDebug.setFloor(floor, seed) から呼ぶ。シードは文字列で受ける
     * （JS の数値は 53 ビットまでしか正確でないため、__gameState の seed
     * 文字列をそのまま渡せるようにする）。読めなければ false。 */
    public static boolean debugSetFloorSeed(int floorNumber, String seed) {
        if (debugActions == null || seed == null) {
            return false;
        }
        try {
            long s = Long.parseLong(seed);
            return debugActions.setFloor(floorNumber, s);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** __gameDebug.setMasterSeed(seed) から呼ぶ。マスターシードを指定して
     * 最初から開始する（同じ世界線の再現用）。シードは文字列で受ける。 */
    public static boolean debugSetMasterSeed(String seed) {
        if (debugActions == null || seed == null) {
            return false;
        }
        try {
            return debugActions.setMasterSeed(Long.parseLong(seed));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** __gameDebug.giveItem(kind) から呼ぶ。未登録なら false。 */
    public static boolean debugGiveItem(String kindName) {
        return debugActions != null && debugActions.giveItem(kindName);
    }

    /** __gameDebug.setHp(hp) から呼ぶ。未登録なら false。 */
    public static boolean debugSetHp(int hp) {
        return debugActions != null && debugActions.setHp(hp);
    }

    /** __gameDebug.setAttack(atk) から呼ぶ。未登録なら false。 */
    public static boolean debugSetAttack(int attack) {
        return debugActions != null && debugActions.setAttack(attack);
    }

    /** __gameDebug.setDefense(def) から呼ぶ。未登録なら false。 */
    public static boolean debugSetDefense(int defense) {
        return debugActions != null && debugActions.setDefense(defense);
    }

    /** __gameDebug.setLevel(level) から呼ぶ。未登録なら false。 */
    public static boolean debugSetLevel(int level) {
        return debugActions != null && debugActions.setLevel(level);
    }

    /** __gameDebug.setExp(exp) から呼ぶ。未登録なら false。 */
    public static boolean debugSetExp(int exp) {
        return debugActions != null && debugActions.setExp(exp);
    }

    /** __gameDebug.spawnEnemy(kind, hp, atk, def) から呼ぶ。未登録なら false。 */
    public static boolean debugSpawnEnemy(String kindName, int hp, int attack, int defense) {
        return debugActions != null && debugActions.spawnEnemy(kindName, hp, attack, defense);
    }

    /** __gameDebug.setEncyclopediaStage(stage) から呼ぶ。未登録なら false（Issue #292）。 */
    public static boolean debugSetEncyclopediaStage(int stage) {
        return debugActions != null && debugActions.setEncyclopediaStage(stage);
    }

    /** __gameDebug.resetDebug() から呼ぶ。未登録なら何もしない。 */
    public static void debugResetDebug() {
        if (debugActions != null) {
            debugActions.resetDebug();
        }
    }

    /** __gameDebug.help() から呼ぶ。使い方の説明文を返す。
     * 説明文はゲームの状態に触れないので、画面の有無にかかわらず返せる。 */
    public static String debugHelp() {
        return DebugActions.help();
    }

    @Override
    public void create() {
        setScreen(new MallScreen(this));
    }

    @Override
    public void dispose() {
        Screen current = getScreen();
        super.dispose();
        if (current != null) {
            current.dispose();
        }
    }
}
