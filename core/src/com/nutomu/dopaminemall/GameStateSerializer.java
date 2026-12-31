package com.nutomu.dopaminemall;

import java.util.List;

/**
 * ゲーム状態スナップショット（Web版の {@code window.__gameState}）の JSON シリアライザ。
 * {@link MallScreen} から JSON 生成責務を分離し、OpenGL 非依存で単体検証できるようにする（Issue #56）。
 * GWT(HTML5) ビルド互換のため、標準 StringBuilder と Java 8 構文のみを使用する。
 */
final class GameStateSerializer {

    /** 1フレーム分のスナップショット入力（MallScreen 側で再利用し毎フレームの生成を避ける）。 */
    static final class Snapshot {
        String buildVersion;
        boolean titleScreen;
        boolean gameOver;
        boolean japanese;
        String gamepadLayout;
        String subScreen;
        List<String> menuOptions;
        int focusedIndex;
        float fpsAvg;
        float fpsMin;
        float frameMsMax;
        boolean animating;
        Floor floor;
        long masterSeed;
        String lastAction;
        boolean lastActionAccepted;
        List<String> recentEvents;
        int floorNumber;
        int turn;
        int playerX;
        int playerY;
        int playerFacing;
        int playerHp;
        int playerMaxHp;
        int playerLevel;
        int playerExp;
        int expForNextLevel;
        int playerAttack;
        int playerDefense;
        int playerGold;
        float dopamine;
        float dopamineMax;
        String playerStatusSummary;
        int playerStuckStage;
        String heroAction;
        List<Enemy> enemies;
        List<Item> inventory;
        Item equippedWeapon;
        Item equippedArmor;
        boolean showInventory;
        boolean showLog;
        int logCount;
        boolean showHelp;
        boolean showStairsConfirm;
        boolean bossRoomActivated;
        String message;
        String announcement;
    }

    private final StringBuilder sb = new StringBuilder(1024);

    /** 小数1桁の文字列（FPS 表示・JSON 公開用。ロケールに依存しない）。 */
    static String fmt1(float v) {
        int scaled = Math.round(v * 10f);
        return (scaled / 10) + "." + (scaled % 10);
    }

    /** スナップショットを JSON 文字列へシリアライズする。 */
    String serialize(Snapshot s) {
        sb.setLength(0);
        sb.append('{');
        sb.append("\"build\":");
        appendJsonString(sb, s.buildVersion);
        sb.append(",\"screen\":\"");
        sb.append(s.titleScreen ? "title" : (s.gameOver ? "gameover" : "playing"));
        sb.append("\",\"lang\":\"");
        sb.append(s.japanese ? "ja" : "en");
        sb.append("\",\"gamepadLayout\":");
        appendJsonString(sb, s.gamepadLayout != null ? s.gamepadLayout : GamepadSettings.Layout.NINTENDO.prefValue());
        sb.append(",\"subScreen\":\"");
        sb.append(s.subScreen);
        sb.append("\",\"menuOptions\":[");
        if (s.menuOptions != null) {
            for (int i = 0; i < s.menuOptions.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                appendJsonString(sb, s.menuOptions.get(i));
            }
        }
        sb.append("],\"focusedIndex\":").append(s.focusedIndex);
        // FPS 計測（2026-12-13）：直近約5秒の平均 FPS・最低 FPS・最遅フレーム ms。
        sb.append(",\"fps\":").append(fmt1(s.fpsAvg));
        sb.append(",\"fpsMin\":").append(fmt1(s.fpsMin));
        sb.append(",\"frameMsMax\":").append(fmt1(s.frameMsMax));
        sb.append(",\"isAnimating\":").append(s.animating);
        sb.append(",\"isGameOver\":").append(s.gameOver);
        sb.append(",\"seed\":");
        if (s.floor != null) {
            // long は JS の 53bit 精度を超えるため文字列で出す。
            sb.append('"').append(s.floor.seed).append('"');
        } else {
            sb.append("null");
        }
        // マスターシード（同じ値なら同じ世界線が再現される）。
        // runSeed は旧名の互換用に同じ値を出す。
        sb.append(",\"masterSeed\":\"").append(s.masterSeed).append('"');
        sb.append(",\"runSeed\":\"").append(s.masterSeed).append('"');
        sb.append(",\"lastAction\":");
        appendJsonString(sb, s.lastAction);
        sb.append(",\"lastActionAccepted\":").append(s.lastActionAccepted);
        sb.append(",\"recentEvents\":[");
        if (s.recentEvents != null) {
            for (int i = 0; i < s.recentEvents.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                appendJsonString(sb, s.recentEvents.get(i));
            }
        }
        sb.append("],\"floorNumber\":").append(s.floorNumber);
        sb.append(",\"turn\":").append(s.turn);
        sb.append(",\"player\":{\"x\":").append(s.playerX);
        sb.append(",\"y\":").append(s.playerY);
        sb.append(",\"facing\":").append(s.playerFacing);
        sb.append(",\"hp\":").append(s.playerHp);
        sb.append(",\"maxHp\":").append(s.playerMaxHp);
        sb.append(",\"level\":").append(s.playerLevel);
        sb.append(",\"exp\":").append(s.playerExp);
        sb.append(",\"expForNextLevel\":").append(s.expForNextLevel);
        sb.append(",\"attack\":").append(s.playerAttack);
        sb.append(",\"defense\":").append(s.playerDefense);
        sb.append(",\"gold\":").append(s.playerGold);
        sb.append(",\"dopamine\":").append(fmt1(s.dopamine));
        sb.append(",\"dopamineMax\":").append(fmt1(s.dopamineMax));
        sb.append(",\"status\":");
        appendJsonString(sb, s.playerStatusSummary);
        sb.append(",\"stuckStage\":").append(s.playerStuckStage);
        sb.append(",\"heroAction\":");
        appendJsonString(sb, s.heroAction);
        sb.append('}');
        sb.append(",\"enemies\":[");
        if (s.enemies != null) {
            for (int i = 0; i < s.enemies.size(); i++) {
                Enemy e = s.enemies.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"id\":").append(i);
                sb.append(",\"kind\":\"").append(e.kind.name()).append('"');
                sb.append(",\"category\":\"").append(e.kind.category().name()).append('"');
                sb.append(",\"x\":").append(e.x);
                sb.append(",\"y\":").append(e.y);
                sb.append(",\"hp\":").append(e.hp);
                sb.append(",\"maxHp\":").append(e.maxHp);
                sb.append(",\"attack\":").append(e.attack);
                sb.append(",\"isBoss\":").append(e.isBoss);
                sb.append(",\"fast\":").append(e.isFast());
                sb.append(",\"fleeing\":").append(e.fleeing);
                sb.append(",\"stolenCount\":").append(e.stolenItems.size());
                sb.append(",\"bossFluctuationPercent\":").append(fmt1((float) (e.bossFluctuation * 100)));
                sb.append(",\"strong\":").append(e.strong);
                sb.append(",\"stuckStage\":").append(e.stuckStage);
                sb.append(",\"facing\":").append(e.facing);
                sb.append(",\"tileWidth\":").append(e.tileWidth());
                sb.append(",\"tileHeight\":").append(e.tileHeight());
                sb.append(",\"parts\":[");
                boolean firstPart = true;
                for (int dy = 0; dy < e.tileHeight(); dy++) {
                    for (int dx = 0; dx < e.tileWidth(); dx++) {
                        if (!firstPart) {
                            sb.append(',');
                        }
                        firstPart = false;
                        sb.append("{\"x\":").append(e.x + dx);
                        sb.append(",\"y\":").append(e.y + dy);
                        sb.append(",\"part\":\"")
                                .append(e.partAt(e.x + dx, e.y + dy).name())
                                .append("\"}");
                    }
                }
                sb.append(']');
                sb.append('}');
            }
        }
        sb.append("],\"inventory\":[");
        if (s.inventory != null) {
            for (int i = 0; i < s.inventory.size(); i++) {
                Item it = s.inventory.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"kind\":\"").append(it.kind.name()).append('"');
                sb.append(",\"name\":");
                appendJsonString(sb, it.kind.label());
                sb.append(",\"enhance\":").append(it.enhanceLevel);
                sb.append(",\"count\":").append(it.count);
                sb.append(",\"effects\":");
                appendEffects(sb, it);
                if (it.comboBonusPercent > 0) {
                    sb.append(",\"comboBonus\":").append(it.comboBonusPercent);
                }
                appendComboEffect(sb, it);
                sb.append('}');
            }
        }
        sb.append("],\"equippedWeapon\":");
        appendEquipped(sb, s.equippedWeapon);
        sb.append(",\"equippedArmor\":");
        appendEquipped(sb, s.equippedArmor);
        sb.append(",\"showInventory\":").append(s.showInventory);
        sb.append(",\"showLog\":").append(s.showLog);
        sb.append(",\"logCount\":").append(s.logCount);
        sb.append(",\"showHelp\":").append(s.showHelp);
        sb.append(",\"showStairsConfirm\":").append(s.showStairsConfirm);
        if (s.floor != null) {
            sb.append(",\"stairs\":{\"x\":").append(s.floor.stairX);
            sb.append(",\"y\":").append(s.floor.stairY).append('}');
            sb.append(",\"escalator\":{\"x\":").append(s.floor.escX);
            sb.append(",\"y\":").append(s.floor.escY).append('}');
            sb.append(",\"facilities\":[");
            for (int i = 0; i < s.floor.facilities.size(); i++) {
                FacilityPlacement p = s.floor.facilities.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"kind\":\"").append(p.kind.name()).append('"');
                sb.append(",\"x0\":").append(p.x0);
                sb.append(",\"y0\":").append(p.y0);
                sb.append(",\"x1\":").append(p.x1);
                sb.append(",\"y1\":").append(p.y1);
                sb.append('}');
            }
            sb.append(']');
            // 滑る床のタイル一覧（2026-12-08実装。Web検証用）。
            sb.append(",\"slippery\":[");
            boolean firstSlippery = true;
            for (int x = 0; x < s.floor.w; x++) {
                for (int y = 0; y < s.floor.h; y++) {
                    if (s.floor.slippery[x][y]) {
                        if (!firstSlippery) {
                            sb.append(',');
                        }
                        firstSlippery = false;
                        sb.append("{\"x\":").append(x);
                        sb.append(",\"y\":").append(y).append('}');
                    }
                }
            }
            sb.append(']');
            // 床ギミック一覧とボス部屋（2026-12-13決定。Web検証用）。
            sb.append(",\"gimmicks\":[");
            for (int i = 0; i < s.floor.gimmicks.size(); i++) {
                Floor.Gimmick g = s.floor.gimmicks.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"kind\":\"").append(g.kind.name()).append('"');
                sb.append(",\"x\":").append(g.x);
                sb.append(",\"y\":").append(g.y);
                sb.append(",\"switchColor\":\"")
                        .append(g.switchColor == null
                                ? "" : g.switchColor.name())
                        .append('"');
                sb.append(",\"linkX\":").append(g.linkX);
                sb.append(",\"linkY\":").append(g.linkY);
                sb.append(",\"active\":").append(g.active);
                sb.append(",\"inBossRoom\":")
                        .append(s.floor.isInBossRoom(g.x, g.y));
                sb.append('}');
            }
            sb.append(']');
            // ショッピングカート一覧（2026-12-15決定。Web検証用）。
            sb.append(",\"carts\":[");
            for (int i = 0; i < s.floor.carts.size(); i++) {
                Floor.Cart c = s.floor.carts.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append("{\"x\":").append(c.x);
                sb.append(",\"y\":").append(c.y).append('}');
            }
            sb.append(']');
            sb.append(",\"spanningSprites\":");
            sb.append(s.floor.serializeSpanningSpritesJson());
            sb.append(",\"bossRoom\":");
            if (s.floor.hasBossRoom) {
                sb.append("{\"x0\":").append(s.floor.bossRoomX0);
                sb.append(",\"y0\":").append(s.floor.bossRoomY0);
                sb.append(",\"x1\":").append(s.floor.bossRoomX1);
                sb.append(",\"y1\":").append(s.floor.bossRoomY1);
                sb.append(",\"doorX\":").append(s.floor.bossDoorX);
                sb.append(",\"doorY\":").append(s.floor.bossDoorY);
                sb.append(",\"gimmick\":\"")
                        .append(s.floor.bossGimmick == null
                                ? "" : s.floor.bossGimmick.name())
                        .append('"');
                sb.append(",\"activated\":").append(s.bossRoomActivated);
                sb.append(",\"entranceSealed\":").append(s.floor.bossEntranceSealed);
                sb.append(",\"exitDoorX\":").append(s.floor.bossExitDoorX);
                sb.append(",\"exitDoorY\":").append(s.floor.bossExitDoorY);
                sb.append(",\"exitDoorLocked\":").append(s.floor.bossExitDoorLocked);
                sb.append('}');
            } else {
                sb.append("null");
            }
        } else {
            sb.append(",\"stairs\":null,\"escalator\":null,\"facilities\":[]");
            sb.append(",\"slippery\":[],\"gimmicks\":[],\"carts\":[],\"spanningSprites\":[]");
            sb.append(",\"bossRoom\":null");
        }
        sb.append(",\"message\":");
        appendJsonString(sb, s.message);
        sb.append(",\"announcement\":");
        appendJsonString(sb, s.announcement);
        sb.append('}');
        return sb.toString();
    }

    /** 装備中のアイテム1件を JSON にする。未装備なら null。 */
    static void appendEquipped(StringBuilder sb, Item item) {
        if (item == null) {
            sb.append("null");
            return;
        }
        sb.append("{\"kind\":\"").append(item.kind.name()).append('"');
        sb.append(",\"name\":");
        appendJsonString(sb, item.kind.label());
        sb.append(",\"enhance\":").append(item.enhanceLevel);
        sb.append(",\"effects\":");
        appendEffects(sb, item);
        if (item.comboBonusPercent > 0) {
            sb.append(",\"comboBonus\":").append(item.comboBonusPercent);
        }
        appendComboEffect(sb, item);
        sb.append('}');
    }

    /** 魔改造の組み合わせ効果を JSON フィールドとして追加する（Issue #201）。 */
    static void appendComboEffect(StringBuilder sb, Item item) {
        if (item == null || item.comboEffect == null || item.comboEffect.kind == null) {
            return;
        }
        sb.append(",\"comboEffect\":{\"kind\":");
        appendJsonString(sb, item.comboEffect.kind.name());
        sb.append(",\"materialRarity\":").append(item.comboEffect.materialRarity);
        sb.append(",\"ratePercent\":").append(item.comboEffect.displayRatePercent(item.comboBonusPercent));
        if (item.comboEffect.tier != null) {
            sb.append(",\"tier\":");
            appendJsonString(sb, item.comboEffect.tier.name());
        }
        sb.append('}');
    }

    /** アイテムの付与効果リストを JSON 配列として追加する（Issue #199）。 */
    static void appendEffects(StringBuilder sb, Item item) {
        sb.append('[');
        if (item != null && item.effects != null) {
            for (int i = 0; i < item.effects.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                appendJsonString(sb, item.effects.get(i).serializeToken());
            }
        }
        sb.append(']');
    }

    /** 文字列を JSON 文字列リテラルとして追加する（" と \ と制御文字を逃がす）。 */
    static void appendJsonString(StringBuilder sb, String s) {
        sb.append('"');
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"') {
                    sb.append("\\\"");
                } else if (c == '\\') {
                    sb.append("\\\\");
                } else if (c < 0x20) {
                    sb.append("\\u00");
                    sb.append(Character.forDigit((c >> 4) & 0xF, 16));
                    sb.append(Character.forDigit(c & 0xF, 16));
                } else {
                    sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
