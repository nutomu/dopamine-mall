package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 案内所（{@link Facility#INFO_DESK}）に紐づく軽量な受付嬢NPC（Issue #559 第1弾・第2弾）。
 * <ul>
 *   <li>{@link DepositNpc}（預かり・注文管理）とは分離し、フロア情報の案内と館内放送のみを担う。</li>
 *   <li>案内所内の {@link Floor.Tile#COUNTER} マスに配置されるため、敵・カート・ワープ・アイテム配置等の
 *       通行可能判定をそのまま再利用でき、既存ロジックと干渉しない。</li>
 *   <li>話しかけるたびに異なるトピック（残りアイテム数 → 残り敵数 → 転売ヤー／カスタム屋有無 →
 *       エスカレーターの方角・距離）を最新のフロア状態で何度でも案内できる。</li>
 *   <li>館内放送は1フロア1回限り。通常敵のみ（ボス・サボる店員・逃走中盗み敵を除外）を対象に、
 *       案内所から半径 {@link #BROADCAST_RADIUS} 以内かつ最大 {@link #BROADCAST_MAX_ENEMIES} 体を
 *       {@link #BROADCAST_DURATION_TURNS} ターンの間だけ案内所付近へ誘導する。</li>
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

    /** 館内放送で誘導する案内所からの最大チェビシェフ距離（保守的初期値）。 */
    public static final int BROADCAST_RADIUS = 16;
    /** 館内放送で同時に誘導する最大敵体数（保守的初期値）。 */
    public static final int BROADCAST_MAX_ENEMIES = 5;
    /** 館内放送による誘導の有効ターン数（保守的初期値）。 */
    public static final int BROADCAST_DURATION_TURNS = 18;
    /** 誘導先からこの距離以内に到達したら通常AIへ戻す。 */
    public static final int BROADCAST_ARRIVAL_DIST = 2;

    private static final InfoTopic[] TOPICS = InfoTopic.values();

    private boolean present;
    private int x = -1;
    private int y = -1;
    private int nextTopicIndex;
    private boolean broadcastUsed;

    /** ラン開始・リスタート・フロア切替時に状態を初期化する。 */
    public void reset() {
        present = false;
        x = -1;
        y = -1;
        nextTopicIndex = 0;
        broadcastUsed = false;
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

    /** このフロアで既に館内放送を実行済みか。 */
    public boolean isBroadcastUsed() {
        return broadcastUsed;
    }

    /**
     * 館内放送を実行し、条件に合う通常敵を最大 {@link #BROADCAST_MAX_ENEMIES} 体まで誘導する。
     * <ul>
     *   <li>未配置または既に放送済みの場合は何もせず {@code -1} を返す。</li>
     *   <li>ボス（{@code isBoss} / {@code bossRank != NONE}）、サボる店員（{@link EnemySkill#SLACK_OFF}）、
     *       逃走中の盗み敵（{@link Enemy#isFleeingThief()}）は対象外。</li>
     *   <li>案内所位置（{@link #x()}, {@link #y()}）からチェビシェフ距離 {@link #BROADCAST_RADIUS} 以内の
     *       敵を近い順に最大 {@link #BROADCAST_MAX_ENEMIES} 体選び、誘導先をセットする。</li>
     * </ul>
     * @return 実際に誘導した敵体数（未配置・使用済みの場合は -1）
     */
    public int triggerBroadcast(List<Enemy> enemies, int targetX, int targetY) {
        if (!present || broadcastUsed) {
            return -1;
        }
        broadcastUsed = true;
        if (enemies == null || enemies.isEmpty()) {
            return 0;
        }
        final int originX = this.x;
        final int originY = this.y;
        List<Enemy> candidates = new ArrayList<Enemy>();
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e == null || !e.isAlive()) {
                continue;
            }
            if (e.isBoss || e.bossRank != Enemy.BossRank.NONE) {
                continue;
            }
            if (e.hasSkill(EnemySkill.SLACK_OFF) || e.isFleeingThief()) {
                continue;
            }
            if (e.distanceTo(originX, originY) <= BROADCAST_RADIUS) {
                candidates.add(e);
            }
        }
        Collections.sort(candidates, new Comparator<Enemy>() {
            @Override
            public int compare(Enemy a, Enemy b) {
                return Integer.compare(a.distanceTo(originX, originY), b.distanceTo(originX, originY));
            }
        });
        int lured = Math.min(BROADCAST_MAX_ENEMIES, candidates.size());
        for (int i = 0; i < lured; i++) {
            candidates.get(i).setBroadcastTarget(targetX, targetY, BROADCAST_DURATION_TURNS);
        }
        return lured;
    }

    /** 館内放送の結果メッセージを返す（luredCount < 0 は使用済み）。 */
    public static String formatBroadcastMessage(int luredCount) {
        if (luredCount < 0) {
            return Localization.t("msg.info_desk_broadcast_used");
        }
        if (luredCount == 0) {
            return Localization.t("msg.info_desk_broadcast_none");
        }
        return Localization.t("msg.info_desk_broadcast", luredCount);
    }

    /**
     * 次のフロア情報メッセージを最新のフロア状態から生成し、トピックを1つ進める。
     * 何度でも呼び出せ、呼び出すたびに異なるトピックを順番に返す。
     */
    public String nextFloorInfoMessage(int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist) {
        return nextFloorInfoMessage(remainingItems, remainingEnemies,
                hasTrader, hasCustomShop, escalatorCompass, escalatorDist, false);
    }

    /**
     * {@link #nextFloorInfoMessage(int, int, boolean, boolean, String, int)} の
     * ボス部屋奥扉対応版（Issue #800）。{@code bossExitDoor} が true の階では
     * エスカレーター案内が「ボス部屋の奥の扉の先」を指す文言になる
     * （方角・距離は奥の扉までのもの）。
     */
    public String nextFloorInfoMessage(int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist, boolean bossExitDoor) {
        InfoTopic topic = TOPICS[nextTopicIndex];
        nextTopicIndex = (nextTopicIndex + 1) % TOPICS.length;
        return formatTopicMessage(topic, remainingItems, remainingEnemies,
                hasTrader, hasCustomShop, escalatorCompass, escalatorDist, bossExitDoor);
    }

    /** 指定トピックの案内メッセージを生成する。 */
    public static String formatTopicMessage(InfoTopic topic, int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist) {
        return formatTopicMessage(topic, remainingItems, remainingEnemies,
                hasTrader, hasCustomShop, escalatorCompass, escalatorDist, false);
    }

    /** 指定トピックの案内メッセージを生成する（Issue #800：奥扉案内対応）。 */
    public static String formatTopicMessage(InfoTopic topic, int remainingItems, int remainingEnemies,
            boolean hasTrader, boolean hasCustomShop,
            String escalatorCompass, int escalatorDist, boolean bossExitDoor) {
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
                return Localization.t(bossExitDoor
                        ? "msg.info_desk_boss_exit_door" : "msg.info_desk",
                        safeCompass, safeDist);
        }
    }
}
