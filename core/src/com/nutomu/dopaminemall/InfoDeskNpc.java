package com.nutomu.dopaminemall;

/**
 * 案内所（{@link Facility#INFO_DESK}）に紐づく軽量な受付嬢NPC（Issue #559 第1弾）。
 * <ul>
 *   <li>{@link DepositNpc}（預かり・注文管理）とは分離し、フロア情報の案内のみを担う。</li>
 *   <li>案内所内の {@link Floor.Tile#COUNTER} マスに配置されるため、敵・カート・ワープ・アイテム配置等の
 *       通行可能判定をそのまま再利用でき、既存ロジックと干渉しない。</li>
 *   <li>話しかけるたびに異なるトピック（残りアイテム数 → 残り敵数 → 転売ヤー／カスタム屋有無 →
 *       エスカレーターの方角・距離）を最新のフロア状態で何度でも案内する。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class InfoDeskNpc {

    /** 受付嬢がローテーションで案内するフロア情報の種別。 */
    public enum InfoTopic {
        REMAINING_ITEMS,
        REMAINING_ENEMIES,
        FLOOR_NPCS,
        ESCALATOR
    }

    private static final InfoTopic[] TOPICS = InfoTopic.values();

    private boolean present;
    private int x = -1;
    private int y = -1;
    private int nextTopicIndex;

    /** ラン開始・リスタート・フロア切替時に状態を初期化する。 */
    public void reset() {
        present = false;
        x = -1;
        y = -1;
        nextTopicIndex = 0;
    }

    /**
     * 現在フロアの案内所（{@link Facility#INFO_DESK}）を探し、受付嬢NPCを配置する。
     * 案内所内の {@link Floor.Tile#COUNTER} タイルを優先し、テスト用フロア等でカウンターが無い場合は
     * 案内所内の空き床タイルへフォールバックする。案内所が無いフロアでは非配置になる。
     */
    public void spawnForFloor(Floor floor) {
        reset();
        if (floor == null || floor.facilities == null) {
            return;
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
            return;
        }

        int fallbackX = -1;
        int fallbackY = -1;
        for (int ty = infoDesk.y0; ty <= infoDesk.y1; ty++) {
            for (int tx = infoDesk.x0; tx <= infoDesk.x1; tx++) {
                if (!floor.inBounds(tx, ty)) {
                    continue;
                }
                if (floor.tiles[tx][ty] == Floor.Tile.COUNTER) {
                    present = true;
                    x = tx;
                    y = ty;
                    return;
                }
                if (fallbackX < 0 && floor.tiles[tx][ty] == Floor.Tile.FLOOR
                        && (tx != floor.startX || ty != floor.startY)
                        && (tx != floor.escX || ty != floor.escY)
                        && (tx != floor.stairX || ty != floor.stairY)) {
                    fallbackX = tx;
                    fallbackY = ty;
                }
            }
        }
        if (fallbackX >= 0) {
            present = true;
            x = fallbackX;
            y = fallbackY;
        }
    }

    /** 現在フロアに受付嬢NPCが配置されているか。 */
    public boolean isPresent() {
        return present;
    }

    /** 受付嬢NPCのX座標（未配置時は -1）。 */
    public int x() {
        return x;
    }

    /** 受付嬢NPCのY座標（未配置時は -1）。 */
    public int y() {
        return y;
    }

    /** 指定座標に受付嬢NPCがいるか。 */
    public boolean isAt(int tx, int ty) {
        return present && x == tx && y == ty;
    }

    /** 次に案内するトピックのインデックス（0..TOPICS.length-1）。 */
    public int nextTopicIndex() {
        return nextTopicIndex;
    }

    /**
     * 次のフロア情報メッセージを最新のフロア状態から生成し、トピックを1つ進める。
     * 何度でも呼び出せ、呼び出すたびに異なるトピックを順番に返す。
     */
    public String nextFloorInfoMessage(int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist) {
        InfoTopic topic = TOPICS[nextTopicIndex];
        nextTopicIndex = (nextTopicIndex + 1) % TOPICS.length;
        return formatTopicMessage(topic, remainingItems, remainingEnemies,
                hasTrader, hasCustomShop, escalatorCompass, escalatorDist);
    }

    /** 指定トピックの案内メッセージを生成する。 */
    public static String formatTopicMessage(InfoTopic topic, int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist) {
        int safeItems = Math.max(0, remainingItems);
        int safeEnemies = Math.max(0, remainingEnemies);
        int safeDist = Math.max(0, escalatorDist);
        String safeCompass = escalatorCompass != null ? escalatorCompass : "";
        switch (topic) {
            case REMAINING_ITEMS:
                if (safeItems <= 0) {
                    return Localization.t("msg.info_desk_items_none");
                }
                return Localization.t("msg.info_desk_items", safeItems);
            case REMAINING_ENEMIES:
                if (safeEnemies <= 0) {
                    return Localization.t("msg.info_desk_enemies_none");
                }
                return Localization.t("msg.info_desk_enemies", safeEnemies);
            case FLOOR_NPCS:
                if (hasTrader && hasCustomShop) {
                    return Localization.t("msg.info_desk_npcs_both");
                }
                if (hasTrader) {
                    return Localization.t("msg.info_desk_npcs_trader");
                }
                if (hasCustomShop) {
                    return Localization.t("msg.info_desk_npcs_custom");
                }
                return Localization.t("msg.info_desk_npcs_none");
            case ESCALATOR:
            default:
                return Localization.t("msg.info_desk", safeCompass, safeDist);
        }
    }
}
