package com.nutomu.dopaminemall;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

/** 1フロア分のタイルデータ。 */
public class Floor {
    /** タイルの種類。 */
    public enum Tile {
        FLOOR, WALL, SHELF, MACHINE, TABLE, COUNTER, STAGE, SEAT, ESCALATOR, STAIRS;

        /** 歩いて通れるかどうか。 */
        public boolean isWalkable() {
            return this == FLOOR || this == ESCALATOR || this == STAIRS;
        }
    }

    /** 障害物タイルごとの衝突メッセージキーを返す（Issue #148）。 */
    public static String bumpMessageKey(Tile tile) {
        if (tile == null) {
            return "msg.wall_bump";
        }
        switch (tile) {
            case SHELF:
                return "msg.bump_shelf";
            case MACHINE:
                return "msg.bump_machine";
            case TABLE:
                return "msg.bump_table";
            case COUNTER:
                return "msg.bump_counter";
            case STAGE:
                return "msg.bump_stage";
            case SEAT:
                return "msg.bump_seat";
            case WALL:
            default:
                return "msg.wall_bump";
        }
    }

    /** 指定座標の障害物に対応する衝突メッセージキーを返す（範囲外は壁扱い、Issue #148 / #542）。 */
    public String bumpMessageKeyAt(int x, int y) {
        if (x < 0 || x >= w || y < 0 || y >= h) {
            return "msg.wall_bump";
        }
        if (isBossExitDoorLockedAt(x, y)) {
            return "msg.boss_exit_door_locked";
        }
        if (isBossEntranceSealedAt(x, y)) {
            return "msg.boss_entrance_sealed";
        }
        if (blockedByObject[x][y]) {
            return "msg.bump_object";
        }
        return bumpMessageKey(tiles[x][y]);
    }

    public final FloorType type;
    /** フロアごとの特別イベント（Issue #152。通常は NONE）。 */
    public FloorEvent event = FloorEvent.NONE;
    public final int w;
    public final int h;
    public final Tile[][] tiles;
    /** 行ったことのあるタイル（ミニマップ・敵・アイテム表示に使う）。
     * 画面内の明暗は visited ではなく部屋単位で決める（2026-12-13決定：
     * 到達済みエリアは画面内すべて明るく、未入室の部屋だけ暗くする）。 */
    public final boolean[][] visited;
    /** 部屋ID（テナント区画などの壁で囲まれた部屋。-1 は廊下・開けた場所。
     * ドアのタイルは廊下側として -1 にする）。未入室の部屋を暗く表示し、
     * 中身（敵・アイテム・家具）が見えないようにするために使う。 */
    public final int[][] roomId;
    /** 部屋に入ったことがあるか（roomId の添字で引く）。入室した部屋は
     * 全体が明るくなり、ミニマップにも表示される。 */
    public boolean[] roomEntered = new boolean[0];
    /** ドアのタイル（タスク44：部屋の出入口。buildRoom がドアを開ける際に
     * 記録する。描画で目立たせ、ミニマップにも表示するために使う）。 */
    public final boolean[][] doors;
    /** 敵（清掃員等）が生成した滑る床が乾いて元の床に戻るまでの既定ターン数（Issue #248）。 */
    public static final int ENEMY_SLIPPERY_DURATION_TURNS = 25;

    /** 滑る床のタイル（フロア生成時の恒久ギミックおよび清掃員等の一時的な跡）。 */
    public final boolean[][] slippery;
    /**
     * 敵が生成した一時的な滑る床の残りターン数（Issue #248）。
     * 0 は一時的でないこと（{@code slippery[x][y] == true} なら生成時の恒久ギミック）を示す。
     */
    public final int[][] slipperyRemainingTurns;

    /** 床ギミックの種類（2026-12-13決定、スイッチ床は2026-12-14決定）。
     * 前方限定攻撃なし・向き変更ターン消費なしが前提で、体当たりで
     * ボスをギミックに押し込む連携が中心。扉開閉は複雑さの割に
     * 面白さが少ないため見送り、スイッチは床ギミックとして実装する。 */
    public enum GimmickKind {
        /** 滑る床：乗ると進行方向に滑り続ける（清掃員の跡と共通）。 */
        SLIPPERY,
        /** 吸着床：ハマると移動のたびに抜ける判定（1回目10%・2回目30%・
         * 3回目50%・4回目必ず。割合は暫定）。主人公・敵共通。 */
        ADHESIVE,
        /** 地雷：踏むと爆発し、周囲にもダメージ。1回で消える。 */
        MINE,
        /** 回転床：向きがランダムに変わる罠（主人公に不利。2マス敵導入時に活きる）。 */
        SPIN,
        /** 回復床：乗っている間、ターンごとにHP回復。 */
        HEAL,
        /** DP床：乗っている間、ターンごとにドーパミン回復。 */
        DP,
        /** 落とし穴（中層51F以上）：下の階へ落ちる。ボス部屋には置かない。 */
        PITFALL,
        /** 跳ね上げ床（中層51F以上）：上の階へ強制的に上がる。ボス部屋には置かない。 */
        LAUNCH,
        /** 2点ワープ床（トンネル、中層51F以上）：決まった2点を行き来する。
         * ボス部屋のワープはこの2点ワープ（部屋内限定）のみ。 */
        WARP,
        /** 一方通行トンネルワープ床（中層51F以上、通常フロアのみ）：
         * 入口から出口へ一方通行。出口のタイル自体は発動しない。 */
        WARP_ONEWAY,
        /** ランダムワープ床（中層51F以上、通常フロアのみ）：
         * 同じフロアのランダムな場所へ飛ぶ。飛び先からボス部屋は除外
         * （モンスターハウスへは飛んでよい）。 */
        WARP_RANDOM,
        /** スイッチ床（2026-12-14決定）：踏むまで何が起きるか
         * 分からない。5色あり、色ごとに良いこと／悪いことの割合が
         * 違う。主人公が踏んだときだけ1回発動して消える。
         * ボス部屋には置かない（通常フロアのみ）。 */
        SWITCH;

        /** 中層（51F）以上でだけ出るギミックか（天界の秩序が混じる表現）。 */
        public boolean middleTierOnly() {
            return this == PITFALL || this == LAUNCH
                    || this == WARP || this == WARP_ONEWAY
                    || this == WARP_RANDOM;
        }
    }

    /** スイッチ床の色（2026-12-14決定）。青が当たり多め、赤が外れ
     * 多めで、プレイヤーが色ごとの傾向を学習できる並びにする。 */
    public enum SwitchColor {
        BLUE, GREEN, YELLOW, PURPLE, RED
    }

    /** スイッチ床で起きるイベント（2026-12-14決定）。
     * アイテム出現・HP回復・DP回復が良いこと、モンスター・ハウス化・
     * 地雷爆発が悪いこと。SWITCH_EVENT_WEIGHTS の列の並びと対応する。 */
    public enum SwitchEvent {
        ITEM, MONSTER_HOUSE, HEAL, DP, MINE
    }

    /** スイッチ床の色ごとのイベント確率（%、2026-12-14決定）。
     * 行 = SwitchColor の並び（青・緑・黄・紫・赤）、
     * 列 = SwitchEvent の並び（アイテム・モンスター・ハウス・HP回復・
     * DP回復・地雷）。各行の合計は100。数値はゆるめの出発点で、
     * テストプレイで調整する前提。良いこと／悪いことの割合は
     * 青90:10、緑75:25、黄60:40、紫45:55、赤15:85。 */
    public static final int[][] SWITCH_EVENT_WEIGHTS = {
        {30, 5, 30, 30, 5},     // 青：当たり多め
        {25, 10, 25, 25, 15},   // 緑
        {20, 20, 20, 20, 20},   // 黄：五分五分寄り
        {15, 20, 15, 15, 35},   // 紫
        {5, 35, 5, 5, 50},      // 赤：外れ多め
    };

    /** スイッチ床の抽選（roll は0〜99）。確率表からイベントを返す。 */
    public static SwitchEvent switchEventFor(SwitchColor color, int roll) {
        int[] weights = SWITCH_EVENT_WEIGHTS[color.ordinal()];
        int r = ((roll % 100) + 100) % 100;
        for (int i = 0; i < weights.length; i++) {
            if (r < weights[i]) {
                return SwitchEvent.values()[i];
            }
            r -= weights[i];
        }
        return SwitchEvent.MINE;
    }

    /** 床ギミック1つ分の配置。ワープは linkX/linkY が対のタイル。 */
    public static class Gimmick {
        public final GimmickKind kind;
        public final int x;
        public final int y;
        /** ワープの対／出口のタイル（2点・一方通行ワープ以外は -1）。 */
        public int linkX = -1;
        public int linkY = -1;
        /** スイッチ床の色（スイッチ床以外は null）。 */
        public SwitchColor switchColor = null;
        /** まだ有効か（地雷は爆発すると無効になる。スイッチ床も
         * 発動すると無効になる）。 */
        public boolean active = true;

        public Gimmick(GimmickKind kind, int x, int y) {
            this.kind = kind;
            this.x = x;
            this.y = y;
        }
    }

    /** 吸着床から抜ける確率（2026-12-13決定、割合は暫定）。
     * stage は抜けようとした回数（1回目から数える）。 */
    public static double adhesiveEscapeChance(int stage) {
        switch (stage) {
            case 1:
                return 0.10;
            case 2:
                return 0.30;
            case 3:
                return 0.50;
            default:
                return 1.0;
        }
    }

    /** このフロアの床ギミック一覧（配置は FloorGenerator）。 */
    public final List<Gimmick> gimmicks = new ArrayList<Gimmick>();

    /** ショッピングカート（2026-12-15決定）：フロア配置で、持ち物には
     * しない。主人公がぶつかると押されて転がり、敵に当たるとダメージ。
     * 転がる系なので回転床で方向が捻じ曲げられる。 */
    public static class Cart {
        public int x;
        public int y;
        /** 横向き1方向スプライトの左右反転フラグ（false=右向き、true=左向き。Issue #249）。 */
        public boolean facingLeft = false;

        public Cart(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    /** このフロアのショッピングカート一覧（配置は FloorGenerator）。 */
    public final List<Cart> carts = new ArrayList<Cart>();

    /** そのタイルのショッピングカートを返す。なければ null。 */
    public Cart cartAt(int x, int y) {
        for (Cart c : carts) {
            if (c.x == x && c.y == y) {
                return c;
            }
        }
        return null;
    }

    /** ボス部屋（2026-12-13決定）：ボスフロアの専用部屋。
     * ボスは部屋から出られず、入口は安全な準備空間になる。
     * ギミックは1つだけ配置する（落とし穴・跳ね上げ床はなし、
     * ワープは中層以上で部屋内限定）。 */
    public boolean hasBossRoom = false;
    /** ボス部屋の部屋ID（roomId の値。入口ドアは -1）。 */
    public int bossRoomId = -1;
    /** ボス部屋の内側（歩ける範囲）の矩形。 */
    public int bossRoomX0, bossRoomY0, bossRoomX1, bossRoomY1;
    /** ボス部屋の入口ドアのタイル。 */
    public int bossDoorX = -1, bossDoorY = -1;
    /** ボス部屋の奥の小部屋（Issue #800 案A）があるか。入口の反対側の壁の先に
     * 生成時に確保し、エスカレーター1か所だけを置く。部屋なしボスフロアでは false。 */
    public boolean hasBossExitRoom = false;
    /** 奥の扉のタイル（入口の反対側の壁。撃破まで通行不可）。 */
    public int bossExitDoorX = -1, bossExitDoorY = -1;
    /** 奥の小部屋の内側（歩ける範囲）の矩形。 */
    public int bossExitX0, bossExitY0, bossExitX1, bossExitY1;
    /** 入口が封鎖中か（Issue #801）。覚醒済み・ボス生存・主人公が部屋内にいる間だけ
     * true になるよう MallScreen が {@link #syncBossDoors} で導出する。 */
    public boolean bossEntranceSealed = false;
    /** 奥の扉が施錠中か（Issue #800）。ボス生存中は true、撃破で開く。 */
    public boolean bossExitDoorLocked = false;
    /** ボスの初期位置（部屋の奥寄り。巨大ボスは2×2のアンカー＝北西マス）。 */
    public int bossSpawnX = -1, bossSpawnY = -1;
    /** ボスの体の大きさ（巨大ボスは2×2、通常は1×1。2026-12-13決定）。 */
    public int bossSpawnW = 1, bossSpawnH = 1;
    /** ボス部屋のギミック種類（マスターシード派生で決定的に選ぶ）。 */
    public GimmickKind bossGimmick = null;

    /** 座標からギミックを O(1) で引くためのキャッシュ（gimmicks の追加に追従）。 */
    private Gimmick[][] gimmickGrid;
    private int gimmickGridSynced = 0;
    /** ミニマップ静的レイヤーの再同期判定用バージョンカウンタ（Issue #608）。 */
    private int minimapVersion = 0;

    /** ミニマップ静的レイヤーのバージョン番号を返す（Issue #608）。 */
    public int minimapVersion() {
        return minimapVersion;
    }

    /** ミニマップ静的レイヤーの再同期を要求する（Issue #608）。 */
    public void markMinimapDirty() {
        minimapVersion++;
    }

    /** 指定タイルを探索済みにし、未探索から変化した場合のみミニマップを dirty 化する（Issue #608）。 */
    public void markVisited(int x, int y) {
        if (!inBounds(x, y) || visited[x][y]) {
            return;
        }
        visited[x][y] = true;
        minimapVersion++;
    }

    /** そのタイルのギミックを返す（無効化された地雷は除く）。なければ null。 */
    public Gimmick gimmickAt(int x, int y) {
        if (!inBounds(x, y)) {
            return null;
        }
        int size = gimmicks.size();
        if (gimmickGrid == null || gimmickGridSynced != size) {
            if (gimmickGrid == null || gimmickGridSynced > size) {
                gimmickGrid = new Gimmick[w][h];
                gimmickGridSynced = 0;
            }
            for (int i = gimmickGridSynced; i < size; i++) {
                Gimmick g = gimmicks.get(i);
                if (inBounds(g.x, g.y)) {
                    gimmickGrid[g.x][g.y] = g;
                }
            }
            gimmickGridSynced = size;
        }
        Gimmick g = gimmickGrid[x][y];
        return g != null && g.active ? g : null;
    }

    /** そのタイルがボス部屋の内側かどうか（入口ドアは含まない）。 */
    public boolean isInBossRoom(int x, int y) {
        return hasBossRoom && x >= bossRoomX0 && x <= bossRoomX1
                && y >= bossRoomY0 && y <= bossRoomY1;
    }

    /** そのタイルがボス部屋の奥の小部屋の内側かどうか（Issue #800、奥の扉は含まない）。 */
    public boolean isInBossExitRoom(int x, int y) {
        return hasBossExitRoom && x >= bossExitX0 && x <= bossExitX1
                && y >= bossExitY0 && y <= bossExitY1;
    }

    /** そのタイルがボス部屋の入口ドアまたは奥の扉かどうか（Issue #888）。 */
    public boolean isBossDoor(int x, int y) {
        return (hasBossRoom && x == bossDoorX && y == bossDoorY)
                || (hasBossExitRoom && x == bossExitDoorX && y == bossExitDoorY);
    }

    /** そのタイルが封鎖中のボス部屋入口ドアかどうか（Issue #801）。 */
    public boolean isBossEntranceSealedAt(int x, int y) {
        return bossEntranceSealed && x == bossDoorX && y == bossDoorY;
    }

    /** そのタイルが施錠中の奥の扉かどうか（Issue #800）。 */
    public boolean isBossExitDoorLockedAt(int x, int y) {
        return bossExitDoorLocked && x == bossExitDoorX && y == bossExitDoorY;
    }

    /** そのタイルが通行不可のボス部屋の扉（封鎖入口／施錠奥扉）かどうか。 */
    public boolean isSealedBossDoor(int x, int y) {
        return isBossEntranceSealedAt(x, y) || isBossExitDoorLockedAt(x, y);
    }

    /**
     * ボス部屋の扉2枚の状態を現在の戦況から導出して同期する（Issue #800 / #801）。
     * <ul>
     *   <li>奥の扉：ボス生存中は施錠、撃破で開く。</li>
     *   <li>入口：覚醒済み（bossRoomActivated）・ボス生存・主人公が部屋内にいる間だけ封鎖する。
     *       主人公がワープ等で部屋外へ出た場合は封鎖を解いて再入室でき、再び入室すれば
     *       再封鎖される（ワープ脱出で詰まないための扱い）。</li>
     *   <li>入口ドアタイルが敵・カート等で占有されている間は封鎖を遅らせる
     *       （ドア上での挟まり回避。占有が解けた次の同期で封鎖する）。</li>
     * </ul>
     * 封鎖状態そのものは保存せず、この導出で復元できる（覚醒状態とボス生存・
     * 主人公位置が分かれば一意に決まる）ため、中断・再開でも抜け道にならない。
     *
     * @return 入口が新たに封鎖されたら 1、奥の扉が新たに開いたら 2、その両方なら 3、それ以外は 0
     */
    public int syncBossDoors(boolean bossRoomActivated, boolean bossAlive,
            boolean playerInBossRoom, boolean entranceDoorOccupied) {
        boolean newExitLocked = hasBossExitRoom && bossAlive;
        boolean newEntranceSealed = hasBossRoom && bossRoomActivated && bossAlive
                && playerInBossRoom && !entranceDoorOccupied;
        int result = 0;
        if (newEntranceSealed && !bossEntranceSealed) {
            result |= 1;
        }
        if (!newExitLocked && bossExitDoorLocked) {
            result |= 2;
        }
        if (newExitLocked != bossExitDoorLocked || newEntranceSealed != bossEntranceSealed) {
            bossExitDoorLocked = newExitLocked;
            bossEntranceSealed = newEntranceSealed;
            markMinimapDirty();
        }
        return result;
    }
    public int startX;
    public int startY;
    public int escX, escY;
    public int stairX, stairY;
    /** モンスターハウス（M5）：ある場合、敵が詰まった部屋の範囲。 */
    public boolean hasMonsterHouse = false;
    public int mhX0, mhY0, mhX1, mhY1;
    /** このフロアの施設（Q15決定：毎階1〜2施設をランダムで配置）。 */
    public final List<FacilityPlacement> facilities = new ArrayList<FacilityPlacement>();
    /** 壁と入口を持つ閉空間（部屋）のメタデータ一覧（Issue #447）。 */
    public final List<RoomInfo> rooms = new ArrayList<RoomInfo>();

    /** 複数マスにまたがる画像の描画レイヤー種別（Issue #534）。 */
    public enum SpanningLayer {
        /** オブジェクトパス（Yソート対象、大型家具・設備など）。 */
        OBJECT,
        /** 床パス（将来拡張用：カーペット・床装飾など）。 */
        FLOOR
    }

    /** 複数マスにまたがる大型スプライトの配置データ（Issue #534）。 */
    public static class SpanningSprite {
        public final String spriteKey;
        /** アンカー座標（フットプリント北西端のタイル座標）。 */
        public final int x;
        public final int y;
        /** フットプリント幅（タイル数、1以上）。 */
        public final int tileW;
        /** フットプリント高さ（タイル数、1以上）。 */
        public final int tileH;
        /** true の場合、占有マスの通行可能フラグを下げる（移動判定のみ）。 */
        public final boolean solid;
        /** 描画レイヤー（初期実装は OBJECT のみオブジェクトパスで描画）。 */
        public final SpanningLayer layer;
        /** 足元基準Yの微調整オフセット（ワールド座標 px、既定 0）。 */
        public final float footOffsetY;

        public SpanningSprite(String spriteKey, int x, int y, int tileW, int tileH, boolean solid) {
            this(spriteKey, x, y, tileW, tileH, solid, SpanningLayer.OBJECT, 0f);
        }

        public SpanningSprite(String spriteKey, int x, int y, int tileW, int tileH,
                              boolean solid, SpanningLayer layer, float footOffsetY) {
            if (spriteKey == null || spriteKey.isEmpty()) {
                throw new IllegalArgumentException("spriteKey must not be null or empty");
            }
            if (tileW < 1 || tileH < 1) {
                throw new IllegalArgumentException("tileW and tileH must be >= 1");
            }
            this.spriteKey = spriteKey;
            this.x = x;
            this.y = y;
            this.tileW = tileW;
            this.tileH = tileH;
            this.solid = solid;
            this.layer = layer != null ? layer : SpanningLayer.OBJECT;
            this.footOffsetY = footOffsetY;
        }

        public boolean occupies(int tx, int ty) {
            return tx >= x && tx < x + tileW && ty >= y && ty < y + tileH;
        }

        public int eastX() {
            return x + tileW - 1;
        }

        public int southY() {
            return y + tileH - 1;
        }
    }

    /** このフロアに配置された複数マス画像一覧（Issue #534）。 */
    public final List<SpanningSprite> spanningSprites = new ArrayList<SpanningSprite>();
    /** 通行不可の複数マス画像によって塞がれているタイル（Issue #534）。 */
    private final boolean[][] blockedByObject;
    /** このフロアを生成したシード（再現用。FloorGenerator.generate が設定する）。
     * 敵・アイテムの配置もこのシードから派生する。 */
    public long seed = 0;

    public Floor(FloorType type, int w, int h) {
        this.type = type;
        this.w = w;
        this.h = h;
        tiles = new Tile[w][h];
        visited = new boolean[w][h];
        roomId = new int[w][h];
        doors = new boolean[w][h];
        slippery = new boolean[w][h];
        slipperyRemainingTurns = new int[w][h];
        blockedByObject = new boolean[w][h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                tiles[x][y] = Tile.FLOOR;
                roomId[x][y] = -1;
            }
        }
    }

    /**
     * 矩形範囲を1つの部屋として登録し、部屋IDを返す。壁タイルも含めて
     * 登録するので、未入室の間は部屋全体（壁ごと）が暗く表示される。
     * ドアを開けたタイルは、開けた側で roomId を -1 に戻すこと
     * （入口は廊下側から見えるようにするため）。
     */
    public int addRoom(int x0, int y0, int x1, int y1) {
        int id = roomEntered.length;
        boolean[] grown = new boolean[id + 1];
        System.arraycopy(roomEntered, 0, grown, 0, id);
        roomEntered = grown;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (inBounds(x, y)) {
                    roomId[x][y] = id;
                }
            }
        }
        return id;
    }

    /** そのタイルが、まだ入ったことのない部屋の中（壁含む）かどうか。 */
    public boolean isInUnenteredRoom(int x, int y) {
        if (!inBounds(x, y)) {
            return false;
        }
        int id = roomId[x][y];
        return id >= 0 && !roomEntered[id];
    }

    /** 指定した roomId の RoomInfo を返す。見つからなければ null（Issue #447 / #605）。 */
    public RoomInfo roomInfoById(int id) {
        if (id < 0) {
            return null;
        }
        if (id < rooms.size()) {
            RoomInfo fast = rooms.get(id);
            if (fast != null && fast.roomId == id) {
                return fast;
            }
        }
        for (int i = 0; i < rooms.size(); i++) {
            RoomInfo info = rooms.get(i);
            if (info != null && info.roomId == id) {
                return info;
            }
        }
        return null;
    }

    /** 指定タイルが属する閉空間（部屋）の RoomInfo を返す。通路・ドア・範囲外は null（Issue #447）。 */
    public RoomInfo roomInfoAt(int x, int y) {
        if (!inBounds(x, y)) {
            return null;
        }
        return roomInfoById(roomId[x][y]);
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h;
    }

    public boolean isWalkable(int x, int y) {
        return inBounds(x, y) && tiles[x][y].isWalkable() && !blockedByObject[x][y]
                && !isSealedBossDoor(x, y);
    }

    /** 指定タイルが通行不可の複数マス画像により塞がれているか（Issue #534）。 */
    public boolean isBlockedByObject(int x, int y) {
        return inBounds(x, y) && blockedByObject[x][y];
    }

    /**
     * 複数マス画像を配置可能か検証する（Issue #534）。
     * フットプリントはすべて {@link Tile#FLOOR} であり、階段・エスカレーター・出入口（ドア・ボス部屋入口）を
     * 塞がないことを保証する。{@code solid == true} の場合は既存の占有マスとの重複も禁止する。
     */
    public boolean canPlaceSpanningSprite(int x, int y, int tileW, int tileH, boolean solid) {
        if (tileW < 1 || tileH < 1) {
            return false;
        }
        if (!inBounds(x, y) || !inBounds(x + tileW - 1, y + tileH - 1)) {
            return false;
        }
        for (int ty = y; ty < y + tileH; ty++) {
            for (int tx = x; tx < x + tileW; tx++) {
                if (tiles[tx][ty] != Tile.FLOOR) {
                    return false;
                }
                if (doors[tx][ty]) {
                    return false;
                }
                if (hasBossRoom && tx == bossDoorX && ty == bossDoorY) {
                    return false;
                }
                if (isInBossExitRoom(tx, ty)
                        || (tx == bossExitDoorX && ty == bossExitDoorY)) {
                    return false;
                }
                if ((stairX > 0 || stairY > 0) && tx == stairX && ty == stairY) {
                    return false;
                }
                if ((escX > 0 || escY > 0) && tx == escX && ty == escY) {
                    return false;
                }
                if (solid && blockedByObject[tx][ty]) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 複数マス画像を検証付きで配置し、{@code solid} なら占有マスの通行不可フラグを立てる（Issue #534）。 */
    public boolean addSpanningSprite(SpanningSprite sprite) {
        if (sprite == null || !canPlaceSpanningSprite(
                sprite.x, sprite.y, sprite.tileW, sprite.tileH, sprite.solid)) {
            return false;
        }
        spanningSprites.add(sprite);
        if (sprite.solid) {
            boolean changed = false;
            for (int ty = sprite.y; ty < sprite.y + sprite.tileH; ty++) {
                for (int tx = sprite.x; tx < sprite.x + sprite.tileW; tx++) {
                    if (!blockedByObject[tx][ty]) {
                        blockedByObject[tx][ty] = true;
                        changed = true;
                    }
                }
            }
            if (changed) {
                markMinimapDirty();
            }
        }
        return true;
    }

    /** {@link #spanningSprites} の内容から {@code blockedByObject} フラグを全件再構築する（Issue #534）。 */
    public void rebuildSpanningSpriteBlocks() {
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                blockedByObject[x][y] = false;
            }
        }
        for (int i = 0; i < spanningSprites.size(); i++) {
            SpanningSprite s = spanningSprites.get(i);
            if (s == null || !s.solid) {
                continue;
            }
            int x0 = Math.max(0, s.x);
            int y0 = Math.max(0, s.y);
            int x1 = Math.min(w - 1, s.x + s.tileW - 1);
            int y1 = Math.min(h - 1, s.y + s.tileH - 1);
            for (int ty = y0; ty <= y1; ty++) {
                for (int tx = x0; tx <= x1; tx++) {
                    blockedByObject[tx][ty] = true;
                }
            }
        }
        markMinimapDirty();
    }

    /** 複数マス画像一覧と占有フラグをすべてクリアする（Issue #534）。 */
    public void clearSpanningSprites() {
        spanningSprites.clear();
        rebuildSpanningSpriteBlocks();
    }

    /** 複数マス画像一覧を GWT 互換 JSON 配列文字列へシリアライズする（Issue #534）。 */
    public String serializeSpanningSpritesJson() {
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        for (int i = 0; i < spanningSprites.size(); i++) {
            SpanningSprite s = spanningSprites.get(i);
            if (s == null) {
                continue;
            }
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append("{\"spriteKey\":\"");
            appendEscapedJson(sb, s.spriteKey);
            sb.append("\",\"x\":").append(s.x);
            sb.append(",\"y\":").append(s.y);
            sb.append(",\"tileW\":").append(s.tileW);
            sb.append(",\"tileH\":").append(s.tileH);
            sb.append(",\"solid\":").append(s.solid);
            sb.append(",\"layer\":\"").append(s.layer.name()).append('"');
            sb.append(",\"footOffsetY\":").append(s.footOffsetY);
            sb.append('}');
        }
        sb.append(']');
        return sb.toString();
    }

    /**
     * JSON 配列文字列から複数マス画像一覧を復元し、占有フラグを再構築する（Issue #534）。
     * 旧セーブ互換のため、null・空文字・不正な要素は無視して安全に復帰する。
     */
    public void restoreSpanningSpritesJson(String json) {
        spanningSprites.clear();
        if (json != null && !json.trim().isEmpty()) {
            JsonValue root;
            try {
                root = new JsonReader().parse(json);
            } catch (RuntimeException ignored) {
                root = null;
            }
            if (root != null && root.isArray()) {
                for (JsonValue child = root.child; child != null; child = child.next) {
                    if (!child.isObject()) {
                        continue;
                    }
                    String key = child.getString("spriteKey", "");
                    if (key == null || key.isEmpty()) {
                        continue;
                    }
                    int sx = child.getInt("x", 0);
                    int sy = child.getInt("y", 0);
                    int sw = child.getInt("tileW", 1);
                    int sh = child.getInt("tileH", 1);
                    if (sw < 1 || sh < 1) {
                        continue;
                    }
                    boolean solid = child.getBoolean("solid", true);
                    String layerName = child.getString("layer", SpanningLayer.OBJECT.name());
                    SpanningLayer layer = SpanningLayer.OBJECT;
                    if (SpanningLayer.FLOOR.name().equals(layerName)) {
                        layer = SpanningLayer.FLOOR;
                    }
                    float footOffsetY = child.getFloat("footOffsetY", 0f);
                    spanningSprites.add(new SpanningSprite(
                            key, sx, sy, sw, sh, solid, layer, footOffsetY));
                }
            }
        }
        rebuildSpanningSpriteBlocks();
    }

    private static void appendEscapedJson(StringBuilder sb, String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '"') {
                sb.append('\\').append(c);
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else {
                sb.append(c);
            }
        }
    }

    private static final int[] DX_8 = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DY_8 = {1, 0, 1, 1, -1, 0, -1, -1};
    private static final int[] DX_4 = {1, -1, 0, 0};
    private static final int[] DY_4 = {0, 0, 1, -1};

    /**
     * スタート地点から歩いて到達できるタイルまでの距離（BFS、8方向）。
     * 斜め移動も1ターンでできるため、視界・到達可能性も8方向で数える。
     * 到達不能なタイルは -1。
     */
    public int[][] distancesFrom(int sx, int sy) {
        return distancesFrom(sx, sy, DX_8, DY_8);
    }

    /**
     * スタート地点から上下左右4方向のみで到達できるタイルまでの距離（BFS、4方向）。
     * タップ操作では斜め移動できないため、壁の角抜けが必要なレイアウトを弾く
     * フロア生成時の到達性検証で使用する（Issue #850）。到達不能なタイルは -1。
     */
    public int[][] distancesFrom4Dir(int sx, int sy) {
        return distancesFrom(sx, sy, DX_4, DY_4);
    }

    private int[][] distancesFrom(int sx, int sy, int[] dx, int[] dy) {
        int[][] dist = new int[w][h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                dist[x][y] = -1;
            }
        }
        if (!isWalkable(sx, sy)) {
            return dist;
        }
        ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
        dist[sx][sy] = 0;
        queue.add(new int[]{sx, sy});
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            for (int i = 0; i < dx.length; i++) {
                int nx = cur[0] + dx[i];
                int ny = cur[1] + dy[i];
                if (isWalkable(nx, ny) && dist[nx][ny] < 0) {
                    dist[nx][ny] = dist[cur[0]][cur[1]] + 1;
                    queue.add(new int[]{nx, ny});
                }
            }
        }
        return dist;
    }

    /** (x, y) に最も近い歩行可能タイルを探す（スタート地点決め用）。 */
    public int[] nearestWalkable(int x, int y) {
        int[] best = nearestWalkableFiltered(x, y, false, false);
        return best != null ? best : new int[]{1, 1};
    }

    /**
     * (x, y) に最も近い共用部（店舗・施設部屋外、ドア外）の歩行可能タイルを探す（Issue #826）。
     * 共用部候補が0件のときは部屋外（ドア可）→ 全歩行可能タイルの順でフォールバックする。
     */
    public int[] nearestWalkableCommonArea(int x, int y) {
        int[] best = nearestWalkableFiltered(x, y, true, true);
        if (best != null) {
            return best;
        }
        best = nearestWalkableFiltered(x, y, true, false);
        if (best != null) {
            return best;
        }
        return nearestWalkable(x, y);
    }

    private int[] nearestWalkableFiltered(int x, int y, boolean excludeRooms, boolean excludeDoors) {
        int bestDist = Integer.MAX_VALUE;
        int bx = -1;
        int by = -1;
        for (int ix = 0; ix < w; ix++) {
            for (int iy = 0; iy < h; iy++) {
                if (!isWalkable(ix, iy)) {
                    continue;
                }
                if (excludeRooms && roomId[ix][iy] >= 0) {
                    continue;
                }
                if (excludeDoors && doors[ix][iy]) {
                    continue;
                }
                int d = Math.abs(ix - x) + Math.abs(iy - y);
                if (d < bestDist) {
                    bestDist = d;
                    bx = ix;
                    by = iy;
                }
            }
        }
        return bx >= 0 ? new int[]{bx, by} : null;
    }

    /**
     * 敵（清掃員等）が床タイルを一時的な滑る床にする（Issue #248）。
     * <ul>
     *   <li>{@link Tile#FLOOR} 以外（階段・壁等）および {@code blockedByObject} 占有マスは無視する。</li>
     *   <li>ボス部屋の入口ドア・奥扉・封鎖扉は無視する（Issue #854）。</li>
     *   <li>フロア生成時の恒久的な滑る床（{@code slippery == true && slipperyRemainingTurns == 0}）は
     *       恒久のまま維持し、期限付きへ上書きしない。</li>
     *   <li>既に敵由来の滑る床がある場合は残りターンを {@code durationTurns} まで延長する。</li>
     * </ul>
     */
    public void markEnemySlippery(int x, int y, int durationTurns) {
        if (!inBounds(x, y) || tiles[x][y] != Tile.FLOOR || blockedByObject[x][y] || durationTurns <= 0) {
            return;
        }
        if ((hasBossRoom && x == bossDoorX && y == bossDoorY)
                || (hasBossExitRoom && x == bossExitDoorX && y == bossExitDoorY)
                || isSealedBossDoor(x, y)) {
            return;
        }
        if (slippery[x][y] && slipperyRemainingTurns[x][y] == 0) {
            return;
        }
        if (!slippery[x][y]) {
            slippery[x][y] = true;
            markMinimapDirty();
        }
        if (slipperyRemainingTurns[x][y] < durationTurns) {
            slipperyRemainingTurns[x][y] = durationTurns;
        }
    }

    /** 既定の持続ターン数（{@link #ENEMY_SLIPPERY_DURATION_TURNS}）で敵由来の滑る床を設置する。 */
    public void markEnemySlippery(int x, int y) {
        markEnemySlippery(x, y, ENEMY_SLIPPERY_DURATION_TURNS);
    }

    /**
     * 敵由来の滑る床の残りターンを1ターン進め、0 になったタイルを通常の床に戻す（Issue #248）。
     *
     * @return このターンで乾いて解除されたタイル数
     */
    public int tickTemporarySlippery() {
        int expired = 0;
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int rem = slipperyRemainingTurns[x][y];
                if (rem > 0) {
                    rem--;
                    slipperyRemainingTurns[x][y] = rem;
                    if (rem == 0) {
                        slippery[x][y] = false;
                        expired++;
                    }
                }
            }
        }
        if (expired > 0) {
            markMinimapDirty();
        }
        return expired;
    }
}
