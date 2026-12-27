package com.nutomu.dopaminemall;

import java.util.List;

/**
 * 案内所（{@link Facility#INFO_DESK}）に常駐する受付嬢NPC（Issue #559 第1弾）。
 * 預かり・カスタム注文管理と密結合な {@link DepositNpc} とは分離した軽量NPCとして保持する。
 *
 * 第1弾では、話しかけるたびに以下のフロア情報をローテーションで案内する（何度でも利用可能）:
 * 0: エスカレーターの方角と距離
 * 1: 残りのアイテム数
 * 2: 残りの敵の数
 * 3: 転売ヤーの有無
 * 4: カスタム屋の有無
 */
final class InfoDeskNpc {
    static final int TOPIC_COUNT = 5;
    static final int TOPIC_ESCALATOR = 0;
    static final int TOPIC_ITEMS = 1;
    static final int TOPIC_ENEMIES = 2;
    static final int TOPIC_TRADER = 3;
    static final int TOPIC_BLACKSMITH = 4;

    /** 案内所受付嬢の描画ティント（清潔感のあるシアン・ミント系）。 */
    static final float TINT_R = 0.78f;
    static final float TINT_G = 0.94f;
    static final float TINT_B = 1.00f;

    final int x;
    final int y;
    private int talkIndex = 0;

    InfoDeskNpc(int x, int y) {
        this.x = x;
        this.y = y;
    }

    boolean isAt(int tx, int ty) {
        return this.x == tx && this.y == ty;
    }

    String label() {
        return Localization.t("info_desk.npc_label");
    }

    /** 次の案内トピック番号を返し、内部カウンタを1進める。 */
    int nextTopic() {
        int topic = talkIndex % TOPIC_COUNT;
        talkIndex = (talkIndex + 1) % TOPIC_COUNT;
        return topic;
    }

    /** 現在の案内メッセージを生成し、次回トピックへ進める。 */
    String talk(String escalatorDir, int escalatorDist,
                int itemCount, int enemyCount,
                boolean hasTrader, boolean hasBlacksmith) {
        return formatMessage(nextTopic(), escalatorDir, escalatorDist,
                itemCount, enemyCount, hasTrader, hasBlacksmith);
    }

    /** 指定トピック番号に対応する案内メッセージを返す（純粋関数）。 */
    static String formatMessage(int topic, String escalatorDir, int escalatorDist,
                                int itemCount, int enemyCount,
                                boolean hasTrader, boolean hasBlacksmith) {
        switch (Math.floorMod(topic, TOPIC_COUNT)) {
            case TOPIC_ESCALATOR:
                return Localization.t("msg.info_desk", escalatorDir, escalatorDist);
            case TOPIC_ITEMS:
                return Localization.t("info_desk.items", itemCount);
            case TOPIC_ENEMIES:
                return Localization.t("info_desk.enemies", enemyCount);
            case TOPIC_TRADER:
                return Localization.t(hasTrader ? "info_desk.trader_yes" : "info_desk.trader_no");
            case TOPIC_BLACKSMITH:
            default:
                return Localization.t(hasBlacksmith
                        ? "info_desk.blacksmith_yes" : "info_desk.blacksmith_no");
        }
    }

    /**
     * フロアの案内所（{@link Facility#INFO_DESK}）に受付嬢を1体配置する。
     * 案内所がないフロアでは null を返す。
     * 優先順:
     * 1) COUNTER タイルに上下左右で隣接する歩行可能マス（カウンター脇／裏）
     * 2) 案内所エリア内の歩行可能マス
     */
    static InfoDeskNpc spawnForFloor(Floor floor,
                                     List<Enemy> enemies,
                                     List<Item> items,
                                     DepositNpc depositNpcs,
                                     List<int[]> propCoords,
                                     int playerX, int playerY) {
        if (floor == null || floor.facilities == null) {
            return null;
        }
        FacilityPlacement infoDesk = null;
        for (int i = 0; i < floor.facilities.size(); i++) {
            FacilityPlacement fp = floor.facilities.get(i);
            if (fp != null && fp.kind == Facility.INFO_DESK) {
                infoDesk = fp;
                break;
            }
        }
        if (infoDesk == null) {
            return null;
        }

        // 1) COUNTER タイルの上下左右に隣接する空きマスを優先
        int[][] dirs = {{0, -1}, {1, 0}, {-1, 0}, {0, 1}};
        for (int y = infoDesk.y0; y <= infoDesk.y1; y++) {
            for (int x = infoDesk.x0; x <= infoDesk.x1; x++) {
                if (!floor.inBounds(x, y) || floor.tiles[x][y] != Floor.Tile.COUNTER) {
                    continue;
                }
                for (int d = 0; d < dirs.length; d++) {
                    int nx = x + dirs[d][0];
                    int ny = y + dirs[d][1];
                    if (nx >= infoDesk.x0 && nx <= infoDesk.x1
                            && ny >= infoDesk.y0 && ny <= infoDesk.y1
                            && isSpawnCandidate(floor, nx, ny, enemies, items,
                                    depositNpcs, propCoords, playerX, playerY)) {
                        return new InfoDeskNpc(nx, ny);
                    }
                }
            }
        }

        // 2) 案内所エリア内の歩行可能な空きマスにフォールバック
        for (int y = infoDesk.y0; y <= infoDesk.y1; y++) {
            for (int x = infoDesk.x0; x <= infoDesk.x1; x++) {
                if (isSpawnCandidate(floor, x, y, enemies, items,
                        depositNpcs, propCoords, playerX, playerY)) {
                    return new InfoDeskNpc(x, y);
                }
            }
        }
        return null;
    }

    private static boolean isSpawnCandidate(Floor floor, int x, int y,
                                            List<Enemy> enemies,
                                            List<Item> items,
                                            DepositNpc depositNpcs,
                                            List<int[]> propCoords,
                                            int playerX, int playerY) {
        if (!floor.inBounds(x, y) || !floor.isWalkable(x, y)) {
            return false;
        }
        if (x == playerX && y == playerY) {
            return false;
        }
        if (x == floor.stairX && y == floor.stairY) {
            return false;
        }
        if (x == floor.escX && y == floor.escY) {
            return false;
        }
        if (floor.doors != null && floor.doors[x][y]) {
            return false;
        }
        if (floor.cartAt(x, y) != null) {
            return false;
        }
        if (depositNpcs != null && depositNpcs.npcAt(x, y) != null) {
            return false;
        }
        if (enemies != null) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy e = enemies.get(i);
                if (e != null && e.occupies(x, y)) {
                    return false;
                }
            }
        }
        if (items != null) {
            for (int i = 0; i < items.size(); i++) {
                Item it = items.get(i);
                if (it != null && it.x == x && it.y == y) {
                    return false;
                }
            }
        }
        if (propCoords != null) {
            for (int i = 0; i < propCoords.size(); i++) {
                int[] p = propCoords.get(i);
                if (p != null && p.length >= 2 && p[0] == x && p[1] == y) {
                    return false;
                }
            }
        }
        return true;
    }
}
