package com.nutomu.dopaminemall;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 盗み敵（万引き犯・スリ）の逃走行動・ワープ判定・ワープ先選定ロジック（Issue #180）。
 * 純粋ロジックとして切り出し、単体テストと GWT 互換性を保つ。
 */
final class ThiefFleeLogic {

    /** 視界内でもワープできるようになる最小逃走ターン数。 */
    static final int FLEE_WARP_MIN_TURNS = 5;
    /** 強化盗み敵（歪み万引き犯）が視界内でもワープできるようになる最小逃走ターン数。 */
    static final int FLEE_WARP_MIN_TURNS_ENHANCED = 3;
    /** 視界内でもワープできるようになる最小マンハッタン距離。 */
    static final int FLEE_WARP_MIN_DIST = 6;
    /** ワープ先として優先するプレイヤーからの最小マンハッタン距離。 */
    static final int WARP_PREFER_DIST = 12;

    /** タイル移動・配置可否の判定インターフェース（GWT 互換のため独自定義）。 */
    interface TilePredicate {
        boolean test(int x, int y);
    }

    private ThiefFleeLogic() {
    }

    /** 指定座標が主人公の現在視界内か（マンハッタン距離 SIGHT 以内かつ未入室部屋外）。 */
    static boolean isInPlayerSight(Floor floor, int playerX, int playerY,
                                   int x, int y, int sight) {
        if (Math.abs(x - playerX) + Math.abs(y - playerY) > sight) {
            return false;
        }
        return !floor.isInUnenteredRoom(x, y);
    }

    /** ワープ後に通常行動へ戻った盗品所持中の盗み敵が、主人公を見て再逃走すべきか。 */
    static boolean shouldResumeFleeing(Enemy thief, Floor floor,
                                       int playerX, int playerY, int sight) {
        if (thief == null || !thief.isThief() || !thief.hasStolenItems() || thief.fleeing) {
            return false;
        }
        return isInPlayerSight(floor, playerX, playerY, thief.x, thief.y, sight);
    }

    /** 逃走ターンの終わりにワープ条件を満たしているか。 */
    static boolean shouldWarpAfterFleeTurn(Enemy thief, Floor floor,
                                           int playerX, int playerY, int sight) {
        if (thief == null || !thief.isFleeingThief() || thief.stuckStage > 0) {
            return false;
        }
        if (!isInPlayerSight(floor, playerX, playerY, thief.x, thief.y, sight)) {
            return true;
        }
        int manhattan = Math.abs(thief.x - playerX) + Math.abs(thief.y - playerY);
        int minTurns = thief.hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED)
                ? FLEE_WARP_MIN_TURNS_ENHANCED : FLEE_WARP_MIN_TURNS;
        return thief.fleeTurns >= minTurns && manhattan >= FLEE_WARP_MIN_DIST;
    }

    /**
     * 主人公から離れる方向（dx, dy）を選ぶ。
     * チェビシェフ距離・マンハッタン距離が最大化する方向を優先し、
     * 主人公に近づく方向は選ばない。動ける方向がなければ null を返す。
     */
    static int[] chooseFleeStep(Enemy thief, int playerX, int playerY,
                                int[][] dirDxy, TilePredicate canMove) {
        int curCheb = Math.max(Math.abs(thief.x - playerX), Math.abs(thief.y - playerY));
        int curManh = Math.abs(thief.x - playerX) + Math.abs(thief.y - playerY);
        int bestCheb = curCheb;
        int bestManh = curManh;
        int bestDx = 0;
        int bestDy = 0;
        boolean foundBetter = false;

        int lateralDx = 0;
        int lateralDy = 0;
        boolean foundLateral = false;

        for (int i = 0; i < dirDxy.length; i++) {
            int dx = dirDxy[i][0];
            int dy = dirDxy[i][1];
            int nx = thief.x + dx;
            int ny = thief.y + dy;
            if (!canMove.test(nx, ny)) {
                continue;
            }
            int nCheb = Math.max(Math.abs(nx - playerX), Math.abs(ny - playerY));
            int nManh = Math.abs(nx - playerX) + Math.abs(ny - playerY);
            if (nCheb > bestCheb || (nCheb == bestCheb && nManh > bestManh)) {
                bestCheb = nCheb;
                bestManh = nManh;
                bestDx = dx;
                bestDy = dy;
                foundBetter = true;
            } else if (!foundLateral && nCheb == curCheb && nManh == curManh) {
                lateralDx = dx;
                lateralDy = dy;
                foundLateral = true;
            }
        }
        if (foundBetter) {
            return new int[]{bestDx, bestDy};
        }
        if (foundLateral) {
            return new int[]{lateralDx, lateralDy};
        }
        return null;
    }

    /**
     * 盗み敵の逃走ワープ先を選ぶ。
     * 優先順位：
     * 1. 主人公から遠い通常部屋タイル（マンハッタン距離 >= 12）
     * 2. 主人公から遠い通路タイル（マンハッタン距離 >= 12）
     * 3. 視界外の通常部屋タイル
     * 4. 視界外の通路タイル
     * 全候補共通で、歩行可能・ボス部屋除外・階段/エスカレーター除外・床ギミック除外・視界外・主人公から到達可能・占有可を保証する。
     */
    static int[] findWarpDestination(Floor floor, int playerX, int playerY,
                                     int sight, Random rng, TilePredicate canOccupy) {
        int[][] reach = floor.distancesFrom(playerX, playerY);
        List<int[]> farRooms = new ArrayList<int[]>();
        List<int[]> farCorridors = new ArrayList<int[]>();
        List<int[]> outSightRooms = new ArrayList<int[]>();
        List<int[]> outSightCorridors = new ArrayList<int[]>();

        for (int x = 1; x < floor.w - 1; x++) {
            for (int y = 1; y < floor.h - 1; y++) {
                if (!floor.isWalkable(x, y)) {
                    continue;
                }
                if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)) {
                    continue;
                }
                if ((floor.hasBossRoom && x == floor.bossDoorX && y == floor.bossDoorY)
                        || (floor.hasBossExitRoom && x == floor.bossExitDoorX && y == floor.bossExitDoorY)) {
                    continue;
                }
                if ((x == floor.escX && y == floor.escY)
                        || (x == floor.stairX && y == floor.stairY)) {
                    continue;
                }
                if (floor.gimmickAt(x, y) != null) {
                    continue;
                }
                if (reach[x][y] <= 0) {
                    continue;
                }
                if (isInPlayerSight(floor, playerX, playerY, x, y, sight)) {
                    continue;
                }
                if (!canOccupy.test(x, y)) {
                    continue;
                }
                int manhattan = Math.abs(x - playerX) + Math.abs(y - playerY);
                boolean isRoom = floor.roomId[x][y] >= 0;
                int[] pos = new int[]{x, y};
                if (manhattan >= WARP_PREFER_DIST) {
                    if (isRoom) {
                        farRooms.add(pos);
                    } else {
                        farCorridors.add(pos);
                    }
                } else {
                    if (isRoom) {
                        outSightRooms.add(pos);
                    } else {
                        outSightCorridors.add(pos);
                    }
                }
            }
        }

        List<int[]> chosen = !farRooms.isEmpty() ? farRooms
                : !farCorridors.isEmpty() ? farCorridors
                : !outSightRooms.isEmpty() ? outSightRooms
                : outSightCorridors;
        if (chosen.isEmpty()) {
            return null;
        }
        return chosen.get(rng.nextInt(chosen.size()));
    }
}
