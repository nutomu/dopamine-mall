package com.nutomu.dopaminemall.gwt;

import com.nutomu.dopaminemall.DopamineMallGame;

/** デバッグ操作の Web 版への公開（window.__gameDebug）。
 * __gameState（読み取り専用）とは別物で、こちらはゲームの状態を変える。
 * デバッグ用なので Web 版だけに公開する。Android／デスクトップにはない。
 * 実際の処理は core の DebugActions（デバッグメニューと共通）で、
 * ここは JS から呼ぶための薄い入り口だけ。画面がまだない状態で呼ぶと
 * false を返す（何もしない）。
 * 例：__gameDebug.setFloor(5)、__gameDebug.setFloor(5, "12345")、__gameDebug.setMasterSeed("12345")、
 * __gameDebug.giveItem("FRYING_PAN")、__gameDebug.setHp(10)、
 * __gameDebug.setAttack(20)、__gameDebug.setDefense(5)、
 * __gameDebug.setLevel(10)、__gameDebug.setExp(800)、
 * __gameDebug.spawnEnemy("GUARD_YOUNG", 24, 8, 0)、__gameDebug.resetDebug()、
 * __gameDebug.help()（使い方の説明文を返す） */
public class GwtGameDebugBridge {
    /** window.__gameDebug を作る。HtmlLauncher から呼ぶ。 */
    public static void install() {
        installGameDebug();
    }

    private static native void installGameDebug() /*-{
        $wnd.__gameDebug = {
            setFloor: function(floor, seed) {
                if (seed === undefined || seed === null) {
                    return @com.nutomu.dopaminemall.DopamineMallGame::debugSetFloor(I)(floor);
                }
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetFloorSeed(ILjava/lang/String;)(floor, String(seed));
            },
            setMasterSeed: function(seed) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetMasterSeed(Ljava/lang/String;)(String(seed));
            },
            giveItem: function(kind) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugGiveItem(Ljava/lang/String;)(kind);
            },
            setHp: function(hp) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetHp(I)(hp);
            },
            setAttack: function(atk) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetAttack(I)(atk);
            },
            setDefense: function(def) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetDefense(I)(def);
            },
            setLevel: function(level) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetLevel(I)(level);
            },
            setExp: function(exp) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetExp(I)(exp);
            },
            spawnEnemy: function(kind, hp, atk, def) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSpawnEnemy(Ljava/lang/String;III)(kind, hp, atk, def);
            },
            setEncyclopediaStage: function(stage) {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugSetEncyclopediaStage(I)(stage);
            },
            resetDebug: function() {
                @com.nutomu.dopaminemall.DopamineMallGame::debugResetDebug()();
            },
            help: function() {
                return @com.nutomu.dopaminemall.DopamineMallGame::debugHelp()();
            }
        };
    }-*/;
}
