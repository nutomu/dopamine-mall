package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 称号システム用の永続統計カウンタとラン／フロア単位の進行状態トラッカー（Issue #265）。
 * - 永続統計は Preferences（"dopamine-mall"）へコンパクト文字列で保存（3プラットフォーム共通・GWT互換）。
 * - ラン／フロア単位のフラグ（被ダメ有無・DP0%到達・DP200%エッジ・DP100%連続突破）を
 *   純粋Javaで分離管理し、階遷移・リスタート・セーブ復元時のリセット漏れを防ぐ。
 */
public final class TitleStats {

    public static final int LOWER_MAX_FLOOR = 50;
    public static final int MIDDLE_MIN_FLOOR = 51;
    public static final int MIDDLE_MAX_FLOOR = 80;
    public static final int UPPER_MIN_FLOOR = 81;
    public static final int UPPER_MAX_FLOOR = 89;
    public static final int INFINITE_MIN_FLOOR = 90;

    public static final float DP_HIGH_THRESHOLD = 100f;
    public static final float DP_BOSS_THRESHOLD = 150f;
    public static final float DP_MAX_THRESHOLD = 200f;

    // 永続統計カウンタ
    private final Set<Integer> defeatedBossFloors = new HashSet<Integer>();
    private int maxFloorReached = 0;
    private int maxInfiniteDistance = 0;

    private int lowerKills = 0;
    private int middleKills = 0;
    private int upperKills = 0;
    private int infiniteKills = 0;
    private int totalKills = 0;

    private long lowerGold = 0L;
    private long middleGold = 0L;
    private long infiniteGold = 0L;
    private long totalGold = 0L;

    private int customShopUses = 0;
    private int resellerUses = 0;
    private int timeSalePurchases = 0;
    private int vendingAndTicketUses = 0;
    private int gadgetUses = 0;
    private int throwKills = 0;

    private int lowerDp200Count = 0;
    private int middleDp200Count = 0;
    private int infiniteDp200Count = 0;
    private int totalDp200Count = 0;

    private int lowerDp0RecoveryClears = 0;
    private int lowerNoDamageClears = 0;
    private int middleNoDamageClears = 0;
    private int infiniteNoDamageClears = 0;

    private int middleDp150BossKills = 0;
    private int totalDp150BossKills = 0;
    private int maxDp100ClearStreak = 0;

    private int totalRuns = 0;
    private int infiniteEntries = 0;

    /** 永続統計カウンタに未保存の変更があるか（Issue #442）。 */
    private boolean dirty = false;

    // ラン／フロア単位の一時状態（永続化対象外）
    private boolean tookDamageOnCurrentFloor = false;
    private boolean hitDpZeroOnCurrentFloor = false;
    private boolean dp200ActiveOnCurrentFloor = false;
    private int currentDp100ClearStreak = 0;
    private boolean infiniteEnteredInCurrentRun = false;

    public TitleStats() {
        clear();
    }

    /** 永続統計と一時状態をすべて初期化する。 */
    public void clear() {
        defeatedBossFloors.clear();
        maxFloorReached = 0;
        maxInfiniteDistance = 0;
        lowerKills = 0;
        middleKills = 0;
        upperKills = 0;
        infiniteKills = 0;
        totalKills = 0;
        lowerGold = 0L;
        middleGold = 0L;
        infiniteGold = 0L;
        totalGold = 0L;
        customShopUses = 0;
        resellerUses = 0;
        timeSalePurchases = 0;
        vendingAndTicketUses = 0;
        gadgetUses = 0;
        throwKills = 0;
        lowerDp200Count = 0;
        middleDp200Count = 0;
        infiniteDp200Count = 0;
        totalDp200Count = 0;
        lowerDp0RecoveryClears = 0;
        lowerNoDamageClears = 0;
        middleNoDamageClears = 0;
        infiniteNoDamageClears = 0;
        middleDp150BossKills = 0;
        totalDp150BossKills = 0;
        maxDp100ClearStreak = 0;
        totalRuns = 0;
        infiniteEntries = 0;
        dirty = false;
        resetRunState();
    }

    /** ラン単位・フロア単位の一時状態だけをリセットする（リスタート／セーブ復元用）。 */
    public void resetRunState() {
        tookDamageOnCurrentFloor = false;
        hitDpZeroOnCurrentFloor = false;
        dp200ActiveOnCurrentFloor = false;
        currentDp100ClearStreak = 0;
        infiniteEnteredInCurrentRun = false;
    }

    /** 新しいランを開始したときに呼ぶ。 */
    public void onRunStarted() {
        resetRunState();
        int next = safeInc(totalRuns);
        if (next != totalRuns) {
            totalRuns = next;
            dirty = true;
        }
    }

    /** 新しいフロアへ入ったときに呼ぶ。 */
    public void onFloorEntered(int floorNumber, float currentDp) {
        if (floorNumber > maxFloorReached) {
            maxFloorReached = floorNumber;
            dirty = true;
        }
        if (floorNumber >= INFINITE_MIN_FLOOR && !infiniteEnteredInCurrentRun) {
            infiniteEnteredInCurrentRun = true;
            infiniteEntries = safeInc(infiniteEntries);
            dirty = true;
        }
        tookDamageOnCurrentFloor = false;
        hitDpZeroOnCurrentFloor = currentDp <= 0f;
        dp200ActiveOnCurrentFloor = currentDp >= DP_MAX_THRESHOLD;
    }

    /** プレイヤーが現在フロアでダメージを受けたときに呼ぶ。 */
    public void onPlayerDamaged() {
        tookDamageOnCurrentFloor = true;
    }

    /** DP が変化したときに呼ぶ（DP0% 踏破フラグ・DP200% 到達カウントを更新）。 */
    public void onDopamineChanged(int floorNumber, float currentDp) {
        if (currentDp <= 0f) {
            hitDpZeroOnCurrentFloor = true;
        }
        if (currentDp >= DP_MAX_THRESHOLD) {
            if (!dp200ActiveOnCurrentFloor) {
                dp200ActiveOnCurrentFloor = true;
                recordDp200Reached(floorNumber);
            }
        } else {
            dp200ActiveOnCurrentFloor = false;
        }
    }

    /** DP200% 到達を階層帯別・累計へ加算する。 */
    public void recordDp200Reached(int floorNumber) {
        totalDp200Count = safeInc(totalDp200Count);
        dirty = true;
        if (floorNumber <= LOWER_MAX_FLOOR) {
            lowerDp200Count = safeInc(lowerDp200Count);
        } else if (floorNumber <= MIDDLE_MAX_FLOOR) {
            middleDp200Count = safeInc(middleDp200Count);
        } else if (floorNumber >= INFINITE_MIN_FLOOR) {
            infiniteDp200Count = safeInc(infiniteDp200Count);
        }
    }

    /** 階段・エスカレーター等でフロアを突破したときに呼ぶ（突破前の階数を渡す）。 */
    public void onFloorCleared(int clearedFloor, float currentDp) {
        if (clearedFloor <= 0) {
            return;
        }
        if (!tookDamageOnCurrentFloor) {
            if (clearedFloor <= LOWER_MAX_FLOOR) {
                lowerNoDamageClears = safeInc(lowerNoDamageClears);
                dirty = true;
            } else if (clearedFloor <= MIDDLE_MAX_FLOOR) {
                middleNoDamageClears = safeInc(middleNoDamageClears);
                dirty = true;
            } else if (clearedFloor >= INFINITE_MIN_FLOOR) {
                infiniteNoDamageClears = safeInc(infiniteNoDamageClears);
                dirty = true;
            }
        }
        if (clearedFloor <= LOWER_MAX_FLOOR && hitDpZeroOnCurrentFloor && currentDp > 0f) {
            lowerDp0RecoveryClears = safeInc(lowerDp0RecoveryClears);
            dirty = true;
        }
        if (currentDp >= DP_HIGH_THRESHOLD) {
            currentDp100ClearStreak = safeInc(currentDp100ClearStreak);
            if (currentDp100ClearStreak > maxDp100ClearStreak) {
                maxDp100ClearStreak = currentDp100ClearStreak;
                dirty = true;
            }
        } else {
            currentDp100ClearStreak = 0;
        }
    }

    /** 敵を撃破したときに呼ぶ。 */
    public void recordEnemyDefeated(int floorNumber, boolean isBoss, float currentDp, boolean isThrowKill) {
        totalKills = safeInc(totalKills);
        dirty = true;
        if (floorNumber <= LOWER_MAX_FLOOR) {
            lowerKills = safeInc(lowerKills);
        } else if (floorNumber <= MIDDLE_MAX_FLOOR) {
            middleKills = safeInc(middleKills);
        } else if (floorNumber <= UPPER_MAX_FLOOR) {
            upperKills = safeInc(upperKills);
        } else {
            infiniteKills = safeInc(infiniteKills);
        }
        if (isThrowKill) {
            throwKills = safeInc(throwKills);
        }
        if (isBoss && floorNumber > 0) {
            defeatedBossFloors.add(Integer.valueOf(floorNumber));
            if (currentDp >= DP_BOSS_THRESHOLD) {
                totalDp150BossKills = safeInc(totalDp150BossKills);
                if (floorNumber >= MIDDLE_MIN_FLOOR && floorNumber <= MIDDLE_MAX_FLOOR) {
                    middleDp150BossKills = safeInc(middleDp150BossKills);
                }
            }
        }
    }

    /** お金を獲得したときに呼ぶ。 */
    public void recordGoldGained(int floorNumber, int amount) {
        if (amount <= 0) {
            return;
        }
        totalGold = safeAdd(totalGold, amount);
        dirty = true;
        if (floorNumber <= LOWER_MAX_FLOOR) {
            lowerGold = safeAdd(lowerGold, amount);
        } else if (floorNumber <= MIDDLE_MAX_FLOOR) {
            middleGold = safeAdd(middleGold, amount);
        } else if (floorNumber >= INFINITE_MIN_FLOOR) {
            infiniteGold = safeAdd(infiniteGold, amount);
        }
    }

    /** 90F以遠（無限平面）での入口からの到達距離を更新する。 */
    public void recordInfiniteDistance(int distance) {
        if (distance > maxInfiniteDistance) {
            maxInfiniteDistance = distance;
            dirty = true;
        }
    }

    public void recordCustomShopUse() {
        customShopUses = safeInc(customShopUses);
        dirty = true;
    }

    public void recordResellerUse() {
        resellerUses = safeInc(resellerUses);
        dirty = true;
    }

    public void recordTimeSalePurchase() {
        timeSalePurchases = safeInc(timeSalePurchases);
        dirty = true;
    }

    public void recordVendingOrTicketUse() {
        vendingAndTicketUses = safeInc(vendingAndTicketUses);
        dirty = true;
    }

    public void recordGadgetUse() {
        gadgetUses = safeInc(gadgetUses);
        dirty = true;
    }

    /** 永続統計カウンタに未保存の変更があるか（Issue #442）。 */
    public boolean isDirty() {
        return dirty;
    }

    /** 永続保存完了後に未保存フラグをクリアする（Issue #442）。 */
    public void clearDirty() {
        dirty = false;
    }

    // --- ゲッター ---

    public boolean hasDefeatedBossFloor(int floorNumber) {
        return defeatedBossFloors.contains(Integer.valueOf(floorNumber));
    }

    public int maxFloorReached() {
        return maxFloorReached;
    }

    public int maxInfiniteDistance() {
        return maxInfiniteDistance;
    }

    public int lowerKills() {
        return lowerKills;
    }

    public int middleKills() {
        return middleKills;
    }

    public int upperKills() {
        return upperKills;
    }

    public int infiniteKills() {
        return infiniteKills;
    }

    public int totalKills() {
        return totalKills;
    }

    public long lowerGold() {
        return lowerGold;
    }

    public long middleGold() {
        return middleGold;
    }

    public long infiniteGold() {
        return infiniteGold;
    }

    public long totalGold() {
        return totalGold;
    }

    public int customShopUses() {
        return customShopUses;
    }

    public int resellerUses() {
        return resellerUses;
    }

    public int timeSalePurchases() {
        return timeSalePurchases;
    }

    public int vendingAndTicketUses() {
        return vendingAndTicketUses;
    }

    public int gadgetUses() {
        return gadgetUses;
    }

    public int throwKills() {
        return throwKills;
    }

    public int lowerDp200Count() {
        return lowerDp200Count;
    }

    public int middleDp200Count() {
        return middleDp200Count;
    }

    public int infiniteDp200Count() {
        return infiniteDp200Count;
    }

    public int totalDp200Count() {
        return totalDp200Count;
    }

    public int lowerDp0RecoveryClears() {
        return lowerDp0RecoveryClears;
    }

    public int lowerNoDamageClears() {
        return lowerNoDamageClears;
    }

    public int middleNoDamageClears() {
        return middleNoDamageClears;
    }

    public int infiniteNoDamageClears() {
        return infiniteNoDamageClears;
    }

    public int middleDp150BossKills() {
        return middleDp150BossKills;
    }

    public int totalDp150BossKills() {
        return totalDp150BossKills;
    }

    public int maxDp100ClearStreak() {
        return maxDp100ClearStreak;
    }

    public int totalRuns() {
        return totalRuns;
    }

    public int infiniteEntries() {
        return infiniteEntries;
    }

    public boolean tookDamageOnCurrentFloor() {
        return tookDamageOnCurrentFloor;
    }

    public boolean hitDpZeroOnCurrentFloor() {
        return hitDpZeroOnCurrentFloor;
    }

    public int currentDp100ClearStreak() {
        return currentDp100ClearStreak;
    }

    // --- 永続化 ---

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        if (!defeatedBossFloors.isEmpty()) {
            List<Integer> sorted = new ArrayList<Integer>(defeatedBossFloors);
            Collections.sort(sorted);
            appendSep(sb);
            sb.append("boss=");
            for (int i = 0; i < sorted.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(sorted.get(i).intValue());
            }
        }
        appendInt(sb, "mf", maxFloorReached);
        appendInt(sb, "mid", maxInfiniteDistance);
        appendInt(sb, "lk", lowerKills);
        appendInt(sb, "mk", middleKills);
        appendInt(sb, "uk", upperKills);
        appendInt(sb, "ik", infiniteKills);
        appendInt(sb, "tk", totalKills);
        appendLong(sb, "lg", lowerGold);
        appendLong(sb, "mg", middleGold);
        appendLong(sb, "ig", infiniteGold);
        appendLong(sb, "tg", totalGold);
        appendInt(sb, "cs", customShopUses);
        appendInt(sb, "rs", resellerUses);
        appendInt(sb, "ts", timeSalePurchases);
        appendInt(sb, "vt", vendingAndTicketUses);
        appendInt(sb, "gu", gadgetUses);
        appendInt(sb, "thk", throwKills);
        appendInt(sb, "ldp2", lowerDp200Count);
        appendInt(sb, "mdp2", middleDp200Count);
        appendInt(sb, "idp2", infiniteDp200Count);
        appendInt(sb, "tdp2", totalDp200Count);
        appendInt(sb, "ldp0", lowerDp0RecoveryClears);
        appendInt(sb, "lnd", lowerNoDamageClears);
        appendInt(sb, "mnd", middleNoDamageClears);
        appendInt(sb, "ind", infiniteNoDamageClears);
        appendInt(sb, "mb150", middleDp150BossKills);
        appendInt(sb, "tb150", totalDp150BossKills);
        appendInt(sb, "dp100s", maxDp100ClearStreak);
        appendInt(sb, "runs", totalRuns);
        appendInt(sb, "infe", infiniteEntries);
        return sb.toString();
    }

    public void deserialize(String raw) {
        clear();
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String[] entries = raw.split(";");
        for (int i = 0; i < entries.length; i++) {
            String entry = entries[i];
            if (entry == null || entry.isEmpty()) {
                continue;
            }
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq >= entry.length() - 1) {
                continue;
            }
            String key = entry.substring(0, eq);
            String val = entry.substring(eq + 1);
            if ("boss".equals(key)) {
                String[] floors = val.split(",");
                for (int j = 0; j < floors.length; j++) {
                    int f = parseNonNegativeInt(floors[j]);
                    if (f > 0) {
                        defeatedBossFloors.add(Integer.valueOf(f));
                    }
                }
            } else if ("mf".equals(key)) {
                maxFloorReached = clampNonNeg(parseNonNegativeInt(val));
            } else if ("mid".equals(key)) {
                maxInfiniteDistance = clampNonNeg(parseNonNegativeInt(val));
            } else if ("lk".equals(key)) {
                lowerKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("mk".equals(key)) {
                middleKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("uk".equals(key)) {
                upperKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("ik".equals(key)) {
                infiniteKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("tk".equals(key)) {
                totalKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("lg".equals(key)) {
                lowerGold = clampNonNegLong(parseNonNegativeLong(val));
            } else if ("mg".equals(key)) {
                middleGold = clampNonNegLong(parseNonNegativeLong(val));
            } else if ("ig".equals(key)) {
                infiniteGold = clampNonNegLong(parseNonNegativeLong(val));
            } else if ("tg".equals(key)) {
                totalGold = clampNonNegLong(parseNonNegativeLong(val));
            } else if ("cs".equals(key)) {
                customShopUses = clampNonNeg(parseNonNegativeInt(val));
            } else if ("rs".equals(key)) {
                resellerUses = clampNonNeg(parseNonNegativeInt(val));
            } else if ("ts".equals(key)) {
                timeSalePurchases = clampNonNeg(parseNonNegativeInt(val));
            } else if ("vt".equals(key)) {
                vendingAndTicketUses = clampNonNeg(parseNonNegativeInt(val));
            } else if ("gu".equals(key)) {
                gadgetUses = clampNonNeg(parseNonNegativeInt(val));
            } else if ("thk".equals(key)) {
                throwKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("ldp2".equals(key)) {
                lowerDp200Count = clampNonNeg(parseNonNegativeInt(val));
            } else if ("mdp2".equals(key)) {
                middleDp200Count = clampNonNeg(parseNonNegativeInt(val));
            } else if ("idp2".equals(key)) {
                infiniteDp200Count = clampNonNeg(parseNonNegativeInt(val));
            } else if ("tdp2".equals(key)) {
                totalDp200Count = clampNonNeg(parseNonNegativeInt(val));
            } else if ("ldp0".equals(key)) {
                lowerDp0RecoveryClears = clampNonNeg(parseNonNegativeInt(val));
            } else if ("lnd".equals(key)) {
                lowerNoDamageClears = clampNonNeg(parseNonNegativeInt(val));
            } else if ("mnd".equals(key)) {
                middleNoDamageClears = clampNonNeg(parseNonNegativeInt(val));
            } else if ("ind".equals(key)) {
                infiniteNoDamageClears = clampNonNeg(parseNonNegativeInt(val));
            } else if ("mb150".equals(key)) {
                middleDp150BossKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("tb150".equals(key)) {
                totalDp150BossKills = clampNonNeg(parseNonNegativeInt(val));
            } else if ("dp100s".equals(key)) {
                maxDp100ClearStreak = clampNonNeg(parseNonNegativeInt(val));
            } else if ("runs".equals(key)) {
                totalRuns = clampNonNeg(parseNonNegativeInt(val));
            } else if ("infe".equals(key)) {
                infiniteEntries = clampNonNeg(parseNonNegativeInt(val));
            }
        }
    }

    private static void appendSep(StringBuilder sb) {
        if (sb.length() > 0) {
            sb.append(';');
        }
    }

    private static void appendInt(StringBuilder sb, String key, int value) {
        if (value <= 0) {
            return;
        }
        appendSep(sb);
        sb.append(key).append('=').append(value);
    }

    private static void appendLong(StringBuilder sb, String key, long value) {
        if (value <= 0L) {
            return;
        }
        appendSep(sb);
        sb.append(key).append('=').append(value);
    }

    private static int safeInc(int v) {
        return v < Integer.MAX_VALUE ? v + 1 : v;
    }

    private static long safeAdd(long current, int delta) {
        if (delta <= 0) {
            return current;
        }
        if (Long.MAX_VALUE - current < delta) {
            return Long.MAX_VALUE;
        }
        return current + delta;
    }

    private static int parseNonNegativeInt(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1;
        }
        try {
            int v = Integer.parseInt(raw);
            return v >= 0 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long parseNonNegativeLong(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1L;
        }
        try {
            long v = Long.parseLong(raw);
            return v >= 0L ? v : -1L;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static int clampNonNeg(int v) {
        return v < 0 ? 0 : v;
    }

    private static long clampNonNegLong(long v) {
        return v < 0L ? 0L : v;
    }
}
