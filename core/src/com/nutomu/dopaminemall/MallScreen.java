package com.nutomu.dopaminemall;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * M2：ダンジョン生成とターン制移動のテスト実装。
 * - 5種類のフロアタイプに応じたランダム生成（40x30タイル程度）。
 * - フロアは画面より広く、カメラがプレイヤーを追ってスクロールする。
 * - 視界：一度行った部屋と通路だけ明るく見える（主人公の空間把握）。
 * - ミニマップ：Spaceキーで切り替えるオーバーレイ表示。通った道だけ表示。
 * - ターン制：1マス移動＝1ターン。Sキー／ピリオドキーで待機（1ターン）。
 * - 階段：エスカレーター（緑）と非常階段（青）の2か所。乗っただけでは
 *   移動せず、Aボタンで確認ダイアログを出して「はい」で次の階へ
 *   （シレン方式、2026-12-14決定）。
 * - 操作：矢印キー／QWE・ASD・ZXC、タップ移動。ゲームパッド・Fire TVリモコンの十字キーは
 *   Android側で矢印キーとして届くため特別な対応は不要。
 * M3：敵と戦闘のテスト実装。
 * - 敵は下層の3種類：客（弱い・数が多い）、店員（普通・追う）、警備員（強い・たまに出現）。
 * - 戦闘はぶつかり攻撃。ダメージ＝攻撃力−防御力、最低1。
 * - 敵AI：プレイヤーが5マス以内にいると近づく。それ以外はランダムにうろつく。
 * - プレイヤーのHPが0になるとゲームオーバー。Enterキーで最初からリスタート。
 * M4：アイテムと装備のテスト実装。
 * - 3系統：回復（ドリンク／おにぎり／スイーツ）、武器（傘／フライパン）、
 *   防具（エプロン／ジャケット）。フロアに数個ランダム配置。
 * - アイテムのあるマスに移動すると自動で拾う。持ち物は最大24個。
 * - Iキーで持ち物一覧（オーバーレイ表示）。数字キー（1〜0）で選んで使う／装備する。
 *   武器・防具は1つずつ装備でき、交換時は古い装備が持ち物に戻る。
 * - 使う・装備する・拾う操作は1ターン消費する。一覧の開閉だけでは消費しない。
 * M5：階層テーマとボスのテスト実装。
 * - 階数で敵の顔ぶれが変わる。1〜4階は下層（客・店員・警備員）、5〜9階は着ぐるみと
 *   動物、10〜14階はUMA、15階以上は天使や神話の存在。HUD に階層テーマ名を表示する。
 * - ボスフロア（5階ごと）：その階層を代表するボス1体（5F 店長／10F 巨大着ぐるみ／
 *   15F〜 大天使）。HPは通常敵の約5倍、攻撃は約1.5倍。倒すと良いアイテムを落とす。
 *   倒さなくても階段で次の階へ進める。ボスは金色で大きく表示し、記号 'B'。
 * - モンスターハウス：フロアごとに10%の確率で、ランダムな場所に敵6〜10体を詰め込む。
 *   入るとメッセージで知らせる。中の敵は視界ルール通り、入るまで見えない。
 * ※ グラフィックスは風来のシレン風の見下ろし描画（縦方向が真っすぐ）。
 * - 画像生成モデルで作ったスプライトシートを tools/slice_sheets.py で切り出した
 *   PNG（android/assets/sprites2d/）を描画する。1マス＝1つのマップチップ
 *   （壁チップは上面と前面を1枚に含む）。床・壁は四角いチップをグリッド通りに
 *   並べ、家具・キャラクターは立った姿で描く。
 * - 描画順は3/4見下ろし（top-down oblique）の定石：床を全部先に描き、
 *   壁・家具・小物・アイテム・敵・プレイヤーを足元の画面Yで奥から手前に
 *   ソートして描く（Yソート／ペインター法）。カメラはプレイヤーを追従する。
 * - 階層別の雰囲気：下層は明るい現代のモール、上層ほど暗く神秘的に（霧・ランタンの光）。
 * - 移動はターン制のまま、マスからマスへ滑らかに補間するアニメーションを入れる。
 * ※ HUD の文字はデフォルトフォントが ASCII のみのため英字表記。
 * 言語対応（英語・日本語）。
 * - 表示文字列はすべて Localization クラス（翻訳テーブル）で管理する。
 * - 起動時は端末の言語設定で自動判定し（日本語なら日本語、それ以外は英語）、
 *   タイトル画面で Y キーを押すと切り替えられる。切り替えた言語は
 *   Preferences に保存され、次回起動時も維持される。
 * - 日本語表示のときは Noto Sans JP のサブセットから事前に生成した
 *   ビットマップフォント（fonts/font32.fnt / font24.fnt）を読み込む。
 *   英語表示のときは従来のデフォルトフォントのまま。
 * - タイトル画面とゲームオーバー画面の文字は中央揃えで描く（日本語でも崩れない）。
 * M6：音楽・演出・グラフィックスのテスト実装。
 * - BGM：生成チップチューンの WAV ループを3曲（タイトル／ダンジョン／ボス）。
 *   タイトル画面ではタイトル曲、ダンジョンでは環境音楽、ボスフロアと
 *   モンスターハウスでは緊迫感のある曲に切り替わる。デバッグメニューでミュート切替。
 * - タイトル画面：ゲーム開始前に「DOPAMINE MALL」を表示し、Enterキーで開始。
 * - 店内放送：HUD にフロアタイプごとの放送文言が20ターンごとに流れる。
 *   階を上がったときは「Welcome to ○F!」の特別な放送。
 * - 演出：フロアアップ時のきらめき、攻撃・被弾時のフラッシュ、敵撃破時の
 *   パーティクル、プレイヤーを中心とした柔らかい光。視界ルールは変えない。
 * ゲームパッド・Fire TV リモコンでの持ち物一覧操作。
 * - コントローラー拡張は使わず、ゲームパッド・リモコンのボタンは Android の
 *   キーコード（BUTTON_A／BUTTON_B／BUTTON_Y／BUTTON_START／DPAD_CENTER／
 *   BACK など）として keyDown に届く方式。タイトル画面の BUTTON_A 開始と
 *   同じ仕組みで、キー操作（Iキー・数字キー）と並行して使える。
 * - Start／Y ボタンで一覧を開く。開いているときは十字キー上下で項目を移動し、
 *   A／決定ボタンで使う・装備する、B／Back ボタンで閉じる。選んだ項目は
 *   ハイライト表示される。開閉・項目移動だけではターンを消費しない。
 * - Fire TV リモコンの Back ボタンがアプリに届くよう setCatchKey(BACK) する。
 * 8方向移動と向き・アニメーション、シレン風見下ろし。
 * - 移動は8方向。矢印キー／QWE・ASD・ZXC は画面の方向（上＝北(0,-1)、下＝南(0,1)、
 *   左＝西(-1,0)、右＝東(1,0)）に進み、残りの4方向は Q／E／Z／C キーで
 *   移動する（Q＝北西(-1,-1)、E＝北東(1,-1)、Z＝南西(-1,1)、C＝南東(1,1)）。
 *   ゲームパッド・Fire TV リモコンの十字キーは画面の4方向に対応する。
 *   斜め移動も1ターンで、移動先に壁や敵があれば移動できない。
 * - プレイヤーと敵に向き（0=南〜7=南東、時計回り）を持たせ、移動・攻撃した
 *   方向を向く。向きに合った8方向スプライトを描く（ない種類は1枚絵のまま）。
 *   歩行時は移動の補間（約0.12秒）に合わせて歩行フレームを切り替える
 *   （主人公は4フレームを1歩で2フレームずつ、敵は上下の跳ね＋向きの切り替え）。
 *   攻撃時は攻撃方向へ素早く突進して戻る＋斬撃エフェクト＋対象のフラッシュ。
 * - 壁は1マス＝1チップで描く（上面と前面を1枚に含む壁チップをタイルごとに
 *   そのまま1枚描くだけ）。面分割（上面・前面バンド・角）はやめた。
 * 壁の高さ・重なりとキャラクターのサイズ正規化、スプライト確認デバッグモード。
 * - 壁チップはタイルより背が高い（幅64×高さ112＝上面64px＋前面48px）。
 *   下端をタイルの下端に合わせ、上に48pxはみ出して描く。描画順は床先描き＋
 *   足元Yソートのため、壁のはみ出しは先に描かれた床の上に、壁より手前
 *   （南）の行のキャラクターが壁の前面の上に描かれる。
 * - キャラクターの表示サイズ正規化：tools/make_norm.py で測った実寸
 *   （norm.json）を使い、方向ごとの見た目の大きさのばらつきを抑える。
 *   同じ方向の全フレームに同じ倍率を使うため歩行中に脈打たない。
 *   足元には柔らかい影（半透明の楕円）を描く。
 * - スプライト確認デバッグモード：デバッグメニューまたは F1 キーで
 *   開く。キャラクター種別ごとに8方向×停止／歩行／武器使用の3段を表示し、
 *   各セルの下に実寸（幅×高さ）とフレーム数を出す。左右キーで種別を切り替える。
 */
public class MallScreen implements Screen, InputProcessor {
    /** 8方向のグリッド移動量。向き 0=南、1=南西、2=西、3=北西、4=北、5=北東、6=東、7=南東。
     * 画面の上＝北（y が減る方向）、下＝南（y が増える方向）。 */
    static final int[][] DIR_DXY = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1},
            {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    /** グリッドの移動量 (dx, dy) に対応する向き（0〜7）を返す。 */
    static int directionOf(int dx, int dy) {
        for (int d = 0; d < 8; d++) {
            if (DIR_DXY[d][0] == dx && DIR_DXY[d][1] == dy) {
                return d;
            }
        }
        return 0;
    }

    /** 1マスの画面サイズ（四角いチップの幅・高さ。シレン風見下ろし）。
     * Q40・決定73で 64 → 102 に変更（中央8×7表示）。 */
    static final int TILE = 102;
    /** 壁の上面の高さ（1タイル分）。 */
    static final int WALL_TOP_H = TILE;
    /** 壁の前面の高さ（試行：48px→76px。デカール帯76pxが前面に収まる高さ。
     * 2026-12-16、にゅーいち指摘：前面48pxだと窓デカールが上面にはみ出す）。 */
    static final int WALL_FRONT_H = 76;
    /** 壁チップの高さ（上面102px＋前面76px＝178px。下端をタイルの下端に合わせ、上に76pxはみ出す）。 */
    static final float WALL_H = WALL_TOP_H + WALL_FRONT_H;
    /** 壁装飾帯・デカールの高さ（76px。前面76pxにちょうど収まる）。
     * 旧式 WALL_FRONT_H + 28 のままだと前面を高くしてもはみ出しが残るため固定値にした。 */
    static final int WALL_DECO_H = 76;
    /** 壁装飾の種類（Sprites.wallDeco の添字）。 */
    static final int DECO_SUPERMARKET = 0;
    /** 壁デカールの種類（Sprites.wallDecal / shopDecal の添字）。 */
    static final int DECAL_POSTER = 0;
    static final int DECAL_SIGN = 1;
    static final int DECAL_WINDOW = 2;
    // 店種別デカール（ハナ、下層現代モール）。3〜5=ショーウィンドウ、6〜9=サイン看板。
    static final int DECAL_WINDOW_BOUTIQUE = 3;
    static final int DECAL_WINDOW_CAFE = 4;
    static final int DECAL_WINDOW_BOOKSTORE = 5;
    static final int DECAL_SIGN_BOUTIQUE = 6;
    static final int DECAL_SIGN_GENERAL = 7;
    static final int DECAL_SIGN_CAFE = 8;
    static final int DECAL_SIGN_BOOKSTORE = 9;
    /** 店種専用ポスター（ハナ、Issue #454）。店構えのポスター枠でのみ使う。 */
    static final int DECAL_POSTER_BOUTIQUE = 10;
    static final int DECAL_POSTER_GENERAL = 11;
    static final int DECAL_POSTER_CAFE = 12;
    static final int DECAL_POSTER_BOOKSTORE = 13;
    /** 店舗看板デカールの描画スケール（現行の半分サイズ、Issue #477）。 */
    static final float SHOP_SIGN_DECAL_SCALE = 0.5f;
    /** 壁ポスター系デカールの等比スケール（Issue #815, #896）。
     * 実画面確認で 0.70f 等へ比較調整しやすいよう単一定数で管理する。 */
    static final float POSTER_DECAL_SCALE = 0.75f;
    /** 汎用看板デカール（DECAL_SIGN）の等比縮小スケール（Issue #815, #896）。
     * sign_modern の横幅占有率が高く店舗袖看板より目立ちすぎないよう 0.45f を据え置く。 */
    static final float GENERIC_SIGN_DECAL_SCALE = 0.45f;
    /** 壁ポスター系・汎用看板デカールの縦配置比率（0=壁前面下端, 0.5=中央, 1=上端）。
     * 壁前面の中央〜やや上へ配置するため 0.6f とする（Issue #815）。 */
    static final float POSTER_AND_SIGN_DECAL_Y_ANCHOR = 0.6f;
    static final int VIEW_W = 1280;
    /** 画面の高さ（Q40・決定73で 800 → 720 に変更。16:9）。 */
    static final int VIEW_H = 720;
    /** ダンジョン表示の列数・行数（Q40・決定73：中央8×7）。 */
    static final int DUNGEON_COLS = 8;
    static final int DUNGEON_ROWS = 7;
    /** 左右の闇エリアの幅（(VIEW_W - DUNGEON_COLS*TILE) / 2 = 232）。
     * ダンジョン幅は 8*102=816、左右に各232pxの闇が残る。 */
    static final int SIDE_W = (VIEW_W - DUNGEON_COLS * TILE) / 2;
    /** メッセージログに残す最大件数（Q28(b)）。HUD に 3 行表示する。 */
    static final int MESSAGE_LOG_MAX = MessageLog.DEFAULT_CAPACITY;
    /** 視界の広さ（プレイヤーから歩いて何マス先まで「行った場所」にするか）。 */
    static final int SIGHT = 8;
    static final int SIGHT_GRID_SIZE = SIGHT * 2 + 1;
    static final int SIGHT_GRID_LEN = SIGHT_GRID_SIZE * SIGHT_GRID_SIZE;
    static final int[] SIGHT_DX = {1, 1, 0, -1, -1, -1, 0, 1};
    static final int[] SIGHT_DY = {1, 0, 1, 1, -1, 0, -1, -1};

    private final int[] sightVisitedStamp = new int[SIGHT_GRID_LEN];
    private int sightStamp = 0;
    private final int[] sightQueueX = new int[SIGHT_GRID_LEN];
    private final int[] sightQueueY = new int[SIGHT_GRID_LEN];
    private final int[] sightQueueDist = new int[SIGHT_GRID_LEN];

    /** タイル座標 tx を画面 X 座標（タイル中心）に変換する。 */
    static float tileX(float tx) {
        return tx * TILE;
    }

    /** タイル座標 ty を画面 Y 座標（タイル中心）に変換する。
     * libGDX のワールド座標は Y が上向きなので、グリッドの y が増える
     * （画面の下）ほど Y は小さくなる。 */
    static float tileY(float ty) {
        return -ty * TILE;
    }

    /** 画面座標をタイル座標に逆変換する（タップ移動用）。 */
    static float[] screenToTile(float wx, float wy) {
        return new float[]{wx / TILE, -wy / TILE};
    }

    private final DopamineMallGame game;
    private OrthographicCamera camera;
    private Viewport viewport;
    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private BitmapFont hudFont;
    /** ドット絵スプライト集。 */
    private Sprites sprites;
    /** 中央揃えで文字を描くためのレイアウト（タイトル画面・ゲームオーバー用）。 */
    private final GlyphLayout layout = new GlyphLayout();
    private MallOverlayRenderer overlayRenderer;
    private MallHudRenderer hudRenderer;
    private final MallHudRenderer.HudState hudState = new MallHudRenderer.HudState();
    private MallDebugRenderer debugRenderer;
    private final MallDebugRenderer.DebugMenuState debugMenuState = new MallDebugRenderer.DebugMenuState();
    private final MallDebugRenderer.StateOverlayData stateOverlayData = new MallDebugRenderer.StateOverlayData();

    Floor floor;
    int playerX;
    int playerY;
    /** プレイヤーの描画用補間位置（タイル単位）。移動時に目標タイルへ滑らかに寄る。 */
    float playerRx;
    float playerRy;
    /** プレイヤー描画補間の速度（タイル/秒）。開始・停止・方向転換で
     * 速度が瞬時に切り替わると離散的／揺り戻すように見えるため、
     * 速度自体を連続的に変化させる（2026-12-13、にゅーいちの指摘）。 */
    float playerVx;
    float playerVy;
    /** smoothMove の結果受け渡し用（毎フレームの確保を避ける）。 */
    private final float[] smoothOut = new float[4];
    /** 描画補間の経由点キュー（論理位置の履歴）。
     * 論理位置は描画が追いつく前に次のマスへ進む（長押し先行発行・
     * 連打バッファ・2方向同時押しの途中経過）ため、描画が最新目標へ
     * 直接向かうと「下→右」のような2ターン移動が直線補間になり、
     * 角の壁マスを横切ってすり抜けたように見える（2026-12-27指摘）。
     * 描画は経由点を順に辿り、実際の移動経路に沿って進む。 */
    final List<int[]> playerRenderWaypoints = new ArrayList<int[]>();
    int lastPlayerLogicalX = Integer.MIN_VALUE;
    int lastPlayerLogicalY = Integer.MIN_VALUE;
    /** プレイヤーの向き（0=南〜7=南東）。 */
    private int playerFacing = 0;
    /** 方向転換の予約（Fキー。タスク43）：次に押した方向キーで向きだけ変える。 */
    private boolean faceReserved = false;
    /** 歩行アニメーション1サイクルの長さ（秒）。シレン式に静止中も歩行を続け、
     * 静止時と移動時で同じ速度にする（2026-12-11決定、プレビューで0.96秒を選択）。 */
    private static final float WALK_CYCLE = 0.96f;
    /** 1マスの移動にかける時間（秒）。Issue #252 で 0.40秒から 0.34秒へ調整（斜め移動も1マス同時間維持）。 */
    static final float MOVE_TIME = 0.34f;
    /** 歩行アニメーションの位相（秒）。静止中も常に進む（常時歩行）。
     * キーリピートが補間より速いと補間進捗ではフレームが張り付くため、時間で駆動する。
     * WALK_CYCLEで折り返す。 */
    private float walkAnimTime = 0f;
    /** ビルドのバージョン表示（タイトル画面用。CI が version.txt を生成する）。 */
    private String buildVersion = "dev";
    /** 今の移動の距離（タイル単位、直進1・斜め√2）。移動の補間中かどうかの判定用。 */
    private float moveDist = 0f;
    /** 攻撃時の突進アニメーション（0 なら攻撃中でない）。 */
    private float attackLungeTimer = 0f;
    /** 突進する方向（向き 0〜7）。 */
    private int attackDir = 0;
    /** 攻撃アニメーションの長さ（秒）。 */
    private static final float ATTACK_LUNGE_TIME = 0.18f;
    /** 待機時の小さな足踏みモーション（0 なら待機モーション中でない、Issue #332）。 */
    private float waitHopTimer = 0f;
    /** 待機モーションの長さ（秒）。 */
    private static final float WAIT_HOP_TIME = 0.14f;
    /** 斬撃エフェクトの表示時間。 */
    private float slashTimer = 0f;
    private int slashX, slashY;
    private static final float SLASH_TIME = 0.22f;
    /** 主人公の正面アクション（2026-12-13承認）：飲む／食べる／罠リアクション。
     * 8方向作るのは現実的でないため、正面のみで済むアクションに限定し、
     * 向きによらず正面スプライトを一定時間再生して通常に戻る。
     * ターン進行は止めない（表示だけの演出）。 */
    private String heroAction = null;
    private float heroActionTimer = 0f;
    /** アクション再生時間（秒）。8フレームで1フレーム0.12秒（歩行と同じ）。 */
    private static final float HERO_ACTION_TIME = 0.96f;
    private static final int HERO_ACTION_FRAMES = 8;
    // floorNumber／gameOver／message／inventory／MAX_INVENTORY は
    // DebugActions（デバッグメニューと window.__gameDebug の共通コア）から
    // 使うためパッケージ可視にする。
    int floorNumber = 1;
    /** このプレイのマスターシード（2026-12-13決定）。
     * プレイ開始時に決まり（URL パラメータ ?seed= 指定があればそれ）、
     * ゲームの骨子部分のランダム（マップ生成・敵／アイテム配置・
     * ボスの強さの揺らぎ）はすべてここから派生する。
     * 戦闘ダメージ乱数やドロップ抽選などの細かいランダムは対象外。
     * 同じマスターシードなら同じ世界線が再現される（デバッグ用）。
     * 各階の生成シードは FloorGenerator.floorSeed(masterSeed, floorNumber)。 */
    private long masterSeed = DopamineMallGame.initialMasterSeed() != null
            ? DopamineMallGame.initialMasterSeed().longValue()
            : new Random().nextLong();
    /** ゲーム進行中の乱数（戦闘・ドロップ・AI・ギミック等）を masterSeed 由来で再現するためのソルト（Issue #53）。 */
    private static final long PLAY_RNG_SALT = 0x504C4159524E47L;
    /** ゲーム進行ロジック用のシード付き乱数（描画パーティクル等のフレームレート依存演出には使わない）。 */
    Random playRng = new Random(masterSeed ^ PLAY_RNG_SALT);
    int turn = 0;
    /** ミニマップ表示モード（0: OFF、1: 全体図オーバーレイ、2: 右上角ミニマップ）。 */
    /** ミニマップの表示モード（0=オフ、1=全体図、2=右の闇のコンパクト表示）。
     * Q40：右の闇のミニマップを既定で表示する（Spaceで切り替え）。 */
    private int minimapMode = 2;
    private static final String PREFS_NAME = "dopamine-mall";
    private static final String PREFS_KEY_MUTED = "muted";
    private static final String PREFS_KEY_MINIMAP_MODE = "minimapMode";
    private static final String PREFS_KEY_REDUCED_EFFECTS = "reducedEffects";

    /** プレイヤーのステータス（M3＋手順4：レベル・経験値）。
     * レベル1で最大HP50・攻撃6・防御0。レベルアップでHP+5（2026-12-14調整。敵の一次関数の伸びに
     * 主人公の成長が追いついていなかったため）、4レベルごとに
     * 攻撃+1、10レベルごとに防御+1（装備とは別に加算）。 */
    static final int PLAYER_BASE_MAX_HP = 50;
    private static final int PLAYER_ATTACK = 6;
    private static final int PLAYER_DEFENSE = 0;
    /** レベルアップに必要な累計経験値の係数：累計 8×レベル²（手順4）。 */
    static final int EXP_FACTOR = 8;
    /** 1レベルあたりの最大HP上昇。 */
    static final int HP_PER_LEVEL = 5;
    /** 攻撃力が1上がるレベル間隔。 */
    static final int ATK_LEVEL_INTERVAL = 4;
    /** 防御力が1上がるレベル間隔。 */
    static final int DEF_LEVEL_INTERVAL = 10;
    /** レベルの上限（90FでLv52が目標。余裕を持たせて99）。 */
    static final int MAX_LEVEL = 99;
    int playerHp = PLAYER_BASE_MAX_HP;
    /** 主人公の状態異常（バフ・デバフ共通定義。2026-12-13決定）。敵と共通の仕組み。 */
    final StatusEffect.Holder playerStatus = new StatusEffect.Holder();
    /** 中央フロア／施設オーバーレイと下部状態変化ボックスの状態（Issue #147）。 */
    private final NotificationBanner notificationBanner = new NotificationBanner();
    /** L1（アイテム）／R1（DPアクション）統一クロス選択状態（Issue #261）。 */
    final QuickActionSelector quickActionSelector = new QuickActionSelector();
    /** 連続で壁にぶつかった回数（3回連続で「壁だ。」を表示、移動成功でリセット。Issue #251）。 */
    private int consecutiveWallBumps = 0;
    /** 現在プレイヤーが入っている施設（同一施設内での再通知を防ぐ、Issue #147）。 */
    private FacilityPlacement currentFacility = null;
    /** 現フロアで初回入室バナーを表示済みの部屋ID（再入室時の重複表示を防ぐ、Issue #447）。 */
    private final java.util.Set<Integer> announcedRoomIds = new java.util.HashSet<Integer>();
    /** 倍速時の敵ターン省略トグル（隔回で敵が行動しない＝2回行動）。 */
    private boolean playerHasteToggle = false;
    // ---- ドーパミンシステム（2026-12-13決定） ----
    // 満腹度の代わり。刺激がないと死ぬ。初期100%・最大200%。
    // 数値はゆるめの初期値で、テストプレイ／シミュレーションで調整する前提。
    /** ドーパミンの初期値（%）。 */
    static final float DOPAMINE_INITIAL = 100f;
    /** ドーパミンの最大値（%）。100%を超えると攻撃上昇・防御低下。 */
    static final float DOPAMINE_MAX = 200f;
    /** 1ターンあたりのドーパミン減少（%）。100%から0%まで400ターン。
     * シミュレーション（2026-12-13）：0.2だと通常プレイ（150ターン/フロア・
     * 4体撃破）で+17.5%/フロアと余り、200%に張り付く。0.25で+10%/フロア、
     * じっくり探索（250ターン）では-2.5%/フロアと、刺激を求める圧が残る。 */
    static final float DOPAMINE_DECAY_PER_TURN = 0.25f;
    /** 敵を倒したときのドーパミン回復（%）。 */
    static final float DOPAMINE_PER_KILL = 5f;
    /** ボスを倒したときのドーパミン回復（%）。 */
    static final float DOPAMINE_PER_BOSS_KILL = 25f;
    /** フロアを登ったときのドーパミン回復（%）。 */
    static final float DOPAMINE_PER_FLOOR = 20f;
    /** ドーパミン低下の警告を出すしきい値（%）。 */
    static final float DOPAMINE_LOW_THRESHOLD = 20f;
    /** DPアクション（2026-12-13決定）：ヒットアンドアウェイの消費（%）。
     * 数値は出発点で、テストプレイ／シミュレーションで調整する。 */
    static final float DOPAMINE_COST_HIT_AND_AWAY = 10f;
    /** DPアクション：体当たりの消費（%）。2026-12-14調整で15→12
     * （ボス戦で体当たり連携がDP切れで止まらないように）。 */
    static final float DOPAMINE_COST_TACKLE = 12f;
    /** ボス戦DP獲得（2026-12-13決定）：ボスへの攻撃が当たるたびの回復（%）。
     * 戦いが長引くほど昂って200%に近づく。通常敵には付かない。 */
    static final float DOPAMINE_PER_BOSS_HIT = 2f;
    /** HP自然回復の速度：歩行・待機1ターンあたり最大HPのこの割合を
     * 蓄積し、1に達するごとにHP+1（最大HP50で10ターンに1回復）。 */
    static final float HP_REGEN_FRACTION_PER_TURN = 0.002f;
    /** ドーパミン0%で歩行したときのHP減少（シレン準拠）。 */
    static final int DOPAMINE_ZERO_WALK_HP_LOSS = 1;
    // ---- 敵の追加出現（2026-12-13決定） ----
    // 一定ターンごとに視界外へ敵1体。ボスフロアでは追加出現なし
    // （ボス戦に集中させるため。レベリング救済はボス前のフロアで行う）。
    // 間隔の根拠（シミュレーション 2026-12-13）：
    // 撃破DP+5%に対し減少0.25%/ターンなので、間隔20ターンで収支ゼロ。
    // 30ターンだと1体あたりDP-2.5%で、9F付近Lv10→11（12体撃破）で
    // DP約-30%。粘るほどDP切れに近づくスリルが残り、力業の救済は成立する。
    /** 追加出現の間隔（ターン）。 */
    static final int RESPAWN_INTERVAL_TURNS = 30;
    /** 追加出現を止める敵の上限数。 */
    static final int RESPAWN_ENEMY_CAP = 10;
    // ---- 床ギミック（2026-12-13決定） ----
    // 数値は出発点で、テストプレイ／シミュレーションで調整する。
    /** 地雷のダメージ（防御無視）：基礎値＋階数/2、±1/8のランダム。
     * 被害範囲は周囲8マス固定で、範囲内は同じダメージ。 */
    static final int MINE_DAMAGE_BASE = 10;
    /** 回復床：乗っている間、1ターンに最大HPのこの割合を回復（最低1）。 */
    static final float HEAL_FLOOR_FRACTION_PER_TURN = 0.01f;
    /** DP床：乗っている間、1ターンに回復するドーパミン（%）。 */
    static final float DP_FLOOR_PER_TURN = 1f;
    // スイッチ床（2026-12-14決定）の効果量。色ごとの確率表は
    // Floor.SWITCH_EVENT_WEIGHTS。数値はゆるめの出発点で調整前提。
    /** スイッチ床のHP回復：最大HPのこの割合。 */
    static final float SWITCH_HEAL_FRACTION = 0.30f;
    /** スイッチ床のドーパミン回復（%）。 */
    static final float SWITCH_DP_GAIN = 30f;
    /** スイッチ床のモンスター・ハウス化で出る敵の数（6〜10体、
     * 通常のモンスターハウスと同じ幅）。 */
    static final int SWITCH_MONSTER_HOUSE_MIN = 6;
    static final int SWITCH_MONSTER_HOUSE_MAX = 10;
    /** このフロアでの経過ターン（追加出現の判定用）。 */
    private int turnsOnFloor = 0;
    /** 現在のドーパミン（%）。 */
    float dopamine = DOPAMINE_INITIAL;
    /** HP自然回復の蓄積（1.0でHP+1）。 */
    private float hpRegenProgress = 0f;
    /** ドーパミン低下警告の段階（0=なし、1=20%以下、2=10%以下、3=5%以下）。
     * 回復して段階が下がったら、その分だけリセットされる。 */
    private int dopamineLowWarnedStage = 0;
    /** このターンの行動種別（自然回復と0%ペナルティの判定用）。
     * 0=その他、1=歩行、2=待機。enemyTurn の最後にリセットする。 */
    private static final int TURN_ACTION_OTHER = 0;
    private static final int TURN_ACTION_WALK = 1;
    private static final int TURN_ACTION_WAIT = 2;
    private int pendingTurnAction = TURN_ACTION_OTHER;
    /** プレイヤーのレベル（手順4：経験値で上がる）。 */
    int playerLevel = 1;
    /** プレイヤーの累計経験値（手順4：敵1体で 5＋階、ボスは×5）。 */
    int playerExp = 0;
    /** プレイヤーの所持金（Q38・決定71：Phase 1、初期値0、階を移動しても保持）。 */
    int playerGold = 0;
    /** 敵がプレイヤーを追い始める距離（マンハッタン距離）。 */
    private static final int CHASE_RANGE = 5;
    // 敵ドロップ率（2026-12-13決定）：敵種ごとの関連アイテムを、
    // レアリティ値 R で決まる率 max(2%, 15%×(1-R/100)) で落とす
    // （Item.dropChanceForRarity）。旧・一律12%ランダム消耗品は廃止。
    /** 盗む敵（万引き犯・スリ）が攻撃時にアイテムを盗む確率。 */
    private static final double STEAL_CHANCE = 0.5;
    /** 盗む敵が持ち歩ける盗品の上限（持ち物をごっそり奪われないための歯止め）。 */
    /** モブ4体の特殊な動き（2026-12-08実装。仮の値でゆるめに実装）。
     * サボる店員がターンをスキップする確率。 */
    private static final double SLACK_SKIP_CHANCE = 0.6;
    /** おせっかい店員が主人公を追い始める距離（通常の CHASE_RANGE=5 より遠い）。 */
    private static final int MEDDLESOME_CHASE_RANGE = 8;
    /** ゲームセンター店員がメダルを投げる射程（チェビシェフ距離）。 */
    // ゲームセンター店員のメダル投擲射程は Item.Kind.MEDAL.throwRange へ統一（Issue #284）。
    /** ダーツの射程（シレンの矢と同じ10マス）。 */
    private static final int ARROW_RANGE = 10;
    /** ショッピングカートのダメージ倍率（攻撃力×1.2。2026-12-15決定、
     * 数値はゆるめの出発点）。 */
    private static final double CART_POWER = 1.2;
    /** 割引シールを貼る店員が隣接時に攻撃の代わりにシールを貼る確率。 */
    private static final double STICKER_CHANCE = 0.5;
    /** 逃げ出した蛇が攻撃時に毒を付与する確率（Issue #243）。 */
    private static final double SNAKE_POISON_CHANCE = 0.35;
    /** 本物の怪人が攻撃時に状態異常（毒／麻痺）を付与する確率（Issue #243）。 */
    private static final double REAL_VILLAIN_STATUS_CHANCE = 0.30;
    /** 歪みクレーマーの叫び射程・発動率・DP減少量・混乱確率（Issue #243）。 */
    private static final int COMPLAINER_SHOUT_RANGE = 3;
    private static final double COMPLAINER_SHOUT_CHANCE = 0.35;
    private static final float COMPLAINER_SHOUT_DP_LOSS = 8f;
    private static final double COMPLAINER_SHOUT_CONFUSE_CHANCE = 0.40;
    /** 上層敵（81–90F）固有スキル定数（Issue #387）。 */
    static final int PETRIFY_GAZE_RANGE = 5;
    private static final double PETRIFY_GAZE_CHANCE = 0.45;
    private static final double CURSE_SLOW_CHANCE = 0.35;
    private static final double VAMPIRE_CHARM_CHANCE = 0.35;
    static final int LIGHTNING_BOLT_RANGE = 5;
    private static final double LIGHTNING_BOLT_CHANCE = 0.40;
    private static final double LIGHTNING_BOLT_PARALYSIS_CHANCE = 0.25;
    private static final double LIGHTNING_BOLT_ATK_SCALE = 0.75;

    List<Enemy> enemies = new ArrayList<Enemy>();
    boolean gameOver = false;
    /** HUD 付近に表示する1行メッセージ（攻撃した／されたときなど）。 */
    String message = "";
    /** メッセージ履歴リングバッファ（最大 MESSAGE_LOG_MAX 件。Issue #177：ログタブで時系列閲覧）。
     * 階遷移では保持し、新規ラン開始・リスタート時のみクリアする。 */
    final MessageLog messageLog = new MessageLog(MESSAGE_LOG_MAX);
    /** 武器組み合わせ効果の発動メッセージ再利用バッファ（Issue #537）。 */
    final List<String> weaponComboMessages = new ArrayList<String>();
    /** ログ履歴タブを開いているか（Issue #177）。 */
    boolean showLog = false;
    /** ログ履歴画面の先頭表示インデックス（0 = 最古）。開いた瞬間に最下端へ自動スクロールする。 */
    private int logScrollTop = 0;

    /** アイテム（M4）。 */
    static final int MAX_INVENTORY = 24;
    private List<Item> items = new ArrayList<Item>();
    List<Item> inventory = new ArrayList<Item>();
    Item equippedWeapon = null;
    Item equippedArmor = null;
    /** 持ち物一覧の表示順（常時自動並べ替え済み順序を維持する。Issue #773）。 */
    final List<Item> inventoryDisplayOrder = new ArrayList<Item>();
    boolean showInventory = false;
    /** 持ち物メニュー内の「強さの内訳」サブ枠表示フラグ（Issue #511）。 */
    boolean showInventoryStatus = false;
    boolean showSkills = false;
    private int selectedSkill = 0;
    /** 持ち物一覧で現在選んでいる項目（ハイライト表示用）。 */
    int selectedItem = 0;

    /** 現在押されているキー（keyDown で追加、keyUp で除去。長押し判定用）。 */
    java.util.Set<Integer> heldKeys = new java.util.HashSet<Integer>();
    /** 瞬間移動ダッシュを既に実行した方向（B＋方向を押しっぱなしにしても
     * 繰り返さない。Bか方向を離す／方向を変えるとリセットする）。 */
    private int dashDoneDx = 0;
    private int dashDoneDy = 0;
    /** 方向キー押しっぱなし移動の最小発行間隔（秒、Issue #372）。
     * updateBufferedMove のクールダウンと揃え、remain == 0f でも毎フレーム連射を防ぐ。 */
    static final float HOLD_MOVE_MIN_INTERVAL = MOVE_TIME * 0.8f;
    /** 方向キー押しっぱなし移動の初回ディレイ（秒、Issue #560）。
     * 左スティック等の短い倒し込みで意図せず2マス進んでしまう誤爆を防ぐため、
     * 1歩目→2歩目のみ {@link #HOLD_MOVE_MIN_INTERVAL} より長く待ち、3歩目以降は維持する。 */
    static final float HOLD_MOVE_INITIAL_DELAY = 0.40f;
    /** 単方向キー入力から斜め合成（2方向目入力）を待つ猶予時間（秒、Issue #706）。
     * Web Gamepad ブリッジの同フレーム2キー連続発火や、十字キー・左スティックの1〜2フレームの
     * 接点／軸ずれで「単方向1歩＋斜め1歩」の2歩進みになるのを防ぐ。 */
    static final float DIAGONAL_GRACE_TIME = 0.035f;
    /** 斜め合成猶予で確定待ちの単方向入力状態（Issue #706）。 */
    boolean pendingCardinalActive = false;
    int pendingCardinalDx = 0;
    int pendingCardinalDy = 0;
    float pendingCardinalTimer = 0f;
    /** 方向キー押しっぱなし移動の経過時間と方向（2026-12-13）。
     * 移動アニメーション（MOVE_TIME）と同じ間隔で次の1マスへ進む。 */
    float holdMoveTimer = 0f;
    int holdMoveDx = 0;
    int holdMoveDy = 0;
    /** 方向キー長押しで2歩目以降（連続移動状態）に入ったか（Issue #560）。 */
    boolean holdMoveRepeating = false;
    /** 押しっぱなしで壁・敵・状態異常等に当たって止まった方向（離すまで再試行しない）。 */
    boolean holdMoveBlocked = false;
    /** A＋B押しっぱなし足踏み（Issue #255）の経過時間と、連続待機に入ったか。
     * 押した瞬間の1ターンはkeyDown側で処理するので、ここでは少し置いてから
     * 繰り返し、短い同時押しで2ターン進んでしまう事故を防ぐ。 */
    private float holdWaitTimer = 0f;
    private boolean holdWaitRepeating = false;
    /** 高速足踏み中に危険・異常変化・DP0%到達で停止したか（A/Bを離すまで再開しない、Issue #371）。 */
    boolean holdWaitBlocked = false;
    private static final float HOLD_WAIT_INITIAL_DELAY = 0.35f;
    /** 連打移動の入力バッファ（Issue #15、2026-12-14）。
     * 方向キーの連打が描画補間（MOVE_TIME=0.34秒/タイル）より速いと、論理位置だけが
     * 先行して描画の遅れが蓄積し、追いつき速度で急に飛んで見えた。
     * 描画が大きく遅れている間の方向入力はここに溜め、描画が追いつく
     * ペースで1マスずつ実行する。方向を変える／方向以外のキーを押す／
     * 階が変わる／敵が隣接したら破棄する（意図しない先行を防ぐ）。 */
    final List<int[]> bufferedMoves = new ArrayList<int[]>();
    /** 入力バッファに溜められる上限（これを超えた連打は捨てる）。 */
    private static final int BUFFERED_MOVE_MAX = 6;
    /** 論理位置が描画位置より先行してよい上限（タイル）。
     * 長押し移動の先行発行（残り0.3マスで次の一歩）と同じ約1.3マス。 */
    private static final float MOVE_LEAD_LIMIT = 1.3f;
    /** バッファ移動を実行した直後の待ち時間。攻撃などで論理位置が
     * 動かなかった場合に、バッファが1フレームごとに流れ出るのを防ぐ。 */
    private float bufferedMoveCooldown = 0f;
    /** 直近の tryMove() で停止すべき床ギミック（吸着・地雷・スイッチ・落とし穴・
     * 跳ね上げ・ワープ）が発動したか（Issue #373）。tryMove() 入口で必ず false にリセットする。 */
    private boolean lastTryMoveGimmickStop = false;
    /** 直前の tryMove() が鈍足（SLOW）のスキップターンで消費されたか（Issue #372）。 */
    private boolean lastTryMoveSlowSkipped = false;
    /** 直前の tryMove() でワープ床が発動したか（Issue #372）。 */
    private boolean lastTryMoveWarped = false;
    /** 敵を倒した直後の誤移動防止（2026-12-14、にゅーいち承認）。
     * 方向キーで攻撃して隣の敵を倒したとき、連打の勢いで同じ方向へ
     * 移動してしまう（罠や敵群への突入事故になる）ため、倒した直後の
     * 短い間だけ、同じ方向への移動入力を無効にする。攻撃入力自体
     * （倒したマスに別の敵が入ってきた場合）や別方向は通常通り。
     * 長押しの場合は無効期間が過ぎればそのまま移動が始まる
     * （押し直しは不要）。 */
    private static final float DEFEAT_MOVE_GUARD_TIME = 0.25f;
    private float defeatMoveGuardTimer = 0f;
    private int defeatMoveGuardDx = 0;
    private int defeatMoveGuardDy = 0;
    /** 最後に押された方向キー（複数方向が押されているときの優先方向）。 */
    private int lastDirectionKey = -1;
    /** 直前のゲームプレイ入力と、それが受理されたかどうか（__gameState 公開用）。
     * accepted は入力がゲームの変化を起こした場合に true、壁にぶつかるなど
     * 無視された場合に false。 */
    private String lastAction = "";
    private boolean lastActionAccepted = false;
    /** 直近の出来事（最大 10 件、古いものから捨てる。__gameState 公開用）。
     * ローカライズ文ではなく出来事のキー（"picked_up" など）を入れる。 */
    private List<String> recentEvents = new ArrayList<String>();
    /** 最近使ったアイテムの種類（新しい順、最大 5 件。L+R 切り替え用）。 */
    private java.util.List<Item.Kind> recentItems = new java.util.ArrayList<Item.Kind>();
    /** L+R 切り替えで現在指している recentItems の位置。 */
    private int recentIndex = -1;
    /** 右HUD「最近」表示用：拾得・使用・装備の履歴（新しい順、最大8件）。
     * 種類と動作キー（"picked"／"used"／"equipped"）を並行リストで保持し、
     * 表示時に現在の言語で整形する。 */
    private java.util.List<Item.Kind> recentActivityKinds = new java.util.ArrayList<Item.Kind>();
    private List<String> recentActivityActions = new ArrayList<String>();
    /** ボスとモンスターハウス（M5）。 */
    private boolean isBossFloor = false;
    /** ボス部屋（2026-12-13決定）：主人公が入室してボスが動き出したか。
     * 入室前は入口の外が安全な準備空間になるよう、ボスは動かない。 */
    boolean bossRoomActivated = false;
    /** ボス部屋入口の入室前警告（Issue #801）を今回の接近で表示済みか。
     * 入口から離れるとリセットされ、再接近でまた1回だけ表示する。 */
    boolean bossDoorWarned = false;
    /** 吸着床にハマっている段階（2026-12-13決定）。0=ハマっていない。
     * 1以上は次に抜けようとする回数（Floor.adhesiveEscapeChance）。
     * 移動だけが制限され、攻撃・アイテム使用はできる。 */
    int playerStuckStage = 0;
    /** 押しても動かなかったカートの再押し破壊判定（Issue #24）。 */
    private Floor.Cart blockedCartTarget = null;
    private int blockedCartDx = 0;
    private int blockedCartDy = 0;
    private int blockedCartTurn = -1;
    /** 進行中のカート突き飛ばしアニメーション一覧（Issue #249）。 */
    private final List<ProjectileAndCartLogic.CartPushAnim> activeCartAnims =
            new ArrayList<ProjectileAndCartLogic.CartPushAnim>();
    /** カート敵衝突・壁衝突の視覚エフェクト一覧（Issue #249）。 */
    private final List<CartImpactEffect> cartImpactEffects = new ArrayList<CartImpactEffect>();
    private final int[] cartHitBufX = new int[16];
    private final int[] cartHitBufY = new int[16];

    private static final class CartImpactEffect {
        final float x;
        final float y;
        final boolean enemyHit;
        final float duration;
        float timer;

        CartImpactEffect(float x, float y, boolean enemyHit, float duration) {
            this.x = x;
            this.y = y;
            this.enemyHit = enemyHit;
            this.duration = duration;
            this.timer = duration;
        }
    }
    /** 進行中の投擲アニメーション一覧（主人公・敵共通、Issue #284）。 */
    private final List<ProjectileAndCartLogic.ThrowAnim> activeThrowAnims =
            new ArrayList<ProjectileAndCartLogic.ThrowAnim>();
    /** 投擲の命中・壁衝突エフェクト一覧（Issue #284）。 */
    private final List<ThrowImpactEffect> throwImpactEffects = new ArrayList<ThrowImpactEffect>();
    private final int[] throwHitBufX = new int[16];
    private final int[] throwHitBufY = new int[16];

    private static final class ThrowImpactEffect {
        final float x;
        final float y;
        final boolean targetHit;
        final float duration;
        float timer;

        ThrowImpactEffect(float x, float y, boolean targetHit, float duration) {
            this.x = x;
            this.y = y;
            this.targetHit = targetHit;
            this.duration = duration;
            this.timer = duration;
        }
    }
    private boolean monsterHouseAnnounced = false;
    /** 施設の案内メッセージ（Q6・Q15：案内所とトイレのふるまい）。階ごとに1回だけ出す。 */
    /** 案内所の軽量な受付嬢NPC（Issue #559 第1弾）。 */
    final InfoDeskNpc infoDeskNpc = new InfoDeskNpc();
    private boolean toiletAnnounced = false;

    /** 音楽・タイトル画面・店内放送・演出（M6）。 */
    private MusicManager music = new MusicManager();
    /** 効果音（タスク25：壁ぶつかりの「ドン」）。BGM とは別系統。 */
    private SoundEffects sfx = new SoundEffects();
    /** ダッシュ中に壁ぶつかりの反応を出したかどうか（連打防止）。 */
    private boolean dashBumpShown = false;
    /** ダッシュ中に最後に進んだ方向（方向転換で dashBumpShown をリセットする）。 */
    private int dashLastDx = 0;
    private int dashLastDy = 0;
    boolean titleScreen = true;
    /** タイトル画面のメニュー項目数（ゲーム開始／図鑑・称号／操作説明／言語切り替え、Issue #150）。 */
    private static final int TITLE_MENU_COUNT = 4;
    /** タイトル画面のメニュー選択（0=ゲーム開始、1=図鑑・称号、2=操作説明、3=言語切り替え）。 */
    private int titleMenuIndex = 0;
    /** スプライト確認デバッグモード（デバッグメニューまたは F1 キーから開く）。 */
    boolean spriteDebug = false;
    /** __gameState の画面オーバーレイ表示（O で切替。スクリーンショットから
     * 状態を読めるようにするデバッグ表示。表示のみでゲームプレイに影響しない）。 */
    private boolean showStateOverlay = false;
    /** FPS 計測（2026-12-13、にゅーいち依頼）：描画が著しく重くなっていないか
     * テストプレイで確認できるよう、直近フレームの所要時間を保持する。
     * 通常画面には表示せず、デバッグメニューと __gameState でのみ公開する。 */
    private static final int FPS_WINDOW_FRAMES = 300;
    private final float[] frameTimes = new float[FPS_WINDOW_FRAMES];
    private int frameTimeIndex = 0;
    private int frameTimeCount = 0;
    /** 直近ウィンドウの平均 FPS（フレーム時間の平均の逆数）。 */
    private float fpsAvg = 0f;
    /** 直近ウィンドウの最低 FPS（最も遅いフレームの逆数。低下検知用）。 */
    private float fpsMin = 0f;
    /** 直近ウィンドウで最も遅いフレームの所要時間（ミリ秒）。 */
    private float frameMsMax = 0f;
    /** 操作説明のヘルプオーバーレイ表示（Tab で開閉。タスク45）。
     * 全操作のキーマッピングを表示する。ターンは消費しない。
     * 開いている間は閉じるキー（Tab／N／Esc）以外の入力を受け付けない。 */
    boolean showHelp = false;
    /** ヘルプ画面で現在表示中のセクション番号（0..4、Issue #241）。 */
    private int helpSection = MallOverlayRenderer.HELP_SECTION_GAMEPAD;
    private final Prop cartRenderProp = new Prop(0, 0, Sprites.Prop.CART);
    /** 階段確認ダイアログ（2026-12-14決定、シレン方式）：階段・
     * エスカレーターの上でAボタンを押すと開く。開いている間は
     * 選択・決定・キャンセル以外の入力を受け付けず、ターンは消費しない。 */
    boolean showStairsConfirm = false;
    /** ショップメニュー（自販機・食券機、Issue #149）。 */
    boolean showShopMenu = false;
    private ShopMenu.Kind activeShopKind = ShopMenu.Kind.VENDING;
    private int selectedShopItem = 0;
    /** NPC（カスタム屋・転売ヤー、1ラン内完結、Issue #151 / #198 / #200）。 */
    final DepositNpc depositNpcs = new DepositNpc();
    boolean showNpcMenu = false;
    DepositNpc.FloorNpc activeNpc = null;
    private final NpcDialog npcDialog = new NpcDialog();
    private int selectedNpcItem = 0;
    boolean showInfoDeskMenu = false;
    int infoDeskMenuIndex = 0;
    private static final int INFO_DESK_MENU_COUNT = 3;
    private final CustomShopSession customShop = new CustomShopSession();
    private final float[] customTouchBtnGeom = new float[4];
    /** 防具の組み合わせ効果（回復系）を1ターン最大1回に制限するための最終発動ターン（Issue #201 / #890）。 */
    private int lastArmorComboTurn = -1;
    /** 値引きシール等で直前に劣化した装備部位（0=武器, 1=防具, -1=なし。連続直撃緩和用、Issue #222）。 */
    private int lastStickerSlot = -1;
    /** 図鑑基盤＋称号（3段階登録・達成率称号・小さなバフ、Issue #150）。 */
    final Encyclopedia encyclopedia = new Encyclopedia();
    /** 称号解放差分検出用の再利用バッファ（非ネスト呼び出し前提、Issue #616）。 */
    private boolean[] titleSnapshotBuf;
    /** 1挑戦の戦績・初達成記録とアイテム永続初入手記録（Issue #289）。 */
    final RunRecord runRecord = new RunRecord();
    /** ゲームオーバー画面の経過秒数（フェードイン・プロンプト演出用、Issue #289）。 */
    static final float GAME_OVER_HOLD_SECONDS = 1.2f;
    static final float GAME_OVER_INPUT_LOCK_SECONDS = 0.5f;
    float gameOverElapsed = 0f;
    float gameOverOverlayElapsed = 0f;
    boolean gameOverOverlayShown = false;
    GameOverCause gameOverCause = GameOverCause.UNKNOWN;
    String gameOverSourceName = "";
    int gameOverDamage = 0;
    /** 最小限のストーリー表示・既読管理（Issue #169）。 */
    final StoryManager storyManager = new StoryManager();
    /** このラン開始時に確定した称号（ラン途中の切り替えで最大HPが増減しないようにする）。 */
    Encyclopedia.Title runTitle = Encyclopedia.Title.NONE;
    boolean showEncyclopedia = false;
    private int encyclopediaTab = 0;
    private int encyclopediaCursor = 0;
    /** 設定画面（Xメニュー「設定」タブ、Issue #240 / #326）。 */
    boolean showSettings = false;
    private int selectedSetting = 0;
    /** Startボタン専用のポーズ画面状態（Issue #326）。 */
    boolean showPauseMenu = false;
    private int pauseMenuIndex = MallOverlayRenderer.PAUSE_ROW_RESUME;
    boolean pauseConfirmQuit = false;
    private int pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
    String pauseNotice = null;
    private float runPlayTimeSeconds = 0f;
    private boolean hasSuspendSave = false;
    /** ゲームパッドのボタンレイアウト設定（既定 Nintendo、Issue #240）。 */
    private GamepadSettings.Layout gamepadLayout = GamepadSettings.Layout.NINTENDO;
    /** 階段確認の選択（0=はい、1=いいえ）。開くたびに「はい」に戻す。 */
    private int stairsConfirmIndex = 0;
    /** デバッグメニュー（隠しコマンド：コナミコマンドで開く。テスト用）。
     * Q30(b)：G キー単独やタイトルメニューからは開けない。 */
    boolean debugMenu = false;
    /** コナミコマンドの入力種別（konamiInput の戻り値）。 */
    private static final int KONAMI_UP = 0;
    private static final int KONAMI_DOWN = 1;
    private static final int KONAMI_LEFT = 2;
    private static final int KONAMI_RIGHT = 3;
    private static final int KONAMI_B = 4;
    private static final int KONAMI_A = 5;
    /** コナミコマンド（上上下下左右左右BA）の並び。キーボードの矢印キー＋B＋Aと、
     * ゲームパッドの十字キー＋Bボタン＋Aボタンは同じ入力として判定する
     * （十字キーは libGDX では矢印キーと同じキーコードになる）。 */
    private static final int[] KONAMI_SEQUENCE = {
            KONAMI_UP, KONAMI_UP, KONAMI_DOWN, KONAMI_DOWN,
            KONAMI_LEFT, KONAMI_RIGHT, KONAMI_LEFT, KONAMI_RIGHT,
            KONAMI_B, KONAMI_A};
    /** コナミコマンドの進行位置（次に期待する入力の位置）。 */
    private int konamiIndex = 0;
    /** デバッグメニューで現在選んでいる行。 */
    int debugMenuIndex = 0;
    /** 巨大ボスの部位色分けマーカー表示（デバッグ切替・セッション内のみ保持、デフォルト OFF。Issue #775）。 */
    boolean showGiantPartMarkers = false;
    /** デバッグメニューで指定中の階数（Enter でその階へ移動する）。 */
    int debugFloorValue = 1;
    /** デバッグメニューで指定中のアイテム種類（Item.Kind.values() の位置）。 */
    int debugItemIndex = 0;
    /** デバッグメニューで指定中の HP（Enter で適用する）。 */
    int debugHpValue = PLAYER_BASE_MAX_HP;
    /** デバッグメニューで指定中のレベル（Enter で適用するまでは反映しない）。 */
    int debugLevelValue = 1;
    /** デバッグメニューで指定中の攻撃力（Enter で適用する）。 */
    int debugAttackValue = PLAYER_ATTACK;
    /** デバッグメニューで指定中の防御力（Enter で適用する）。 */
    int debugDefenseValue = PLAYER_DEFENSE;
    /** デバッグメニュー数値行の長押しリピート開始までの初回ディレイ（秒、Issue #772）。 */
    static final float DEBUG_HOLD_INITIAL_DELAY = HOLD_WAIT_INITIAL_DELAY;
    /** デバッグメニュー数値行の長押しリピート間隔（秒、Issue #772）。 */
    static final float DEBUG_HOLD_REPEAT_INTERVAL = 0.08f;
    /** デバッグメニュー数値行のリピート効果音の間引き間隔（回数、Issue #772）。 */
    static final int DEBUG_HOLD_SFX_INTERVAL = 3;
    /** デバッグメニュー数値行の長押し状態（Issue #772）。 */
    int debugHoldDir = 0;
    float debugHoldTimer = 0f;
    float debugHoldRepeatElapsed = 0f;
    boolean debugHoldRepeating = false;
    int debugHoldRepeatTicks = 0;
    int debugHoldSfxPlayedCount = 0;
    /** デバッグメニューで指定中の図鑑詳細度（0=未発見, 1=目撃, 2=撃破, 3=コンプ、Issue #292）。 */
    private int debugEncyclopediaStage = 0;
    /** デバッグメニューで選択中のストーリー閲覧開始場面インデックス（Issue #323）。 */
    private int debugStoryIndex = 0;
    /** デバッグメニューから開いたストーリー一気通貫閲覧の終了後にデバッグメニューへ戻すか（Issue #323）。 */
    boolean returnToDebugMenuAfterStoryBrowse = false;
    /** 攻撃力・防御力のデバッグ用上書き（null なら基本値＋装備で計算する）。
     * DebugActions（デバッグメニューと window.__gameDebug の共通コア）が設定する。 */
    Integer debugAttackOverride = null;
    Integer debugDefenseOverride = null;
    /** デバッグ操作の共通コア（デバッグメニューと window.__gameDebug で共用）。 */
    private final DebugActions debugActions = new DebugActions(this);
    /** デバッグモードで表示中のキャラクター種別（0=主人公、1〜=敵の種類順）。 */
    private int debugKindIndex = 0;
    /** 主人公スプライト確認のアクション一覧（null=歩行8方向配置）。 */
    static final String[] HERO_DEBUG_ACTIONS = {null, "drink", "eat", "trap"};
    /** デバッグモードで表示中のアクション種別（0=歩行、1〜=HERO_DEBUG_ACTIONS）。 */
    private int debugActionIndex = 0;
    /** デバッグモードのアニメーション用タイマー（歩行・アクションの再生に使う）。 */
    private float debugTime = 0f;
    // 20ターンごとの定型フレーバー放送・常時放送欄は廃止（Issue #176）。
    /** モンスターハウスに入ったあとボス曲を流しているかどうか。 */
    private boolean monsterHouseMusic = false;
    /** 演出用パーティクル（きらめき・撃破時の破片・霧）。 */
    private static class Particle {
        float x, y, vx, vy, life, maxLife, size;
        float r, g, b;
        /** 描画時の不透明度の上限（霧は薄くする）。 */
        float alpha = 1f;
        /** テクスチャ付きパーティクル（霧）。null なら円で描く。 */
        TextureRegion tex = null;
        /** テクスチャの描画幅（ピクセル）。 */
        float texW = 0f;
    }

    /** 装飾用の小物（2.5D）。床タイルに置くだけで、移動を妨げない。 */
    private static class Prop {
        int x, y;
        Sprites.Prop kind;

        Prop(int x, int y, Sprites.Prop kind) {
            this.x = x;
            this.y = y;
            this.kind = kind;
        }
    }
    /** 3/4見下ろし描画のソート対象1単位（2026-11-28：床先描き＋足元Yソート）。
     * 描く絵そのものは持たず、既存の drawWall／drawTerrain／drawProp／
     * drawItem／drawCharacter／drawPlayer を呼ぶための軽量な記述子。
     * kind はソートの副キー1（種別ランク）でもある。
     * AlwaysFront層はなし：現状のアセットには屋根の張り出し・樹冠のような
     * 「常にキャラの上に描くべきもの」がなく、壁のはみ出しは壁自身の
     * スプライトに含まれるため。必要になれば別パスで追加する。 */
    static class Renderable {
        static final int KIND_ITEM = 0;
        static final int KIND_WALL = 1;
        static final int KIND_TERRAIN = 2;
        static final int KIND_SPANNING_SPRITE = 3;
        static final int KIND_ENEMY = 4;
        static final int KIND_PLAYER = 5;
        static final int KIND_NPC = 6;
        static final int KIND_CART = 7;
        static final int KIND_RECEPTIONIST = 8;

        int kind;
        /** 足元の画面座標（ワールド座標、y-up。北ほど大きい）。ソートキー。 */
        float footX, footY;
        /** アンカーとなるタイル（壁・家具・小物・アイテム用）。 */
        int x, y;
        /** 決定的なタイブレーク用ID（タイルは y*10000+x、敵は敵一覧の添字、プレイヤーは0）。 */
        int id;
        /** 壁・家具の明るさ（1=通常、未入室の部屋では暗くなる）。 */
        float shade = 1f;
        Enemy enemy;
        Item item;
        Prop prop;
        DepositNpc.FloorNpc npc;
        Floor.Cart cart;
        Floor.SpanningSprite spanningSprite;
    }

    /** 足元Yソート用コンパレータ（1インスタンスを使い回す）。
     * footYの降順（北＝奥から先に描く）。同値は種別ランクの昇順
     * （同じ足元Yではキャラが壁・家具より後に＝手前に描かれる）、
     * 次にfootXの昇順（西から描く）、最後にIDの昇順で決定的にする。 */
    static final Comparator<Renderable> RENDERABLE_ORDER =
            new Comparator<Renderable>() {
                @Override
                public int compare(Renderable a, Renderable b) {
                    int c = Float.compare(b.footY, a.footY);
                    if (c != 0) {
                        return c;
                    }
                    c = a.kind - b.kind;
                    if (c != 0) {
                        return c;
                    }
                    c = Float.compare(a.footX, b.footX);
                    if (c != 0) {
                        return c;
                    }
                    return a.id - b.id;
                }
            };

    /** 毎フレームの描画対象リスト（フィールドで使い回し、clear() する）。 */
    final ArrayList<Renderable> renderables = new ArrayList<Renderable>();
    /** sortRenderables() 用の再利用ソートバッファ（Collections.sort の毎フレーム配列確保を避ける。Issue #621）。 */
    Renderable[] renderableSortBuf = new Renderable[512];
    /** Renderable の再利用プール（毎フレームの new を抑える）。 */
    private final ArrayList<Renderable> renderablePool = new ArrayList<Renderable>();
    private int renderablePoolUsed = 0;

    /**
     * renderables を {@link #RENDERABLE_ORDER} で安定ソートする（Issue #621）。
     * libGDX の {@link com.badlogic.gdx.utils.Sort} と再利用配列を使い、定常フレームのアロケーションを抑える。
     */
    void sortRenderables() {
        int n = renderables.size();
        if (n <= 1) {
            return;
        }
        if (renderableSortBuf.length < n) {
            int nextCap = renderableSortBuf.length;
            while (nextCap < n) {
                nextCap *= 2;
            }
            renderableSortBuf = new Renderable[nextCap];
        }
        for (int i = 0; i < n; i++) {
            renderableSortBuf[i] = renderables.get(i);
        }
        com.badlogic.gdx.utils.Sort.instance().sort(renderableSortBuf, RENDERABLE_ORDER, 0, n);
        for (int i = 0; i < n; i++) {
            renderables.set(i, renderableSortBuf[i]);
            renderableSortBuf[i] = null;
        }
    }

    /** プールから Renderable を1つ借りる（なければ作ってプールに足す）。 */
    private Renderable obtainRenderable() {
        Renderable r;
        if (renderablePoolUsed < renderablePool.size()) {
            r = renderablePool.get(renderablePoolUsed);
        } else {
            r = new Renderable();
            renderablePool.add(r);
        }
        renderablePoolUsed++;
        r.enemy = null;
        r.item = null;
        r.prop = null;
        r.npc = null;
        r.cart = null;
        r.spanningSprite = null;
        r.shade = 1f;
        return r;
    }

    private List<Prop> props = new ArrayList<Prop>();
    private List<Particle> particles = new ArrayList<Particle>();
    /** 固定容量プール＋戦闘代表演出システム（Issue #450 第1段階）。 */
    final CombatEffectSystem combatEffects = new CombatEffectSystem();
    /** 演出軽減モード（画面揺れ・強フラッシュ抑制、Issue #450）。 */
    boolean reducedEffects = false;
    /** アイテム拾得時の演出（Issue #104）。主人公の描画到着まで床に留まり、
     * 到達した瞬間に頭上へ浮き上がりながらフェードアウトする。 */
    private static class PickupEffect {
        Item.Kind kind;
        int tileX;
        int tileY;
        float waitElapsed;
        boolean collecting;
        float animElapsed;
    }
    private static final float PICKUP_TRIGGER_DIST = 0.35f;
    private static final float PICKUP_MAX_WAIT = 0.25f;
    private static final float PICKUP_ANIM_DURATION = 0.30f;
    private final List<PickupEffect> pickupEffects = new ArrayList<PickupEffect>();
    /** 地雷爆発の3x3範囲フラッシュ演出（Issue #160）。 */
    private final MineExplosionEffect mineExplosions = new MineExplosionEffect();
    /** 攻撃・被弾時の画面フラッシュ（0 になると消える）。 */
    private float flashTimer = 0f;
    private float flashR, flashG, flashB;
    /** 攻撃したタイルのフラッシュ。 */
    private float attackFlashTimer = 0f;
    private int attackFlashX, attackFlashY;
    /** 霧の発生間隔を測るタイマー（上層の雰囲気用）。 */
    private float fogTimer = 0f;

    public MallScreen(DopamineMallGame game) {
        this.game = game;
    }

    @Override
    public void show() {
        camera = new OrthographicCamera();
        viewport = new FitViewport(VIEW_W, VIEW_H, camera);
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        overlayRenderer = new MallOverlayRenderer(camera, batch, shapes, layout);
        hudRenderer = new MallHudRenderer(camera, batch, shapes, layout);
        debugRenderer = new MallDebugRenderer(camera, batch, shapes, layout);
        // 言語設定を読み込み、現在の言語に合わせたフォントを用意する。
        Localization.init();
        Fonts.load();
        font = Fonts.font;
        hudFont = Fonts.hudFont;
        sprites = new Sprites();
        loadFloor();
        music.load();
        sfx.load();
        loadUserPreferences();
        encyclopedia.loadFromPreferences();
        runRecord.loadFromPreferences();
        storyManager.loadFromPreferences();
        runTitle = encyclopedia.selectedTitle();
        playerHp = playerMaxHp();
        // タイトル画面は無音（2026-12-16決定）。開始時に下層BGMが鳴り出す。
        buildVersion = loadBuildVersion();
        Gdx.input.setInputProcessor(this);
        // デバッグ操作の共通コアを登録する（window.__gameDebug の入り口が呼ぶ）。
        DopamineMallGame.setDebugActions(debugActions);
        // Fire TV リモコンの Back ボタンを OS に取られずアプリで受け取る。
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        // Web（HTML5）では矢印キーやスペースがブラウザに取られてページが
        // スクロールするため、ゲームで使うキーをブラウザに渡さない。
        // Tab もブラウザのフォーカス移動に取られるため、同じくキャッチする
        // （2026-12-08 キーボード配置変更：ヘルプが Tab キーになったため）。
        if (Gdx.app.getType() == Application.ApplicationType.WebGL) {
            Gdx.input.setCatchKey(Input.Keys.LEFT, true);
            Gdx.input.setCatchKey(Input.Keys.RIGHT, true);
            Gdx.input.setCatchKey(Input.Keys.UP, true);
            Gdx.input.setCatchKey(Input.Keys.DOWN, true);
            Gdx.input.setCatchKey(Input.Keys.SPACE, true);
            Gdx.input.setCatchKey(Input.Keys.TAB, true);
        }
    }

    /** 新しい階のフロアを生成してプレイヤーと敵・アイテムを配置する。 */
    private void loadFloor() {
        loadFloorWithSeed(null);
    }

    /** シードを指定してフロアを作り直す（null ならこの周回のシード）。
     * デバッグ操作（DebugActions）から使うためパッケージ可視。 */
    void loadFloorWithSeed(Long seed) {
        long floorSeed = seed == null ? FloorGenerator.floorSeed(masterSeed, floorNumber)
                : seed.longValue();
        floor = FloorGenerator.generate(floorNumber, floorSeed);
        playerX = floor.startX;
        playerY = floor.startY;
        snapPlayerRenderPosition();
        playerFacing = 0;
        walkAnimTime = 0f;
        moveDist = 0f;
        // 階が変わったら連打の溜めは持ち越さない（Issue #15）。
        bufferedMoves.clear();
        // 落とし穴・跳ね上げ床等で enemyTurn() を通らず階移動した際に
        // 直前の歩行種別（TURN_ACTION_WALK）を次フロアへ持ち越さない（Issue #421）。
        resetPendingTurnAction();
        pickupEffects.clear();
        mineExplosions.clear();
        particles.clear();
        combatEffects.clear();
        bufferedMoveCooldown = 0f;
        showStairsConfirm = false;
        showShopMenu = false;
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        customShop.reset();
        npcDialog.clearDone();
        showEncyclopedia = false;
        showLog = false;
        showSkills = false;
        showSettings = false;
        showPauseMenu = false;
        pauseConfirmQuit = false;
        pauseNotice = null;
        defeatMoveGuardTimer = 0f;
        attackLungeTimer = 0f;
        waitHopTimer = 0f;
        slashTimer = 0f;
        flashTimer = 0f;
        attackFlashTimer = 0f;
        combatEffects.clear();
        heroAction = null;
        heroActionTimer = 0f;
        enemies = FloorGenerator.spawnEnemies(floor, floorNumber);
        turnsOnFloor = 0;
        items = FloorGenerator.spawnItems(floor, floorNumber, enemies);
        spawnProps();
        isBossFloor = Enemy.isBossFloor(floorNumber);
        spawnDepositNpcs();
        infoDeskNpc.spawnForFloor(floor);
        preloadFloorSprites();
        bossRoomActivated = false;
        bossDoorWarned = false;
        // 扉の状態は戦況から導出する（Issue #800 / #801）。生成直後は
        // 奥の扉だけ施錠され、入口は開いている。
        syncBossDoors();
        playerStuckStage = 0;
        blockedCartTarget = null;
        blockedCartTurn = -1;
        activeCartAnims.clear();
        cartImpactEffects.clear();
        activeThrowAnims.clear();
        throwImpactEffects.clear();
        monsterHouseAnnounced = false;
        toiletAnnounced = false;
        currentFacility = facilityAt(playerX, playerY);
        announcedRoomIds.clear();
        if (floor.inBounds(playerX, playerY) && floor.roomId[playerX][playerY] >= 0) {
            announcedRoomIds.add(floor.roomId[playerX][playerY]);
        }
        monsterHouseMusic = false;
        // 前の階の下部バナーが残らないようにする（ログ履歴自体はフロアを跨いで保持。Issue #177）。
        quickActionSelector.reset();
        clearBannerMessage();
        updateVisibility();
        // フロアイベント告知（セール等）は色変え重要メッセージとして下部2行＋ログへ流す（Issue #176）。
        if (!titleScreen && floor.event == FloorEvent.SALE) {
            setImportantMessage(Localization.t("announce.event_sale", floorNumber));
        } else if (!titleScreen && floor.event == FloorEvent.BLACKOUT) {
            setImportantMessage(Localization.t("announce.event_blackout", floorNumber));
        }
        // 2階以降はフロアアップのきらめきを散らす。
        if (floorNumber > 1) {
            spawnSparkles();
        }
        if (!titleScreen) {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().onFloorEntered(floorNumber, dopamine);
            if (floorNumber >= TitleStats.INFINITE_MIN_FLOOR) {
                encyclopedia.titleStats().recordInfiniteDistance(floorNumber);
            }
            syncAndSaveTitleProgress(titlesBefore);
            updateMusic();
            showFloorBanner();
        }
    }

    /** フロア移動時の中央オーバーレイを表示する（Issue #147）。 */
    private void showFloorBanner() {
        if (floor == null) {
            return;
        }
        String title = floorNumber + "F";
        String subtitle = floor.type.label();
        if (isBossFloor) {
            subtitle += " / " + Localization.t("hud.boss_floor");
        } else if (floor.event != null && floor.event != FloorEvent.NONE) {
            subtitle += " / " + floor.event.label();
        }
        notificationBanner.showCenter(title, subtitle);
    }

    /** フロア開始時に出現する敵・アイテム・小物・ギミックのテクスチャを先読みする（Issue #87）。
     * 初回描画時の同期 PNG デコードによるフレーム落ち（ヒッチ）を防ぐ。 */
    private void preloadFloorSprites() {
        if (sprites == null || floor == null) {
            return;
        }
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            sprites.preloadEnemy(e.kind, e.isBoss);
        }
        for (int i = 0; i < items.size(); i++) {
            sprites.itemTexture(items.get(i).kind);
        }
        for (int i = 0; i < props.size(); i++) {
            sprites.propTexture(props.get(i).kind);
        }
        if (!floor.carts.isEmpty()) {
            sprites.propTexture(Sprites.Prop.CART);
        }
        if (!depositNpcs.floorNpcs().isEmpty() || infoDeskNpc.isPresent()) {
            sprites.preloadEnemy(Enemy.Kind.CHARISMATIC_CLERK, false);
            sprites.preloadEnemy(Enemy.Kind.MEDDLESOME_CLERK, false);
        }
        for (int i = 0; i < floor.gimmicks.size(); i++) {
            Floor.Gimmick g = floor.gimmicks.get(i);
            if (g.active && g.kind != Floor.GimmickKind.SWITCH) {
                sprites.gimmickTexture(g.kind);
            }
        }
    }

    /** 装飾用の小物をフロアの空いている床タイルに数個配置する（移動を妨げない）。 */
    private void spawnProps() {
        props = new ArrayList<Prop>();
        // カートの絵は押せるショッピングカート用に使うため、
        // 装飾小物には入れない（2026-12-15決定）。
        Sprites.Prop[] lowerKinds = {Sprites.Prop.VENDING,
                Sprites.Prop.BENCH, Sprites.Prop.PLANT, Sprites.Prop.SIGN,
                Sprites.Prop.TRASH};
        Sprites.Prop[] upperKinds = {Sprites.Prop.LANTERN, Sprites.Prop.LAMP,
                Sprites.Prop.PLANT, Sprites.Prop.COINS, Sprites.Prop.SIGN};
        Sprites.Prop[] kinds = floorNumber <= 50 ? lowerKinds : upperKinds;
        // 装飾小物もフロアのシードから決める（同じ階に入り直すと配置も同じになる）。
        Random random = new Random(floor.seed + 3);
        int count = 6 + (int) (random.nextDouble() * 5);
        int tries = 0;
        while (props.size() < count && tries < 200) {
            tries++;
            int x = 1 + (int) (random.nextDouble() * (floor.w - 2));
            int y = 1 + (int) (random.nextDouble() * (floor.h - 2));
            if (floor.tiles[x][y] != Floor.Tile.FLOOR || floor.isBlockedByObject(x, y)) {
                continue;
            }
            if (Math.abs(x - floor.startX) + Math.abs(y - floor.startY) <= 2) {
                continue;
            }
            if (x == floor.escX && y == floor.escY) {
                continue;
            }
            if (x == floor.stairX && y == floor.stairY) {
                continue;
            }
            if (enemyAt(x, y) != null || itemAt(x, y) != null || propAt(x, y) != null) {
                continue;
            }
            // 装飾小物はボス部屋の中・奥の小部屋・ボス部屋ドアやギミックの上には置かない（Issue #888）。
            if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                    || floor.isBossDoor(x, y)
                    || floor.gimmickAt(x, y) != null
                    || floor.cartAt(x, y) != null) {
                continue;
            }
            if (LowerMallStyle.isLowerTier(floorNumber)) {
                // 下層（Issue #454）：入口付近・通路中央を避け、場所の意味に合わせた小物を配置
                if (!LowerMallStyle.isSuitableLowerPropTile(floor, x, y, tries < 140)) {
                    continue;
                }
                int roll = (int) (random.nextDouble() * 100);
                props.add(new Prop(x, y, LowerMallStyle.chooseLowerPropKind(floor, x, y, roll)));
            } else {
                int roll = (int) (random.nextDouble() * kinds.length);
                props.add(new Prop(x, y, LowerMallStyle.chooseUpperPropKind(floor, x, y, kinds, roll)));
            }
        }
        // ショップPhase1（Issue #149）：フードコート部屋には食券機（VENDING表現）を1台配置し、
        // 下層（1〜50F）でも自販機が最低1台は見つかるようにする。
        if (floor.facilities != null) {
            for (FacilityPlacement fp : floor.facilities) {
                if (fp.kind == Facility.FOOD_COURT) {
                    placeShopPropInRoom(fp);
                }
            }
        }
        if (floorNumber <= 50 && !props.isEmpty()) {
            boolean hasVending = false;
            for (Prop p : props) {
                if (p.kind == Sprites.Prop.VENDING) {
                    hasVending = true;
                    break;
                }
            }
            if (!hasVending) {
                Prop first = props.get(0);
                props.set(0, new Prop(first.x, first.y, Sprites.Prop.VENDING));
            }
        }
    }

    /** フードコート施設内の空き床タイルに食券機（自販機スプライト）を1台配置する（Issue #149）。 */
    private void placeShopPropInRoom(FacilityPlacement fp) {
        for (int y = fp.y0; y <= fp.y1; y++) {
            for (int x = fp.x0; x <= fp.x1; x++) {
                if (floor.tiles[x][y] == Floor.Tile.FLOOR
                        && !floor.isBlockedByObject(x, y)
                        && (x != floor.startX || y != floor.startY)
                        && (x != floor.escX || y != floor.escY)
                        && (x != floor.stairX || y != floor.stairY)
                        && enemyAt(x, y) == null && itemAt(x, y) == null
                        && propAt(x, y) == null && floor.gimmickAt(x, y) == null
                        && floor.cartAt(x, y) == null) {
                    props.add(new Prop(x, y, Sprites.Prop.VENDING));
                    return;
                }
            }
        }
    }

    boolean hasPropAt(int x, int y) {
        return propAt(x, y) != null;
    }

    /** 指定したタイルにある装飾小物を返す。なければ null。 */
    private Prop propAt(int x, int y) {
        for (int i = 0; i < props.size(); i++) {
            Prop p = props.get(i);
            if (p.x == x && p.y == y) {
                return p;
            }
        }
        return null;
    }

    /** 状況に応じた BGM を選ぶ（ボスフロア／モンスターハウスはボス曲）。 */
    private void updateMusic() {
        if (titleScreen) {
            // タイトル画面は無音。戻ってきたときは再生中のBGMを止める。
            music.stop();
            return;
        }
        boolean hasBossRoom = floor != null && floor.hasBossRoom;
        if (shouldPlayBossMusic(isBossFloor, bossAlive(), hasBossRoom, bossRoomActivated)) {
            music.playBoss();
            return;
        }
        if (monsterHouseMusic) {
            music.playBoss();
            return;
        }
        switch (floorMusicTrack(floorNumber)) {
            case LOWER:
                music.playLower();
                break;
            case MIDDLE:
                music.playMiddle();
                break;
            case DUNGEON:
            default:
                music.playDungeon();
                break;
        }
    }

    /** フロアBGMの種類（単体テスト用の純粋ヘルパー）。 */
    enum FloorMusicTrack {
        LOWER, MIDDLE, DUNGEON
    }

    /** フロア番号から通常フロアBGMを選ぶ。下層1〜50F、中層51〜80F、
     * 上層81F〜は上層BGM未決定のため従来の dungeon.ogg をフォールバックにする。 */
    static FloorMusicTrack floorMusicTrack(int floorNumber) {
        if (floorNumber <= 50) {
            return FloorMusicTrack.LOWER;
        }
        if (floorNumber <= 80) {
            return FloorMusicTrack.MIDDLE;
        }
        return FloorMusicTrack.DUNGEON;
    }

    /** ボス戦 BGM を再生すべきか判定する（Issue #753、単体テスト用の純粋ヘルパー）。
     * ボス部屋があるフロアでは入室（bossRoomActivated=true）後のみボス BGM にし、
     * ボス部屋が彫れなかったフロア（hasBossRoom=false）は従来どおり入場時点でボス BGM にする。 */
    static boolean shouldPlayBossMusic(boolean isBossFloor, boolean bossAlive,
                                       boolean hasBossRoom, boolean bossRoomActivated) {
        return isBossFloor && bossAlive && (!hasBossRoom || bossRoomActivated);
    }

    /** ボスがまだ生きているかどうか。 */
    private boolean bossAlive() {
        return hasAliveBoss(enemies);
    }

    /** 敵一覧に生存中のボスが残っているか（Issue #487、単体テスト用の純粋ヘルパー）。 */
    static boolean hasAliveBoss(List<Enemy> enemies) {
        if (enemies == null) {
            return false;
        }
        for (Enemy e : enemies) {
            if (e != null && e.isBoss && e.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** ボス未撃破により次階への出口（エスカレーター／跳ね上げ床）が封鎖されているか（Issue #487）。 */
    private boolean isExitLockedByBoss() {
        return isExitLockedByBoss(isBossFloor, enemies);
    }

    /** ボス未撃破による出口封鎖判定（Issue #487、単体テスト用の純粋ヘルパー）。 */
    static boolean isExitLockedByBoss(boolean isBossFloor, List<Enemy> enemies) {
        return isBossFloor && hasAliveBoss(enemies);
    }

    /** モンスターハウスの中にまだ敵がいるかどうか。 */
    private boolean monsterHouseHasEnemies() {
        return monsterHouseHasEnemies(floor, enemies);
    }

    /** モンスターハウス領域内に敵が残っているか判定する（単体テスト用の純粋ヘルパー）。 */
    static boolean monsterHouseHasEnemies(Floor floor, List<Enemy> enemies) {
        if (!floor.hasMonsterHouse) {
            return false;
        }
        for (Enemy e : enemies) {
            if (e.x + e.tileWidth() - 1 >= floor.mhX0 && e.x <= floor.mhX1
                    && e.y + e.tileHeight() - 1 >= floor.mhY0
                    && e.y <= floor.mhY1) {
                return true;
            }
        }
        return false;
    }

    /** レベル L に到達するのに必要な累計経験値（8×L²）。 */
    static int expForLevel(int level) {
        return GameRules.expForLevel(level);
    }

    /** 現在のレベルでの最大HP（50＋3×(レベル−1)）。 */
    int playerMaxHp() {
        return GameRules.playerMaxHp(playerLevel) + runTitle.bonusMaxHp;
    }

    /** ドーパミン100%超えの補正率（%）。 */
    private int dopamineBoostPercent() {
        return GameRules.dopamineBoostPercent(dopamine);
    }

    /** ドーパミンを加算する（0〜最大値に収める）。低下警告の状態も更新する。 */
    private void addDopamine(float amount) {
        dopamine = GameRules.clampDopamine(dopamine, amount);
        // 回復したら、現在の段階より上の警告はリセットして再び出せるようにする。
        dopamineLowWarnedStage = Math.min(dopamineLowWarnedStage,
                dopamineWarningStage());
        if (!titleScreen) {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().onDopamineChanged(floorNumber, dopamine);
            syncAndSaveTitleProgress(titlesBefore);
        }
    }

    /** 現在のドーパミン量に対応する低下警告の段階（0〜3）。 */
    private int dopamineWarningStage() {
        return GameRules.dopamineWarningStage(dopamine);
    }

    /** プレイヤーの攻撃力（表示・デバッグ用に整数へ丸めた値）。 */
    private int playerAttack() {
        return (int) Math.round(playerAttackEffective());
    }

    /** ドーパミン補正込みの攻撃力（小数）。 */
    private float playerAttackEffective() {
        return GameRules.playerAttackEffective(
                PLAYER_ATTACK, playerLevel, equippedWeapon, dopamine, debugAttackOverride);
    }

    /** プレイヤーの防御力（表示・デバッグ用の整数値）。 */
    private int playerDefense() {
        return (int) Math.round(playerDefenseEffective());
    }

    /** ドーパミン補正込みの防御力（小数、最低0）。 */
    private float playerDefenseEffective() {
        return GameRules.playerDefenseEffective(
                PLAYER_DEFENSE, playerLevel, equippedArmor, dopamine, debugDefenseOverride);
    }

    /** 指定したタイルにあるアイテムを返す。なければ null。 */
    Item itemAt(int x, int y) {
        return GimmickLogic.itemAt(items, x, y);
    }

    /** 指定したタイルにいる敵を返す。いなければ null。
     * 巨大ボス（2026-12-13決定）は2×2のどのマスでもその敵を返す。 */
    private Enemy enemyAt(int x, int y) {
        return GimmickLogic.enemyAt(enemies, x, y);
    }

    /** 敵の体のどれかのマスが探索済みか（表示判定用）。 */
    private boolean enemyVisible(Enemy e) {
        for (int dy = 0; dy < e.tileHeight(); dy++) {
            for (int dx = 0; dx < e.tileWidth(); dx++) {
                if (floor.inBounds(e.x + dx, e.y + dy)
                        && floor.visited[e.x + dx][e.y + dy]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 敵の体の下にあるギミック一覧（巨大ボスは複数マス分）。 */
    private List<Floor.Gimmick> gimmicksUnder(Enemy e) {
        return GimmickLogic.gimmicksUnder(floor, e);
    }

    /** 敵の体のどれかのマスが滑る床か（清掃員は滑らない）。 */
    private boolean enemyOnSlippery(Enemy e) {
        return GimmickLogic.enemyOnSlippery(floor, e);
    }

    /**
     * デバッグ用：任意のステータスの敵をプレイヤーの隣に1体出現させる。
     * 戦闘システムの検討（手順1）で、任意のステータスの敵と戦えるようにする。
     * プレイヤーの周囲8タイルのうち、歩行可で敵のいない最初のタイルに置く。
     * 空きがなければ false を返す。
     */
    boolean spawnDebugEnemy(Enemy.Kind kind, int hp, int attack, int defense) {
        // 巨大ボス（2×2）は体全体が収まるアンカーを探す。
        for (int ay = playerY - kind.tileHeight(); ay <= playerY + 1; ay++) {
            for (int ax = playerX - kind.tileWidth(); ax <= playerX + 1; ax++) {
                Enemy probe = new Enemy(kind, ax, ay, hp, attack, defense);
                if (probe.distanceTo(playerX, playerY) != 1) {
                    continue;
                }
                boolean ok = true;
                for (int dy = 0; dy < kind.tileHeight() && ok; dy++) {
                    for (int dx = 0; dx < kind.tileWidth() && ok; dx++) {
                        if (!floor.isWalkable(ax + dx, ay + dy)
                                || enemyAt(ax + dx, ay + dy) != null
                                || floor.cartAt(ax + dx, ay + dy) != null) {
                            ok = false;
                        }
                    }
                }
                if (ok) {
                    enemies.add(probe);
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * プレイヤーから歩いて SIGHT マス以内の場所を「行った場所」として記録する。
     * 隣接する壁や障害物も見えるようにする。
     *
     * ただし、まだ入ったことのない部屋の中は記録しない（2026-12-13決定：
     * 未入室の部屋は暗くして中身が分からないようにする。モンスターハウス
     * などのドキドキのため）。視界のBFSは未入室の部屋へ入らず、ドアの
     * タイル（廊下側）までで止まる。部屋に足を踏み入れたら、その部屋
     * 全体を記録して明るくする。
     */
    private void updateVisibility() {
        int playerRoom = floor.roomId[playerX][playerY];
        if (playerRoom >= 0 && !floor.roomEntered[playerRoom]) {
            floor.roomEntered[playerRoom] = true;
            for (int x = 0; x < floor.w; x++) {
                for (int y = 0; y < floor.h; y++) {
                    if (floor.roomId[x][y] == playerRoom) {
                        floor.markVisited(x, y);
                    }
                }
            }
        }
        sightStamp = updateSightVisited(
                floor, playerX, playerY,
                sightVisitedStamp, sightStamp,
                sightQueueX, sightQueueY, sightQueueDist);
        // 図鑑①目撃登録（視界内に入った敵を全階層共通で永続記録、Issue #150）。
        if (enemies != null && !enemies.isEmpty()) {
            boolean seenChanged = false;
            boolean[] titlesBefore = null;
            for (int i = 0; i < enemies.size(); i++) {
                Enemy e = enemies.get(i);
                if (enemyVisible(e) && encyclopedia.stageOf(e.kind) == Encyclopedia.Stage.UNSEEN) {
                    if (titlesBefore == null) {
                        titlesBefore = captureTitleUnlockSnapshot();
                    }
                    if (encyclopedia.recordSeen(e.kind)) {
                        seenChanged = true;
                    }
                }
            }
            if (seenChanged) {
                encyclopedia.saveToPreferences();
                notifyNewlyUnlockedTitles(titlesBefore);
            }
        }
    }

    /**
     * プレイヤーから歩行距離 SIGHT 以内の到達タイルを局所固定バッファ（17×17）＋世代スタンプの
     * 8方向BFSで辿り、その場で floor.markVisited() と周囲3×3の壁輪郭記録を行う（Issue #612）。
     * 未入室の部屋の中へは進まず、非壁タイルは隣接でも記録しない。
     * 更新後の世代スタンプ値を返す。
     */
    static int updateSightVisited(
            Floor floor,
            int playerX,
            int playerY,
            int[] visitedStamp,
            int currentStamp,
            int[] queueX,
            int[] queueY,
            int[] queueDist) {
        int stamp = currentStamp + 1;
        if (stamp <= 0) {
            java.util.Arrays.fill(visitedStamp, 0);
            stamp = 1;
        }
        if (!floor.isWalkable(playerX, playerY)) {
            return stamp;
        }
        int originIdx = SIGHT * SIGHT_GRID_SIZE + SIGHT;
        visitedStamp[originIdx] = stamp;
        queueX[0] = playerX;
        queueY[0] = playerY;
        queueDist[0] = 0;
        int head = 0;
        int tail = 1;
        while (head < tail) {
            int cx = queueX[head];
            int cy = queueY[head];
            int d = queueDist[head];
            head++;

            floor.markVisited(cx, cy);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int mx = cx + dx;
                    int my = cy + dy;
                    if (!floor.inBounds(mx, my)) {
                        continue;
                    }
                    // 未入室の部屋の中身は隣接でも記録しない
                    // （壁の輪郭だけはミニマップに出てよい）。
                    if (floor.isInUnenteredRoom(mx, my)
                            && floor.tiles[mx][my] != Floor.Tile.WALL) {
                        continue;
                    }
                    floor.markVisited(mx, my);
                }
            }

            if (d >= SIGHT) {
                continue;
            }
            for (int i = 0; i < 8; i++) {
                int nx = cx + SIGHT_DX[i];
                int ny = cy + SIGHT_DY[i];
                if (!floor.isWalkable(nx, ny) || floor.isInUnenteredRoom(nx, ny)) {
                    continue;
                }
                int lIdx = (nx - playerX + SIGHT) * SIGHT_GRID_SIZE + (ny - playerY + SIGHT);
                if (visitedStamp[lIdx] == stamp) {
                    continue;
                }
                visitedStamp[lIdx] = stamp;
                queueX[tail] = nx;
                queueY[tail] = ny;
                queueDist[tail] = d + 1;
                tail++;
            }
        }
        return stamp;
    }

    private final float[] cameraPosBuf = new float[2];

    /**
     * プレイヤーの描画補間座標からカメラ位置を計算し、フロア端クランプ後に整数ピクセルへスナップする（Issue #313）。
     * 小数カメラ座標によるビットマップフォント・HUD・タイルのサブピクセル震えを防ぐ。
     */
    static void computeSnappedCameraPosition(float targetX, float targetY, int floorW, int floorH, float[] out) {
        // 見下ろし世界の範囲（タイル中心 ± 半タイル）
        float minX = -TILE / 2f;
        float maxX = (floorW - 1) * TILE + TILE / 2f;
        float minY = -(floorH - 1) * TILE - TILE / 2f;
        float maxY = TILE / 2f + 96f; // 上の行の家具・キャラクターが画面上にはみ出す分
        float worldW = maxX - minX;
        float worldH = maxY - minY;
        float cx = targetX;
        float cy = targetY;
        if (worldW <= VIEW_W) {
            cx = (minX + maxX) / 2f;
        } else {
            cx = Math.max(minX + VIEW_W / 2f, Math.min(maxX - VIEW_W / 2f, cx));
        }
        if (worldH <= VIEW_H) {
            cy = (minY + maxY) / 2f;
        } else {
            cy = Math.max(minY + VIEW_H / 2f, Math.min(maxY - VIEW_H / 2f, cy));
        }
        out[0] = Math.round(cx);
        out[1] = Math.round(cy);
    }

    /** カメラをプレイヤーに追従させる（フロアの端でははみ出さない）。描画用の補間位置を使う。 */
    private void followCamera() {
        computeSnappedCameraPosition(tileX(playerRx), tileY(playerRy), floor.w, floor.h, cameraPosBuf);
        camera.position.set(
                cameraPosBuf[0] + Math.round(combatEffects.shakeOffsetX()),
                cameraPosBuf[1] + Math.round(combatEffects.shakeOffsetY()),
                0);
        camera.update();
    }

    /**
     * 主人公の行動可否（状態異常。2026-12-13決定）。
     * 睡眠・麻痺では行動できず、鈍足では隔ターン行動になる。
     * 行動できない場合は1ターン消費して false を返す。
     */
    private boolean beginPlayerAction() {
        lastTryMoveSlowSkipped = false;
        if (playerStatus.incapacitated()) {
            setMessage(Localization.t("msg.status_cannot_act"));
            turn++;
            pendingTurnAction = TURN_ACTION_WAIT;
            enemyTurn();
            return false;
        }
        if (!playerStatus.consumeSpeedTurn()) {
            lastTryMoveSlowSkipped = true;
            turn++;
            pendingTurnAction = TURN_ACTION_WAIT;
            enemyTurn();
            return false;
        }
        return true;
    }

    /** 状態異常を敵に付ける（ボスには持続半分）。メッセージと結果演出も出す（Issue #821）。 */
    private void applyStatusToEnemy(Enemy target, StatusEffect.Kind kind, int duration) {
        target.status.apply(kind, duration, target.isBoss);
        if (enemyVisible(target)) {
            triggerStatusResultEffect(combatEffects, sfx, target.centerX(), target.centerY(), kind);
        }
        setMessage(Localization.t("msg.status_applied", target.label(), kind.label()));
        recordEvent("status_applied");
    }

    /** 状態異常を主人公に付ける。ログと下部2行ボックス（状態色）へ通知する（Issue #147 / #176）。 */
    private void applyStatusToPlayer(StatusEffect.Kind kind, int duration) {
        applyStatusToPlayer(kind, duration,
                Localization.t("msg.status_applied_player", kind.label()));
    }

    /** 状態異常を主人公に付け、指定メッセージを状態色付きで通知し結果演出・イベント記録を行う（Issue #147 / #176 / #396 / #821）。 */
    private void applyStatusToPlayer(StatusEffect.Kind kind, int duration, String msg) {
        String shown = applyPlayerStatusWithNotification(
                playerStatus, kind, duration, msg,
                notificationBanner, messageLog, floorNumber, recentEvents);
        if (shown != null) {
            message = shown;
        }
        triggerStatusResultEffect(combatEffects, sfx, playerX, playerY, kind);
        if (flashTimer <= 0f && kind != null) {
            float[] accent = NotificationBanner.statusBorderColor(kind);
            flash(accent[0], accent[1], accent[2]);
        }
    }

    /**
     * 主人公へ状態異常を付与し、状態アクセントカラー付き通知と
     * {@code status_applied_player} イベント記録を共通実行する（Issue #147 / #176 / #396）。
     *
     * @return バナー表示が更新された場合は {@code msg}、抑制された場合は {@code null}
     */
    static String applyPlayerStatusWithNotification(
            StatusEffect.Holder status,
            StatusEffect.Kind kind,
            int duration,
            String msg,
            NotificationBanner banner,
            MessageLog log,
            int floorNumber,
            List<String> recentEvents) {
        status.apply(kind, duration, false);
        float[] accent = NotificationBanner.statusBorderColor(kind);
        String shown = null;
        if (banner.showStatus(msg, accent[0], accent[1], accent[2])) {
            shown = msg;
            log.add(floorNumber, msg, accent[0], accent[1], accent[2]);
        }
        recentEvents.add("status_applied_player");
        while (recentEvents.size() > 10) {
            recentEvents.remove(0);
        }
        return shown;
    }

    /**
     * 敵がダメージを受けた際の睡眠解除を共通処理する（Issue #396）。
     * 生存中かつ {@code dealt > 0} で {@link StatusEffect.Kind#SLEEP} が付与されている場合に
     * 睡眠を解除して {@code true} を返す。
     */
    static boolean wakeEnemyFromDamage(Enemy target, int dealt) {
        if (target != null && target.isAlive() && dealt > 0
                && target.status.has(StatusEffect.Kind.SLEEP)) {
            target.status.clear(StatusEffect.Kind.SLEEP);
            return true;
        }
        return false;
    }

    /** 攻撃・被弾で主人公の睡眠を解除し、ログと下部2行ボックス（緑）へ通知する（Issue #147 / #176）。 */
    private void wakePlayerFromSleep() {
        if (!playerStatus.has(StatusEffect.Kind.SLEEP)) {
            return;
        }
        playerStatus.clear(StatusEffect.Kind.SLEEP);
        setRecoveryMessage(Localization.t("msg.status_woke_player"));
    }

    /**
     * tryMove() における預かりNPC接触の扱い（Issue #377）。
     */
    enum NpcBumpAction {
        /** 事前チェックでターン・鈍足トグル・吸着脱出を消費せずにメニューを開く。 */
        OPEN_MENU_NO_TURN,
        /** 混乱中のランダム移動先がNPC：リロール防止のためメニューを開かず衝突SE＋1ターン消費（Issue #83）。 */
        CONFUSED_BUMP_CONSUME_TURN,
        /** 事前チェックを行わず beginPlayerAction() へ進む（行動不能・混乱・敵優先・NPCなし）。 */
        DEFER_TO_BEGIN_ACTION
    }

    /**
     * 方向キー移動で預かりNPCへ接触する際の事前チェック方針を判定する（Issue #377）。
     * 非行動不能・非混乱時は、鈍足のトグル状態や吸着床（stuckStage > 0）にかかわらず
     * beginPlayerAction() より前でメニューを開く（Aボタン会話 openNpcMenuInFront() と一貫）。
     */
    static NpcBumpAction resolvePreCheckNpcBump(
            StatusEffect.Holder status, boolean enemyAtTarget, boolean npcAtTarget) {
        if (!npcAtTarget || enemyAtTarget) {
            return NpcBumpAction.DEFER_TO_BEGIN_ACTION;
        }
        if (status.incapacitated() || status.has(StatusEffect.Kind.CONFUSION)) {
            return NpcBumpAction.DEFER_TO_BEGIN_ACTION;
        }
        return NpcBumpAction.OPEN_MENU_NO_TURN;
    }

    /**
     * beginPlayerAction() 通過後に預かりNPCへ接触した場合の扱いを判定する（Issue #377）。
     * 非混乱時は事前チェックで処理済みのため、通常は混乱中のランダム移動先がNPCだった場合のみ到達する。
     * 混乱中は壁・カート（Issue #83）と同様にメニューを開かず衝突扱い＋1ターン消費とし、リロールを防ぐ。
     */
    static NpcBumpAction resolvePostActionNpcBump(boolean confused) {
        return confused ? NpcBumpAction.CONFUSED_BUMP_CONSUME_TURN : NpcBumpAction.OPEN_MENU_NO_TURN;
    }

    /**
     * 移動を試みる。移動先に敵がいたらぶつかり攻撃をする。
     * プレイヤーの行動のあと、敵が1回ずつ行動する（ターン制）。
     * 移動または攻撃できたら true、壁にぶつかるなどで動けなければ false を返す。
     */
    boolean tryMove(int dx, int dy) {
        // Issue #801: 入口ドアの占有が解けていたら、移動判定の前に封鎖を確定させる。
        syncBossDoors();
        lastTryMoveGimmickStop = false;
        lastTryMoveSlowSkipped = false;
        lastTryMoveWarped = false;
        if (gameOver) {
            return false;
        }
        boolean smashBlockedCart = false;
        if (!playerStatus.incapacitated() && !playerStatus.has(StatusEffect.Kind.CONFUSION)) {
            int preNx = playerX + dx;
            int preNy = playerY + dy;
            boolean hasPreEnemy = enemyAt(preNx, preNy) != null;
            DepositNpc.FloorNpc preNpc = hasPreEnemy ? null : depositNpcs.npcAt(preNx, preNy);
            boolean preReceptionist = !hasPreEnemy && preNpc == null && infoDeskNpc.isAt(preNx, preNy);
            if (resolvePreCheckNpcBump(playerStatus, hasPreEnemy, preNpc != null || preReceptionist)
                    == NpcBumpAction.OPEN_MENU_NO_TURN) {
                // 預かりNPC・受付嬢NPC（Issue #151 / #377 / #559）：非行動不能・非混乱時は beginPlayerAction() より前に拾い、
                // ターン非消費・鈍足トグル非消費で会話する（Aボタン会話と一貫）。
                // 吸着床の脱出判定より前のため、吸着中も脱出判定なしで会話が開く現行線引きを維持する。
                blockedCartTarget = null;
                playerFacing = directionOf(dx, dy);
                if (preNpc != null) {
                    openNpcMenu(preNpc);
                } else {
                    talkToReceptionist();
                }
                return false;
            }
            if (!hasPreEnemy) {
                Floor.Cart preCart = floor.cartAt(preNx, preNy);
                if (preCart != null) {
                    // にゅーいち決定（2026-12-20、Issue #249）：方向キー単独ではカートを押さない（攻撃で押す）。
                    blockedCartTarget = null;
                    playerFacing = directionOf(dx, dy);
                    setMessage(Localization.t("msg.bump_cart"));
                    sfx.playBump();
                    return false;
                } else if (!floor.isWalkable(preNx, preNy)) {
                    blockedCartTarget = null;
                    playerFacing = directionOf(dx, dy);
                    showBumpMessage(floor.bumpMessageKeyAt(preNx, preNy));
                    sfx.playBump();
                    return false;
                } else {
                    blockedCartTarget = null;
                }
            } else if (isBlockedByBossRoomBoundary(floor, playerX, playerY, preNx, preNy)) {
                // Issue #864: ボス部屋外（入口ドア含む）から部屋内の敵への通常近接攻撃は遮断（ターン消費なし・移動に落とさない）。
                blockedCartTarget = null;
                playerFacing = directionOf(dx, dy);
                setMessage(Localization.t("msg.hit_and_away_boss_room_boundary"));
                return false;
            } else {
                blockedCartTarget = null;
            }
        } else {
            blockedCartTarget = null;
        }
        if (!beginPlayerAction()) {
            blockedCartTarget = null;
            return true;
        }
        // 混乱：ランダムな方向に動く（2026-12-13決定）。
        // 混乱中は移動先が壁・押せないカート・預かりNPCでも1ターン消費する（Issue #83 / #377。
        // ターン非消費だと方向キーを押し直して移動方向を再抽選できてしまう）。
        boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        if (confused) {
            int[] d = DIR_DXY[playRng.nextInt(DIR_DXY.length)];
            dx = d[0];
            dy = d[1];
            setMessage(Localization.t("msg.status_confused"));
        }
        int nx = playerX + dx;
        int ny = playerY + dy;
        playerFacing = directionOf(dx, dy);
        Enemy target = enemyAt(nx, ny);
        if (target != null) {
            if (isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny)) {
                // Issue #864: 混乱時の境界跨ぎは空振りで1ターン消費（敵のいるマスへ移動に落とさない）。
                sfx.playBump();
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
            attackEnemyAt(nx, ny, target);
            return true;
        }
        // 預かりNPC衝突処理（Issue #151 / #377）：
        // 非行動不能・非混乱時は上の事前チェックで処理済み、睡眠・麻痺・鈍足スキップ時は
        // beginPlayerAction() で早期リターンするため、ここへ到達するのは実質「混乱中のランダム移動先が
        // 預かりNPCだった場合」のみ。混乱中は壁・カート（Issue #83）と同様にメニューを開かず
        // 衝突SE＋1ターン消費とし、メニューを閉じて方向キーを押し直すリロールを防ぐ。
        // メッセージは混乱時に既に msg.status_confused が出ているため、新規文言を足さずそのまま残す。
        DepositNpc.FloorNpc bumpedNpc = depositNpcs.npcAt(nx, ny);
        boolean bumpedReceptionist = bumpedNpc == null && infoDeskNpc.isAt(nx, ny);
        if (bumpedNpc != null || bumpedReceptionist) {
            if (resolvePostActionNpcBump(confused) == NpcBumpAction.CONFUSED_BUMP_CONSUME_TURN) {
                sfx.playBump();
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
            if (bumpedNpc != null) {
                openNpcMenu(bumpedNpc);
            } else {
                talkToReceptionist();
            }
            return false;
        }
        // ショッピングカート（Issue #249）：方向キー単独移動では押さず障害物として止める（攻撃で押す）。
        Floor.Cart cart = floor.cartAt(nx, ny);
        if (cart != null) {
            setMessage(Localization.t("msg.bump_cart"));
            sfx.playBump();
            if (confused) {
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
            return false;
        }
        if (!floor.isWalkable(nx, ny)) {
            // タスク25／Issue #148／#251：障害物の種類ごとに衝突メッセージを出し分ける（「壁だ。」は3回連続衝突で表示）。
            showBumpMessage(floor.bumpMessageKeyAt(nx, ny));
            sfx.playBump();
            if (confused) {
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
            return false;
        }
        // 吸着床（2026-12-13決定）：ハマっている間は移動のたびに
        // 抜ける判定。抜けられなければ1ターン消費する。
        // ぶつかり攻撃と壁ぶつかりは判定なし（移動だけが制限される）。
        if (playerStuckStage > 0 && !tryEscapeAdhesivePlayer()) {
            turn++;
            pendingTurnAction = TURN_ACTION_WAIT;
            enemyTurn();
            return true;
        }
        moveDist = (float) Math.sqrt(dx * dx + dy * dy);
        playerX = nx;
        playerY = ny;
        consecutiveWallBumps = 0;
        cancelConsumeHeroAction();
        turn++;
        pendingTurnAction = TURN_ACTION_WALK;
        updateVisibility();
        pickUpItem();
        if (gameOver) {
            return true;
        }
        // 床ギミック（2026-12-13決定）：敵ターンより先に処理する
        // （地雷で倒れた敵が行動しない、落とし穴で階が変わる、など）。
        int floorBefore = floorNumber;
        boolean gimmickStop = processPlayerGimmickOnEnter(dx, dy);
        lastTryMoveGimmickStop = gimmickStop;
        if (gameOver || floorNumber != floorBefore) {
            return true;
        }
        checkBossRoomEntry();
        // ボス戦前会話が表示された場合は enemyTurn() 側で敵ターンをスキップする（Issue #405）。
        enemyTurn();
        if (!gameOver) {
            checkMonsterHouseEntry();
            checkFacilityEntry();
            // 滑る床：乗ったタイルが滑る床なら、入力した方向に滑り続ける
            // （2026-12-08実装）。滑った先でもアイテム・施設をチェックする。
            // ギミックで止まった場合・吸着床・ストーリー会話表示中・行動不能時は滑らない（Issue #390）。
            if (!gimmickStop && canContinueSlipperySlide(
                    gameOver, playerStuckStage, floor.slippery[playerX][playerY],
                    storyManager.isShowing(), playerStatus.incapacitated())) {
                if (slideOnSlippery(dx, dy)) {
                    lastTryMoveGimmickStop = true;
                }
                afterSlideChecks();
            }
        }
        if (gameOver) {
            return true;
        }
        // 階段確認（2026-12-14決定）：乗っただけでは移動しない。
        // Aボタンで確認ダイアログを出すよう案内だけする。
        if (onStairsTile()) {
            setMessage(Localization.t(isExitLockedByBoss() ? "msg.stairs_boss_locked" : "msg.stairs_hint"));
        }
        return true;
    }

    /** 今いるマスが階段・エスカレーターか。 */
    private boolean onStairsTile() {
        Floor.Tile t = floor.tiles[playerX][playerY];
        return t == Floor.Tile.ESCALATOR || t == Floor.Tile.STAIRS;
    }

    /** 階段確認ダイアログを開く（階段の上でAボタン。ターンは消費しない）。 */
    private boolean openStairsConfirm() {
        if (gameOver || !onStairsTile()) {
            return false;
        }
        if (playerStatus.incapacitated()) {
            bufferedMoves.clear();
            beginPlayerAction();
            return false;
        }
        // Issue #487: ボスフロアではボス撃破まで次階へ進めない
        if (isExitLockedByBoss()) {
            sfx.playCancel();
            setMessage(Localization.t("msg.stairs_boss_locked"));
            bufferedMoves.clear();
            return false;
        }
        showStairsConfirm = true;
        stairsConfirmIndex = 0;
        sfx.playSelect();
        bufferedMoves.clear();
        return true;
    }

    /** 階段・エスカレーターで次の階へ進む（確認ダイアログの「はい」）。 */
    private void ascendStairs() {
        showStairsConfirm = false;
        if (gameOver) {
            return;
        }
        if (playerStatus.incapacitated()) {
            beginPlayerAction();
            return;
        }
        // Issue #487: 防御的ガード（ボス未撃破のまま昇階させない）
        if (isExitLockedByBoss()) {
            sfx.playCancel();
            setMessage(Localization.t("msg.stairs_boss_locked"));
            return;
        }
        // Issue #455: 次階への出口はエスカレーターへ統一
        recordEvent("escalator_up");
        sfx.play(SoundEffects.Se.STAIRS);
        boolean[] titlesBefore = captureTitleUnlockSnapshot();
        encyclopedia.titleStats().onFloorCleared(floorNumber, dopamine);
        syncAndSaveTitleProgress(titlesBefore);
        // フロアを登るとドーパミン回復（2026-12-13決定）。
        addDopamine(DOPAMINE_PER_FLOOR);
        floorNumber++;
        loadFloor();
    }

    /** 現在地または向き先に利用可能なショップ（自販機／食券機）があれば種別を返す（Issue #149）。 */
    private ShopMenu.Kind activeShopKindAtPlayer() {
        FacilityPlacement fp = facilityAt(playerX, playerY);
        if (fp != null && fp.kind == Facility.FOOD_COURT) {
            return ShopMenu.Kind.FOOD_COURT;
        }
        Prop here = propAt(playerX, playerY);
        if (here != null && here.kind == Sprites.Prop.VENDING) {
            return ShopMenu.Kind.VENDING;
        }
        int fx = playerX + DIR_DXY[playerFacing][0];
        int fy = playerY + DIR_DXY[playerFacing][1];
        if (floor.inBounds(fx, fy)) {
            Prop front = propAt(fx, fy);
            if (front != null && front.kind == Sprites.Prop.VENDING) {
                FacilityPlacement ffp = facilityAt(fx, fy);
                return (ffp != null && ffp.kind == Facility.FOOD_COURT)
                        ? ShopMenu.Kind.FOOD_COURT : ShopMenu.Kind.VENDING;
            }
        }
        return null;
    }

    /** ショップメニューを開く（ターンは消費しない、Issue #149）。 */
    private boolean openShopMenu() {
        if (gameOver) {
            return false;
        }
        ShopMenu.Kind kind = activeShopKindAtPlayer();
        if (kind == null) {
            return false;
        }
        if (playerStatus.incapacitated()) {
            bufferedMoves.clear();
            beginPlayerAction();
            return false;
        }
        activeShopKind = kind;
        selectedShopItem = 0;
        showShopMenu = true;
        sfx.playSelect();
        bufferedMoves.clear();
        return true;
    }

    /** ショップメニューのカーソルを上下に動かす。 */
    private boolean moveShopSelection(int delta) {
        java.util.List<ShopMenu.Entry> entries = ShopMenu.entriesFor(activeShopKind);
        if (entries.isEmpty()) {
            return false;
        }
        selectedShopItem = (selectedShopItem + delta + entries.size()) % entries.size();
        return true;
    }

    /**
     * ショップメニューから指定番号の商品を購入する（Issue #149）。
     * 所持金不足・持ち物満杯・満タン時は購入せず理由を表示し、ターンを消費しない。
     * 購入成功時は所持金を差し引き、持ち物反映または回復を行って1ターン進める。
     */
    private boolean buyShopItem(int index) {
        java.util.List<ShopMenu.Entry> entries = ShopMenu.entriesFor(activeShopKind);
        if (index < 0 || index >= entries.size()) {
            return false;
        }
        ShopMenu.Entry entry = entries.get(index);
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        ShopMenu.PurchaseStatus status = ShopMenu.validatePurchase(
                entry, ev, playerGold, inventory, MAX_INVENTORY,
                playerHp, playerMaxHp(), dopamine, DOPAMINE_MAX);
        if (status == ShopMenu.PurchaseStatus.INSUFFICIENT_GOLD) {
            setMessage(Localization.t("shop.no_gold"));
            sfx.playCancel();
            return false;
        }
        if (status == ShopMenu.PurchaseStatus.INVENTORY_FULL) {
            setMessage(Localization.t("shop.inv_full"));
            sfx.playCancel();
            return false;
        }
        if (status == ShopMenu.PurchaseStatus.MAX_CARRY) {
            setMessage(Localization.t("shop.max_carry"));
            sfx.playCancel();
            return false;
        }
        if (status == ShopMenu.PurchaseStatus.ALREADY_FULL) {
            setMessage(Localization.t("shop.already_full"));
            sfx.playCancel();
            return false;
        }

        showShopMenu = false;
        if (!beginPlayerAction()) {
            return false;
        }
        int price = entry.effectivePrice(ev);
        playerGold -= price;
        if (entry.isMealService()) {
            if (entry.healFull) {
                playerHp = playerMaxHp();
            } else {
                playerHp = Math.min(playerMaxHp(), playerHp + entry.healHp);
            }
            if (entry.restoreDp > 0f) {
                addDopamine(entry.restoreDp);
            }
            setMessage(Localization.t(entry.logKey, Localization.formatCurrency(price)));
            sfx.play(SoundEffects.Se.ITEM_EAT);
            recordEvent("shop_meal");
        } else {
            Item bought = new Item(entry.itemKind, playerX, playerY, entry.count);
            Item.addToInventory(inventory, bought, MAX_INVENTORY);
            recordItemAcquired(entry.itemKind);
            recordRecentActivity(entry.itemKind, "picked");
            setMessage(Localization.t("shop.bought", entry.label(), Localization.formatCurrency(price)));
            sfx.play(SoundEffects.Se.ITEM_GET);
            recordEvent("shop_buy");
        }
        {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().recordVendingOrTicketUse();
            if (ev == FloorEvent.SALE) {
                encyclopedia.titleStats().recordTimeSalePurchase();
            }
            syncAndSaveTitleProgress(titlesBefore);
        }
        turn++;
        pendingTurnAction = TURN_ACTION_OTHER;
        enemyTurn();
        return true;
    }

    /** 現在フロアに預かりNPCを配置する（Issue #151）。 */
    private void spawnDepositNpcs() {
        List<int[]> propCoords = new ArrayList<int[]>();
        if (props != null) {
            for (int i = 0; i < props.size(); i++) {
                Prop p = props.get(i);
                propCoords.add(new int[]{p.x, p.y});
            }
        }
        depositNpcs.spawnForFloor(floor, floorNumber, isBossFloor, enemies, items, propCoords, playRng);
    }

    /** Aボタン（決定／攻撃／話す／待機）の解決結果（Issue #314, #327, #332）。 */
    enum ConfirmAction {
        MESSAGE_ADVANCE,
        STAIRS,
        ATTACK,
        NPC,
        SHOP,
        WAIT
    }

    /**
     * Aボタン（決定／攻撃／話す／待機）の優先順位を解決する（Issue #314, #327, #332, #666）。
     * 優先順位：メッセージ送り → 階段確認 → 正面の敵への攻撃 → 正面NPCと話す → 正面カートへの攻撃 → ショップ → 1ターン待機。
     */
    static ConfirmAction resolveConfirmAction(
            boolean hasPendingMessages,
            boolean onStairs,
            boolean enemyInFront,
            boolean npcInFront,
            boolean shopAvailable,
            boolean cartInFront) {
        if (hasPendingMessages) {
            return ConfirmAction.MESSAGE_ADVANCE;
        }
        if (onStairs) {
            return ConfirmAction.STAIRS;
        }
        if (enemyInFront) {
            return ConfirmAction.ATTACK;
        }
        if (npcInFront) {
            return ConfirmAction.NPC;
        }
        if (cartInFront) {
            return ConfirmAction.ATTACK;
        }
        if (shopAvailable) {
            return ConfirmAction.SHOP;
        }
        return ConfirmAction.WAIT;
    }

    /** 向き先の隣接1マスに敵がいるか（Issue #327）。 */
    private boolean enemyInFrontOfPlayer() {
        if (floor == null) {
            return false;
        }
        int fx = playerX + DIR_DXY[playerFacing][0];
        int fy = playerY + DIR_DXY[playerFacing][1];
        if (!floor.inBounds(fx, fy)) {
            return false;
        }
        return enemyAt(fx, fy) != null;
    }

    /** 向き先の隣接1マスにショッピングカートがあるか（Issue #332）。 */
    private boolean cartInFrontOfPlayer() {
        if (floor == null) {
            return false;
        }
        int fx = playerX + DIR_DXY[playerFacing][0];
        int fy = playerY + DIR_DXY[playerFacing][1];
        if (!floor.inBounds(fx, fy)) {
            return false;
        }
        return floor.cartAt(fx, fy) != null;
    }

    /** 向き先に預かりNPCがいれば返す（Issue #151）。 */
    private DepositNpc.FloorNpc npcInFrontOfPlayer() {
        if (floor == null) {
            return null;
        }
        int fx = playerX + DIR_DXY[playerFacing][0];
        int fy = playerY + DIR_DXY[playerFacing][1];
        if (!floor.inBounds(fx, fy)) {
            return null;
        }
        return depositNpcs.npcAt(fx, fy);
    }

    /** 向き先に案内所の受付嬢NPCがいるか（Issue #559）。 */
    private boolean isReceptionistInFrontOfPlayer() {
        if (floor == null || !infoDeskNpc.isPresent()) {
            return false;
        }
        int fx = playerX + DIR_DXY[playerFacing][0];
        int fy = playerY + DIR_DXY[playerFacing][1];
        return floor.inBounds(fx, fy) && infoDeskNpc.isAt(fx, fy);
    }

    /** 向き先の預かりNPCまたは案内所の受付嬢NPCへ話しかける（ターン非消費、Issue #151 / #559）。 */
    private boolean openNpcMenuInFront() {
        DepositNpc.FloorNpc npc = npcInFrontOfPlayer();
        if (npc != null) {
            return openNpcMenu(npc);
        }
        if (isReceptionistInFrontOfPlayer()) {
            return talkToReceptionist();
        }
        return false;
    }

    /** 案内所の受付嬢NPCに話しかけ、案内所メニュー（フロア情報／館内放送／やめる）を開く（ターン非消費、Issue #559）。 */
    private boolean talkToReceptionist() {
        if (gameOver || !infoDeskNpc.isPresent()) {
            return false;
        }
        if (playerStatus.incapacitated()) {
            bufferedMoves.clear();
            beginPlayerAction();
            return false;
        }
        npcDialog.clearDone();
        showInfoDeskMenu = true;
        infoDeskMenuIndex = 0;
        sfx.playSelect();
        recordEvent("info_desk_menu");
        bufferedMoves.clear();
        return true;
    }

    /** 案内所メニューの選択を実行する（0=フロア情報、1=館内放送、2=やめる）。 */
    private boolean confirmInfoDeskMenu() {
        showInfoDeskMenu = false;
        if (infoDeskMenuIndex == 0) {
            return executeInfoDeskFloorInfo();
        }
        if (infoDeskMenuIndex == 1) {
            boolean ok = executeInfoDeskBroadcast();
            npcDialog.triggerReceptionistDone(ok
                    ? NpcDialog.Stage.RECEPTION_BROADCAST_DONE
                    : NpcDialog.Stage.RECEPTION_CLOSE);
            return ok;
        }
        npcDialog.triggerReceptionistDone(NpcDialog.Stage.RECEPTION_CLOSE);
        sfx.playCancel();
        return false;
    }

    /** 最新のフロア情報をローテーションで1件案内する（Issue #559 第1弾）。 */
    private boolean executeInfoDeskFloorInfo() {
        int remainingItems = items != null ? items.size() : 0;
        int remainingEnemies = enemies != null ? enemies.size() : 0;
        boolean hasTrader = false;
        boolean hasCustomShop = false;
        List<DepositNpc.FloorNpc> floorNpcs = depositNpcs.floorNpcs();
        for (int i = 0; i < floorNpcs.size(); i++) {
            DepositNpc.NpcKind k = floorNpcs.get(i).kind;
            if (k == DepositNpc.NpcKind.TRADER) {
                hasTrader = true;
            } else if (k == DepositNpc.NpcKind.BLACKSMITH) {
                hasCustomShop = true;
            }
        }
        int[] offset = nearestEscalatorOffset(floor, playerX, playerY);
        int dist = Math.max(Math.abs(offset[0]), Math.abs(offset[1]));
        String msg = infoDeskNpc.nextFloorInfoMessage(
                remainingItems, remainingEnemies, hasTrader, hasCustomShop,
                compassName(offset[0], offset[1]), dist, floor.hasBossExitRoom);
        // Issue #794: 案内嬢のフロア情報は会話バーへ本文を表示し、通常メッセージには重複させずログへ1回だけ残す
        logNpcInfoOnce(msg);
        npcDialog.triggerReceptionistInfo(NpcDialog.Stage.RECEPTION_INFO,
                NpcDialog.stripReceptionistPrefix(msg));
        sfx.playSelect();
        recordEvent("info_desk");
        bufferedMoves.clear();
        return true;
    }

    /** 館内放送を実行し、条件に合う通常敵を案内所付近へ誘導する（Issue #559 第2弾）。 */
    private boolean executeInfoDeskBroadcast() {
        int targetX = infoDeskNpc.isPresent() ? infoDeskNpc.x() : playerX;
        int targetY = infoDeskNpc.isPresent() ? infoDeskNpc.y() : playerY;
        if (floor != null && floor.inBounds(playerX, playerY)) {
            targetX = playerX;
            targetY = playerY;
        }
        int lured = infoDeskNpc.triggerBroadcast(enemies, targetX, targetY);
        setMessage(InfoDeskNpc.formatBroadcastMessage(lured));
        if (lured > 0) {
            sfx.playSelect();
            recordEvent("info_desk_broadcast");
        } else {
            sfx.playCancel();
            recordEvent(lured == 0 ? "info_desk_broadcast_none" : "info_desk_broadcast_used");
        }
        bufferedMoves.clear();
        return lured >= 0;
    }

    /** 指定した預かりNPCのメニューを開く（Issue #151）。 */
    private boolean openNpcMenu(DepositNpc.FloorNpc npc) {
        if (gameOver || npc == null) {
            return false;
        }
        if (playerStatus.incapacitated()) {
            bufferedMoves.clear();
            beginPlayerAction();
            return false;
        }
        activeNpc = npc;
        selectedNpcItem = 0;
        customShop.reset();
        npcDialog.clearDone();
        showNpcMenu = true;
        sfx.playSelect();
        bufferedMoves.clear();
        return true;
    }

    /** カスタム屋・預かりNPCの候補一覧（装備中の武器・防具を先頭に含める、Issue #235）。 */
    private java.util.List<Item> npcMenuItems() {
        return DepositNpc.buildMenuItems(inventory, equippedWeapon, equippedArmor);
    }

    private boolean isCustomShopOpen() {
        return showNpcMenu && activeNpc != null && activeNpc.kind == DepositNpc.NpcKind.BLACKSMITH;
    }

    private CustomShop.Preview currentCustomPreview() {
        if (!isCustomShopOpen()) {
            return null;
        }
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        return customShop.currentPreview(npcMenuItems(), ev);
    }

    /** NPCメニューのカーソルを上下に動かす（カスタム屋は全7画面の状態マシンへ委譲）。 */
    private boolean moveNpcSelection(int delta) {
        if (isCustomShopOpen()) {
            java.util.List<Item> items = npcMenuItems();
            FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
            return customShop.moveVertical(delta, items, customShop.currentPreview(items, ev));
        }
        java.util.List<Item> items = npcMenuItems();
        if (items.isEmpty()) {
            return false;
        }
        selectedNpcItem = (selectedNpcItem + delta + items.size()) % items.size();
        return true;
    }

    /** NPCメニューを即座に終了する Select キー（BUTTON_SELECT / SPACE）かどうか（Issue #498）。 */
    static boolean isNpcSelectCloseKey(int keycode) {
        return keycode == Input.Keys.BUTTON_SELECT || keycode == Input.Keys.SPACE;
    }

    /** NPC会話を未確定のまま一気に終了する（Selectボタン用。費用・アイテム消費は発生しない。Issue #498）。 */
    private void closeNpcMenuDirectly() {
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        customShop.reset();
        sfx.playCancel();
    }

    /** カスタム屋メニューで「ひとつ前に戻る」／入口メニューまたは他NPCなら閉じる（Issue #492 / #498）。 */
    private void backOrCloseNpcMenu() {
        if (isCustomShopOpen()) {
            if (customShop.back(npcMenuItems())) {
                sfx.playCancel();
                return;
            }
        }
        closeNpcMenuDirectly();
    }

    /** カスタム屋新UIの決定操作（入口・修理・4ステップ・確認画面、Issue #492）。 */
    private boolean confirmCustomShop() {
        if (!isCustomShopOpen()) {
            return false;
        }
        java.util.List<Item> items = npcMenuItems();
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        CustomShopSession.Screen screen = customShop.screen();

        if (screen == CustomShopSession.Screen.ENTRY) {
            int opt = customShop.entryCursor();
            if (opt == CustomShopSession.ENTRY_CUSTOMIZE) {
                customShop.enterCustomize(items);
                sfx.playSelect();
                return true;
            }
            if (opt == CustomShopSession.ENTRY_REPAIR) {
                customShop.enterRepair(items);
                sfx.playSelect();
                return true;
            }
            backOrCloseNpcMenu();
            return true;
        }

        if (screen == CustomShopSession.Screen.REPAIR) {
            return executeRepairInCustomShop();
        }

        if (screen == CustomShopSession.Screen.STEP1_BASE) {
            int invIdx = customShop.selectableInventoryIndex(customShop.itemCursor(), items);
            if (invIdx < 0) {
                sfx.playCancel();
                return false;
            }
            CustomShop.Status st = customShop.confirmBase(invIdx, items);
            if (st == CustomShop.Status.OK) {
                sfx.playSelect();
                return true;
            }
            setMessage(Localization.t("npc.not_enhanceable"));
            sfx.playCancel();
            return false;
        }

        if (screen == CustomShopSession.Screen.STEP2_MATERIAL) {
            int invIdx = customShop.selectableInventoryIndex(customShop.itemCursor(), items);
            if (invIdx < 0) {
                sfx.playCancel();
                return false;
            }
            CustomShop.Status st = customShop.confirmMaterial(invIdx, items, ev, playRng);
            if (st == CustomShop.Status.OK) {
                sfx.playSelect();
                return true;
            }
            if (st == CustomShop.Status.SAME_ITEM) {
                setMessage(Localization.t("custom.same_item"));
            }
            sfx.playCancel();
            return false;
        }

        if (screen == CustomShopSession.Screen.STEP3_COMBO) {
            CustomShop.Preview prev = customShop.currentPreview(items, ev);
            if (prev == null) {
                sfx.playCancel();
                return false;
            }
            customShop.confirmComboStep(prev);
            sfx.playSelect();
            return true;
        }

        if (screen == CustomShopSession.Screen.STEP4_EFFECTS) {
            int cursor = customShop.effectCursor();
            if (cursor < customShop.effectMask().length) {
                customShop.toggleEffect(cursor);
                sfx.playSelect();
                return true;
            }
            if (customShop.advanceFromEffectsToConfirm()) {
                sfx.playSelect();
                return true;
            }
            sfx.playCancel();
            return false;
        }

        // CONFIRM
        return executeCustomizeInCustomShop();
    }

    /** 魔改造を確定実行し、完了台詞（係数ボーナス段階別）付きで入口メニューへ戻る（Issue #492）。 */
    private boolean executeCustomizeInCustomShop() {
        java.util.List<Item> items = npcMenuItems();
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        CustomShop.Preview prev = customShop.currentPreview(items, ev);
        if (prev == null) {
            sfx.playCancel();
            return false;
        }
        if (playerGold < prev.fee) {
            setMessage(Localization.t("npc.no_gold"));
            sfx.playCancel();
            return false;
        }
        int baseIdx = customShop.baseIndex();
        int matIdx = customShop.materialIndex();
        Item material = (matIdx >= 0 && matIdx < items.size()) ? items.get(matIdx) : null;
        CustomShop.Result res = CustomShop.executeWithSelectedEffects(
                items, baseIdx, matIdx, customShop.effectMask(), customShop.replaceCombo(),
                customShop.lockedCandidateCombo(),
                equippedWeapon, equippedArmor, playerGold, ev, playRng);
        if (res.status != CustomShop.Status.OK) {
            sfx.playCancel();
            return false;
        }
        playerGold -= res.feePaid;
        if (res.unequippedWeapon) {
            equippedWeapon = null;
        }
        if (res.unequippedArmor) {
            equippedArmor = null;
        }
        if (material != null && !DepositNpc.containsIdentity(items, material)) {
            DepositNpc.removeByIdentity(inventory, material);
        }
        String fxSummary = CustomShop.formatEffectList(res.keptEffects);
        String afterEnhStr = Item.formatEnhanceSigned(res.afterEnhance);
        NpcDialog.Stage doneStage = NpcDialog.stageForCustomDone(res.enhanceBonusTier);
        String doneMsg = res.addedComboBonusPercent > 0
                ? Localization.t("custom.done_overflow",
                        res.customizedBase.kind.label(), res.consumedMaterialName,
                        Localization.formatCurrency(res.feePaid),
                        afterEnhStr, res.totalComboBonusPercent, fxSummary)
                : Localization.t("custom.done",
                        res.customizedBase.kind.label(), res.consumedMaterialName,
                        Localization.formatCurrency(res.feePaid),
                        afterEnhStr, fxSummary);
        // Issue #829: 会話バーはNPCの完了セリフ、結果文（ナレーション）は通常メッセージ＋ログへ出す
        customShop.returnToEntry(doneStage);
        setMessage(doneMsg);
        sfx.play(SoundEffects.Se.ITEM_GET);
        recordEvent("custom_shop");
        {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().recordCustomShopUse();
            syncAndSaveTitleProgress(titlesBefore);
        }
        return true;
    }

    /** 修理画面で選択中のマイナス強化装備を 0 まで修理し、入口メニューへ戻る（Issue #492）。 */
    private boolean executeRepairInCustomShop() {
        java.util.List<Item> items = npcMenuItems();
        java.util.List<Item> repairable = customShop.collectRepairableItems(items);
        if (repairable.isEmpty()) {
            setMessage(Localization.t("custom.repair_not_needed"));
            sfx.playCancel();
            return false;
        }
        Item target = repairable.get(customShop.repairCursor());
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        int fee = CustomShop.repairFeeFor(target, ev);
        if (playerGold < fee) {
            setMessage(Localization.t("npc.no_gold"));
            sfx.playCancel();
            return false;
        }
        CustomShop.RepairResult res = CustomShop.repair(target, playerGold, ev);
        if (res.status != CustomShop.Status.OK) {
            sfx.playCancel();
            return false;
        }
        playerGold -= res.feePaid;
        String repairMsg = Localization.t("custom.repair_done",
                target.kind.label(),
                Item.formatEnhanceSigned(res.beforeEnhance),
                Localization.formatCurrency(res.feePaid));
        // Issue #829: 会話バーはNPCの完了セリフ、結果文（ナレーション）は重要メッセージ＋ログへ出す
        customShop.returnToEntry(NpcDialog.Stage.CUSTOM_REPAIR_DONE);
        setMessage(repairMsg, NotificationBanner.IMPORTANT_R,
                NotificationBanner.IMPORTANT_G, NotificationBanner.IMPORTANT_B);
        sfx.play(SoundEffects.Se.ITEM_GET);
        recordEvent("custom_repair");
        return true;
    }

    /** カスタム屋新UIのタッチ入力処理（全7画面共通パネル座標、Issue #492）。 */
    private boolean handleCustomShopTouch(float wx, float wy) {
        float[] g = overlayRenderer.customShopPanelGeometry();
        float x0 = g[0];
        float y0 = g[1];
        float panelW = g[2];
        float panelH = g[3];
        if (wx < x0 || wx > x0 + panelW || wy < y0 - panelH || wy > y0) {
            backOrCloseNpcMenu();
            recordLastAction("close_npc", true);
            return true;
        }
        java.util.List<Item> items = npcMenuItems();
        CustomShopSession.Screen cs = customShop.screen();

        if (cs == CustomShopSession.Screen.ENTRY) {
            for (int i = 0; i < CustomShopSession.ENTRY_OPTION_COUNT; i++) {
                float ry = MallOverlayRenderer.customEntryRowY(y0, i);
                if (wy >= ry && wy <= ry + MallOverlayRenderer.CUSTOM_ENTRY_ROW_H) {
                    if (i == customShop.entryCursor()) {
                        recordLastAction("custom_shop", confirmCustomShop());
                    } else {
                        customShop.setEntryCursor(i);
                        sfx.playSelect();
                        recordLastAction("npc_select", true);
                    }
                    return true;
                }
            }
            return true;
        }

        if (cs == CustomShopSession.Screen.REPAIR) {
            MallOverlayRenderer.customSingleButtonBounds(x0, y0, panelW, panelH, customTouchBtnGeom);
            if (MallOverlayRenderer.isPointInRect(wx, wy, customTouchBtnGeom[0], customTouchBtnGeom[1],
                    customTouchBtnGeom[2], customTouchBtnGeom[3])) {
                recordLastAction("custom_repair", confirmCustomShop());
                return true;
            }
            java.util.List<Item> repairable = customShop.collectRepairableItems(items);
            int start = MallOverlayRenderer.customShopWindowStart(
                    customShop.repairCursor(), repairable.size(), MallOverlayRenderer.CUSTOM_REPAIR_VISIBLE_ROWS);
            int end = Math.min(repairable.size(), start + MallOverlayRenderer.CUSTOM_REPAIR_VISIBLE_ROWS);
            for (int i = start; i < end; i++) {
                float ry = MallOverlayRenderer.customListRowY(y0, false, i - start);
                if (wy >= ry && wy <= ry + MallOverlayRenderer.CUSTOM_LIST_ROW_H) {
                    customShop.setRepairCursor(i, repairable.size());
                    sfx.playSelect();
                    recordLastAction("npc_select", true);
                    return true;
                }
            }
            return true;
        }

        if (cs == CustomShopSession.Screen.STEP1_BASE || cs == CustomShopSession.Screen.STEP2_MATERIAL) {
            java.util.List<Item> selectable = customShop.collectSelectableItems(items);
            int start = MallOverlayRenderer.customShopWindowStart(
                    customShop.itemCursor(), selectable.size(), MallOverlayRenderer.CUSTOM_LIST_VISIBLE_ROWS);
            int end = Math.min(selectable.size(), start + MallOverlayRenderer.CUSTOM_LIST_VISIBLE_ROWS);
            for (int i = start; i < end; i++) {
                float ry = MallOverlayRenderer.customListRowY(y0, true, i - start);
                if (wy >= ry && wy <= ry + MallOverlayRenderer.CUSTOM_LIST_ROW_H) {
                    if (i == customShop.itemCursor()) {
                        recordLastAction("custom_shop", confirmCustomShop());
                    } else {
                        customShop.setItemCursor(i, selectable.size());
                        sfx.playSelect();
                        recordLastAction("npc_select", true);
                    }
                    return true;
                }
            }
            return true;
        }

        if (cs == CustomShopSession.Screen.STEP3_COMBO) {
            CustomShop.Preview prev = currentCustomPreview();
            if (prev == null) {
                return true;
            }
            int radioCount = CustomShopSession.comboRadioOptionCount(prev);
            for (int i = 0; i < radioCount; i++) {
                float cy = MallOverlayRenderer.customComboCardY(y0, i);
                if (wy >= cy && wy <= cy + MallOverlayRenderer.CUSTOM_COMBO_CARD_H) {
                    if (prev.canChooseComboKeepOrReplace) {
                        customShop.setReplaceCombo(i == 1);
                    }
                    customShop.setComboCursor(i);
                    sfx.playSelect();
                    recordLastAction("custom_combo_toggle", true);
                    return true;
                }
            }
            MallOverlayRenderer.customSingleButtonBounds(x0, y0, panelW, panelH, customTouchBtnGeom);
            if (MallOverlayRenderer.isPointInRect(wx, wy, customTouchBtnGeom[0], customTouchBtnGeom[1],
                    customTouchBtnGeom[2], customTouchBtnGeom[3])) {
                customShop.setComboCursor(radioCount);
                customShop.advanceFromComboToEffects(prev);
                sfx.playSelect();
                recordLastAction("custom_shop", true);
                return true;
            }
            return true;
        }

        if (cs == CustomShopSession.Screen.STEP4_EFFECTS) {
            int candCount = Math.min(4, customShop.effectMask().length);
            for (int i = 0; i < candCount; i++) {
                float ry = MallOverlayRenderer.customEffectRowY(y0, i);
                if (wy >= ry && wy <= ry + MallOverlayRenderer.CUSTOM_EFFECT_ROW_H) {
                    customShop.setEffectCursor(i);
                    customShop.toggleEffect(i);
                    sfx.playSelect();
                    recordLastAction("custom_effect_toggle", true);
                    return true;
                }
            }
            MallOverlayRenderer.customSingleButtonBounds(x0, y0, panelW, panelH, customTouchBtnGeom);
            if (MallOverlayRenderer.isPointInRect(wx, wy, customTouchBtnGeom[0], customTouchBtnGeom[1],
                    customTouchBtnGeom[2], customTouchBtnGeom[3])) {
                customShop.setEffectCursor(customShop.effectMask().length);
                boolean ok = customShop.advanceFromEffectsToConfirm();
                if (ok) {
                    sfx.playSelect();
                } else {
                    sfx.playCancel();
                }
                recordLastAction("custom_shop", ok);
                return true;
            }
            return true;
        }

        // CONFIRM
        MallOverlayRenderer.customSingleButtonBounds(x0, y0, panelW, panelH, customTouchBtnGeom);
        if (MallOverlayRenderer.isPointInRect(wx, wy, customTouchBtnGeom[0], customTouchBtnGeom[1],
                customTouchBtnGeom[2], customTouchBtnGeom[3])) {
            recordLastAction("custom_shop", confirmCustomShop());
            return true;
        }
        return true;
    }

    /** 預かりNPCに選択中アイテムを預ける（Issue #151）。 */
    private boolean confirmNpcDeposit(int index) {
        if (activeNpc == null || activeNpc.returning) {
            return false;
        }
        java.util.List<Item> items = npcMenuItems();
        if (items.isEmpty()) {
            setMessage(Localization.t("npc.empty_bag"));
            sfx.playCancel();
            return false;
        }
        FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
        Item target = (index >= 0 && index < items.size()) ? items.get(index) : null;
        DepositNpc.ActionStatus preCheck = depositNpcs.canDeposit(activeNpc.kind, target, playerGold, ev);
        if (preCheck != DepositNpc.ActionStatus.OK) {
            if (preCheck == DepositNpc.ActionStatus.INSUFFICIENT_GOLD) {
                setMessage(Localization.t("npc.no_gold"));
            } else if (preCheck == DepositNpc.ActionStatus.NOT_ENHANCEABLE) {
                setMessage(Localization.t("npc.not_enhanceable"));
            } else if (preCheck == DepositNpc.ActionStatus.MAX_ENHANCED) {
                setMessage(Localization.t("npc.max_enhanced"));
            } else if (preCheck == DepositNpc.ActionStatus.ALREADY_DEPOSITED) {
                setMessage(Localization.t("npc.already_deposited"));
            } else {
                setMessage(Localization.t("npc.empty_bag"));
            }
            sfx.playCancel();
            return false;
        }
        DepositNpc.NpcKind npcKind = activeNpc.kind;
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        if (!beginPlayerAction()) {
            return false;
        }
        DepositNpc.DepositResult res = depositNpcs.deposit(
                npcKind, items, index, equippedWeapon, equippedArmor,
                playerGold, floorNumber, ev, playRng);
        if (res.status != DepositNpc.ActionStatus.OK) {
            sfx.playCancel();
            return false;
        }
        playerGold -= res.feePaid;
        if (res.unequippedWeapon) {
            equippedWeapon = null;
        }
        if (res.unequippedArmor) {
            equippedArmor = null;
        }
        if (target != null && !DepositNpc.containsIdentity(items, target)) {
            DepositNpc.removeByIdentity(inventory, target);
        }
        String msgKey = npcKind == DepositNpc.NpcKind.BLACKSMITH
                ? "npc.deposited_blacksmith" : "npc.deposited_trader";
        String depositMsg = Localization.t(msgKey,
                DepositNpc.formatItemName(res.order.depositedItem),
                Localization.formatCurrency(res.feePaid));
        setMessage(depositMsg);
        if (npcKind == DepositNpc.NpcKind.TRADER) {
            // Issue #829: 転売ヤーのセリフは会話バー、結果文（ナレーション）は通常メッセージ＋ログへ出す
            npcDialog.triggerDone(npcKind, NpcDialog.Stage.TRADER_DEPOSIT_DONE);
        }
        sfx.playSelect();
        recordEvent("npc_deposit");
        if (npcKind == DepositNpc.NpcKind.TRADER) {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().recordResellerUse();
            syncAndSaveTitleProgress(titlesBefore);
        }
        turn++;
        pendingTurnAction = TURN_ACTION_OTHER;
        enemyTurn();
        return true;
    }

    /** 再会した預かりNPCから完成品を受け取る（Issue #151）。 */
    private boolean confirmNpcClaim() {
        if (activeNpc == null || !activeNpc.returning) {
            return false;
        }
        DepositNpc.NpcKind npcKind = activeNpc.kind;
        DepositNpc.DepositOrder order = depositNpcs.getOrder(npcKind);
        if (order == null) {
            showNpcMenu = false;
            activeNpc = null;
            sfx.playCancel();
            return false;
        }
        ShopMenu.PurchaseStatus fit = ShopMenu.checkInventoryFit(
                inventory, order.resultItem.kind, order.resultItem.count, MAX_INVENTORY);
        if (fit == ShopMenu.PurchaseStatus.MAX_CARRY) {
            setMessage(Localization.t("npc.claim_max_carry"));
            sfx.playCancel();
            return false;
        }
        if (fit != ShopMenu.PurchaseStatus.OK) {
            setMessage(Localization.t("npc.claim_inv_full"));
            sfx.playCancel();
            return false;
        }
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        if (!beginPlayerAction()) {
            return false;
        }
        DepositNpc.ClaimResult res = depositNpcs.claim(npcKind, inventory, MAX_INVENTORY);
        if (res.status != DepositNpc.ActionStatus.OK) {
            sfx.playCancel();
            return false;
        }
        recordItemAcquired(res.receivedItem.kind);
        recordRecentActivity(res.receivedItem.kind, "picked");
        if (npcKind == DepositNpc.NpcKind.BLACKSMITH) {
            setMessage(Localization.t("npc.claimed_blacksmith",
                    DepositNpc.formatItemName(res.receivedItem)));
        } else {
            // Issue #829: 転売ヤーのセリフは会話バー、受取結果文（ナレーション）は通常メッセージ＋ログへ出す
            String claimMsg = Localization.t("npc.claimed_trader",
                    DepositNpc.formatItemName(res.receivedItem),
                    res.order.formatTradeHistory());
            setMessage(claimMsg);
            npcDialog.triggerDone(npcKind, NpcDialog.Stage.TRADER_CLAIM_DONE);
        }
        sfx.play(SoundEffects.Se.ITEM_GET);
        recordEvent("npc_claim");
        turn++;
        pendingTurnAction = TURN_ACTION_OTHER;
        enemyTurn();
        return true;
    }

    /**
     * 滑る床（2026-12-08実装）：今いるタイルが滑る床なら、指定した方向に
     * 滑り続ける。滑った1マスごとに1ターン進み、その間、敵も動く。
     * 壁・敵のいるマスにぶつかるか、滑らない床に着くまで止まらない。
     * 敵・NPCのいるマスには入らない（敵は enemyAt で判定。NPC は
     * コード上に実体がないため、敵と同じ扱いで止まる）。
     * 落とし穴との相互作用は実装しない（罠システムが存在しないため後回し）。
     * ダッシュ着地・斜め移動からも同じ方向へ滑る（破綻しないよう共通化）。
     */
    private boolean slideOnSlippery(int dx, int dy) {
        if (!canContinueSlipperySlide(gameOver, playerStuckStage,
                floor.slippery[playerX][playerY],
                storyManager.isShowing(), playerStatus.incapacitated())) {
            return false;
        }
        setMessage(Localization.t("msg.slippery"));
        sfx.play(SoundEffects.Se.SLIPPERY);
        while (canContinueSlipperySlide(gameOver, playerStuckStage,
                floor.slippery[playerX][playerY],
                storyManager.isShowing(), playerStatus.incapacitated())) {
            syncBossDoors();
            int nx = playerX + dx;
            int ny = playerY + dy;
            if (enemyAt(nx, ny) != null || depositNpcs.npcAt(nx, ny) != null
                    || !floor.isWalkable(nx, ny) || floor.cartAt(nx, ny) != null) {
                break;
            }
            playerX = nx;
            playerY = ny;
            playerFacing = directionOf(dx, dy);
            moveDist = (float) Math.sqrt(dx * dx + dy * dy);
            turn++;
            pendingTurnAction = TURN_ACTION_WALK;
            updateVisibility();
            pickUpItem();
            // 滑った先のギミック（地雷・吸着床・ワープ・落とし穴等）。
            int floorBefore = floorNumber;
            boolean gimmickStop = processPlayerGimmickOnEnter(dx, dy);
            if (gameOver || floorNumber != floorBefore) {
                return gimmickStop;
            }
            checkBossRoomEntry();
            if (shouldStopSlipperySlideBeforeEnemyTurn(storyManager.isShowing())) {
                // ボス戦前会話で enemyTurn() を通らず中断した際に TURN_ACTION_WALK を残留させない（Issue #421）。
                resetPendingTurnAction();
                return gimmickStop;
            }
            enemyTurn();
            if (gimmickStop) {
                return true;
            }
            if (shouldStopSlipperySlideAfterEnemyTurn(
                    gameOver, playerStatus.incapacitated(), storyManager.isShowing())) {
                break;
            }
        }
        return false;
    }

    /**
     * 滑る床の連続滑走を開始・継続してよいか判定する（Issue #390）。
     * ゲームオーバー・吸着床拘束・非滑走タイルに加え、ストーリー会話表示中や
     * 睡眠／麻痺などの行動不能時は滑走を開始・継続しない。
     */
    static boolean canContinueSlipperySlide(
            boolean gameOver, int playerStuckStage, boolean onSlipperyTile,
            boolean storyShowing, boolean playerIncapacitated) {
        return !gameOver && playerStuckStage == 0 && onSlipperyTile
                && !storyShowing && !playerIncapacitated;
    }

    /**
     * 滑走ステップ内の {@code checkBossRoomEntry()} 直後に {@code enemyTurn()} を
     * 実行せず滑走を停止すべきか判定する（Issue #390）。
     * ボス戦前会話が発火した直後に敵が先制行動しないよう止める。
     */
    static boolean shouldStopSlipperySlideBeforeEnemyTurn(boolean storyShowing) {
        return storyShowing;
    }

    /**
     * 未消化のターン行動種別を {@link #TURN_ACTION_OTHER} へリセットする（Issue #421）。
     * 階移動や滑る床でのボス戦前会話中断など、{@code enemyTurn()} を通らずに
     * 早期 return する経路で {@code TURN_ACTION_WALK} が残留するのを防ぐ。
     */
    void resetPendingTurnAction() {
        pendingTurnAction = TURN_ACTION_OTHER;
    }

    /** テスト用：現在の未消化ターン行動種別が歩行（{@code TURN_ACTION_WALK}）かどうかを返す。 */
    boolean isPendingTurnActionWalk() {
        return pendingTurnAction == TURN_ACTION_WALK;
    }

    /**
     * ストーリー会話表示中（ボス戦前会話・ボス撃破後会話など）に
     * そのターンの {@code enemyTurn()} をスキップすべきか判定する（Issue #405）。
     * 会話表示中は敵の行動・状態異常・DPターン処理を進めず、
     * 会話終了後に主人公の行動から再開できるようにする。
     * {@code skipRead} ON 等で会話が開かなかった場合（{@code storyShowing == false}）は
     * 従来どおり {@code enemyTurn()} を実行する。
     */
    static boolean shouldSkipEnemyTurnForStory(boolean storyShowing) {
        return storyShowing;
    }

    /**
     * {@code onPlayerTurnEnd(true)} の {@code tickEnemyStatusEffects()} 直後に
     * 毒ダメージによるボス撃破後ストーリー会話が開いた場合、後続の主人公側ターン終了処理
     * （毒ダメージ・床ギミック・DP減衰・HP自然回復）を中断すべきか判定する（Issue #415）。
     * {@code skipRead} ON 等で会話が開かなかった場合は {@code false} を返し従来どおり続行する。
     */
    static boolean shouldStopTurnEndAfterEnemyStatusForStory(boolean storyShowing) {
        return shouldSkipEnemyTurnForStory(storyShowing);
    }

    /**
     * 滑走ステップ内の {@code enemyTurn()} 後に滑走を停止すべきか判定する（Issue #390）。
     * 敵ターンで死亡・睡眠／麻痺などの行動不能・ストーリー表示が起きた場合は即停止する。
     */
    static boolean shouldStopSlipperySlideAfterEnemyTurn(
            boolean gameOver, boolean playerIncapacitated, boolean storyShowing) {
        return gameOver || playerIncapacitated || storyShowing;
    }

    /** 滑り終わった後の処理：最終位置でのアイテム拾いと施設チェック。 */
    private void afterSlideChecks() {
        if (gameOver) {
            return;
        }
        pickUpItem();
        checkMonsterHouseEntry();
        checkFacilityEntry();
    }


    // ============ 床ギミックとボス部屋（2026-12-13決定） ============
    // 前方限定攻撃なし・向き変更ターン消費なしが前提。体当たりでボスを
    // ギミックに押し込む連携が中心。ボスはボス部屋から出られず、通常敵は
    // ボス部屋に入れない。落とし穴・跳ね上げ床・2点ワープは中層（51F）
    // 以上のみで、ボス部屋には落とし穴・跳ね上げ床を置かず、ワープは
    // 部屋内限定の2点になる（配置は FloorGenerator）。

    /**
     * ボス部屋の扉（入口封鎖 #801／奥の扉施錠 #800）を現在の戦況へ同期する。
     * 状態の導出は {@link Floor#syncBossDoors} が行い、ここでは入口が新たに
     * 封鎖されたときの通知だけを行う。主人公がワープ等で部屋外へ出れば
     * 封鎖は解けて再入室でき、再入室で再び封鎖される。
     */
    private void syncBossDoors() {
        if (floor == null || !floor.hasBossRoom) {
            return;
        }
        boolean entranceOccupied = enemyAt(floor.bossDoorX, floor.bossDoorY) != null
                || floor.cartAt(floor.bossDoorX, floor.bossDoorY) != null;
        int changed = floor.syncBossDoors(bossRoomActivated, bossAlive(),
                floor.isInBossRoom(playerX, playerY), entranceOccupied);
        if ((changed & 1) != 0) {
            setImportantMessage(Localization.t("msg.boss_entrance_sealed_now"));
            recordEvent("boss_entrance_sealed");
            sfx.playBump();
        }
    }

    /**
     * ボス部屋への入室チェック。初めて入ったらボスが動き出し、入口が封鎖される
     * （Issue #801）。入室前は入口の外が安全な準備空間になる。
     * 入口ドアに近づいた時点（ドア上・隣接）で、入ると出られない旨を
     * 接近ごとに1回だけ警告する。斜め入室でも警告を踏めるよう隣接で出す。
     */
    private void checkBossRoomEntry() {
        if (!floor.hasBossRoom) {
            return;
        }
        if (!floor.isInBossRoom(playerX, playerY)) {
            // 入室前警告（覚醒前・ボス生存中のみ）。
            int doorDist = Math.max(Math.abs(playerX - floor.bossDoorX),
                    Math.abs(playerY - floor.bossDoorY));
            if (doorDist > 1) {
                bossDoorWarned = false;
            } else if (!bossRoomActivated && bossAlive() && !bossDoorWarned) {
                bossDoorWarned = true;
                setImportantMessage(Localization.t("msg.boss_room_door_warning"));
                recordEvent("boss_room_door_warning");
            }
            // ワープ等で部屋外へ出た場合は入口封鎖を解き、再入室できるようにする。
            syncBossDoors();
            return;
        }
        if (bossRoomActivated) {
            // 再入室（ワープ脱出後など）：入口を再封鎖する。
            syncBossDoors();
            return;
        }
        bossRoomActivated = true;
        Enemy boss = null;
        for (Enemy e : enemies) {
            if (e.isBoss) {
                boss = e;
                break;
            }
        }
        if (boss != null) {
            setMessage(Localization.t("msg.boss_room_enter", boss.label()));
            storyManager.triggerBossPreBattle(boss.kind);
        }
        recordEvent("boss_room_enter");
        sfx.play(SoundEffects.Se.BOSS_APPEAR);
        updateMusic();
        // 覚醒と同時に入口を封鎖する（主人公はドア内側にいるため挟まらない）。
        syncBossDoors();
    }

    /** 主人公の正面アクション再生を開始する（表示だけの演出。
     * playerFacing は変えないのでゲームプレイに影響しない）。 */
    void startHeroAction(String action) {
        heroAction = action;
        heroActionTimer = HERO_ACTION_TIME;
    }

    /** 飲食アクション（eat / drink）を次の移動・行動でキャンセル対象とするか判定する（Issue #669）。
     * {@code trap} など飲食以外の正面アクションは対象外。 */
    static boolean isConsumeHeroAction(String action) {
        return "eat".equals(action) || "drink".equals(action);
    }

    /** 飲食アニメーション再生中なら即座にキャンセルする（Issue #669）。
     * アイテム消費・ターン進行は確定済みのため演出のみリセットする。 */
    void cancelConsumeHeroAction() {
        if (heroActionTimer > 0f && isConsumeHeroAction(heroAction)) {
            heroAction = null;
            heroActionTimer = 0f;
        }
    }

    String currentHeroAction() {
        return heroAction;
    }

    float currentHeroActionTimer() {
        return heroActionTimer;
    }

    /** 吸着床から抜ける判定（主人公）。抜けたら true。
     * 確率は回数で上がる（1回目10%・2回目30%・3回目50%・4回目必ず。
     * 割合は暫定、2026-12-13決定）。 */
    private boolean tryEscapeAdhesivePlayer() {
        if (playRng.nextDouble() < Floor.adhesiveEscapeChance(playerStuckStage)) {
            playerStuckStage = 0;
            setMessage(Localization.t("msg.gimmick_escaped"));
            recordEvent("gimmick_escaped");
            return true;
        }
        playerStuckStage = Math.min(4, playerStuckStage + 1);
        setMessage(Localization.t("msg.gimmick_stuck"));
        recordEvent("gimmick_stuck");
        // 抜けられずにもがく罠リアクション（正面アクション）。
        startHeroAction("trap");
        return false;
    }

    /**
     * 吸着床にハマっている敵が、このターンに脱出判定を行うべきか（Issue #375）。
     * 通常敵は主人公に隣接していれば近接攻撃できるため非隣接時（{@code distanceToPlayer > 1}）のみ判定するが、
     * 逃走中の盗み敵は隣接していても攻撃せず逃走ターン（{@code fleeingThiefTurn}）へ入るため、
     * 距離にかかわらず脱出判定を行う。
     */
    static boolean shouldAttemptAdhesiveEscape(int stuckStage, int distanceToPlayer,
                                               boolean fleeingThief) {
        return stuckStage > 0 && (distanceToPlayer > 1 || fleeingThief);
    }

    /** 吸着床から抜ける判定（敵）。主人公と共通の確率。 */
    private boolean tryEscapeAdhesiveEnemy(Enemy e) {
        if (playRng.nextDouble() < Floor.adhesiveEscapeChance(e.stuckStage)) {
            e.stuckStage = 0;
            if (enemyVisible(e)) {
                setMessage(Localization.t("msg.gimmick_escaped_enemy", e.label()));
            }
            recordEvent("gimmick_escaped_enemy");
            return true;
        }
        e.stuckStage = Math.min(4, e.stuckStage + 1);
        if (enemyVisible(e)) {
            setMessage(Localization.t("msg.gimmick_stuck_enemy", e.label()));
        }
        recordEvent("gimmick_stuck_enemy");
        return false;
    }

    /**
     * プレイヤーが踏んだときに連続移動（滑り・先行入力バッファ等）を止めるべき床ギミック種別か（Issue #373）。
     * 回転床・回復床・DP床・滑る床は {@code false}、
     * 吸着床・地雷・スイッチ床・落とし穴・跳ね上げ床・ワープ3種は {@code true}。
     */
    static boolean isPlayerGimmickStopKind(Floor.GimmickKind kind) {
        if (kind == null) {
            return false;
        }
        switch (kind) {
            case SLIPPERY:
            case SPIN:
            case HEAL:
            case DP:
                return false;
            case ADHESIVE:
            case MINE:
            case SWITCH:
            case PITFALL:
            case LAUNCH:
            case WARP:
            case WARP_ONEWAY:
            case WARP_RANDOM:
            default:
                return true;
        }
    }

    /**
     * 主人公が新しいタイルに入ったときのギミック処理。
     * 移動・ダッシュ・滑りの各1マスで呼ぶ。滑り／ダッシュの連鎖を
     * 止めるべきとき（吸着・地雷・スイッチ・ワープ・階移動）は true を返す。
     * 階が変わった場合は呼び出し側が floorNumber の変化で判定する。
     */
    boolean processPlayerGimmickOnEnter(int dx, int dy) {
        Floor.Gimmick g = floor.gimmickAt(playerX, playerY);
        if (g == null) {
            return false;
        }
        switch (g.kind) {
            case SLIPPERY:
                // 滑る床は既存の滑り処理（slideOnSlippery）に任せる。
                break;
            case ADHESIVE:
                playerStuckStage = 1;
                setMessage(Localization.t("msg.gimmick_adhesive"));
                recordEvent("gimmick_adhesive");
                // ハマった瞬間の罠リアクション（正面アクション）。
                startHeroAction("trap");
                break;
            case MINE:
                explodeMine(g);
                break;
            case SPIN:
                // 回転床：向きがランダムに変わる罠（必ず今と違う向き）。
                playerFacing = (playerFacing + 1
                        + playRng.nextInt(7)) % 8;
                setMessage(Localization.t("msg.gimmick_spin"));
                recordEvent("gimmick_spin");
                break;
            case HEAL:
                setRecoveryMessage(Localization.t("msg.gimmick_heal"));
                recordEvent("gimmick_heal");
                break;
            case DP:
                setRecoveryMessage(Localization.t("msg.gimmick_dp"));
                recordEvent("gimmick_dp");
                break;
            case SWITCH:
                // スイッチ床（2026-12-14決定）：1回だけ発動し、
                // 滑り／ダッシュの連鎖は止める。
                triggerSwitchFloor(g);
                break;
            case PITFALL:
                floorNumber = Math.max(1, floorNumber - 1);
                loadFloor();
                setMessage(Localization.t("msg.gimmick_pitfall", floorNumber));
                recordEvent("gimmick_pitfall");
                break;
            case LAUNCH: {
                // Issue #487: ボス未撃破のまま跳ね上げ床で次階へ抜けないよう防御ガード
                if (isExitLockedByBoss()) {
                    sfx.playCancel();
                    setMessage(Localization.t("msg.gimmick_launch_boss_locked"));
                } else {
                    boolean[] titlesBefore = captureTitleUnlockSnapshot();
                    encyclopedia.titleStats().onFloorCleared(floorNumber, dopamine);
                    syncAndSaveTitleProgress(titlesBefore);
                    addDopamine(DOPAMINE_PER_FLOOR);
                    floorNumber++;
                    loadFloor();
                    setMessage(Localization.t("msg.gimmick_launch", floorNumber));
                    recordEvent("gimmick_launch");
                }
                break;
            }
            case WARP:
            case WARP_ONEWAY:
            case WARP_RANDOM:
            default:
                // ワープ3種（2026-12-13決定）：2点・一方通行は決まった
                // 出口へ、ランダムはボス部屋を除くランダムな場所へ。
                int[] warpDest = g.kind == Floor.GimmickKind.WARP_RANDOM
                        ? randomWarpDestination()
                        : new int[]{g.linkX, g.linkY};
                if (warpDest == null || enemyAt(warpDest[0], warpDest[1]) != null
                        || floor.cartAt(warpDest[0], warpDest[1]) != null
                        || depositNpcs.npcAt(warpDest[0], warpDest[1]) != null) {
                    setMessage(Localization.t("msg.gimmick_warp_blocked"));
                    recordEvent("gimmick_warp_blocked");
                    break;
                }
                playerX = warpDest[0];
                playerY = warpDest[1];
                lastTryMoveWarped = true;
                snapPlayerRenderPosition();
                playerStuckStage = 0;
                updateVisibility();
                setMessage(Localization.t("msg.gimmick_warp"));
                recordEvent("gimmick_warp");
                sfx.play(SoundEffects.Se.WARP);
                pickUpItem();
                checkBossRoomEntry();
                checkMonsterHouseEntry();
                checkFacilityEntry();
                break;
        }
        return isPlayerGimmickStopKind(g.kind);
    }

    /**
     * 敵が新しいタイルに入ったときのギミック処理（移動・混乱・
     * 体当たりの吹き飛ばし・滑りの各1マスで呼ぶ）。
     * 連鎖を止めるべきとき（吸着・地雷・ワープ・落下・消滅）は true。
     */
    private boolean processEnemyGimmickOnEnter(Enemy e, int dx, int dy) {
        if (!enemies.contains(e)) {
            return true;
        }
        // 巨大ボス（2026-12-13決定）は体の下のギミックすべてが対象。
        // 優先順位：地雷＞吸着床＞落とし穴／跳ね上げ床＞ワープ＞回転床。
        List<Floor.Gimmick> under = gimmicksUnder(e);
        boolean onAdhesive = false;
        for (Floor.Gimmick g : under) {
            if (g.kind == Floor.GimmickKind.ADHESIVE) {
                onAdhesive = true;
            }
        }
        if (!onAdhesive) {
            // 吸着床でないタイルに移ったらハマりは解ける
            // （体当たりで吸着床から吹き飛ばされた場合など）。
            e.stuckStage = 0;
        }
        if (under.isEmpty()) {
            return false;
        }
        boolean visible = enemyVisible(e);
        for (Floor.Gimmick g : under) {
            if (g.kind == Floor.GimmickKind.MINE) {
                explodeMine(g);
                return true;
            }
        }
        if (onAdhesive) {
            e.stuckStage = 1;
            if (visible) {
                setMessage(Localization.t("msg.gimmick_adhesive_enemy", e.label()));
            }
            recordEvent("gimmick_adhesive_enemy");
            return true;
        }
        for (Floor.Gimmick g : under) {
            if (g.kind == Floor.GimmickKind.PITFALL
                    || g.kind == Floor.GimmickKind.LAUNCH) {
                if (e.isBoss) {
                    // ボス部屋に落とし穴・跳ね上げ床はないため通常起きない。
                    // 万一の保険としてボスは落下・跳ね上げで消えない。
                    return true;
                }
                enemies.remove(e);
                if (monsterHouseMusic && !monsterHouseHasEnemies()) {
                    monsterHouseMusic = false;
                    updateMusic();
                }
                if (visible) {
                    setMessage(Localization.t(g.kind == Floor.GimmickKind.PITFALL
                            ? "msg.gimmick_pitfall_enemy"
                            : "msg.gimmick_launch_enemy", e.label()));
                }
                recordEvent(g.kind == Floor.GimmickKind.PITFALL
                        ? "gimmick_pitfall_enemy" : "gimmick_launch_enemy");
                returnStolenItems(e, visible);
                return true;
            }
        }
        for (Floor.Gimmick g : under) {
            if (g.kind == Floor.GimmickKind.WARP
                    || g.kind == Floor.GimmickKind.WARP_ONEWAY
                    || g.kind == Floor.GimmickKind.WARP_RANDOM) {
                return warpEnemy(e, g, visible);
            }
        }
        for (Floor.Gimmick g : under) {
            if (g.kind == Floor.GimmickKind.SPIN) {
                // 回転床：向きが変わり、巨大ボスの部位配置も回転する。
                e.facing = (e.facing + 1 + playRng.nextInt(7)) % 8;
                recordEvent("gimmick_spin_enemy");
                return false;
            }
        }
        // 滑る床は呼び出し側の slideEnemy、回復床は tickFloorGimmicks、
        // DP床とスイッチ床は敵には効果がない（スイッチ床は主人公が
        // 踏んだときだけ発動する）。
        return false;
    }

    /** 敵のワープ（巨大ボスは体全体が収まるアンカーへ飛ぶ）。
     * 収まる場所がなければワープしない。連鎖を止めるため常に true。 */
    private boolean warpEnemy(Enemy e, Floor.Gimmick g, boolean visible) {
        for (int tries = 0; tries < 20; tries++) {
            int[] warpDest = g.kind == Floor.GimmickKind.WARP_RANDOM
                    ? randomWarpDestination()
                    : new int[]{g.linkX, g.linkY};
            if (warpDest == null) {
                break;
            }
            // 出口マスが体の中に入るアンカー候補を順に試す。
            for (int oy = 0; oy < e.tileHeight(); oy++) {
                for (int ox = 0; ox < e.tileWidth(); ox++) {
                    int ax = warpDest[0] - ox;
                    int ay = warpDest[1] - oy;
                    if (ax == e.x && ay == e.y) {
                        continue;
                    }
                    if (!canEnemyMoveTo(e, ax, ay)) {
                        continue;
                    }
                    e.x = ax;
                    e.y = ay;
                    e.rx = e.x;
                    e.ry = e.y;
                    e.vx = 0f;
                    e.vy = 0f;
                    e.renderWaypoints.clear();
                    if (visible) {
                        setMessage(Localization.t("msg.gimmick_warp_enemy", e.label()));
                    }
                    recordEvent("gimmick_warp_enemy");
                    return true;
                }
            }
            if (g.kind != Floor.GimmickKind.WARP_RANDOM) {
                break;
            }
        }
        if (visible) {
            setMessage(Localization.t("msg.gimmick_warp_blocked"));
        }
        recordEvent("gimmick_warp_blocked");
        return true;
    }

    /** 敵が滑る床に乗ったとき、進行方向に滑り続ける（2026-12-13決定）。
     * 体当たりでボスを滑る床に押し込む連携用。壁・敵・主人公・
     * ボス部屋の境界の手前で止まる。滑った先のギミックも処理する。
     * 戻り値は滑走中に後続移動を止めるべきギミックで停止したか（壁手前等の通常停止は false）。 */
    private boolean slideEnemy(Enemy e, int dx, int dy) {
        while (e.isAlive() && enemies.contains(e) && e.stuckStage == 0
                && enemyOnSlippery(e)) {
            int nx = e.x + dx;
            int ny = e.y + dy;
            if (!canEnemyMoveTo(e, nx, ny)) {
                break;
            }
            e.x = nx;
            e.y = ny;
            e.facing = directionOf(dx, dy);
            if (processEnemyGimmickOnEnter(e, dx, dy)) {
                return true;
            }
        }
        return false;
    }

    /** 地雷の爆発（2026-12-13決定）：踏んだマスの周囲8マスにも
     * 固定ダメージ（防御無視）。隣の地雷は誘爆する。1回で消える。 */
    private void explodeMine(Floor.Gimmick mine) {
        if (!mine.active) {
            return;
        }
        mine.active = false;
        floor.markMinimapDirty();
        // 被害範囲は周囲8マス固定、ダメージは少しランダム（±1/8。
        // 数値は調整前提、2026-12-13決定）。
        int damage = GimmickLogic.calcMineDamage(
                MINE_DAMAGE_BASE, floorNumber, playRng);
        recordEvent("gimmick_mine");
        sfx.play(SoundEffects.Se.MINE);
        flash(1f, 0.5f, 0.2f);
        spawnMineExplosionParticles(mine.x, mine.y);
        mineExplosions.trigger(mine.x, mine.y);
        // 周囲の敵にダメージ（倒れたら通常の撃破処理で経験値・DP・ドロップ）。
        for (Enemy e : new ArrayList<Enemy>(enemies)) {
            if (!enemies.contains(e)) {
                continue;
            }
            if (e.distanceTo(mine.x, mine.y) > 1) {
                continue;
            }
            // 巨大ボスは爆発範囲に入った部位の中で一番効く倍率を使う
            // （無敵部位だけならダメージ0）。
            double partMult = GimmickLogic.minePartMultiplier(e, mine.x, mine.y);
            int dealt = e.takeFixedDamage(damage, partMult);
            if (enemyVisible(e)) {
                setMessage(dealt > 0
                        ? Localization.t("msg.gimmick_mine_enemy", e.label(), dealt)
                        : Localization.t("msg.part_invincible", e.label()));
            }
            if (dealt > 0 && e.status.has(StatusEffect.Kind.SLEEP)) {
                e.status.clear(StatusEffect.Kind.SLEEP);
            }
            if (!e.isAlive()) {
                onEnemyDefeated(e, dealt);
            }
        }
        // 主人公が周囲にいればダメージ（踏んだ本人も含む）。
        if (!gameOver && GimmickLogic.chebyshev(playerX, playerY, mine.x, mine.y) <= 1) {
            playerHp -= damage;
            if (damage > 0) {
                encyclopedia.titleStats().onPlayerDamaged();
            }
            setMessage(Localization.t("msg.gimmick_mine", damage));
            if (playerHp > 0 && damage > 0) {
                wakePlayerFromSleep();
            }
            recordEvent("damaged");
            if (playerHp <= 0) {
                triggerGameOver(GameOverCause.LANDMINE, "", damage);
            }
            playPlayerDamageSe();
        }
        if (gameOver) {
            return;
        }
        // 隣の地雷を誘爆させる。
        for (Floor.Gimmick g : new ArrayList<Floor.Gimmick>(floor.gimmicks)) {
            if (gameOver) {
                return;
            }
            if (g.active && g.kind == Floor.GimmickKind.MINE
                    && GimmickLogic.chebyshev(g.x, g.y, mine.x, mine.y) <= 1) {
                explodeMine(g);
            }
        }
    }

    /**
     * スイッチ床の発動（2026-12-14決定）：踏むまで何が起きるか
     * 分からず、5色ごとに良いこと／悪いことの割合が違う
     * （確率表は Floor.SWITCH_EVENT_WEIGHTS）。
     * 抽選はマスターシード由来で決定的：同じ世界線の同じ階の
     * 同じスイッチは、入り直しても同じイベントになる
     * （アイテムの種類や敵の配置も同じ抽選の続きで決める）。
     * 1回だけ発動して消える。敵が踏んでも発動しない。
     */
    private void triggerSwitchFloor(Floor.Gimmick g) {
        if (g.active) {
            g.active = false;
            floor.markMinimapDirty();
        }
        Floor.SwitchColor color = g.switchColor == null
                ? Floor.SwitchColor.YELLOW : g.switchColor;
        Random random = GimmickLogic.switchFloorRng(
                masterSeed, floor.seed, floorNumber, g.x, g.y);
        Floor.SwitchEvent event = Floor.switchEventFor(
                color, random.nextInt(100));
        setMessage(Localization.t("msg.gimmick_switch"));
        recordEvent("gimmick_switch_" + color.name().toLowerCase()
                + "_" + event.name().toLowerCase());
        switch (event) {
            case ITEM: {
                Item.Kind kind = Item.pickKind(random, floorNumber);
                int[] pos = switchItemTile(random);
                if (pos != null) {
                    items.add(new Item(kind, pos[0], pos[1]));
                } else {
                    dropItemAtOrNear(kind, playerX, playerY);
                }
                setMessage(Localization.t("msg.gimmick_switch_item"));
                break;
            }
            case MONSTER_HOUSE:
                spawnSwitchMonsterHouse(random);
                setMessage(Localization.t(
                        "msg.gimmick_switch_monster_house"));
                break;
            case HEAL: {
                int heal = Math.max(1, (int) Math.round(
                        playerMaxHp() * SWITCH_HEAL_FRACTION));
                playerHp = Math.min(playerMaxHp(), playerHp + heal);
                setRecoveryMessage(Localization.t("msg.gimmick_switch_heal"));
                break;
            }
            case DP:
                addDopamine(SWITCH_DP_GAIN);
                setRecoveryMessage(Localization.t("msg.gimmick_switch_dp"));
                break;
            case MINE:
            default:
                // 地雷爆発は既存の地雷と同じ処理（周囲8マス・誘爆）。
                // 一時的な地雷として爆発させるので、スイッチ床自体は
                // 上で無効化済みのまま消える。
                explodeMine(new Floor.Gimmick(
                        Floor.GimmickKind.MINE, g.x, g.y));
                break;
        }
    }

    /** スイッチ床のアイテム出現先：主人公の周囲8マスの空きタイルから
     * 決定的に1つ選ぶ。なければ null（主人公の足元に落とす）。 */
    private int[] switchItemTile(Random random) {
        return GimmickLogic.switchItemTile(
                floor, playerX, playerY, enemies, items, depositNpcs, random);
    }

    /**
     * スイッチ床のモンスター・ハウス化（2026-12-14決定）：
     * 今いる部屋（廊下なら主人公中心の5×5）に敵6〜10体を出す。
     * 主人公の隣接マスには出さない（発動直後の敵ターンで
     * いきなり殴られないため）。ボス部屋の中には出さない。
     * 通常のモンスターハウスと同じくボス曲に切り替わる。
     */
    private void spawnSwitchMonsterHouse(Random random) {
        int[] bounds = GimmickLogic.switchMonsterHouseBounds(floor, playerX, playerY);
        int x0 = bounds[0];
        int y0 = bounds[1];
        int x1 = bounds[2];
        int y1 = bounds[3];
        List<int[]> tiles = GimmickLogic.switchMonsterHouseSpawnTiles(
                floor, playerX, playerY, bounds, enemies, depositNpcs);
        int count = Math.min(tiles.size(), SWITCH_MONSTER_HOUSE_MIN
                + random.nextInt(SWITCH_MONSTER_HOUSE_MAX
                        - SWITCH_MONSTER_HOUSE_MIN + 1));
        if (count <= 0) {
            return;
        }
        for (int i = 0; i < count; i++) {
            int[] pos = tiles.remove(random.nextInt(tiles.size()));
            Enemy spawned = Enemy.spawnMob(
                    Enemy.pickKind(floorNumber, random),
                    pos[0], pos[1], floorNumber, random);
            enemies.add(spawned);
            if (sprites != null) {
                sprites.preloadEnemy(spawned.kind, spawned.isBoss);
            }
        }
        // モンスターハウスとして記録し、ボス曲に切り替える
        // （既にモンスターハウスがある階では範囲を上書きする）。
        floor.hasMonsterHouse = true;
        floor.mhX0 = x0;
        floor.mhY0 = y0;
        floor.mhX1 = x1;
        floor.mhY1 = y1;
        monsterHouseAnnounced = true;
        monsterHouseMusic = true;
        updateMusic();
    }

    /** ランダムワープの飛び先を選ぶ（2026-12-13決定）。
     * 同じフロアの歩行可能タイルからランダムに選び、ボス部屋は除外
     * （モンスターハウスへは飛んでよい）。階段・ギミック・敵・主人公の
     * いるタイルも除く。見つからなければ null。 */
    private int[] randomWarpDestination() {
        return GimmickLogic.randomWarpDestination(
                floor, playerX, playerY, enemies, depositNpcs, playRng);
    }

    /** 1行動分の床ギミック経過結果（Issue #397 テスト用）。 */
    static final class FloorGimmickTickResult {
        final int playerHeal;
        final float playerDpGain;
        final int enemiesHealed;
        final int expiredSlipperyTiles;

        FloorGimmickTickResult(int playerHeal, float playerDpGain,
                               int enemiesHealed, int expiredSlipperyTiles) {
            this.playerHeal = playerHeal;
            this.playerDpGain = playerDpGain;
            this.enemiesHealed = enemiesHealed;
            this.expiredSlipperyTiles = expiredSlipperyTiles;
        }
    }

    /**
     * 1行動分の床ギミック（主人公の回復床・DP床、敵の回復床、一時滑る床）を進める（Issue #397）。
     * - 主人公側の回復床・DP床は毎行動処理する。
     * - 敵側の回復床回復と一時滑る床のカウントダウンは enemyTurnExecuted == true のときのみ進める。
     */
    static FloorGimmickTickResult tickFloorGimmicksOnce(
            Floor floor, int playerX, int playerY, int playerHp, int playerMaxHp,
            List<Enemy> enemies, boolean enemyTurnExecuted) {
        if (floor == null) {
            return new FloorGimmickTickResult(0, 0f, 0, 0);
        }
        int playerHeal = 0;
        float playerDpGain = 0f;
        Floor.Gimmick pg = floor.gimmickAt(playerX, playerY);
        if (pg != null && pg.kind == Floor.GimmickKind.HEAL
                && playerHp < playerMaxHp) {
            int heal = GimmickLogic.healFloorAmount(
                    playerMaxHp, HEAL_FLOOR_FRACTION_PER_TURN);
            playerHeal = Math.min(playerMaxHp, playerHp + heal) - playerHp;
        } else if (pg != null && pg.kind == Floor.GimmickKind.DP) {
            playerDpGain = DP_FLOOR_PER_TURN;
        }
        int enemiesHealed = 0;
        int expiredSlippery = 0;
        if (enemyTurnExecuted) {
            enemiesHealed = GimmickLogic.applyHealFloorToEnemies(
                    floor, enemies, HEAL_FLOOR_FRACTION_PER_TURN);
            expiredSlippery = floor.tickTemporarySlippery();
        }
        return new FloorGimmickTickResult(
                playerHeal, playerDpGain, enemiesHealed, expiredSlippery);
    }

    /** 回復床・DP床・一時滑る床のターン経過（2026-12-13決定、Issue #397）。
     * 乗って待機するとターンごとに回復する。回復床は通常の自然回復
     * （歩行・待機で最大HPの0.2%/ターン）に上乗せされる形で、
     * 実質の自然回復割合が増える。onPlayerTurnEnd から呼ぶ。
     * 敵の回復床回復と一時滑る床カウントダウンは enemyTurnExecuted == true のときのみ進める。 */
    private void tickFloorGimmicks(boolean enemyTurnExecuted) {
        FloorGimmickTickResult res = tickFloorGimmicksOnce(
                floor, playerX, playerY, playerHp, playerMaxHp(),
                enemies, enemyTurnExecuted);
        if (res.playerHeal > 0) {
            playerHp += res.playerHeal;
        }
        if (res.playerDpGain > 0f) {
            addDopamine(res.playerDpGain);
        }
    }

    /** 攻撃結果に応じた簡潔な効果タグ（2回攻撃・特効・クリティカル）を組み立てる（Issue #199）。 */
    private static String buildAttackPrefix(WeaponCombat.ActionOutcome outcome) {
        if (outcome == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (outcome.hits.size() >= 2) {
            sb.append(Localization.t("msg.double_hit_tag"));
        }
        if (outcome.anySlayer) {
            sb.append(Localization.t("msg.slayer_tag"));
        }
        if (outcome.anyCritical) {
            sb.append(Localization.t("msg.crit_tag"));
        }
        return sb.toString();
    }

    /** 指定マスの敵を攻撃する（ぶつかり攻撃と X ボタンの攻撃で共有）。 */
    void attackEnemyAt(int nx, int ny, Enemy target) {
        attackEnemyAt(nx, ny, target, true);
    }

    /** 指定マスの敵を攻撃する。endTurn=false のときはターン終了処理
     * （turn++ と enemyTurn）を呼び出し側で行う（体当たりの吹き飛ばし用）。 */
    private void attackEnemyAt(int nx, int ny, Enemy target, boolean endTurn) {
        cancelConsumeHeroAction();
        // 巨大ボスの部位（2026-12-13決定）：当たったマスの部位で
        // ダメージ倍率が変わる（弱点1.75倍、無敵0）。
        Enemy.Part part = target.partAt(nx, ny);
        double partMult = Enemy.partDamageMultiplier(part);
        // 通常攻撃の解決（Issue #199）：1打ごとの特効・クリティカル・スタンガン追加固定ダメージと、
        // 2回攻撃・攻撃アクション末尾の1ターン1回判定フックを WeaponCombat へ委譲する。
        WeaponCombat.ActionOutcome outcome = WeaponCombat.resolveAttackAction(
                playerAttackEffective(), equippedWeapon, target, partMult, playRng);
        int damage = outcome.totalDamage;
        if (outcome.totalSpecialProcDamage > 0) {
            setMessage(Localization.t("msg.special_proc", outcome.totalSpecialProcDamage));
            recordEvent("special_proc");
        }
        if (outcome.anyCritical) {
            recordEvent("critical_hit");
        }
        if (outcome.anySlayer) {
            recordEvent("slayer_hit");
        }
        if (outcome.hits.size() >= 2) {
            recordEvent("double_attack");
        }
        // 武器の組み合わせ効果（Issue #201 / #521 / #537）：
        // 連続攻撃（WEAPON_FOLLOW_UP）は WeaponCombat 側で攻撃回数として解決済み。
        // その他の攻撃系効果は実際に命中した各ヒット（hit.damage > 0）に対して抽選・発動する（麻痺CD/ボス半減・スリ上限2回維持）。
        damage += applyWeaponComboEffects(outcome, target, partMult);
        // ボス戦DP獲得（2026-12-13決定）：攻撃が当たるたびに昂る。
        if (target.isBoss && damage > 0) {
            addDopamine(DOPAMINE_PER_BOSS_HIT);
        }
        recordEvent("attack");
        sfx.play(SoundEffects.Se.ATTACK);
        flash(1f, 1f, 0.6f);
        attackFlashTimer = 0.2f;
        attackFlashX = nx;
        attackFlashY = ny;
        // 攻撃アニメーション：攻撃方向へ突進＋斬撃エフェクト＋対象のフラッシュ
        attackLungeTimer = ATTACK_LUNGE_TIME;
        attackDir = playerFacing;
        slashTimer = SLASH_TIME;
        slashX = nx;
        slashY = ny;
        combatEffects.spawnAttackEffect(nx, ny,
                Integer.compare(nx, playerX), Integer.compare(ny, playerY),
                outcome.anyCritical, target.isBoss, outcome.hits.size() >= 2);
        if (target.isAlive()) {
            if (part == Enemy.Part.INVINCIBLE) {
                setMessage(Localization.t("msg.part_invincible", target.label()));
                recordEvent("part_invincible");
            } else if (part == Enemy.Part.WEAK) {
                setMessage(buildAttackPrefix(outcome)
                        + Localization.t("msg.part_weak", target.label(), damage));
                recordEvent("part_weak");
            } else {
                setMessage(buildAttackPrefix(outcome)
                        + Localization.t("msg.attacked", target.label(), damage));
            }
            // 睡眠は攻撃を受けると解ける（2026-12-13決定）。
            if (damage > 0 && target.status.has(StatusEffect.Kind.SLEEP)) {
                target.status.clear(StatusEffect.Kind.SLEEP);
                setMessage(Localization.t("msg.status_woke", target.label()));
            }
        } else {
            // 隣の敵を倒したら、連打の勢いで同じ方向へ移動しないよう
            // 短時間だけその方向の移動入力を無効にする（2026-12-14）。
            // ヒットアンドアウェイ（2マス先）は対象外（隣のマスは
            // もともと空いており、方向連打で倒したわけではないため）。
            int adx = Integer.compare(nx, playerX);
            int ady = Integer.compare(ny, playerY);
            if (Math.max(Math.abs(nx - playerX),
                    Math.abs(ny - playerY)) == 1) {
                defeatMoveGuardTimer = DEFEAT_MOVE_GUARD_TIME;
                defeatMoveGuardDx = adx;
                defeatMoveGuardDy = ady;
                // 溜まっていた同じ方向の連打も勢いなので破棄する。
                for (int i = bufferedMoves.size() - 1; i >= 0; i--) {
                    int[] m = bufferedMoves.get(i);
                    if (m[0] == adx && m[1] == ady) {
                        bufferedMoves.remove(i);
                    }
                }
                // 長押し中なら無効期間のあとそのまま移動が始まるよう、
                // 敵に当たって止まっていた状態は解除しておく。
                holdMoveBlocked = false;
            }
            onEnemyDefeated(target, damage);
        }
        flushWeaponComboMessages();
        if (endTurn) {
            turn++;
            enemyTurn();
        }
    }

    /** 回転床で捻じ曲げられた新しい方向（2026-12-15決定）。
     * 今の方向とは必ず違うランダムな方向を返す。ダッシュ途中と
     * 転がる系（ボーリング玉・ショッピングカート）に効く。
     * ヒットアンドアウェイは影響を受けない。 */
    private int[] spinTwistDirection(int dx, int dy) {
        return GameRules.spinTwistDirection(dx, dy, playRng);
    }

    /** 転がる系・投擲打撲系が敵に当たったときのダメージ処理。
     * ダメージはプレイヤー攻撃力×power（防御で軽減される）。
     * 巨大ボスの部位倍率・ボス戦DP・睡眠解除・撃破処理は近接と同じ。 */
    private void damageEnemyThrown(Enemy target, int x, int y, double power, boolean isThrowKill) {
        Enemy.Part part = target.partAt(x, y);
        double partMult = Enemy.partDamageMultiplier(part);
        int damage = target.takeDamage(playerAttackEffective() * power, partMult, playRng);
        if (target.isBoss && damage > 0) {
            addDopamine(DOPAMINE_PER_BOSS_HIT);
        }
        recordEvent("attack");
        flash(1f, 1f, 0.6f);
        attackFlashTimer = 0.2f;
        attackFlashX = x;
        attackFlashY = y;
        combatEffects.spawnAttackEffect(x, y,
                Integer.compare(x, playerX), Integer.compare(y, playerY),
                false, target.isBoss, false);
        if (target.isAlive()) {
            if (part == Enemy.Part.INVINCIBLE) {
                setMessage(Localization.t("msg.part_invincible", target.label()));
            } else if (part == Enemy.Part.WEAK) {
                setMessage(Localization.t("msg.part_weak", target.label(), damage));
            } else {
                setMessage(Localization.t("msg.attacked", target.label(), damage));
            }
            if (damage > 0 && target.status.has(StatusEffect.Kind.SLEEP)) {
                target.status.clear(StatusEffect.Kind.SLEEP);
                setMessage(Localization.t("msg.status_woke", target.label()));
            }
        } else {
            onEnemyDefeated(target, damage, isThrowKill);
        }
    }

    /** ショッピングカートを押して転がす（2026-12-15決定）。
     * 壁・家具・階段・他のカート・主人公・ボス部屋の手前で止まる。
     * 敵のいるマスは通り抜けてダメージを与える（1体につき1回）。
     * 回転床に乗ると方向が捻じ曲げられる。1マスも動けなければ false
     * （ターン消費は呼び出し側）。 */
    private boolean canPushCart(Floor.Cart cart, int dx, int dy) {
        return GimmickLogic.canPushCart(
                floor, cart, dx, dy, playerX, playerY, depositNpcs);
    }

    private boolean pushCart(Floor.Cart cart, int dx, int dy) {
        boolean initialFacingLeft = (dx < 0) ? true : (dx > 0 ? false : cart.facingLeft);
        ProjectileAndCartLogic.CartPushResult res = ProjectileAndCartLogic.simulateCartPush(
                floor, cart, dx, dy, playerX, playerY, depositNpcs, enemies, playRng,
                new ProjectileAndCartLogic.CartHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        damageEnemyThrown(target, x, y, CART_POWER, false);
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        setMessage(Localization.t("msg.roll_spin",
                                Localization.isJapanese()
                                        ? "ショッピングカート" : "shopping cart"));
                        recordEvent("cart_spin");
                    }
                });
        if (res.moved) {
            // 同一カートの旧アニメーションがあれば置き換えて最新の突き飛ばし演出を再生する（Issue #249）
            for (int i = activeCartAnims.size() - 1; i >= 0; i--) {
                if (activeCartAnims.get(i).cart == cart) {
                    activeCartAnims.remove(i);
                }
            }
            activeCartAnims.add(new ProjectileAndCartLogic.CartPushAnim(
                    cart, res, initialFacingLeft));
            if (res.hitCount == 0 && !res.spun) {
                setMessage(Localization.t("msg.cart_push"));
                recordEvent("cart_push");
            }
        }
        return res.moved;
    }

    /** 押せないカートを再押しまたは攻撃で破壊・撤去する（Issue #24）。 */
    private void destroyCart(Floor.Cart cart, int nx, int ny) {
        floor.carts.remove(cart);
        blockedCartTarget = null;
        blockedCartTurn = -1;
        flash(1f, 0.85f, 0.45f);
        attackFlashTimer = 0.2f;
        attackFlashX = nx;
        attackFlashY = ny;
        attackLungeTimer = ATTACK_LUNGE_TIME;
        attackDir = playerFacing;
        slashTimer = SLASH_TIME;
        slashX = nx;
        slashY = ny;
        sfx.playBump();
        setMessage(Localization.t("msg.cart_destroy"));
        recordEvent("cart_destroy");
        turn++;
        enemyTurn();
    }

    /** DPアクション：ヒットアンドアウェイ（2026-12-13決定、DP10%消費）。
     * 向いている方向に1マス開けた先（2マス先）の敵を近接攻撃する。
     * 主人公はその場から動かないので、敵の反撃を受けにくい。
     * 操作は R1＋X（キーボード U＋J）、単押しエイリアスは数字キー6。 */
    private boolean hitAndAway() {
        if (gameOver) {
            return false;
        }
        boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        int dx = DIR_DXY[playerFacing][0];
        int dy = DIR_DXY[playerFacing][1];
        int midX = playerX + dx;
        int midY = playerY + dy;
        int nx = playerX + dx * 2;
        int ny = playerY + dy * 2;
        Enemy target = enemyAt(nx, ny);
        if (!playerStatus.incapacitated()) {
            boolean midWalkable = floor.isWalkable(midX, midY);
            boolean midHasEnemy = enemyAt(midX, midY) != null;
            boolean midHasCart = floor.cartAt(midX, midY) != null;
            boolean midHasNpc = depositNpcs != null && depositNpcs.npcAt(midX, midY) != null;
            boolean blockedByBossBoundary = isBlockedByBossRoomBoundary(
                    floor, playerX, playerY, nx, ny);
            boolean hasTarget = target != null;
            if (!confused && !canHitAndAwayTarget(
                    midWalkable, midHasEnemy, midHasCart, midHasNpc,
                    blockedByBossBoundary, hasTarget)) {
                setMessage(Localization.t(resolveHitAndAwayBlockedMessageKey(
                        midWalkable, midHasEnemy, midHasCart, midHasNpc,
                        blockedByBossBoundary, hasTarget)));
                return false;
            }
            if (dopamine < DOPAMINE_COST_HIT_AND_AWAY) {
                setMessage(Localization.t("msg.dp_not_enough"));
                return false;
            }
        }
        if (!beginPlayerAction()) {
            return true;
        }
        // 混乱中はランダム方向へ攻撃を試み、成立時のみDP消費、対象なし／中間遮蔽／ボス部屋境界時は空振り＋1ターン消費（Issue #133 / #382）。
        if (confused) {
            int[] d = DIR_DXY[playRng.nextInt(DIR_DXY.length)];
            dx = d[0];
            dy = d[1];
            playerFacing = directionOf(dx, dy);
            midX = playerX + dx;
            midY = playerY + dy;
            nx = playerX + dx * 2;
            ny = playerY + dy * 2;
            target = enemyAt(nx, ny);
            setMessage(Localization.t("msg.status_confused"));
            if (!canHitAndAwayTarget(
                    floor.isWalkable(midX, midY),
                    enemyAt(midX, midY) != null,
                    floor.cartAt(midX, midY) != null,
                    depositNpcs != null && depositNpcs.npcAt(midX, midY) != null,
                    isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny),
                    target != null)) {
                sfx.playBump();
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
        }
        addDopamine(-DOPAMINE_COST_HIT_AND_AWAY);
        recordEvent("hit_and_away");
        triggerMovementEffect(combatEffects, sfx, null,
                SkillEffectCatalog.PlayerAction.DP_HIT_AND_AWAY,
                playerX, playerY, nx, ny, true);
        attackEnemyAt(nx, ny, target);
        return true;
    }

    /** DPアクション：体当たり（2026-12-13決定、DP12%消費）。
     * 向いている方向の隣の敵を近接攻撃し、生き残ったら後ろへ飛ばす。
     * 飛距離は敵の体重で決まる（Enemy.knockbackTiles：通常2〜3マス、
     * ボスは重くて1マス）。壁・家具・他の敵に当たったらそこで止まる。
     * 操作は R1＋A（キーボード U＋M）、単押しエイリアスは数字キー7。 */
    boolean tackle() {
        if (gameOver) {
            return false;
        }
        boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        int dx = DIR_DXY[playerFacing][0];
        int dy = DIR_DXY[playerFacing][1];
        int nx = playerX + dx;
        int ny = playerY + dy;
        Enemy target = enemyAt(nx, ny);
        if (!playerStatus.incapacitated()) {
            boolean blockedByBossBoundary = isBlockedByBossRoomBoundary(
                    floor, playerX, playerY, nx, ny);
            if (!confused && !canMeleeOrTackleTarget(blockedByBossBoundary, target != null)) {
                setMessage(Localization.t(resolveMeleeOrTackleBlockedMessageKey(
                        blockedByBossBoundary, target != null)));
                return false;
            }
            if (dopamine < DOPAMINE_COST_TACKLE) {
                setMessage(Localization.t("msg.dp_not_enough"));
                return false;
            }
        }
        if (!beginPlayerAction()) {
            return true;
        }
        // 混乱中はランダム方向へ攻撃を試み、成立時のみDP消費、対象なし／ボス部屋境界時は空振り＋1ターン消費（Issue #133 / #864）。
        if (confused) {
            int[] d = DIR_DXY[playRng.nextInt(DIR_DXY.length)];
            dx = d[0];
            dy = d[1];
            playerFacing = directionOf(dx, dy);
            nx = playerX + dx;
            ny = playerY + dy;
            target = enemyAt(nx, ny);
            setMessage(Localization.t("msg.status_confused"));
            if (!canMeleeOrTackleTarget(
                    isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny),
                    target != null)) {
                sfx.playBump();
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
        }
        addDopamine(-DOPAMINE_COST_TACKLE);
        recordEvent("tackle");
        attackEnemyAt(nx, ny, target, false);
        if (target.isAlive() && enemies.contains(target)) {
            float knockOriginX = target.centerX();
            float knockOriginY = target.centerY();
            int moved = 0;
            // 巨大ボスも全体が1マス移動する（knockbackTiles はボス1マス）。
            int tiles = target.knockbackTiles();
            boolean gimmickTriggered = false;
            boolean gimmickStopped = false;
            while (moved < tiles) {
                int tx = target.x + dx;
                int ty = target.y + dy;
                // 壁・家具・他の敵・ボス部屋の境界で止まる
                // （ボスは部屋から出られず、通常敵は部屋に入れない）。
                if (!canEnemyMoveTo(target, tx, ty)) {
                    break;
                }
                target.x = tx;
                target.y = ty;
                moved++;
                // 吹き飛んだ先のギミック（2026-12-13決定）：
                // 吸着床・地雷・ワープ等で止まり、滑る床では滑り続ける。
                if (processEnemyGimmickOnEnter(target, dx, dy)) {
                    gimmickTriggered = true;
                    gimmickStopped = true;
                    break;
                }
                if (target.isAlive() && enemies.contains(target)
                        && enemyOnSlippery(target)) {
                    gimmickStopped = slideEnemy(target, dx, dy);
                    gimmickTriggered = true;
                    break;
                }
            }
            if (moved > 0 && !gameOver && target.isAlive() && enemies.contains(target)) {
                if (!gimmickStopped) {
                    triggerMovementEffect(combatEffects, sfx, null,
                            SkillEffectCatalog.PlayerAction.DP_TACKLE,
                            knockOriginX, knockOriginY, target.centerX(), target.centerY(), false);
                }
                if (!gimmickTriggered) {
                    setMessage(Localization.t("msg.knocked_back", target.label(), moved));
                }
                if (Math.abs(target.rx - target.x) > 0.001f
                        || Math.abs(target.ry - target.y) > 0.001f) {
                    enqueueRenderWaypoint(target.renderWaypoints, target.x, target.y);
                }
            }
        }
        if (gameOver) {
            return true;
        }
        turn++;
        enemyTurn();
        if (target != null && target.isAlive() && enemies.contains(target)
                && !target.renderWaypoints.isEmpty()) {
            enqueueRenderWaypoint(target.renderWaypoints, target.x, target.y);
        }
        return true;
    }

    /** 主人公がダメージを受けたときのSE。ゲームオーバー時は
     * ゲームオーバー音を優先し、ダメージ音と重ねない。 */
    private void playPlayerDamageSe() {
        sfx.play(gameOver ? SoundEffects.Se.GAME_OVER
                : SoundEffects.Se.DAMAGE);
    }

    /** ゲームオーバーになったときのSE（毒・DP0%歩行など、
     * ダメージ音を鳴らさない経路用）。 */
    private void playGameOverSeIfNeeded() {
        if (gameOver) {
            sfx.play(SoundEffects.Se.GAME_OVER);
        }
    }

    private boolean[] captureTitleUnlockSnapshot() {
        titleSnapshotBuf = encyclopedia.titleUnlockSnapshotInto(titleSnapshotBuf);
        return titleSnapshotBuf;
    }

    /** 新規解放された称号をログと下部2行ボックス（金色）で強調通知する（Issue #181 / #176）。 */
    private void syncAndSaveTitleProgress(boolean[] titlesBefore) {
        List<Encyclopedia.Title> unlocked = encyclopedia.newlyUnlockedSince(titlesBefore);
        if (!unlocked.isEmpty()) {
            encyclopedia.saveToPreferences();
            for (int i = 0; i < unlocked.size(); i++) {
                Encyclopedia.Title title = unlocked.get(i);
                runRecord.recordTitleUnlocked(title);
                if (!titleScreen) {
                    setImportantMessage(Localization.t("enc.title_unlocked_msg", title.label()));
                }
            }
        } else {
            encyclopedia.saveIfTitleStatsDirty();
        }
    }

    private void recordTitleGoldGained(int gold) {
        if (gold <= 0) {
            return;
        }
        boolean[] titlesBefore = captureTitleUnlockSnapshot();
        encyclopedia.titleStats().recordGoldGained(floorNumber, gold);
        syncAndSaveTitleProgress(titlesBefore);
    }

    private void notifyNewlyUnlockedTitles(boolean[] titlesBefore) {
        List<Encyclopedia.Title> unlocked = encyclopedia.newlyUnlockedSince(titlesBefore);
        for (int i = 0; i < unlocked.size(); i++) {
            Encyclopedia.Title title = unlocked.get(i);
            runRecord.recordTitleUnlocked(title);
            setImportantMessage(Localization.t("enc.title_unlocked_msg", title.label()));
        }
    }

    /** 装備・アイテムの入手を記録し、初入手なら永続保存する（Issue #289）。 */
    void recordItemAcquired(Item.Kind kind) {
        if (runRecord.recordItemAcquired(kind)) {
            runRecord.saveToPreferences();
        }
    }

    /**
     * 死亡・リスタート遷移時にストーリー表示状態・復帰フラグ・退場フェード・入力状態を確実にクリアする（Issue #349）。
     * 開いている各種モーダル／メニュー状態のクローズは {@link #closeAllModalsOnScreenReset()} が担当する。
     */
    void clearStoryStateOnScreenReset(boolean clearInputBuffers) {
        storyManager.dismiss();
        returnToDebugMenuAfterStoryBrowse = false;
        if (overlayRenderer != null) {
            overlayRenderer.resetStoryState();
        }
        if (clearInputBuffers) {
            quickActionSelector.reset();
            bufferedMoves.clear();
        }
    }

    /**
     * ゲームオーバー・リスタート遷移時に開いている全モーダル／メニュー状態を確実に閉じる（Issue #352）。
     * ストーリー表示・クイックアクション・先行入力のクリアは {@link #clearStoryStateOnScreenReset(boolean)} が担当する。
     * 新しいモーダル状態を追加した場合は、ここにもクローズ処理を追加すること。
     */
    void closeAllModalsOnScreenReset() {
        closePauseMenu();
        showSettings = false;
        showHelp = false;
        showEncyclopedia = false;
        showInventory = false;
        showInventoryStatus = false;
        showSkills = false;
        showLog = false;
        showShopMenu = false;
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        customShop.reset();
        showStairsConfirm = false;
        debugMenu = false;
        resetDebugMenuHold();
        spriteDebug = false;
    }

    /** ゲームオーバー状態へ遷移する共通処理（死因未指定時のフォールバック、Issue #289 / #352 / #710）。 */
    void triggerGameOver() {
        triggerGameOver(GameOverCause.UNKNOWN, "", 0);
    }

    /** ゲームオーバー状態へ遷移する共通処理（死因・一拍置く待機を保持、Issue #710）。 */
    void triggerGameOver(GameOverCause cause, String sourceName, int damage) {
        playerHp = 0;
        if (!gameOver) {
            gameOverElapsed = 0f;
            gameOverOverlayElapsed = 0f;
            gameOverOverlayShown = false;
            gameOverCause = (cause != null) ? cause : GameOverCause.UNKNOWN;
            gameOverSourceName = (sourceName != null) ? sourceName : "";
            gameOverDamage = Math.max(0, damage);
        }
        gameOver = true;
        closeAllModalsOnScreenReset();
        clearStoryStateOnScreenReset(true);
        encyclopedia.saveIfTitleStatsDirty();
        if (gameOverCause == GameOverCause.UNKNOWN) {
            setMessage(Localization.t("msg.game_over"));
        }
        recordEvent("game_over");
    }

    /**
     * 敵を倒したときの後処理（死亡演出・ドロップ・モンスターハウス音楽・ボス報酬）。
     * attackEnemyAt と throwDartAt から共通で使う。
     */
    private void onEnemyDefeated(Enemy target, int damage) {
        onEnemyDefeated(target, damage, false);
    }

    void onEnemyDefeated(Enemy target, int damage, boolean isThrowKill) {
        sfx.play(SoundEffects.Se.ENEMY_DEFEAT);
        // 敵を倒すとドーパミン回復（2026-12-13決定。ボスは多め）。
        addDopamine(target.isBoss ? DOPAMINE_PER_BOSS_KILL : DOPAMINE_PER_KILL);
        spawnDeathParticles(target);
        enemies.remove(target);
        boolean[] titlesBefore = captureTitleUnlockSnapshot();
        boolean wasFirstDefeat = encyclopedia.defeatsOf(target.kind) == 0;
        boolean detailUnlocked = encyclopedia.recordDefeat(target.kind, playRng);
        encyclopedia.titleStats().recordEnemyDefeated(floorNumber, target.isBoss, dopamine, isThrowKill);
        runRecord.recordEnemyDefeat(target.kind, target.isBoss, wasFirstDefeat);
        encyclopedia.saveToPreferences();
        notifyNewlyUnlockedTitles(titlesBefore);
        if (target.isBoss) {
            // ボスを倒すと良いアイテムをその場に落とす。
            Item.Kind[] loot = {Item.Kind.FRYING_PAN, Item.Kind.JACKET, Item.Kind.SWEETS};
            Item.Kind drop = loot[playRng.nextInt(loot.length)];
            dropItemAtOrNear(drop, target.x, target.y);
            setMessage(Localization.t("msg.defeated_boss",
                    target.label(), drop.label()));
            if (isBossFloor && !bossAlive()) {
                // Issue #800 / #801: 撃破で入口の封鎖と奥の扉の施錠を両方解く。
                syncBossDoors();
                setImportantMessage(Localization.t(floor.hasBossExitRoom
                        ? "msg.boss_defeated_doors_open"
                        : "msg.boss_defeated_exit_unlocked"));
            }
            recordEvent("defeated_boss");
            storyManager.triggerBossDefeated(target.kind);
            updateMusic();
        } else {
            // Q28(a)：倒したときもダメージを表示する（msg.defeated_with_damage）。
            // ボスを倒したときはドロップ情報が大事なので msg.defeated_boss のまま。
            setMessage(Localization.t("msg.defeated_with_damage",
                    target.label(), damage, target.label()));
            recordEvent("defeated");
            // アイテムドロップ（2026-12-07決定）：盗品の返却か低確率の消耗品ドロップ。
            handleEnemyDrop(target);
            // モンスターハウスの中の敵を倒しきったらボス曲から戻る。
            if (monsterHouseMusic && !monsterHouseHasEnemies()) {
                monsterHouseMusic = false;
                updateMusic();
            }
        }
        if (detailUnlocked) {
            setMessage(Localization.t("enc.detail_unlocked", target.kind.label()));
        }
        // 経験値を得る（手順4：2026-12-09決定の組み合わせ案）。
        // 敵1体で 5＋階、ボスは×5。レベルアップしたら最大HPの上昇分だけ回復（シレン・トルネコ式）。
        int exp = 5 + floorNumber;
        if (target.isBoss) {
            exp *= 5;
        }
        // お金ドロップ（Q38・決定71：Phase 1。Issue #196 で10倍＋円表記。Issue #238 で 75F 狂った副店長に金庫ボーナス追加）。
        int gold = calculateEnemyGoldDrop(target.kind, target.isBoss, floorNumber, playRng.nextInt(3));
        playerGold += gold;
        recordTitleGoldGained(gold);
        setMessage(Localization.t("msg.gold_gained", Localization.formatCurrency(gold)));
        recordEvent("gold_gained");

        int levelsGained = gainExp(exp);
        if (levelsGained > 0) {
            onLevelUp(levelsGained);
        }
    }

    /** 75F 狂った副店長（金庫イベント）撃破時の追加通貨ボーナス（Issue #238）。 */
    static final int MAD_ASSISTANT_MANAGER_VAULT_BONUS_GOLD = 10000;

    /** 敵撃破時の獲得通貨量を計算する（75F 狂った副店長はセリフに合わせた多額ボーナスを加算）。 */
    static int calculateEnemyGoldDrop(Enemy.Kind kind, boolean isBoss, int floorNumber, int rngRoll0To2) {
        int gold = (2 + floorNumber + rngRoll0To2) * 10;
        if (isBoss) {
            gold *= 5;
            if (kind == Enemy.Kind.MAD_ASSISTANT_MANAGER) {
                gold += MAD_ASSISTANT_MANAGER_VAULT_BONUS_GOLD;
            }
        }
        return gold;
    }

    /** 経験値を加算する。上がったレベル数を返す（複数レベル上がることもある）。 */
    int gainExp(int amount) {
        playerExp += amount;
        int gained = 0;
        while (playerLevel < MAX_LEVEL && playerExp >= expForLevel(playerLevel + 1)) {
            playerLevel++;
            gained++;
        }
        return gained;
    }

    /** レベルアップ時の処理：最大HPの上昇分だけHPを回復し（シレン・トルネコ式）、
     * メッセージを出してジングルを鳴らす。複数レベル上がった場合は上昇分×レベル数だけ回復する。
     * 既にHPが満タンの場合は回復量0で、メッセージもHP回復なしの文言になる。 */
    private void onLevelUp(int levelsGained) {
        int recovered = Math.max(0, Math.min(playerMaxHp() - playerHp, HP_PER_LEVEL * levelsGained));
        playerHp += recovered;
        if (recovered > 0) {
            setMessage(Localization.t("msg.level_up", playerLevel, recovered));
        } else {
            setMessage(Localization.t("msg.level_up_full", playerLevel));
        }
        sfx.playLevelUp();
        recordEvent("level_up");
    }

    /**
     * 敵を倒したときのアイテムドロップ。
     * 盗品を持っている敵は盗んだものを必ず全て落として返す（2026-12-07決定）。
     * それ以外の通常モブは、敵種ごとの関連アイテムをレアリティ値 R で
     * 決まる率（Item.dropChanceForRarity）で落とす（2026-12-13決定）。
     * 関連アイテムの R がその階の出現上限を超える場合は落とさない。
     */
    private boolean returnStolenItems(Enemy target, boolean showMessage) {
        if (target.stolenItems.isEmpty()) {
            return false;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < target.stolenItems.size(); i++) {
            Item stolen = target.stolenItems.get(i);
            dropItemAtOrNear(stolen, target.x, target.y);
            if (i > 0) {
                names.append(Localization.isJapanese() ? "、" : ", ");
            }
            names.append(stolen.kind.label());
        }
        target.stolenItems.clear();
        if (showMessage) {
            setMessage(Localization.t("msg.stolen_returned", names.toString()));
        }
        recordEvent("stolen_returned");
        return true;
    }

    private void handleEnemyDrop(Enemy target) {
        if (returnStolenItems(target, true)) {
            return;
        }
        Item.Kind drop = Item.relatedDropKind(target.kind);
        if (Item.canAppearOnFloor(drop, floorNumber)
                && playRng.nextDouble() < Item.dropChanceForRarity(drop.rarity)) {
            dropItemAtOrNear(drop, target.x, target.y);
            setMessage(Localization.t("msg.drop", target.label(), drop.label()));
            recordEvent("drop");
        }
    }

    /**
     * アイテムを指定マスに落とす。すでにアイテムがあるマスなら、周囲8マスの
     * 歩行可能で敵・アイテムのないマスを探す。見つからなければそのまま置く
     * （同じマスのアイテムは踏むたびに1つずつ拾える）。
     */
    private void dropItemAtOrNear(Item.Kind kind, int x, int y) {
        dropItemAtOrNear(new Item(kind, x, y), x, y);
    }

    /** 既存の Item インスタンス（割引シールなどの状態を含む）を指定マスまたは周囲に落とす。
     * ショッピングカートのあるマスには落とさない（カートの下に埋まって拾えなくなるため。Issue #82）。 */
    private void dropItemAtOrNear(Item item, int x, int y) {
        placeItemAtOrNear(item, x, y, floor, enemies, items, depositNpcs);
    }

    /** 既存の Item インスタンスを指定マスまたは周囲の空き歩行可能マスへ配置する（単体テスト用の純粋ヘルパー）。 */
    static void placeItemAtOrNear(Item item, int x, int y, Floor floor,
            List<Enemy> enemies, List<Item> items, DepositNpc depositNpcs) {
        if (GimmickLogic.itemAt(items, x, y) == null && floor.cartAt(x, y) == null
                && (depositNpcs == null || depositNpcs.npcAt(x, y) == null)) {
            item.x = x;
            item.y = y;
            items.add(item);
            return;
        }
        // ボス部屋外（入口タイル含む）からのドロップが近傍探索でボス部屋内へはみ出さないようにする（Issue #379）。
        boolean originInBossRoom = floor.isInBossRoom(x, y);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = x + dx;
                int ny = y + dy;
                if (!floor.isWalkable(nx, ny)) {
                    continue;
                }
                if (!originInBossRoom && floor.isInBossRoom(nx, ny)) {
                    continue;
                }
                if (GimmickLogic.enemyAt(enemies, nx, ny) != null
                        || GimmickLogic.itemAt(items, nx, ny) != null
                        || floor.cartAt(nx, ny) != null
                        || (depositNpcs != null && depositNpcs.npcAt(nx, ny) != null)) {
                    continue;
                }
                item.x = nx;
                item.y = ny;
                items.add(item);
                return;
            }
        }
        item.x = x;
        item.y = y;
        items.add(item);
    }

    /**
     * モンスターハウス領域内に未入室の部屋（暗闇）が含まれているかを返す（Issue #709）。
     * 部屋外の通路に立っただけで、中身が見えないまま演出が先行するのを防ぐために使用する。
     */
    static boolean hasUnenteredRoomInMonsterHouse(Floor floor) {
        if (floor == null || !floor.hasMonsterHouse) {
            return false;
        }
        int x0 = Math.max(0, floor.mhX0);
        int x1 = Math.min(floor.w - 1, floor.mhX1);
        int y0 = Math.max(0, floor.mhY0);
        int y1 = Math.min(floor.h - 1, floor.mhY1);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (floor.isWalkable(x, y) && floor.isInUnenteredRoom(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * モンスターハウス演出を開始すべきか判定する（Issue #709）。
     * - 入り口（ドア）マスに立っただけでは開始しない（部屋内がまだ暗いままのため）。
     * - 部屋の中へ一歩入った時点で、モンスターハウス範囲内または同室内にモンスターハウスの
     *   敵がいる場合に開始する。
     * - 部屋外（通路・オープンエリア）では範囲内に入ったとき開始するが、範囲内に未入室の
     *   暗い部屋が含まれ、かつ可視済みのモンスターハウス敵がいない場合は先行発火させない。
     */
    static boolean shouldTriggerMonsterHouseEntry(
            Floor floor, List<Enemy> enemies, int playerX, int playerY,
            boolean monsterHouseAnnounced) {
        if (floor == null || !floor.hasMonsterHouse || monsterHouseAnnounced
                || !floor.inBounds(playerX, playerY)) {
            return false;
        }
        if (floor.doors[playerX][playerY]) {
            return false;
        }
        boolean inBoundsRect = playerX >= floor.mhX0 && playerX <= floor.mhX1
                && playerY >= floor.mhY0 && playerY <= floor.mhY1;
        int playerRoom = floor.roomId[playerX][playerY];
        if (playerRoom >= 0) {
            if (inBoundsRect) {
                return true;
            }
            if (enemies != null) {
                for (int i = 0; i < enemies.size(); i++) {
                    Enemy e = enemies.get(i);
                    if (e == null) {
                        continue;
                    }
                    if (e.x + e.tileWidth() - 1 >= floor.mhX0 && e.x <= floor.mhX1
                            && e.y + e.tileHeight() - 1 >= floor.mhY0 && e.y <= floor.mhY1
                            && floor.inBounds(e.x, e.y)
                            && floor.roomId[e.x][e.y] == playerRoom) {
                        return true;
                    }
                }
            }
            return false;
        }
        if (!inBoundsRect) {
            return false;
        }
        if (!hasUnenteredRoomInMonsterHouse(floor)) {
            return true;
        }
        if (enemies != null) {
            for (int i = 0; i < enemies.size(); i++) {
                Enemy e = enemies.get(i);
                if (e == null) {
                    continue;
                }
                if (e.x + e.tileWidth() - 1 >= floor.mhX0 && e.x <= floor.mhX1
                        && e.y + e.tileHeight() - 1 >= floor.mhY0 && e.y <= floor.mhY1) {
                    for (int dy = 0; dy < e.tileHeight(); dy++) {
                        for (int dx = 0; dx < e.tileWidth(); dx++) {
                            int ex = e.x + dx;
                            int ey = e.y + dy;
                            if (floor.inBounds(ex, ey) && floor.visited[ex][ey]
                                    && !floor.isInUnenteredRoom(ex, ey)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /**
     * モンスターハウスに入ったかどうかを調べる。初めて入ったときにだけ
     * メッセージ・イベント・BGM を開始する（Issue #709：入り口マスではなく
     * 一歩部屋に入って中が見えたタイミングで開始する）。
     */
    void checkMonsterHouseEntry() {
        if (!shouldTriggerMonsterHouseEntry(floor, enemies, playerX, playerY, monsterHouseAnnounced)) {
            return;
        }
        monsterHouseAnnounced = true;
        setMessage(Localization.t("msg.monster_house"));
        recordEvent("monster_house");
        // モンスターハウスに入ったら、中に敵がいるときだけボス曲に切り替える（Issue #115）。
        if (monsterHouseHasEnemies()) {
            monsterHouseMusic = true;
            updateMusic();
        }
    }

    /**
     * 施設に入ったかどうかを調べる。初めて入ったときにだけメッセージで知らせる。
     * 案内所（Q6決定）：階段の方角と距離を教える。トイレは表示のみ
     * （安全地帯は2026-12-13に廃止）。
     */
    /**
     * 現在座標で中央部屋名バナーを表示すべきタイトルを返す（Issue #447）。
     * 入口を持つ閉空間（roomId >= 0、ボス部屋除く）へそのフロアで初めて入ったときのみ
     * 施設名またはテナント店種名を返し、通路・広い空間・再入室時は null を返す。
     */
    static String resolveRoomEntryBannerTitle(Floor floor, int x, int y,
            java.util.Set<Integer> announcedRoomIds) {
        if (floor == null || !floor.inBounds(x, y)) {
            return null;
        }
        int rid = floor.roomId[x][y];
        if (rid < 0) {
            return null;
        }
        if (announcedRoomIds != null && announcedRoomIds.contains(rid)) {
            return null;
        }
        RoomInfo info = floor.roomInfoById(rid);
        if (info == null) {
            return null;
        }
        String title = info.bannerTitle();
        if (title == null) {
            return null;
        }
        if (announcedRoomIds != null) {
            announcedRoomIds.add(rid);
        }
        return title;
    }

    private void checkFacilityEntry() {
        String roomBanner = resolveRoomEntryBannerTitle(floor, playerX, playerY, announcedRoomIds);
        if (roomBanner != null) {
            notificationBanner.showCenter(floorNumber + "F", roomBanner);
        }
        FacilityPlacement fp = facilityAt(playerX, playerY);
        if (fp != currentFacility) {
            currentFacility = fp;
        }
        if (fp == null) {
            Prop p = propAt(playerX, playerY);
            if (p != null && p.kind == Sprites.Prop.VENDING) {
                setMessage(Localization.t("shop.vending_hint"));
            }
            return;
        }
        if (fp.kind == Facility.FOOD_COURT) {
            Prop p = propAt(playerX, playerY);
            if (p != null && p.kind == Sprites.Prop.VENDING) {
                setMessage(Localization.t("shop.food_court_hint"));
            }
        }
        if (fp.kind == Facility.TOILET && !toiletAnnounced) {
            toiletAnnounced = true;
            setMessage(Localization.t("msg.toilet"));
            recordEvent("toilet");
        }
    }

    /** プレイヤーが立っている施設（なければ null）。 */
    private FacilityPlacement facilityAt(int x, int y) {
        if (floor == null || floor.facilities == null) {
            return null;
        }
        for (FacilityPlacement fp : floor.facilities) {
            if (x >= fp.x0 && x <= fp.x1 && y >= fp.y0 && y <= fp.y1) {
                return fp;
            }
        }
        return null;
    }

    /** 方角を8方位の名前で返す（dx, dy はプレイヤーから見た先への差）。 */
    private static String compassName(int dx, int dy) {
        int sx = dx == 0 ? 0 : (dx > 0 ? 1 : -1);
        int sy = dy == 0 ? 0 : (dy > 0 ? 1 : -1);
        if (sx == 0 && sy == -1) {
            return Localization.t("dir.n");
        }
        if (sx == 1 && sy == -1) {
            return Localization.t("dir.ne");
        }
        if (sx == 1 && sy == 0) {
            return Localization.t("dir.e");
        }
        if (sx == 1 && sy == 1) {
            return Localization.t("dir.se");
        }
        if (sx == 0 && sy == 1) {
            return Localization.t("dir.s");
        }
        if (sx == -1 && sy == 1) {
            return Localization.t("dir.sw");
        }
        if (sx == -1 && sy == 0) {
            return Localization.t("dir.w");
        }
        // sx == -1 && sy == -1（dx = dy = 0 は階段が施設内にないため実質起きない）。
        return Localization.t("dir.nw");
    }

    /**
     * 今いるマスにアイテムがあれば拾う（移動の一部として1ターンを消費済み）。
     * 持ち物がいっぱいのときは拾わず、その場に残してメッセージで知らせる。
     */
    private void pickUpItem() {
        Item it = itemAt(playerX, playerY);
        if (it == null) {
            return;
        }
        Item.AddResult res = Item.addToInventory(inventory, it, MAX_INVENTORY);
        if (res == Item.AddResult.FULL) {
            setMessage(Localization.t("msg.inv_full_pickup", it.kind.label()));
            return;
        }
        if (res == Item.AddResult.MAX_CARRY) {
            setMessage(Localization.t("msg.inv_max_carry", it.kind.label()));
            return;
        }
        if (res == Item.AddResult.ADDED_ALL) {
            items.remove(it);
        }
        addPickupEffect(it.kind, it.x, it.y);
        sfx.play(SoundEffects.Se.ITEM_GET);
        recordItemAcquired(it.kind);
        recordRecentActivity(it.kind, "picked");
        setMessage(Localization.t("msg.picked_up", it.kind.label()));
        recordEvent("picked_up");
    }

    /**
     * 持ち物一覧で選んだアイテムを使う／装備する。1ターン消費する。
     * 回復アイテムなら使ってHPを回復する。武器・防具なら装備する。
     * 装備中のものと交換する場合は古い装備が持ち物に戻る。
     * 装備交換は持ち物が満杯でも許可する（個数が増えないため。Issue #76）。
     * 使えたら true、何もしなければ false を返す。
     */
    boolean useItem(int index) {
        return useItem(index, true);
    }

    /** アイテムを使う・装備する。record が true なら「最近使ったもの」に記録する。 */
    private boolean useItem(int index, boolean record) {
        if (gameOver || index < 0 || index >= inventory.size()) {
            return false;
        }
        Item it = inventory.get(index);
        if (!beginPlayerAction()) {
            showInventory = false;
            return true;
        }
        if (record) {
            recordRecent(it.kind);
        }
        // 自分に付ける状態異常アイテム（カフェイン錠：倍速。2026-12-13決定）。
        if (it.kind.statusKind != null && it.kind.statusSelf) {
            inventory.remove(index);
            recordRecentActivity(it.kind, "used");
            if (it.kind.category() == Item.Category.GADGET) {
                boolean[] titlesBefore = captureTitleUnlockSnapshot();
                encyclopedia.titleStats().recordGadgetUse();
                syncAndSaveTitleProgress(titlesBefore);
            }
            applyStatusToPlayer(it.kind.statusKind, it.kind.statusDuration);
            turn++;
            enemyTurn();
            showInventory = false;
            return true;
        }
        if (it.kind.type == Item.Type.CONSUMABLE) {
            int before = playerHp;
            // 割引シール付きなら回復量は半分（Item.effectiveHeal）。
            playerHp = Math.min(playerMaxHp(), playerHp + it.effectiveHeal());
            // 刺激物（ドリンク・スイーツ）はドーパミンも回復する（2026-12-13決定）。
            float dopamineBefore = dopamine;
            addDopamine(it.effectiveDopamine());
            inventory.remove(index);
            recordRecentActivity(it.kind, "used");
            if (it.effectiveDopamine() > 0) {
                setRecoveryMessage(formatConsumableUsedMessage(
                        it.kind.label(),
                        it.effectiveHeal(),
                        playerHp - before,
                        (int) Math.round(dopamine - dopamineBefore)));
            } else {
                setRecoveryMessage(Localization.t("msg.used", it.kind.label(), playerHp - before));
            }
            recordEvent("used");
            // 正面アクション（2026-12-13承認、Issue #290更新）：ドリンクは飲む、
            // おにぎり・ハンバーガー・スイーツは食べる。固定アイテム作り込みのため
            // 使用アイテムと絵が一致するものだけに付ける。
            if (it.kind == Item.Kind.DRINK || it.kind == Item.Kind.ENERGY_DRINK) {
                startHeroAction("drink");
                sfx.play(SoundEffects.Se.ITEM_DRINK);
            } else if (it.kind.isEatAction()) {
                startHeroAction("eat");
                sfx.play(SoundEffects.Se.ITEM_EAT);
            }
            turn++;
            enemyTurn();
            // タスク48：使った後は持ち物画面を自動で閉じる（開いたままだと
            // 空の持ち物が表示されて分かりにくいため）。失敗時は開いたまま。
            showInventory = false;
            return true;
        }
        // ダーツを投げる（指定したダーツを使う。投げたダーツは消える）。
        // recordRecent は上で record フラグに応じて処理済みのため、ここでは重複更新しない（Issue #111）。
        if (it.kind.type == Item.Type.ARROW) {
            if (throwDartAt(index, false)) {
                turn++;
                enemyTurn();
                // タスク48：使った後は持ち物画面を自動で閉じる（開いたままだと
                // 空の持ち物が表示されて分かりにくいため）。
                showInventory = false;
                return true;
            }
            return false;
        }
        // 武器・防具の装備（交換：持ち物が満杯でも個数が増えないため許可。Issue #76）
        // 交換時は元スロットへ戻してリスト位置が飛ばないようにする（Issue #482）。
        boolean isWeapon = it.kind.type == Item.Type.WEAPON;
        Item current = isWeapon ? equippedWeapon : equippedArmor;
        if (current != null) {
            inventory.set(index, current);
        } else {
            inventory.remove(index);
        }
        if (isWeapon) {
            equippedWeapon = it;
        } else {
            equippedArmor = it;
        }
        recordRecentActivity(it.kind, "equipped");
        sfx.play(SoundEffects.Se.EQUIP);
        setMessage(Localization.t("msg.equipped", it.kind.label()));
        recordEvent("equipped");
        turn++;
        enemyTurn();
        // Issue #482：装備後はリスト表示を維持し、敵ターンで gameOver になったときだけ強制クローズする。
        if (gameOver) {
            showInventory = false;
        }
        return true;
    }

    /**
     * 持ち物一覧画面の表示用統合リスト（装備中の武器・防具＋未装備の持ち物、Issue #482 案A）。
     * {@code inventory} 本体は変更せず、表示・選択対象のみ統合する。
     */
    static List<Item> buildInventoryMenuItems(List<Item> inventory,
                                              Item equippedWeapon,
                                              Item equippedArmor) {
        return DepositNpc.buildMenuItems(inventory, equippedWeapon, equippedArmor);
    }

    /** 持ち物一覧の表示順を現在の装備・持ち物集合と同期する（既出アイテムの位置を維持。Issue #501）。 */
    static void syncInventoryDisplayOrder(List<Item> order, List<Item> inventory,
                                          Item equippedWeapon, Item equippedArmor) {
        if (order.isEmpty()) {
            if (equippedWeapon != null) {
                order.add(equippedWeapon);
            }
            if (equippedArmor != null && equippedArmor != equippedWeapon) {
                order.add(equippedArmor);
            }
            if (inventory != null) {
                for (int i = 0; i < inventory.size(); i++) {
                    Item it = inventory.get(i);
                    if (it != null && !DepositNpc.containsIdentity(order, it)) {
                        order.add(it);
                    }
                }
            }
            return;
        }
        for (int i = order.size() - 1; i >= 0; i--) {
            Item it = order.get(i);
            boolean exists = (it == equippedWeapon) || (it == equippedArmor)
                    || (inventory != null && DepositNpc.containsIdentity(inventory, it));
            if (!exists) {
                order.remove(i);
            }
        }
        if (inventory != null) {
            for (int i = 0; i < inventory.size(); i++) {
                Item it = inventory.get(i);
                if (it != null && !DepositNpc.containsIdentity(order, it)) {
                    order.add(it);
                }
            }
        }
        if (equippedWeapon != null && !DepositNpc.containsIdentity(order, equippedWeapon)) {
            order.add(equippedWeapon);
        }
        if (equippedArmor != null && !DepositNpc.containsIdentity(order, equippedArmor)) {
            order.add(equippedArmor);
        }
    }

    /** 整理ソート用のカテゴリ優先度（武器→防具→投擲→ガジェット→消耗品、Issue #501）。 */
    static int inventorySortCategoryRank(Item.Category category) {
        if (category == Item.Category.WEAPON) return 0;
        if (category == Item.Category.ARMOR) return 1;
        if (category == Item.Category.RANGED) return 2;
        if (category == Item.Category.GADGET) return 3;
        return 4;
    }

    /**
     * 持ち物一覧の自動並べ替え比較（Issue #501 / #773）。
     * 装備中（武器→防具）→ カテゴリ順 → 名前順 → kind順 → 強化値降順 → 個数降順 → 魔改造済み優先
     * → 内部連番（{@link Item#sortOrderId} 昇順）の安定タイブレーク。
     */
    static int compareInventoryItems(Item a, Item b, Item equippedWeapon, Item equippedArmor) {
        int eqA = (a == equippedWeapon) ? 0 : (a == equippedArmor ? 1 : 2);
        int eqB = (b == equippedWeapon) ? 0 : (b == equippedArmor ? 1 : 2);
        if (eqA != eqB) {
            return eqA - eqB;
        }
        int catA = inventorySortCategoryRank(a.kind.category());
        int catB = inventorySortCategoryRank(b.kind.category());
        if (catA != catB) {
            return catA - catB;
        }
        int nameCmp = a.kind.label().compareTo(b.kind.label());
        if (nameCmp != 0) {
            return nameCmp;
        }
        int kindCmp = a.kind.ordinal() - b.kind.ordinal();
        if (kindCmp != 0) {
            return kindCmp;
        }
        if (a.enhanceLevel != b.enhanceLevel) {
            return b.enhanceLevel - a.enhanceLevel;
        }
        if (a.count != b.count) {
            return b.count - a.count;
        }
        int modA = CustomShop.isCustomized(a) ? 0 : 1;
        int modB = CustomShop.isCustomized(b) ? 0 : 1;
        if (modA != modB) {
            return modA - modB;
        }
        return a.sortOrderId < b.sortOrderId ? -1 : (a.sortOrderId > b.sortOrderId ? 1 : 0);
    }

    /**
     * 持ち物一覧を「装備中（武器→防具）→ カテゴリ順 → 名前・強化値順（降順）→ 個数降順 → 魔改造済み優先
     * → 安定タイブレーク」で常時自動並べ替えする（Issue #773）。
     * 描画ループから呼ばれてもヒープ割り当てが発生しないようインプレース挿入ソートを使う。
     */
    static void sortInventoryOrder(List<Item> order, List<Item> inventory,
                                   Item equippedWeapon, Item equippedArmor) {
        syncInventoryDisplayOrder(order, inventory, equippedWeapon, equippedArmor);
        int n = order.size();
        for (int i = 1; i < n; i++) {
            Item key = order.get(i);
            int j = i - 1;
            while (j >= 0 && compareInventoryItems(order.get(j), key, equippedWeapon, equippedArmor) > 0) {
                order.set(j + 1, order.get(j));
                j--;
            }
            if (j + 1 != i) {
                order.set(j + 1, key);
            }
        }
    }

    /**
     * 強さの内訳サブ枠切替キー（Issue #511 / #519）かどうか。
     * <p>ゲームパッドのトリガー（R2/L2）・バンパー（R1/L1）、キーボード R、および
     * Web 版ゲームパッド合成キー（{@code Keys.Y}=L1 / {@code Keys.U}=R1）を受け付ける。
     * ゲームパッド Y ボタン（{@code BUTTON_Y} / {@code Keys.H}）は未割り当てのため含めない。</p>
     */
    static boolean isInventoryStatusKey(int keycode) {
        return keycode == Input.Keys.BUTTON_R2
                || keycode == Input.Keys.BUTTON_L2
                || keycode == Input.Keys.BUTTON_R1
                || keycode == Input.Keys.BUTTON_L1
                || keycode == Input.Keys.R
                || keycode == Input.Keys.U
                || keycode == Input.Keys.Y;
    }

    /** 現在の持ち物一覧画面の表示用統合リスト（常時自動並べ替え済み）を返す（Issue #482 / #773）。 */
    List<Item> inventoryMenuItems() {
        sortInventoryOrder(inventoryDisplayOrder, inventory, equippedWeapon, equippedArmor);
        return inventoryDisplayOrder;
    }

    /**
     * 持ち物一覧画面（統合ビュー）の項目を決定する（Issue #482 / #773）。
     * 装備中アイテムを再選択した場合は装備を外し、未装備アイテムは従来どおり {@link #useItem(int)} を呼ぶ。
     * 自動並べ替えで並びが変わっても操作対象アイテムへカーソルを追従させ、消費等で消えた場合は
     * 同位置（末尾なら1つ前）へフォールバックする。
     */
    boolean activateInventoryMenuItem(int displayIndex) {
        if (gameOver) {
            return false;
        }
        List<Item> display = inventoryMenuItems();
        if (displayIndex < 0 || displayIndex >= display.size()) {
            return false;
        }
        Item target = display.get(displayIndex);
        if (target == equippedWeapon) {
            boolean ok = unequipItem(true);
            if (ok && showInventory) {
                focusInventoryMenuItem(target);
                clampSelectedItem();
            }
            return ok;
        }
        if (target == equippedArmor) {
            boolean ok = unequipItem(false);
            if (ok && showInventory) {
                focusInventoryMenuItem(target);
                clampSelectedItem();
            }
            return ok;
        }
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.get(i) == target) {
                boolean ok = useItem(i, true);
                if (ok && showInventory) {
                    focusInventoryMenuItem(target);
                    clampSelectedItem();
                }
                return ok;
            }
        }
        return false;
    }

    /** 並び順が変わる初回装備・装備解除後に、操作対象アイテムの新しい表示位置へカーソルを追従させる（Issue #482）。 */
    private void focusInventoryMenuItem(Item target) {
        if (target == null) {
            return;
        }
        List<Item> after = inventoryMenuItems();
        for (int i = 0; i < after.size(); i++) {
            if (after.get(i) == target) {
                selectedItem = i;
                return;
            }
        }
    }

    /**
     * 装備中の武器または防具を外して持ち物へ戻す（Issue #482）。
     * 持ち物が満杯の場合はメッセージを出してターン消費なしで止める。
     */
    boolean unequipItem(boolean weapon) {
        Item current = weapon ? equippedWeapon : equippedArmor;
        if (gameOver || current == null) {
            return false;
        }
        if (inventory.size() >= MAX_INVENTORY) {
            sfx.playCancel();
            setMessage(Localization.t("msg.inv_full_unequip"));
            return false;
        }
        if (!beginPlayerAction()) {
            showInventory = false;
            return true;
        }
        if (weapon) {
            equippedWeapon = null;
        } else {
            equippedArmor = null;
        }
        inventory.add(0, current);
        sfx.play(SoundEffects.Se.EQUIP);
        setMessage(Localization.t("msg.unequipped", current.kind.label()));
        recordEvent("unequipped");
        turn++;
        enemyTurn();
        if (gameOver) {
            showInventory = false;
        }
        return true;
    }

    private boolean waitTurn() {
        if (gameOver) {
            return false;
        }
        if (!beginPlayerAction()) {
            return true;
        }
        cancelConsumeHeroAction();
        turn++;
        pendingTurnAction = TURN_ACTION_WAIT;
        enemyTurn();
        return true;
    }

    /** A単押しによる1ターン待機（Issue #332）。
     * 誤爆に気づけるよう、メッセージ「待機した」・小さな足踏みモーション・控えめなSEを添える。 */
    private boolean waitTurnWithFeedback() {
        if (gameOver) {
            return false;
        }
        if (!beginPlayerAction()) {
            return true;
        }
        cancelConsumeHeroAction();
        waitHopTimer = WAIT_HOP_TIME;
        sfx.playWait();
        setMessage(Localization.t("msg.waited"));
        turn++;
        pendingTurnAction = TURN_ACTION_WAIT;
        enemyTurn();
        return true;
    }

    // ============ 操作（Q8/Q9/Q11/Q12/Q13：長押し・修飾ボタン） ============

    // Issue #587: 毎フレーム入力判定のゼロアロケーション用定数（読み取り専用・外部非公開）。
    private static final int[] DELTA_UP = {0, -1};
    private static final int[] DELTA_DOWN = {0, 1};
    private static final int[] DELTA_LEFT = {-1, 0};
    private static final int[] DELTA_RIGHT = {1, 0};
    private static final int[] DELTA_UP_LEFT = {-1, -1};
    private static final int[] DELTA_UP_RIGHT = {1, -1};
    private static final int[] DELTA_DOWN_LEFT = {-1, 1};
    private static final int[] DELTA_DOWN_RIGHT = {1, 1};
    private static final int[] DIAGONAL_KEYS = {
            Input.Keys.Q, Input.Keys.E, Input.Keys.Z, Input.Keys.C
    };
    private static final int[] CARDINAL_KEYS = {
            Input.Keys.UP, Input.Keys.DOWN,
            Input.Keys.LEFT, Input.Keys.RIGHT,
            Input.Keys.W, Input.Keys.X, Input.Keys.A, Input.Keys.D
    };
    private static final int[] FACING_KEYS = {
            Input.Keys.UP, Input.Keys.DOWN,
            Input.Keys.LEFT, Input.Keys.RIGHT,
            Input.Keys.W, Input.Keys.X, Input.Keys.A, Input.Keys.D,
            Input.Keys.Q, Input.Keys.E, Input.Keys.Z, Input.Keys.C
    };
    /** {@link #heldDirection()} / {@link #heldFacingDirection()} の再利用バッファ（呼び出し側で保持・変更禁止）。 */
    private final int[] heldDirectionBuf = new int[2];
    private final int[] heldFacingDirectionBuf = new int[2];

    /** 方向キーの移動量を返す（方向キーでなければ null）。
     * 返却配列は共有の読み取り専用静的配列のため、呼び出し側で絶対に変更しないこと（Issue #587）。
     * 2026-12-08 キーボード配置変更：下は X キー（S は待機になった）。 */
    private static int[] directionDelta(int keycode) {
        switch (keycode) {
            case Input.Keys.UP:
            case Input.Keys.W:
                return DELTA_UP;
            case Input.Keys.DOWN:
            case Input.Keys.X:
                return DELTA_DOWN;
            case Input.Keys.LEFT:
            case Input.Keys.A:
                return DELTA_LEFT;
            case Input.Keys.RIGHT:
            case Input.Keys.D:
                return DELTA_RIGHT;
            case Input.Keys.Q:
                return DELTA_UP_LEFT;
            case Input.Keys.E:
                return DELTA_UP_RIGHT;
            case Input.Keys.Z:
                return DELTA_DOWN_LEFT;
            case Input.Keys.C:
                return DELTA_DOWN_RIGHT;
            default:
                return null;
        }
    }

    /** 方向キー（Q/E/Z/C の斜めを含む）かどうか。 */
    private static boolean isDirectionKey(int keycode) {
        return directionDelta(keycode) != null;
    }

    /** ダッシュに関わるキー（Bボタン／Nキー または方向キー）かどうか。 */
    private boolean isDashKey(int keycode) {
        return keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                || isDirectionKey(keycode);
    }

    /** 指定キーが今押されているか。 */
    private boolean isHeld(int keycode) {
        return heldKeys.contains(Integer.valueOf(keycode));
    }

    /** L1ボタン（クイックアクション：DPスキル。キーボードは Y キー）が押されているか。 */
    private boolean isLHeld() {
        return isHeld(Input.Keys.BUTTON_L1) || isHeld(Input.Keys.Y);
    }

    /** Yボタン（向き変更の修飾ボタン。キーボードは H キー）が押されているか。 */
    private boolean isYHeld() {
        return isHeld(Input.Keys.BUTTON_Y) || isHeld(Input.Keys.H);
    }

    /** R1ボタン（斜め移動アシスト。キーボードは U キー）が押されているか（Issue #330）。 */
    private boolean isR1Held() {
        return isHeld(Input.Keys.BUTTON_R1) || isHeld(Input.Keys.U);
    }

    /** Aボタン（決定／攻撃／話す。キーボード・Webパッド合成は M キー）が押されているか（Issue #250 / #314）。 */
    private boolean isAHeld() {
        return isHeld(Input.Keys.BUTTON_A) || isHeld(Input.Keys.M);
    }

    /** Bボタン（キャンセル／ダッシュ。キーボード・Webパッド合成は N キー）が押されているか。 */
    private boolean isBHeld() {
        return isHeld(Input.Keys.BUTTON_B) || isHeld(Input.Keys.N);
    }

    /** 同フレーム同時押しでも A+B 足踏みを優先できるよう、heldKeys に加え実入力の押下状態も参照する（Issue #314）。 */
    private boolean isAHeldForWaitCombo() {
        return isAHeld() || (Gdx.input != null
                && (Gdx.input.isKeyPressed(Input.Keys.BUTTON_A) || Gdx.input.isKeyPressed(Input.Keys.M)));
    }

    /** 同フレーム同時押しでも A+B 足踏みを優先できるよう、heldKeys に加え実入力の押下状態も参照する（Issue #314）。 */
    private boolean isBHeldForWaitCombo() {
        return isBHeld() || (Gdx.input != null
                && (Gdx.input.isKeyPressed(Input.Keys.BUTTON_B) || Gdx.input.isKeyPressed(Input.Keys.N)));
    }

    /**
     * ゲームパッドの待機（トルネコ式 A＋B 同時押し）入力かどうか（Issue #250）。
     * B を押しながら A、または A を押しながら B のどちらの押下順でも成立する。
     * Web 版ゲームパッドの合成キー（M＝A、N＝B）にも対応する。
     */
    static boolean isGamepadWaitCombo(int keycode, boolean aHeld, boolean bHeld) {
        boolean isAKey = keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M;
        boolean isBKey = keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N;
        return (isAKey && bHeld) || (isBKey && aHeld);
    }

    /**
     * A＋B押しっぱなし足踏みの繰り返し間隔（秒、Issue #255）。
     * トルネコ式に、敵が近いほどゆっくりにし、隣接したら止める
     * （押しっぱなしのまま殴られ続ける事故を防ぐ）。
     * 距離はチェビシェフ距離。-1 は繰り返し停止。
     */
    static float holdWaitInterval(int nearestEnemyDistance) {
        if (nearestEnemyDistance <= 1) {
            return -1f;
        }
        if (nearestEnemyDistance == 2) {
            return 0.30f;
        }
        if (nearestEnemyDistance == 3) {
            return 0.15f;
        }
        return 0.07f;
    }

    /** 見えている敵までの最短チェビシェフ距離。いなければ大きな値。
     * 見えていない敵（壁の向こう・未探索）で間隔が変わると索敵に
     * 使えてしまうため、表示済みの敵だけを対象にする。 */
    private int nearestVisibleEnemyDistance() {
        int best = Integer.MAX_VALUE;
        for (Enemy e : enemies) {
            if (!enemyVisible(e)) {
                continue;
            }
            int dx = Math.max(Math.max(e.x - playerX,
                    playerX - (e.x + e.tileWidth() - 1)), 0);
            int dy = Math.max(Math.max(e.y - playerY,
                    playerY - (e.y + e.tileHeight() - 1)), 0);
            best = Math.min(best, Math.max(dx, dy));
        }
        return best;
    }

    /**
     * A＋B高速足踏み（{@code updateHoldWait()}）の1ターン終了後に連続足踏みを停止すべきか（Issue #371）。
     * HP満タン到達では止めず、以下の危険・異常変化・DP0%到達のいずれかで停止する：
     * <ul>
     *   <li>HP減少（{@code hpAfter < hpBefore}：遠距離被弾・毒・地雷等）</li>
     *   <li>通常1ターン自然減衰を超える異常なDP減少
     *       （{@code dopamineBefore - dopamineAfter > GameRules.dopamineDecayPerTurn(dopamineBefore) + 0.01f}）</li>
     *   <li>DP 0% への到達（{@code dopamineBefore > 0f && dopamineAfter <= 0f}）</li>
     *   <li>有害状態異常（睡眠・麻痺・混乱・毒・鈍足）の新規付与
     *       （{@code (harmfulStatusMaskAfter & ~harmfulStatusMaskBefore) != 0}）</li>
     *   <li>毒（{@code POISON}）継続中（回復床や自然回復と相殺されて {@code hpAfter >= hpBefore} の場合も停止）</li>
     * </ul>
     */
    static boolean shouldStopHoldWaitAfterTurn(
            int hpBefore, int hpAfter,
            float dopamineBefore, float dopamineAfter,
            int harmfulStatusMaskBefore, int harmfulStatusMaskAfter) {
        if (hpAfter < hpBefore) {
            return true;
        }
        if (dopamineBefore - dopamineAfter
                > GameRules.dopamineDecayPerTurn(dopamineBefore) + 0.01f) {
            return true;
        }
        if (dopamineBefore > 0f && dopamineAfter <= 0f) {
            return true;
        }
        if ((harmfulStatusMaskAfter & ~harmfulStatusMaskBefore) != 0) {
            return true;
        }
        int poisonBit = 1 << StatusEffect.Kind.POISON.ordinal();
        return (harmfulStatusMaskBefore & poisonBit) != 0;
    }

    void resetHoldWait() {
        holdWaitTimer = 0f;
        holdWaitRepeating = false;
        holdWaitBlocked = false;
    }

    /** A＋B押しっぱなしの高速足踏み（Issue #255 / #371）。方向入力がある間は
     * B＋方向ダッシュを優先するため、ここは方向なしのときだけ呼ばれる。 */
    void updateHoldWait(float delta) {
        if (holdWaitBlocked) {
            return;
        }
        float interval = holdWaitInterval(nearestVisibleEnemyDistance());
        if (interval < 0f) {
            resetHoldWait();
            return;
        }
        holdWaitTimer += delta;
        float threshold = holdWaitRepeating ? interval : HOLD_WAIT_INITIAL_DELAY;
        if (holdWaitTimer >= threshold) {
            holdWaitTimer = 0f;
            holdWaitRepeating = true;
            int hpBefore = playerHp;
            float dopamineBefore = dopamine;
            int harmfulMaskBefore = harmfulStatusMask(playerStatus);
            boolean acted = waitTurn();
            recordLastAction("wait", acted);
            if (acted && shouldStopHoldWaitAfterTurn(
                    hpBefore, playerHp,
                    dopamineBefore, dopamine,
                    harmfulMaskBefore, harmfulStatusMask(playerStatus))) {
                holdWaitBlocked = true;
                holdWaitRepeating = false;
            }
        }
    }

    /** 押下中の上下左右成分から方向を合成する（Issue #245 / #330）。 */
    static int[] composeHeldDirection(int dx, int dy) {
        return composeHeldDirection(dx, dy, false);
    }

    /**
     * 押下中の上下左右成分から方向を合成する（Issue #245 / #330）。
     * 2方向同時押し（例: 上＋右）は斜めになる。
     * {@code diagonalOnly == true}（R1斜め移動アシスト押下中）は斜め以外の単方向入力を無視して {@code null} を返す。
     * 既存テスト互換のため新規配列を返す。ホットパスでは {@link #composeHeldDirection(int, int, boolean, int[])} を使う。
     */
    static int[] composeHeldDirection(int dx, int dy, boolean diagonalOnly) {
        return composeHeldDirection(dx, dy, diagonalOnly, null);
    }

    /**
     * {@link #composeHeldDirection(int, int, boolean)} のゼロアロケーション版（Issue #587）。
     * {@code out} が非 null（長さ2以上）ならそこへ書き込んで返し、null なら新規 {@code int[2]} を返す。
     * 方向が確定しない場合は {@code out} を変更せず {@code null} を返す。
     */
    static int[] composeHeldDirection(int dx, int dy, boolean diagonalOnly, int[] out) {
        if (dx > 1) dx = 1;
        if (dx < -1) dx = -1;
        if (dy > 1) dy = 1;
        if (dy < -1) dy = -1;
        if (dx == 0 && dy == 0) {
            return null;
        }
        if (diagonalOnly && (dx == 0 || dy == 0)) {
            return null;
        }
        int[] target = (out != null) ? out : new int[2];
        target[0] = dx;
        target[1] = dy;
        return target;
    }

    /** 今押されている方向キーから移動方向を決める。移動しない場合は null。
     * 返却配列は読み取り専用の共有静的配列または再利用バッファのため、呼び出し側で保持・変更せず即座に読むこと（Issue #587）。
     * Q/E/Z/C は単独で斜め。十字キー・W/X/A/D の2方向同時押しも斜め。R1押下中は斜めのみ許可（Issue #330）。 */
    private int[] heldDirection() {
        for (int k : DIAGONAL_KEYS) {
            if (isHeld(k)) {
                return directionDelta(k);
            }
        }
        int dx = 0;
        int dy = 0;
        for (int k : CARDINAL_KEYS) {
            if (isHeld(k)) {
                int[] d = directionDelta(k);
                dx += d[0];
                dy += d[1];
            }
        }
        return composeHeldDirection(dx, dy, isR1Held(), heldDirectionBuf);
    }

    /** 向き変更用に、今押されている方向キーをそのまま合成する（Issue #245）。
     * 返却配列は再利用バッファのため、呼び出し側で保持・変更せず即座に読むこと（Issue #587）。 */
    private int[] heldFacingDirection() {
        int dx = 0;
        int dy = 0;
        for (int k : FACING_KEYS) {
            if (isHeld(k)) {
                int[] d = directionDelta(k);
                dx += d[0];
                dy += d[1];
            }
        }
        return composeHeldDirection(dx, dy, false, heldFacingDirectionBuf);
    }

    /** 斜め合成猶予の保留状態をクリアする（Issue #706）。 */
    void clearPendingCardinalMove() {
        pendingCardinalActive = false;
        pendingCardinalDx = 0;
        pendingCardinalDy = 0;
        pendingCardinalTimer = 0f;
    }

    /** 猶予確定・斜め確定後に長押しタイマーを初期化する（Issue #706 / #911）。
     * 猶予時間と HOLD_MOVE_INITIAL_DELAY が二重に効かないよう経過時間を引き継ぎ、
     * 大フレームスパイクで同フレーム2歩目が出ないよう DIAGONAL_GRACE_TIME で上限を切る。
     * 1歩目でボス部屋入口警告（bossDoorWarned）が発火した場合は {@code blocked = true}
     * を引き継ぎ、押しっぱなしの2歩目でそのまま入室しないようにする。 */
    private void seedHoldMoveAfterGrace(int dx, int dy, float elapsed) {
        seedHoldMoveAfterGrace(dx, dy, elapsed, false);
    }

    private void seedHoldMoveAfterGrace(int dx, int dy, float elapsed, boolean blocked) {
        holdMoveDx = dx;
        holdMoveDy = dy;
        holdMoveTimer = Math.min(Math.max(0f, elapsed), DIAGONAL_GRACE_TIME);
        holdMoveRepeating = false;
        holdMoveBlocked = blocked;
    }

    /** 方向キーの keyDown での移動。押下中の方向を合成して決めるため、
     * 2方向同時押し（2つ目の keyDown）で斜めに進む（Issue #245 / #314）。
     * 単方向入力は {@link #DIAGONAL_GRACE_TIME} だけ確定を保留し、同フレームまたは
     * 数フレーム内の2方向目入力を斜め1歩へ統合する（Issue #706）。 */
    private boolean moveInDirection(int dx, int dy) {
        int[] dir = heldDirection();
        if (dir != null) {
            if (dir[0] != 0 && dir[1] != 0) {
                clearPendingCardinalMove();
                boolean bossDoorWarnedBefore = bossDoorWarned;
                boolean moved = requestMove(dir[0], dir[1]);
                seedHoldMoveAfterGrace(dir[0], dir[1], 0f, !bossDoorWarnedBefore && bossDoorWarned);
                return moved;
            }
            pendingCardinalActive = true;
            pendingCardinalDx = dir[0];
            pendingCardinalDy = dir[1];
            pendingCardinalTimer = 0f;
            return true;
        }
        if (isR1Held() && (dx == 0 || dy == 0)) {
            clearPendingCardinalMove();
            return false;
        }
        // 反対方向キー同時押し（LEFT+RIGHT 等）で heldDirection() が相殺された場合、
        // heldDirection() の仕様どおり移動を確定せず相殺状態にする。
        if (pendingCardinalActive) {
            pendingCardinalDx = 0;
            pendingCardinalDy = 0;
            return false;
        }
        return requestMove(dx, dy);
    }

    /**
     * 斜め合成猶予で保留中の単方向移動を更新する（Issue #706）。
     * このフレームで移動を確定・発行した場合は {@code true} を返す。
     */
    boolean updatePendingCardinalMove(float delta) {
        if (!pendingCardinalActive) {
            return false;
        }
        if (isGameplayInputBlocked()
                || isBHeld() || isYHeld() || isLHeld() || quickActionSelector.isOpen()
                || isR1Held()) {
            clearPendingCardinalMove();
            return false;
        }
        int[] dir = heldDirection();
        if (dir != null && dir[0] != 0 && dir[1] != 0) {
            clearPendingCardinalMove();
            boolean bossDoorWarnedBefore = bossDoorWarned;
            requestMove(dir[0], dir[1]);
            seedHoldMoveAfterGrace(dir[0], dir[1], 0f, !bossDoorWarnedBefore && bossDoorWarned);
            return true;
        }
        if (delta > 0f) {
            pendingCardinalTimer += delta;
        }
        if (pendingCardinalTimer < DIAGONAL_GRACE_TIME) {
            return false;
        }
        float elapsed = pendingCardinalTimer;
        if (dir == null) {
            clearPendingCardinalMove();
            return false;
        }
        int commitDx = dir[0];
        int commitDy = dir[1];
        clearPendingCardinalMove();
        boolean bossDoorWarnedBefore = bossDoorWarned;
        requestMove(commitDx, commitDy);
        seedHoldMoveAfterGrace(commitDx, commitDy, elapsed, !bossDoorWarnedBefore && bossDoorWarned);
        return true;
    }

    /** Q11：Xボタンで向き先の隣接マスの敵を攻撃する（剣の挙動。矢・ガジェットは未実装）。
     * 攻撃できたら true、目の前に敵がいなければ false を返す。 */
    private boolean attackFacing() {
        if (gameOver) {
            return false;
        }
        boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        int dx = DIR_DXY[playerFacing][0];
        int dy = DIR_DXY[playerFacing][1];
        int nx = playerX + dx;
        int ny = playerY + dy;
        Enemy target = enemyAt(nx, ny);
        Floor.Cart cart = floor.cartAt(nx, ny);
        if (!playerStatus.incapacitated() && !confused) {
            boolean blockedByBossBoundary = isBlockedByBossRoomBoundary(
                    floor, playerX, playerY, nx, ny);
            if (!canMeleeOrTackleTarget(blockedByBossBoundary, target != null) && cart == null) {
                setMessage(Localization.t(resolveMeleeOrTackleBlockedMessageKey(
                        blockedByBossBoundary, target != null)));
                return false;
            }
        }
        if (!beginPlayerAction()) {
            blockedCartTarget = null;
            return true;
        }
        blockedCartTarget = null;
        // 混乱中は向き攻撃もランダム方向へ逸れる（Issue #129。tryMove() と一貫させる）。
        if (confused) {
            int[] d = DIR_DXY[playRng.nextInt(DIR_DXY.length)];
            dx = d[0];
            dy = d[1];
            playerFacing = directionOf(dx, dy);
            nx = playerX + dx;
            ny = playerY + dy;
            target = enemyAt(nx, ny);
            cart = floor.cartAt(nx, ny);
            setMessage(Localization.t("msg.status_confused"));
        }
        if (target != null) {
            if (isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny)) {
                sfx.playBump();
                turn++;
                pendingTurnAction = TURN_ACTION_WAIT;
                enemyTurn();
                return true;
            }
            attackEnemyAt(nx, ny, target);
            return true;
        }
        if (cart != null) {
            // 明示的な攻撃アクションでカートを突き飛ばす。押せない位置なら破壊・撤去する（Issue #249）。
            if (canPushCart(cart, dx, dy) && pushCart(cart, dx, dy)) {
                attackLungeTimer = ATTACK_LUNGE_TIME;
                attackDir = playerFacing;
                sfx.play(SoundEffects.Se.ATTACK);
                turn++;
                pendingTurnAction = TURN_ACTION_WALK;
                enemyTurn();
            } else {
                destroyCart(cart, nx, ny);
            }
            return true;
        }
        if (confused) {
            sfx.playBump();
            turn++;
            pendingTurnAction = TURN_ACTION_WAIT;
            enemyTurn();
            return true;
        }
        return true;
    }

    /** 向きだけ変える（移動しない。ターンも消費しない）。
     * Y＋方向と F 予約の方向転換で共用する（タスク43）。 */
    private void changeFacing(int dx, int dy) {
        blockedCartTarget = null;
        playerFacing = directionOf(dx, dy);
        recordLastAction("face:" + dirName(dx, dy), true);
    }

    /** ダッシュで 1 マス進む（障害物・敵があれば進まず false を返す。攻撃はしない）。 */
    boolean tryDashStep(int dx, int dy) {
        syncBossDoors();
        if (gameOver) {
            return false;
        }
        // 睡眠・麻痺・鈍足・混乱中はダッシュステップを進めない
        // （dash() 入口で tryMove() にフォールバック済み。ここではターン・トグルを消費しない）。
        if (playerStatus.incapacitated()
                || playerStatus.has(StatusEffect.Kind.SLOW)
                || playerStatus.has(StatusEffect.Kind.CONFUSION)) {
            return false;
        }
        int nx = playerX + dx;
        int ny = playerY + dy;
        playerFacing = directionOf(dx, dy);
        if (enemyAt(nx, ny) != null || depositNpcs.npcAt(nx, ny) != null
                || !floor.isWalkable(nx, ny) || floor.cartAt(nx, ny) != null) {
            // タスク25／Issue #148：ダッシュが障害物やカートで止まったときも
            // 対象に応じた衝突メッセージを1回だけ出す（敵・預かりNPCの前で止まったときは出さない）。
            if (!dashBumpShown && enemyAt(nx, ny) == null && depositNpcs.npcAt(nx, ny) == null
                    && !infoDeskNpc.isAt(nx, ny)) {
                String bumpKey = !floor.isWalkable(nx, ny)
                        ? floor.bumpMessageKeyAt(nx, ny) : "msg.bump_cart";
                showBumpMessage(bumpKey);
                sfx.playBump();
                dashBumpShown = true;
            }
            return false;
        }
        // 吸着床（2026-12-13決定）：ハマっている間はダッシュでも
        // 抜ける判定が要る。抜けられなければ1ターン消費して止まる。
        if (playerStuckStage > 0 && !tryEscapeAdhesivePlayer()) {
            turn++;
            pendingTurnAction = TURN_ACTION_WAIT;
            enemyTurn();
            return true;
        }
        moveDist = (float) Math.sqrt(dx * dx + dy * dy);
        playerX = nx;
        playerY = ny;
        consecutiveWallBumps = 0;
        // ダッシュが1マス進めたら、次に壁にぶつかったとき改めて反応を出す。
        dashBumpShown = false;
        turn++;
        pendingTurnAction = TURN_ACTION_WALK;
        updateVisibility();
        pickUpItem();
        if (gameOver) {
            return true;
        }
        int floorBefore = floorNumber;
        boolean gimmickStop = processPlayerGimmickOnEnter(dx, dy);
        if (gameOver || floorNumber != floorBefore) {
            return true;
        }
        checkBossRoomEntry();
        // ボス戦前会話が表示された場合は enemyTurn() 側で敵ターンをスキップする（Issue #405）。
        enemyTurn();
        if (!gameOver) {
            checkMonsterHouseEntry();
            checkFacilityEntry();
            // 滑る床：ダッシュの着地が滑る床なら、ダッシュ方向に滑り続ける
            // （2026-12-08実装）。会話表示中や行動不能時は滑らない（Issue #390）。
            if (!gimmickStop && canContinueSlipperySlide(
                    gameOver, playerStuckStage, floor.slippery[playerX][playerY],
                    storyManager.isShowing(), playerStatus.incapacitated())) {
                slideOnSlippery(dx, dy);
                afterSlideChecks();
            }
        }
        if (gameOver) {
            return true;
        }
        // 階段確認（2026-12-14決定）：ダッシュで踏んでも移動しない。
        // dash() 側で階段マスに止まるので、ここでは案内だけ出す。
        if (onStairsTile()) {
            setMessage(Localization.t(isExitLockedByBoss() ? "msg.stairs_boss_locked" : "msg.stairs_hint"));
        }
        return true;
    }

    /** 瞬間移動ダッシュ（2026-12-13、にゅーいち指示：トルネコ／シレン式）。
     * B＋方向で、ぶつかるまで一気に移動する。1マスごとに tryDashStep を
     * 通すので、ターン経過・敵の行動・ドーパミン減少・自然回復・
     * アイテム拾い・滑る床・階段判定は移動したマス数分だけ正しく進む。
     * 停止条件：
     * - 壁・家具・敵の手前（攻撃はしない）
     * - 分岐・曲がり角（通路で横方向の開口が新たに現れたマス）
     * - 部屋への入口（廊下から部屋に入ったマス）／モンスターハウス・
     *   施設の入口案内が出たとき
     * - アイテムのあるマス（拾って止まる）
     * - 敵が隣接したとき（通り過ぎて殴られ続けないため）
     * - HP減少・通常自然減衰を超えるDP減少・ボス部屋起動・ストーリー発火（非表示→表示）
     * - 滑る床で滑った後／階段・エスカレーターのマス（乗って止まる）
     * - ゲームオーバー
     * 描画位置は到着地点へ即座に合わせる（瞬間移動なので滑らせない）。
     * 1マス以上進めたら true。 */
    boolean dash(int dx, int dy) {
        if (gameOver) {
            return false;
        }
        // 睡眠・麻痺・鈍足・混乱中はダッシュせず、通常移動（行動不能・隔ターン・ランダム移動）にフォールバックする。
        if (playerStatus.incapacitated()
                || playerStatus.has(StatusEffect.Kind.SLOW)
                || playerStatus.has(StatusEffect.Kind.CONFUSION)) {
            return tryMove(dx, dy);
        }
        boolean moved = false;
        // 安全上限：フロアの対角より長くは進まないはずだが、念のため。
        // 回転床で方向が捻じ曲げられると直線より長く進むことがある。
        int limit = (floor.w + floor.h) * 2 + 8;
        for (int step = 0; step < limit && !gameOver; step++) {
            int nx = playerX + dx;
            int ny = playerY + dy;
            if (enemyAt(nx, ny) != null || !floor.isWalkable(nx, ny)
                    || floor.cartAt(nx, ny) != null
                    || depositNpcs.npcAt(nx, ny) != null) {
                if (!moved) {
                    // 1歩も進めないときは壁ぶつかりの反応を出す。
                    tryDashStep(dx, dy);
                }
                break;
            }
            boolean itemAhead = itemAt(nx, ny) != null;
            Floor.Tile tileAhead = floor.tiles[nx][ny];
            boolean stairsAhead = tileAhead == Floor.Tile.ESCALATOR
                    || tileAhead == Floor.Tile.STAIRS;
            boolean slipperyAhead = floor.slippery[nx][ny];
            Floor.Gimmick gimmickTile = floor.gimmickAt(nx, ny);
            boolean gimmickAhead = gimmickTile != null;
            boolean spinAhead = gimmickTile != null
                    && gimmickTile.kind == Floor.GimmickKind.SPIN;
            int roomBefore = floor.roomId[playerX][playerY];
            boolean mhBefore = monsterHouseAnnounced;
            boolean toiletBefore = toiletAnnounced;
            int floorBefore = floorNumber;
            int prevX = playerX;
            int prevY = playerY;
            int hpBefore = playerHp;
            float dopamineBefore = dopamine;
            boolean bossBefore = bossRoomActivated;
            boolean bossDoorWarnedBefore = bossDoorWarned;
            boolean storyBefore = storyManager.isShowing();
            if (!tryDashStep(dx, dy)) {
                break;
            }
            moved = true;
            if (gameOver || floorNumber != floorBefore) {
                break;
            }
            // Issue #365 / #911：遠距離被弾・毒・DP0%歩行ダメージ・異常なDP減少・ボス部屋起動・
            // ボス部屋入口の入室前警告発火・ストーリー発火（非表示→表示の遷移）を検知したら即座にダッシュを停止する。
            if (shouldStopDashAfterStep(
                    hpBefore, playerHp,
                    dopamineBefore, dopamine,
                    bossBefore, bossRoomActivated,
                    storyBefore, storyManager.isShowing(),
                    bossDoorWarnedBefore, bossDoorWarned)) {
                break;
            }
            // ダッシュ中に状態異常（睡眠・麻痺・鈍足・混乱）を受けたらその場で停止する。
            if (playerStatus.incapacitated()
                    || playerStatus.has(StatusEffect.Kind.SLOW)
                    || playerStatus.has(StatusEffect.Kind.CONFUSION)) {
                break;
            }
            // 滑って直線から外れた／滑る床の上に止まったらダッシュ終了。
            if (slipperyAhead || floor.slippery[playerX][playerY]
                    || playerX != prevX + dx || playerY != prevY + dy) {
                break;
            }
            if (itemAhead) {
                break;
            }
            // 階段・エスカレーターのマスで止まる（2026-12-14決定。
            // 乗っただけでは移動せず、Aボタンで確認する）。
            if (stairsAhead || onStairsTile()) {
                break;
            }
            // 回転床（2026-12-15決定）：ダッシュ途中でも止まらず、
            // 捻じ曲げられた向き（processPlayerGimmickOnEnter が
            // ランダム化した playerFacing）に方向転換して進み続ける。
            boolean spun = false;
            if (spinAhead) {
                dx = DIR_DXY[playerFacing][0];
                dy = DIR_DXY[playerFacing][1];
                spun = true;
                recordEvent("dash_spin");
            }
            // ギミックのあるマスで止まる（踏んだ効果を確認できるように。
            // 回転床だけは上記の通り進み続ける）。
            if ((gimmickAhead && !spun) || playerStuckStage > 0) {
                break;
            }
            // 部屋への入口・モンスターハウス・施設案内で止まる。
            if ((roomBefore < 0 && floor.roomId[playerX][playerY] >= 0)
                    || monsterHouseAnnounced != mhBefore
                    || toiletAnnounced != toiletBefore) {
                break;
            }
            if (enemyAdjacent()) {
                break;
            }
            if (!spun && isDashBranch(dx, dy, prevX, prevY)) {
                break;
            }
        }
        // 瞬間移動：描画位置を到着地点へ即座に合わせる。敵もこの間に
        // 何ターンも動いているので、同じく描画位置を合わせる。
        snapPlayerRenderPosition();
        for (Enemy e : enemies) {
            e.rx = e.x;
            e.ry = e.y;
            e.vx = 0f;
            e.vy = 0f;
            e.renderWaypoints.clear();
        }
        return moved;
    }

    /**
     * ダッシュ1ステップ後に安全のため即座に停止すべき危険・イベント変化が起きたかを判定する（Issue #365）。
     * <ul>
     *   <li>HP減少（遠距離被弾・毒・DP0%歩行ダメージ等）</li>
     *   <li>通常1ターン自然減衰を超える異常なDP減少（歪みクレーマーの遠距離叫び等）</li>
     *   <li>ボス部屋起動状態の変化（{@code bossAfter != bossBefore}）</li>
     *   <li>ストーリー表示の非表示→表示への遷移（{@code !storyBefore && storyAfter}；開始前から表示中なら止めない）</li>
     * </ul>
     * <p>既知の限界：HP／DPはステップ前後の純減で判定するため、同一ステップ内で回復床・自然回復・DP床・
     * アイテム取得等が重なった場合、小さい被弾やDP減少が相殺されて停止しない場合があり得る。
     * また、滑る床（{@code slideOnSlippery()}）の内部ループは本判定の範囲外。</p>
     */
    static boolean shouldStopDashAfterStep(
            int hpBefore, int hpAfter,
            float dopamineBefore, float dopamineAfter,
            boolean bossBefore, boolean bossAfter,
            boolean storyBefore, boolean storyAfter) {
        return shouldStopDashAfterStep(
                hpBefore, hpAfter,
                dopamineBefore, dopamineAfter,
                bossBefore, bossAfter,
                storyBefore, storyAfter,
                false, false);
    }

    /**
     * ダッシュ1ステップ後に安全のため即座に停止すべき危険・イベント変化が起きたかを判定する（Issue #365 / #911）。
     * 8引数版に加えて、ボス部屋入口の入室前警告の {@code false -> true} 遷移
     * （{@code !bossDoorWarnedBefore && bossDoorWarnedAfter}）も検知する。
     */
    static boolean shouldStopDashAfterStep(
            int hpBefore, int hpAfter,
            float dopamineBefore, float dopamineAfter,
            boolean bossBefore, boolean bossAfter,
            boolean storyBefore, boolean storyAfter,
            boolean bossDoorWarnedBefore, boolean bossDoorWarnedAfter) {
        if (hpAfter < hpBefore) {
            return true;
        }
        if (dopamineBefore - dopamineAfter
                > GameRules.dopamineDecayPerTurn(dopamineBefore) + 0.01f) {
            return true;
        }
        if (bossAfter != bossBefore) {
            return true;
        }
        if (!bossDoorWarnedBefore && bossDoorWarnedAfter) {
            return true;
        }
        return !storyBefore && storyAfter;
    }

    /** プレイヤーの周囲8マスに敵がいるか。 */
    private boolean enemyAdjacent() {
        for (Enemy e : enemies) {
            if (e.distanceTo(playerX, playerY) <= 1) {
                return true;
            }
        }
        return false;
    }

    /** 今いるマスがダッシュの分岐・曲がり角か（直進ダッシュのみ判定）。 */
    private boolean isDashBranch(int dx, int dy, int prevX, int prevY) {
        return isDashBranch(floor, playerX, playerY, dx, dy, prevX, prevY);
    }

    /**
     * 指定マスが直進ダッシュの分岐・曲がり角かを判定する純粋ヘルパー（Issue #712）。
     * <ul>
     *   <li>斜めダッシュ（{@code dx != 0 && dy != 0}）や無移動は常に {@code false}。</li>
     *   <li>部屋内（{@code roomId >= 0}）では従来どおり両側とも開いているマスを
     *       「開けた場所」として素通りし、壁際・柱横からの誤停止を防ぐ。</li>
     *   <li>通路側（{@code roomId < 0}）では前のマスですでに両側とも開いていた場合のみ
     *       開けた場所扱いとし、1マス通路から十字路・両側開口T字路に入った際の新規開口でも停止する。</li>
     * </ul>
     */
    static boolean isDashBranch(Floor floor, int x, int y, int dx, int dy, int prevX, int prevY) {
        if (floor == null || (dx == 0 && dy == 0) || (dx != 0 && dy != 0)) {
            return false;
        }
        // 直交方向（横）の2方向。
        int px = dy;
        int py = dx;
        boolean sideA = floor.isWalkable(x + px, y + py);
        boolean sideB = floor.isWalkable(x - px, y - py);
        boolean inRoom = floor.inBounds(x, y) && floor.roomId[x][y] >= 0;
        if (inRoom && sideA && sideB) {
            return false;
        }
        boolean prevA = floor.isWalkable(prevX + px, prevY + py);
        boolean prevB = floor.isWalkable(prevX - px, prevY - py);
        if (sideA && sideB && prevA && prevB) {
            return false;
        }
        return (sideA && !prevA) || (sideB && !prevB);
    }

    /** 長押し移動を毎フレーム処理する（ダンジョン内のみ）。
     * 方向キー押しっぱなし：移動アニメーション（MOVE_TIME=0.34秒）と同じ
     * 間隔で1マスずつ進む。アニメーション完了を待ってから次へ進むので
     * 描画が遅れず、がくつかない。壁・敵の前では止まる（攻撃はしない）。
     * B＋方向：瞬間移動ダッシュ（ぶつかるまで一気に進む。押しっぱなし
     * でも1回だけ。方向を変えるか、Bか方向を離して押し直すと再実行）。
     * 以前は方向キー長押しでは繰り返さなかったが（2026-11-30決定）、
     * 移動速度を落として押しっぱなしでも押しすぎ事故が起きないようにした
     * うえで、にゅーいちが押しっぱなし移動を前提に指摘したため変更
     * （2026-12-13）。 */
    /** メニューや演出オーバーレイ表示中で、ダンジョン側の移動・操作を遮断すべきか（Issue #246）。 */
    static boolean isGameplayInputBlocked(
            boolean gameOver, boolean titleScreen, boolean spriteDebug,
            boolean showInventory, boolean showLog, boolean debugMenu,
            boolean showHelp, boolean showSettings, boolean showStairsConfirm,
            boolean showShopMenu, boolean showNpcMenu, boolean showEncyclopedia,
            boolean storyShowing) {
        return gameOver || titleScreen || spriteDebug || showInventory || showLog
                || debugMenu || showHelp || showSettings || showStairsConfirm
                || showShopMenu || showNpcMenu || showEncyclopedia || storyShowing;
    }

    private boolean isGameplayInputBlocked() {
        return showPauseMenu || showSkills || showInfoDeskMenu
                || isGameplayInputBlocked(gameOver, titleScreen, spriteDebug,
                showInventory, showLog, debugMenu, showHelp, showSettings,
                showStairsConfirm, showShopMenu, showNpcMenu, showEncyclopedia,
                // 会話モード終了のフェードアウト中も入力を受け付けない
                storyManager.isShowing()
                        || (overlayRenderer != null && overlayRenderer.isStoryExiting()));
    }

    private void updateHeldInput(float delta) {
        if (isGameplayInputBlocked()) {
            dashBumpShown = false;
            dashDoneDx = 0;
            dashDoneDy = 0;
            holdMoveTimer = 0f;
            holdMoveDx = 0;
            holdMoveDy = 0;
            holdMoveRepeating = false;
            holdMoveBlocked = false;
            clearPendingCardinalMove();
            resetHoldWait();
            return;
        }
        if (isYHeld() || isLHeld() || quickActionSelector.isOpen()) {
            dashBumpShown = false;
            clearPendingCardinalMove();
            resetHoldWait();
            return;
        }
        if (!isBHeld()) {
            resetHoldWait();
            dashBumpShown = false;
            dashLastDx = 0;
            dashLastDy = 0;
            dashDoneDx = 0;
            dashDoneDy = 0;
            if (updatePendingCardinalMove(delta) || pendingCardinalActive) {
                return;
            }
            updateHoldMove(delta);
            return;
        }
        clearPendingCardinalMove();
        holdMoveTimer = 0f;
        holdMoveDx = 0;
        holdMoveDy = 0;
        holdMoveRepeating = false;
        holdMoveBlocked = false;
        int[] dir = heldDirection();
        if (dir == null) {
            dashBumpShown = false;
            dashDoneDx = 0;
            dashDoneDy = 0;
            // A＋B押しっぱなしで高速足踏み（Issue #255）。
            if (isAHeld()) {
                updateHoldWait(delta);
            } else {
                resetHoldWait();
            }
            return;
        }
        resetHoldWait();
        // 方向が変わったら、壁ぶつかりの反応を改めて出す（別の壁にぶつかったため）。
        if (dir[0] != dashLastDx || dir[1] != dashLastDy) {
            dashBumpShown = false;
            dashLastDx = dir[0];
            dashLastDy = dir[1];
        }
        if (dir[0] == dashDoneDx && dir[1] == dashDoneDy) {
            return;
        }
        dashDoneDx = dir[0];
        dashDoneDy = dir[1];
        recordLastAction("dash:" + dirName(dir[0], dir[1]),
                dash(dir[0], dir[1]));
    }

    /** 方向キー押しっぱなしの通常移動。keyDownの1歩目のあと、描画位置が
     * 目標タイルへ近づいた時点で次の1マスを先行して出す。到着してから
     * 出すと1マスごとに止まって離散的に見えるため、目標を先へ伸ばして
     * 速度を保ったまま画面が流れるようにする（2026-12-13指摘）。
     * 壁・敵・カートに当たったらその方向では止まり、キーを離すか方向を変えるまで
     * 再試行しない（壁ぶつかり音の連打や、押しっぱなしでの誤攻撃・誤押しを防ぐ）。 */
    void updateHoldMove(float delta) {
        int[] dir = heldDirection();
        if (dir == null) {
            holdMoveTimer = 0f;
            holdMoveDx = 0;
            holdMoveDy = 0;
            holdMoveRepeating = false;
            holdMoveBlocked = false;
            return;
        }
        if (dir[0] != holdMoveDx || dir[1] != holdMoveDy) {
            holdMoveDx = dir[0];
            holdMoveDy = dir[1];
            holdMoveTimer = 0f;
            holdMoveRepeating = false;
            holdMoveBlocked = false;
            return;
        }
        // 倒した直後の誤移動防止：無効期間中は進まないが、止まった
        // 状態（holdMoveBlocked）にはしない。押し続けていれば期間が
        // 過ぎた時点でそのまま長押し移動が始まる（2026-12-14）。
        if (isDefeatMoveGuarded(dir[0], dir[1])) {
            return;
        }
        if (holdMoveBlocked) {
            return;
        }
        // 階段確認（2026-12-14決定）：長押しで階段に乗ったら止まる。
        // 素通りしたいときは一度離して押し直す（keyDownの1歩で離れる）。
        if (onStairsTile()) {
            holdMoveBlocked = true;
            return;
        }
        // Issue #372：睡眠・麻痺・混乱・吸着床ハマり中は長押しを止め、押し直しにする。
        if (shouldStopHoldMoveBeforeStep(
                playerStatus.incapacitated(),
                playerStatus.has(StatusEffect.Kind.CONFUSION),
                playerStuckStage)) {
            holdMoveBlocked = true;
            return;
        }
        holdMoveTimer += delta;
        // 目標タイルまで残り0.3マス以下かつ経過時間ガードを満たしたら次の一歩を発行する。
        // 1歩目→2歩目は HOLD_MOVE_INITIAL_DELAY（Issue #560）、3歩目以降は
        // HOLD_MOVE_MIN_INTERVAL（MOVE_TIME * 0.8f、Issue #372）で下限ガードする。
        float remain = playerRenderLag();
        if (!canTriggerHoldMoveStep(holdMoveTimer, remain, holdMoveRepeating)) {
            return;
        }
        holdMoveTimer = 0f;
        holdMoveRepeating = true;
        int nx = playerX + dir[0];
        int ny = playerY + dir[1];
        if (enemyAt(nx, ny) != null || !floor.isWalkable(nx, ny)
                || floor.cartAt(nx, ny) != null
                || depositNpcs.npcAt(nx, ny) != null) {
            playerFacing = directionOf(dir[0], dir[1]);
            holdMoveBlocked = true;
            return;
        }
        int floorBefore = floorNumber;
        int xBefore = playerX;
        int yBefore = playerY;
        boolean bossDoorWarnedBefore = bossDoorWarned;
        boolean moved = tryMove(dir[0], dir[1]);
        if (shouldStopHoldMoveAfterStep(
                moved, gameOver,
                floorBefore, floorNumber,
                xBefore, yBefore, playerX, playerY,
                playerStatus.incapacitated(),
                playerStatus.has(StatusEffect.Kind.CONFUSION),
                playerStuckStage,
                lastTryMoveWarped,
                lastTryMoveSlowSkipped,
                bossDoorWarnedBefore, bossDoorWarned)) {
            holdMoveBlocked = true;
        }
    }

    /**
     * 方向キー長押し移動の次の一歩を発行してよいかを判定する（Issue #372 / #560）。
     * 目標タイルまでの残距離が 0.3 マス以下かつ、連続移動中は {@link #HOLD_MOVE_MIN_INTERVAL}、
     * 1歩目→2歩目の初回は {@link #HOLD_MOVE_INITIAL_DELAY} を満たす場合のみ {@code true}。
     */
    static boolean canTriggerHoldMoveStep(float holdMoveTimer, float remain, boolean repeating) {
        float threshold = repeating ? HOLD_MOVE_MIN_INTERVAL : HOLD_MOVE_INITIAL_DELAY;
        return holdMoveTimer >= threshold && remain <= 0.3f;
    }

    /**
     * 方向キー長押し移動の次の一歩を発行してよいかを判定する（Issue #372 互換）。
     * 目標タイルまでの残距離が 0.3 マス以下かつ、最小間隔（{@link #HOLD_MOVE_MIN_INTERVAL}）を
     * 満たす場合のみ {@code true}。
     */
    static boolean canTriggerHoldMoveStep(float holdMoveTimer, float remain) {
        return canTriggerHoldMoveStep(holdMoveTimer, remain, true);
    }

    /**
     * 方向キー長押し移動の1歩実行前に、安全のため停止すべき状態かを判定する（Issue #372）。
     * 睡眠・麻痺（行動不能）、混乱、吸着床ハマり中は長押しを止めて押し直しにする。
     */
    static boolean shouldStopHoldMoveBeforeStep(
            boolean incapacitated, boolean confused, int stuckStage) {
        return incapacitated || confused || stuckStage > 0;
    }

    /**
     * 方向キー長押し移動の1歩実行後に、安全のため {@code holdMoveBlocked = true} にして
     * 押し直しまで停止すべきかを判定する（Issue #372）。
     * <ul>
     *   <li>{@code tryMove()} 失敗・ゲームオーバー・フロア変化</li>
     *   <li>実行後の行動不能（睡眠・麻痺）・混乱・吸着床ハマり</li>
     *   <li>ワープ発動（{@code warped}）または1マス超の移動（{@code max(|dx|,|dy|) > 1}）</li>
     *   <li>座標不変（{@code xAfter == xBefore && yAfter == yBefore}）— ただし鈍足スキップ
     *       （{@code slowSkipped == true}）のみ例外として除外し、最小間隔ガードで継続する</li>
     * </ul>
     */
    static boolean shouldStopHoldMoveAfterStep(
            boolean moved,
            boolean gameOver,
            int floorBefore, int floorAfter,
            int xBefore, int yBefore,
            int xAfter, int yAfter,
            boolean incapacitatedAfter,
            boolean confusedAfter,
            int stuckStageAfter,
            boolean warped,
            boolean slowSkipped) {
        return shouldStopHoldMoveAfterStep(
                moved, gameOver,
                floorBefore, floorAfter,
                xBefore, yBefore, xAfter, yAfter,
                incapacitatedAfter, confusedAfter,
                stuckStageAfter, warped, slowSkipped,
                false, false);
    }

    /**
     * 方向キー長押し移動の1歩実行後に、安全のため {@code holdMoveBlocked = true} にして
     * 押し直しまで停止すべきかを判定する（Issue #372 / #911）。
     * 13引数版に加えて、ボス部屋入口の入室前警告の {@code false -> true} 遷移
     * （{@code !bossDoorWarnedBefore && bossDoorWarnedAfter}）でも停止する。
     */
    static boolean shouldStopHoldMoveAfterStep(
            boolean moved,
            boolean gameOver,
            int floorBefore, int floorAfter,
            int xBefore, int yBefore,
            int xAfter, int yAfter,
            boolean incapacitatedAfter,
            boolean confusedAfter,
            int stuckStageAfter,
            boolean warped,
            boolean slowSkipped,
            boolean bossDoorWarnedBefore,
            boolean bossDoorWarnedAfter) {
        if (!moved || gameOver) {
            return true;
        }
        if (floorAfter != floorBefore) {
            return true;
        }
        if (incapacitatedAfter || confusedAfter || stuckStageAfter > 0) {
            return true;
        }
        if (warped) {
            return true;
        }
        if (!bossDoorWarnedBefore && bossDoorWarnedAfter) {
            return true;
        }
        int stepDist = Math.max(Math.abs(xAfter - xBefore), Math.abs(yAfter - yBefore));
        if (stepDist > 1) {
            return true;
        }
        if (xAfter == xBefore && yAfter == yBefore) {
            return !slowSkipped;
        }
        return false;
    }

    /** 論理位置と描画位置の距離（タイル）。連打で論理位置だけが
     * 先行していないかの判定に使う（Issue #15）。 */
    private float playerRenderLag() {
        float dx = playerX - playerRx;
        float dy = playerY - playerRy;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /** 敵を倒した直後の誤移動防止が効いているか（2026-12-14）。
     * 倒した方向と同じ方向への移動だけを無効にする。倒したマスに
     * 別の敵が入ってきていたら攻撃入力として通常通り通す。 */
    private boolean isDefeatMoveGuarded(int dx, int dy) {
        return defeatMoveGuardTimer > 0f
                && dx == defeatMoveGuardDx && dy == defeatMoveGuardDy
                && enemyAt(playerX + dx, playerY + dy) == null;
    }

    /** 方向入力による1マス移動の入口（Issue #15）。
     * 描画が追いついている間は即座に実行し、描画が大きく遅れている間の
     * 連打は入力バッファに溜めて updateBufferedMove がペース配分して
     * 実行する。バッファに溜めた入力も受理として true を返す。 */
    private boolean requestMove(int dx, int dy) {
        // 倒した直後の同じ方向への連打は、バッファにも溜めずに捨てる
        // （溜めると無効期間が過ぎた直後に勢いで移動してしまうため）。
        if (isDefeatMoveGuarded(dx, dy)) {
            return false;
        }
        if (bufferedMoves.isEmpty() && playerRenderLag() <= MOVE_LEAD_LIMIT) {
            return tryMove(dx, dy);
        }
        // 方向が変わったら、前の方向の溜めは破棄して新しい意図を優先する。
        if (!bufferedMoves.isEmpty()) {
            int[] last = bufferedMoves.get(bufferedMoves.size() - 1);
            if (last[0] != dx || last[1] != dy) {
                bufferedMoves.clear();
            }
        }
        if (bufferedMoves.size() < BUFFERED_MOVE_MAX) {
            bufferedMoves.add(new int[]{dx, dy});
        }
        return true;
    }

    /** 入力バッファの移動を、描画が追いつくペースで1マスずつ実行する
     * （Issue #15）。長押し移動と同じく、目標タイルまで残り0.3マスを
     * 切ったら次の一歩を出す。壁・敵・カートの手前ではバッファを破棄して止まる
     * （連打の勢いで攻撃・カート押ししない。攻撃やカート押しは改めて押して行う）。
     * 敵が隣接したら残りを破棄する（ダッシュの停止条件と同じ安全側）。 */
    void updateBufferedMove(float delta) {
        if (bufferedMoveCooldown > 0f) {
            bufferedMoveCooldown -= delta;
        }
        if (bufferedMoves.isEmpty()) {
            return;
        }
        if (isGameplayInputBlocked()
                || isBHeld() || isYHeld() || isLHeld() || quickActionSelector.isOpen()) {
            bufferedMoves.clear();
            return;
        }
        if (bufferedMoveCooldown > 0f || playerRenderLag() > 0.3f) {
            return;
        }
        int[] dir = bufferedMoves.get(0);
        // 倒した直後の同じ方向の溜めは勢いなので破棄する（2026-12-14。
        // 通常は撃破時と requestMove で捨てているため、念のための安全側）。
        if (isDefeatMoveGuarded(dir[0], dir[1])) {
            bufferedMoves.clear();
            return;
        }
        int nx = playerX + dir[0];
        int ny = playerY + dir[1];
        if (enemyAt(nx, ny) != null || !floor.isWalkable(nx, ny)
                || floor.cartAt(nx, ny) != null
                || depositNpcs.npcAt(nx, ny) != null) {
            playerFacing = directionOf(dir[0], dir[1]);
            bufferedMoves.clear();
            return;
        }
        bufferedMoves.remove(0);
        bufferedMoveCooldown = MOVE_TIME * 0.8f;
        int xBefore = playerX;
        int yBefore = playerY;
        int floorBefore = floorNumber;
        int hpBefore = playerHp;
        float dopamineBefore = dopamine;
        boolean bossBefore = bossRoomActivated;
        boolean bossDoorWarnedBefore = bossDoorWarned;
        boolean storyBefore = storyManager.isShowing();
        int harmfulStatusBefore = harmfulStatusMask(playerStatus);
        boolean moved = tryMove(dir[0], dir[1]);
        // Issue #373 / #911：連打の溜めでも階段・敵隣接・フロア変化・座標不変・停止ギミック・
        // HP減少・異常DP減少・ボス部屋起動・ボス部屋入口警告・ストーリー遷移・有害状態異常の新規付与で破棄する。
        if (shouldClearBufferedMovesAfterStep(
                moved, gameOver, enemyAdjacent(), onStairsTile(),
                floorBefore, floorNumber,
                xBefore, yBefore, playerX, playerY,
                lastTryMoveGimmickStop,
                hpBefore, playerHp,
                dopamineBefore, dopamine,
                bossBefore, bossRoomActivated,
                storyBefore, storyManager.isShowing(),
                harmfulStatusBefore, harmfulStatusMask(playerStatus),
                bossDoorWarnedBefore, bossDoorWarned)) {
            bufferedMoves.clear();
        }
        if (!bossDoorWarnedBefore && bossDoorWarned) {
            holdMoveBlocked = true;
        }
    }

    /**
     * 保持中の有害状態異常（{@code !kind.beneficial}）をビットマスクで返す（Issue #373）。
     * 有利な状態異常（倍速）は含めない。
     */
    static int harmfulStatusMask(StatusEffect.Holder status) {
        if (status == null) {
            return 0;
        }
        int mask = 0;
        StatusEffect.Kind[] kinds = StatusEffect.KINDS;
        for (int i = 0; i < kinds.length; i++) {
            if (!kinds[i].beneficial && status.has(kinds[i])) {
                mask |= (1 << i);
            }
        }
        return mask;
    }

    /**
     * 先行入力バッファ（{@code bufferedMoves}）の1歩実行後に、残りの溜め入力を
     * 安全のため破棄すべきかを判定する（Issue #373）。
     * <ul>
     *   <li>{@code tryMove()} 失敗・ゲームオーバー・敵隣接・階段到達・フロア変化</li>
     *   <li>座標不変（吸着脱出失敗・行動不能・鈍足スキップ・混乱時の衝突など原因を問わず破棄）</li>
     *   <li>停止すべき床ギミック発動（{@code gimmickStop}：ワープ・吸着・地雷・スイッチ・落とし穴・跳ね上げ。
     *       回転床・回復床・DP床・滑る床は {@code gimmickStop == false} で破棄しない）</li>
     *   <li>HP減少・通常自然減衰を超える異常DP減少・ボス部屋起動変化・ストーリーの非表示→表示遷移
     *       （{@link #shouldStopDashAfterStep} と共通判定）</li>
     *   <li>有害状態異常（睡眠・麻痺・混乱・毒・鈍足）の新規付与
     *       （{@code (harmfulStatusAfter & ~harmfulStatusBefore) != 0}）</li>
     * </ul>
     * <p>既知の限界：HP／DPはステップ前後の純減で判定するため、同一ステップ内で回復床・自然回復・DP床・
     * アイテム取得等が重なった場合、小さい被弾やDP減少が相殺されて破棄されない場合があり得る。</p>
     */
    static boolean shouldClearBufferedMovesAfterStep(
            boolean moved,
            boolean gameOver,
            boolean enemyAdjacent,
            boolean onStairs,
            int floorBefore, int floorAfter,
            int xBefore, int yBefore,
            int xAfter, int yAfter,
            boolean gimmickStop,
            int hpBefore, int hpAfter,
            float dopamineBefore, float dopamineAfter,
            boolean bossBefore, boolean bossAfter,
            boolean storyBefore, boolean storyAfter,
            int harmfulStatusBefore, int harmfulStatusAfter) {
        return shouldClearBufferedMovesAfterStep(
                moved, gameOver, enemyAdjacent, onStairs,
                floorBefore, floorAfter,
                xBefore, yBefore, xAfter, yAfter,
                gimmickStop,
                hpBefore, hpAfter,
                dopamineBefore, dopamineAfter,
                bossBefore, bossAfter,
                storyBefore, storyAfter,
                harmfulStatusBefore, harmfulStatusAfter,
                false, false);
    }

    /**
     * 先行入力バッファ（{@code bufferedMoves}）の1歩実行後に、残りの溜め入力を
     * 安全のため破棄すべきかを判定する（Issue #373 / #911）。
     * 21引数版に加えて、ボス部屋入口の入室前警告の {@code false -> true} 遷移でも破棄する。
     */
    static boolean shouldClearBufferedMovesAfterStep(
            boolean moved,
            boolean gameOver,
            boolean enemyAdjacent,
            boolean onStairs,
            int floorBefore, int floorAfter,
            int xBefore, int yBefore,
            int xAfter, int yAfter,
            boolean gimmickStop,
            int hpBefore, int hpAfter,
            float dopamineBefore, float dopamineAfter,
            boolean bossBefore, boolean bossAfter,
            boolean storyBefore, boolean storyAfter,
            int harmfulStatusBefore, int harmfulStatusAfter,
            boolean bossDoorWarnedBefore, boolean bossDoorWarnedAfter) {
        if (!moved || gameOver || enemyAdjacent || onStairs) {
            return true;
        }
        if (floorAfter != floorBefore) {
            return true;
        }
        if (xAfter == xBefore && yAfter == yBefore) {
            return true;
        }
        if (gimmickStop) {
            return true;
        }
        if (shouldStopDashAfterStep(
                hpBefore, hpAfter,
                dopamineBefore, dopamineAfter,
                bossBefore, bossAfter,
                storyBefore, storyAfter,
                bossDoorWarnedBefore, bossDoorWarnedAfter)) {
            return true;
        }
        return (harmfulStatusAfter & ~harmfulStatusBefore) != 0;
    }

    /** 使った・装備したアイテムの種類を「最近使ったもの」に記録する（新しい順、最大 5 件）。 */
    private void recordRecent(Item.Kind kind) {
        recentItems.remove(kind);
        recentItems.add(0, kind);
        while (recentItems.size() > 5) {
            recentItems.remove(recentItems.size() - 1);
        }
    }

    /** 拾得・使用・装備を右HUD「最近」履歴に記録する（新しい順、最大8件）。 */
    private void recordRecentActivity(Item.Kind kind, String action) {
        recentActivityKinds.add(0, kind);
        recentActivityActions.add(0, action);
        while (recentActivityKinds.size() > 8) {
            recentActivityKinds.remove(recentActivityKinds.size() - 1);
            recentActivityActions.remove(recentActivityActions.size() - 1);
        }
    }

    /** 直前の入力を記録する（__gameState 公開用）。デバッグ操作（DebugActions）
     * からも呼ぶためパッケージ可視。 */
    void recordLastAction(String action, boolean accepted) {
        lastAction = action;
        lastActionAccepted = accepted;
    }

    /** 出来事を記録する（最大 10 件まで保持し、古いものから捨てる）。 */
    private void recordEvent(String key) {
        recentEvents.add(key);
        while (recentEvents.size() > 10) {
            recentEvents.remove(0);
        }
    }

    /** メッセージを表示する（Q28(b) / Issue #176）。message に代入しつつ履歴にも残し
     * （最大 MESSAGE_LOG_MAX 件、古いものから捨てる）、下部2行メッセージボックスにも表示する。
     * message への直接代入は使わず、こちらを使うこと。 */
    private void setMessage(String text) {
        setMessage(text, NotificationBanner.NORMAL_R,
                NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B);
    }

    /** 回復・状態解除メッセージ（緑）をログと下部2行ボックスへ出力する（Issue #176）。 */
    private void setRecoveryMessage(String text) {
        setMessage(text, NotificationBanner.RECOVERY_R,
                NotificationBanner.RECOVERY_G, NotificationBanner.RECOVERY_B);
    }

    /** セール等の重要放送・称号解放メッセージ（金／黄）をログと下部2行ボックスへ出力する（Issue #176）。 */
    private void setImportantMessage(String text) {
        setMessage(text, NotificationBanner.IMPORTANT_R,
                NotificationBanner.IMPORTANT_G, NotificationBanner.IMPORTANT_B);
    }

    /**
     * 障害物・壁衝突時のメッセージ出力（Issue #148 / #251）。
     * 「壁だ。」は3回連続衝突したときだけ表示し、家具等の他障害物は即表示しつつ壁衝突カウントをリセットする。
     */
    private void showBumpMessage(String bumpKey) {
        if (NotificationBanner.isWallBumpKey(bumpKey)) {
            consecutiveWallBumps++;
            if (NotificationBanner.shouldShowWallBump(consecutiveWallBumps)) {
                setMessage(Localization.t(bumpKey));
            }
            return;
        }
        consecutiveWallBumps = 0;
        setMessage(Localization.t(bumpKey));
    }

    /** 色指定でメッセージ履歴と下部2行メッセージボックスを同時更新する（Issue #176 / #177 / #251）。 */
    private void setMessage(String text, float r, float g, float b) {
        if (notificationBanner.showStatus(text, r, g, b)) {
            message = text;
            messageLog.add(floorNumber, text, r, g, b);
        }
    }

    /** 対面NPCの情報・結果文を通常メッセージバナーへ重複表示せずログへ1回だけ記録する（Issue #794）。 */
    private void logNpcInfoOnce(String text) {
        logNpcInfoOnce(text, NotificationBanner.NORMAL_R,
                NotificationBanner.NORMAL_G, NotificationBanner.NORMAL_B);
    }

    /** 色指定で対面NPCの情報・結果文をログへ1回だけ記録する（Issue #794）。 */
    private void logNpcInfoOnce(String text, float r, float g, float b) {
        if (text == null || text.isEmpty()) {
            return;
        }
        messageLog.add(floorNumber, text, r, g, b);
    }

    /** 下部バナー表示中のメッセージのみ消す（階遷移時。ログ履歴は保持する。Issue #177）。 */
    private void clearBannerMessage() {
        message = "";
        consecutiveWallBumps = 0;
        notificationBanner.clearStatus();
    }

    /** メッセージと履歴をすべて消す（新規ラン開始・リスタート時）。 */
    private void clearMessage() {
        message = "";
        consecutiveWallBumps = 0;
        messageLog.clear();
        notificationBanner.clearStatus();
        quickActionSelector.reset();
    }

    /** 方向 (dx, dy) の名前（lastAction 用）。 */
    private static String dirName(int dx, int dy) {
        if (dx == 0 && dy == -1) {
            return "north";
        }
        if (dx == 0 && dy == 1) {
            return "south";
        }
        if (dx == -1 && dy == 0) {
            return "west";
        }
        if (dx == 1 && dy == 0) {
            return "east";
        }
        if (dx == -1 && dy == -1) {
            return "northwest";
        }
        if (dx == 1 && dy == -1) {
            return "northeast";
        }
        if (dx == -1 && dy == 1) {
            return "southwest";
        }
        return "southeast";
    }

    /** 今の細かい画面状態（__gameState 公開用）。 */
    private String subScreenName() {
        if (showPauseMenu) {
            return "pause";
        }
        if (showSettings) {
            return "settings";
        }
        if (showHelp) {
            return "help";
        }
        if (spriteDebug) {
            return "debug";
        }
        if (debugMenu) {
            return "debugmenu";
        }
        if (gameOver) {
            return "gameover";
        }
        if (showEncyclopedia) {
            return "encyclopedia";
        }
        if (titleScreen) {
            return "title";
        }
        if (storyManager.isShowing()) {
            return "story";
        }
        if (showStairsConfirm) {
            return "stairs_confirm";
        }
        if (showShopMenu) {
            return "shop";
        }
        if (showNpcMenu) {
            return "npc";
        }
        if (showInfoDeskMenu) {
            return "info_desk";
        }
        if (showLog) {
            return "log";
        }
        if (showSkills) {
            return "skills";
        }
        if (showInventory) {
            return "inventory";
        }
        return "playing";
    }

    /**
     * クイックアクション・Xメニュースキルタブにおける対象有無チェックの実効値を返す（Issue #398）。
     * 混乱中（かつ睡眠・麻痺でない）場合は正面の対象有無にかかわらず {@code true} とし、
     * 非混乱時および睡眠・麻痺中は従来どおり {@code hasTarget} をそのまま返す。
     */
    static boolean resolveTargetAvailabilityForAction(
            boolean hasTarget, boolean confused, boolean incapacitated) {
        return hasTarget || (confused && !incapacitated);
    }

    /**
     * 向いている隣接1マス先の攻撃対象有無（敵またはカート）とボス部屋境界・状態異常から
     * クイックアクション武器の使用可否を判定する（Issue #261 / #398 / #884）。
     */
    static boolean hasAdjacentAttackTarget(
            boolean blockedByBossRoomBoundary,
            boolean hasEnemy,
            boolean hasCart,
            boolean confused,
            boolean incapacitated) {
        boolean hasTarget = canMeleeOrTackleTarget(blockedByBossRoomBoundary, hasEnemy) || hasCart;
        return resolveTargetAvailabilityForAction(hasTarget, confused, incapacitated);
    }

    /** 向いている隣接1マス先に攻撃対象（敵またはカート）がいるか（Issue #261 / #398 / #884）。 */
    private boolean hasAdjacentAttackTarget() {
        int nx = playerX + DIR_DXY[playerFacing][0];
        int ny = playerY + DIR_DXY[playerFacing][1];
        return hasAdjacentAttackTarget(
                isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny),
                enemyAt(nx, ny) != null,
                floor.cartAt(nx, ny) != null,
                playerStatus.has(StatusEffect.Kind.CONFUSION),
                playerStatus.incapacitated());
    }

    /**
     * ボス部屋外（入口タイル含む）からボス部屋内への攻撃・境界跨ぎかどうかを判定する（Issue #382）。
     * 起動状態によらず一貫して遮断し、部屋内からの発動およびボス部屋なしフロアは {@code false}。
     */
    static boolean isBlockedByBossRoomBoundary(Floor floor, int fromX, int fromY,
            int toX, int toY) {
        return floor != null
                && floor.hasBossRoom
                && !floor.isInBossRoom(fromX, fromY)
                && floor.isInBossRoom(toX, toY);
    }

    /**
     * 敵と対象座標がボス部屋境界の同じ側にあるか判定する（Issue #876）。
     * ボス部屋がないフロア（または {@code floor == null}）では常に {@code true}。
     * 巨大ボスも全占有マスがボス部屋内のためアンカー {@code (e.x, e.y)} で判定する。
     */
    static boolean isSameBossRoomSide(Floor floor, Enemy e, int targetX, int targetY) {
        if (floor == null || !floor.hasBossRoom || e == null) {
            return true;
        }
        return floor.isInBossRoom(e.x, e.y) == floor.isInBossRoom(targetX, targetY);
    }

    /**
     * 歪みクレーマーの叫び（DP_DRAIN_SHOUT）が発動可能な位置関係か判定する（Issue #243 / #395）。
     * 射程内・視界内であり、ボス部屋境界をまたがず、壁・障害物で射線が遮られていない場合のみ {@code true}。
     */
    static boolean canComplainerShout(Floor floor, int enemyX, int enemyY,
            int targetX, int targetY, int dist, boolean enemyVisible) {
        if (floor == null || !enemyVisible || dist > COMPLAINER_SHOUT_RANGE) {
            return false;
        }
        if (floor.hasBossRoom
                && floor.isInBossRoom(enemyX, enemyY) != floor.isInBossRoom(targetX, targetY)) {
            return false;
        }
        return GimmickLogic.hasLineOfSight(floor, enemyX, enemyY, targetX, targetY);
    }

    /**
     * 遠距離直線スキル（メダル投げ・石化視線・雷撃）が発動可能な条件か判定する（Issue #857）。
     * 視界内（{@code enemyVisible == true}）かつ8方向直線上で射程内・遮蔽なしの場合のみ {@code true}。
     */
    static boolean canUseRangedStraightSkill(Floor floor, Enemy e,
            int targetX, int targetY, int maxRange,
            List<Enemy> enemies, boolean enemyVisible) {
        return enemyVisible && ProjectileAndCartLogic.canThrowStraightTo(
                floor, e.x, e.y, targetX, targetY, 2, maxRange, enemies, e);
    }

    /**
     * ヒットアンドアウェイ（2マス先攻撃）の射程・遮蔽・ボス部屋境界条件の共通判定（Issue #363 / #382）。
     * 1マス先が歩行可能かつ敵・カート・預かりNPCで遮蔽されておらず、
     * ボス部屋外から部屋内への境界跨ぎでなく、2マス先に敵がいる場合のみ {@code true}。
     */
    static boolean canHitAndAwayTarget(boolean midWalkable, boolean midHasEnemy,
            boolean midHasCart, boolean midHasNpc, boolean blockedByBossRoomBoundary,
            boolean targetHasEnemy) {
        return midWalkable && !midHasEnemy && !midHasCart && !midHasNpc
                && !blockedByBossRoomBoundary && targetHasEnemy;
    }

    /**
     * ヒットアンドアウェイ通常ルートの事前チェックで弾かれた際の表示メッセージキーを返す（Issue #382）。
     * 2マス先に敵がおり、1マス先の遮蔽はないがボス部屋外→部屋内の境界跨ぎで弾かれた場合のみ
     * 専用文言 {@code msg.hit_and_away_boss_room_boundary} を返し、
     * 預かりNPC遮蔽や対象なし等では既存の {@code msg.no_enemy_ahead} を返す。
     */
    static String resolveHitAndAwayBlockedMessageKey(boolean midWalkable, boolean midHasEnemy,
            boolean midHasCart, boolean midHasNpc, boolean blockedByBossRoomBoundary,
            boolean targetHasEnemy) {
        if (midWalkable && !midHasEnemy && !midHasCart && !midHasNpc
                && blockedByBossRoomBoundary && targetHasEnemy) {
            return "msg.hit_and_away_boss_room_boundary";
        }
        return "msg.no_enemy_ahead";
    }

    /** ヒットアンドアウェイの射程（2マス先、1マス先は障害物・敵・NPCなし、ボス部屋境界跨ぎなし）に敵がいるか（Issue #261 / #363 / #382 / #398）。 */
    private boolean hasHitAndAwayTarget() {
        int dx = DIR_DXY[playerFacing][0];
        int dy = DIR_DXY[playerFacing][1];
        int midX = playerX + dx;
        int midY = playerY + dy;
        int tx = playerX + dx * 2;
        int ty = playerY + dy * 2;
        boolean hasTarget = canHitAndAwayTarget(
                floor.isWalkable(midX, midY),
                enemyAt(midX, midY) != null,
                floor.cartAt(midX, midY) != null,
                depositNpcs != null && depositNpcs.npcAt(midX, midY) != null,
                isBlockedByBossRoomBoundary(floor, playerX, playerY, tx, ty),
                enemyAt(tx, ty) != null);
        return resolveTargetAvailabilityForAction(
                hasTarget,
                playerStatus.has(StatusEffect.Kind.CONFUSION),
                playerStatus.incapacitated());
    }

    /**
     * 近接攻撃・体当たりのボス部屋境界チェックを含む対象成立判定（Issue #864）。
     * ボス部屋外（入口ドアタイル含む）から部屋内への攻撃は遮断する。
     */
    static boolean canMeleeOrTackleTarget(boolean blockedByBossRoomBoundary,
            boolean targetHasEnemy) {
        return !blockedByBossRoomBoundary && targetHasEnemy;
    }

    /**
     * 近接攻撃・体当たりの事前チェックで弾かれた際の表示メッセージキーを返す（Issue #864）。
     * ボス部屋境界で遮断された場合はヒットアンドアウェイと揃えて専用文言を返す。
     */
    static String resolveMeleeOrTackleBlockedMessageKey(boolean blockedByBossRoomBoundary,
            boolean targetHasEnemy) {
        if (blockedByBossRoomBoundary && targetHasEnemy) {
            return "msg.hit_and_away_boss_room_boundary";
        }
        return "msg.no_enemy_ahead";
    }

    /** 体当たりの射程（隣接1マス先・ボス部屋境界跨ぎなし）に敵がいるか（Issue #261 / #398 / #864）。 */
    private boolean hasTackleTarget() {
        int nx = playerX + DIR_DXY[playerFacing][0];
        int ny = playerY + DIR_DXY[playerFacing][1];
        boolean hasTarget = canMeleeOrTackleTarget(
                isBlockedByBossRoomBoundary(floor, playerX, playerY, nx, ny),
                enemyAt(nx, ny) != null);
        return resolveTargetAvailabilityForAction(
                hasTarget,
                playerStatus.has(StatusEffect.Kind.CONFUSION),
                playerStatus.incapacitated());
    }

    /** DPスキルを実行する共通ヘルパー（クイックアクション／Xメニュー「スキル」タブ共通。Issue #330）。 */
    private boolean executeDpSkill(int skillIndex) {
        if (gameOver || !QuickActionSelector.isDpSkillUsable(
                skillIndex, dopamine, hasHitAndAwayTarget(), hasTackleTarget())) {
            return false;
        }
        if (skillIndex == QuickActionSelector.DP_SKILL_HIT_AND_AWAY) {
            return hitAndAway();
        }
        if (skillIndex == QuickActionSelector.DP_SKILL_TACKLE) {
            return tackle();
        }
        return false;
    }

    /**
     * L1集約クイックアクションで A を押したときの発動処理（Issue #261 / #330）。
     * 未選択や使えない項目（グレー表示）は無反応・ターン非消費で false を返す。
     */
    private boolean executeQuickActionSelection() {
        if (gameOver || !quickActionSelector.isOpen()) {
            return false;
        }
        QuickActionSelector.Mode mode = quickActionSelector.mode();
        if (mode == QuickActionSelector.Mode.UNSELECTED || mode == QuickActionSelector.Mode.NONE) {
            return false;
        }
        if (mode == QuickActionSelector.Mode.DP_SKILL) {
            boolean ok = executeDpSkill(quickActionSelector.selectedDpSkill());
            if (ok) {
                markQuickActionActivatedIfAlive(quickActionSelector, gameOver);
            }
            return ok;
        }
        // ITEM
        Item sel = quickActionSelector.selectedItem(inventory, equippedWeapon);
        if (!QuickActionSelector.isItemUsable(sel, equippedWeapon, hasAdjacentAttackTarget())) {
            return false;
        }
        if (sel.kind.type == Item.Type.WEAPON) {
            // 装備変更せずその場で1回攻撃（Issue #261 / #330）
            boolean ok = attackFacingWithTemporaryWeapon(sel);
            if (ok) {
                markQuickActionActivatedIfAlive(quickActionSelector, gameOver);
            }
            return ok;
        }
        int invIdx = inventory.indexOf(sel);
        if (invIdx < 0) {
            return false;
        }
        if (sel.kind.type == Item.Type.ARROW) {
            if (!beginPlayerAction()) {
                markQuickActionActivatedIfAlive(quickActionSelector, gameOver);
                return true;
            }
            if (throwDartAt(invIdx, true)) {
                turn++;
                enemyTurn();
                markQuickActionActivatedIfAlive(quickActionSelector, gameOver);
                return true;
            }
            return false;
        }
        boolean ok = useItem(invIdx);
        if (ok) {
            markQuickActionActivatedIfAlive(quickActionSelector, gameOver);
        }
        return ok;
    }

    /**
     * クイックアクション発動完了時の再入ロック設定（Issue #359）。
     * 発動ターン中にゲームオーバーへ遷移した場合は、{@code triggerGameOver()} で
     * 解除された {@code lockedUntilRelease} を再セットしない。
     */
    static void markQuickActionActivatedIfAlive(QuickActionSelector selector, boolean gameOver) {
        if (selector == null) {
            return;
        }
        if (gameOver) {
            selector.reset();
        } else {
            selector.markActivated();
        }
    }

    /**
     * 一時武器攻撃の装備差し替え・復元とターン進行の順序をテスト可能にするコールバック（Issue #359）。
     */
    interface TemporaryWeaponContext {
        Item getEquippedWeapon();
        void setEquippedWeapon(Item weapon);
        void resolveAttackWithoutEndingTurn();
        boolean isGameOver();
        void advanceTurnAfterAttack();
    }

    /**
     * 一時武器へ差し替えて攻撃だけ解決し、本来の装備武器を復元してからターンを進める（Issue #359）。
     * 攻撃解決中にゲームオーバーになった場合は敵ターンを実行しない。
     */
    static void runTemporaryWeaponAttack(Item tempWeapon, TemporaryWeaponContext ctx) {
        Item prevWeapon = ctx.getEquippedWeapon();
        ctx.setEquippedWeapon(tempWeapon);
        try {
            ctx.resolveAttackWithoutEndingTurn();
        } finally {
            ctx.setEquippedWeapon(prevWeapon);
        }
        if (!ctx.isGameOver()) {
            ctx.advanceTurnAfterAttack();
        }
    }

    /**
     * 混乱状態に応じた攻撃方向インデックス（0〜7）を解決する（Issue #364）。
     * 非混乱時は {@code currentFacing} をそのまま返し、混乱時は {@code randomDirIndex} を 0〜7 へ正規化して返す。
     */
    static int resolveConfusedDirectionIndex(int currentFacing, boolean confused, int randomDirIndex) {
        if (!confused) {
            return currentFacing;
        }
        int len = DIR_DXY.length;
        return ((randomDirIndex % len) + len) % len;
    }

    /**
     * クイックアクションの一時武器攻撃における混乱判定・blockedCartTarget クリア・分岐処理を
     * 単体テスト可能にするコールバック（Issue #364）。
     */
    interface TemporaryWeaponActionCallbacks {
        boolean hasEnemyAt(int dx, int dy);
        boolean hasCartAt(int dx, int dy);
        boolean beginPlayerAction();
        void clearBlockedCartTarget();
        int nextRandomDirectionIndex();
        void onConfusedDirectionResolved(int resolvedFacing);
        void attackEnemyWithTemporaryWeapon(Item tempWeapon, int dx, int dy);
        void pushOrDestroyCartAt(int dx, int dy);
        void onConfusedMiss();
    }

    /**
     * 一時武器攻撃の入口チェック・混乱方向再解決・分岐（敵攻撃／カート押し／混乱空振り）を実行する（Issue #364 / #398）。
     * 非混乱時のみ正面対象有無で事前判定し、混乱中は正面に対象がいなくてもランダム方向へ攻撃または空振り（1ターン消費）へ進む。
     * 混乱空振り時は一時武器差し替えを行わず、空振りコールバックのみで1ターン消費する。
     */
    static boolean executeTemporaryWeaponAttack(Item tempWeapon, boolean gameOver, int currentFacing,
            boolean confused, TemporaryWeaponActionCallbacks cb) {
        if (gameOver || tempWeapon == null) {
            return false;
        }
        int dx = DIR_DXY[currentFacing][0];
        int dy = DIR_DXY[currentFacing][1];
        if (!confused && !cb.hasEnemyAt(dx, dy) && !cb.hasCartAt(dx, dy)) {
            return false;
        }
        if (!cb.beginPlayerAction()) {
            cb.clearBlockedCartTarget();
            return true;
        }
        cb.clearBlockedCartTarget();
        if (confused) {
            int resolvedFacing = resolveConfusedDirectionIndex(currentFacing, true, cb.nextRandomDirectionIndex());
            dx = DIR_DXY[resolvedFacing][0];
            dy = DIR_DXY[resolvedFacing][1];
            cb.onConfusedDirectionResolved(resolvedFacing);
        }
        if (cb.hasEnemyAt(dx, dy)) {
            cb.attackEnemyWithTemporaryWeapon(tempWeapon, dx, dy);
            return true;
        }
        if (cb.hasCartAt(dx, dy)) {
            cb.pushOrDestroyCartAt(dx, dy);
            return true;
        }
        if (confused) {
            cb.onConfusedMiss();
            return true;
        }
        return true;
    }

    /** 装備中武器を変えずに、指定武器でその場1回攻撃する（Issue #261 / #359 / #364 / #864）。 */
    private boolean attackFacingWithTemporaryWeapon(final Item tempWeapon) {
        final boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        return executeTemporaryWeaponAttack(tempWeapon, gameOver, playerFacing, confused,
                new TemporaryWeaponActionCallbacks() {
                    @Override
                    public boolean hasEnemyAt(int dx, int dy) {
                        int nx = playerX + dx;
                        int ny = playerY + dy;
                        boolean hasEnemy = enemyAt(nx, ny) != null;
                        boolean blocked = isBlockedByBossRoomBoundary(
                                floor, playerX, playerY, nx, ny);
                        if (!canMeleeOrTackleTarget(blocked, hasEnemy)) {
                            if (!confused && hasEnemy && blocked) {
                                setMessage(Localization.t("msg.hit_and_away_boss_room_boundary"));
                            }
                            return false;
                        }
                        return true;
                    }

                    @Override
                    public boolean hasCartAt(int dx, int dy) {
                        return floor.cartAt(playerX + dx, playerY + dy) != null;
                    }

                    @Override
                    public boolean beginPlayerAction() {
                        return MallScreen.this.beginPlayerAction();
                    }

                    @Override
                    public void clearBlockedCartTarget() {
                        blockedCartTarget = null;
                    }

                    @Override
                    public int nextRandomDirectionIndex() {
                        return playRng.nextInt(DIR_DXY.length);
                    }

                    @Override
                    public void onConfusedDirectionResolved(int resolvedFacing) {
                        playerFacing = resolvedFacing;
                        setMessage(Localization.t("msg.status_confused"));
                    }

                    @Override
                    public void attackEnemyWithTemporaryWeapon(Item weapon, int dx, int dy) {
                        final int attackNx = playerX + dx;
                        final int attackNy = playerY + dy;
                        final Enemy attackTarget = enemyAt(attackNx, attackNy);
                        if (attackTarget == null) {
                            return;
                        }
                        if (isBlockedByBossRoomBoundary(floor, playerX, playerY, attackNx, attackNy)) {
                            setMessage(Localization.t("msg.hit_and_away_boss_room_boundary"));
                            return;
                        }
                        runTemporaryWeaponAttack(weapon, new TemporaryWeaponContext() {
                            @Override
                            public Item getEquippedWeapon() {
                                return equippedWeapon;
                            }

                            @Override
                            public void setEquippedWeapon(Item w) {
                                equippedWeapon = w;
                            }

                            @Override
                            public void resolveAttackWithoutEndingTurn() {
                                attackEnemyAt(attackNx, attackNy, attackTarget, false);
                            }

                            @Override
                            public boolean isGameOver() {
                                return gameOver;
                            }

                            @Override
                            public void advanceTurnAfterAttack() {
                                turn++;
                                enemyTurn();
                            }
                        });
                    }

                    @Override
                    public void pushOrDestroyCartAt(int dx, int dy) {
                        int nx = playerX + dx;
                        int ny = playerY + dy;
                        Floor.Cart cart = floor.cartAt(nx, ny);
                        if (cart == null) {
                            return;
                        }
                        // 目の前がカートの場合は通常攻撃と同じく押し出し／破壊
                        if (canPushCart(cart, dx, dy) && pushCart(cart, dx, dy)) {
                            attackLungeTimer = ATTACK_LUNGE_TIME;
                            attackDir = playerFacing;
                            sfx.play(SoundEffects.Se.ATTACK);
                            turn++;
                            pendingTurnAction = TURN_ACTION_WALK;
                            enemyTurn();
                        } else {
                            destroyCart(cart, nx, ny);
                        }
                    }

                    @Override
                    public void onConfusedMiss() {
                        sfx.playBump();
                        turn++;
                        pendingTurnAction = TURN_ACTION_WAIT;
                        enemyTurn();
                    }
                });
    }

    /** Q12：L+Y＝武器を切り替える（持ち物の武器を順に装備する）。 */
    private boolean switchWeapon() {
        java.util.List<Item> weapons = new java.util.ArrayList<Item>();
        if (equippedWeapon != null) {
            weapons.add(equippedWeapon);
        }
        for (Item it : inventory) {
            if (it.kind.type == Item.Type.WEAPON) {
                weapons.add(it);
            }
        }
        if (weapons.isEmpty()) {
            setMessage(Localization.t("msg.no_weapon"));
            return false;
        }
        int cur = -1;
        for (int i = 0; i < weapons.size(); i++) {
            if (weapons.get(i) == equippedWeapon) {
                cur = i;
                break;
            }
        }
        int next = (cur + 1) % weapons.size();
        Item target = weapons.get(next);
        if (target == equippedWeapon) {
            setMessage(Localization.t("msg.equipped", target.kind.label()));
            return true;
        }
        int idx = inventory.indexOf(target);
        if (idx < 0) {
            setMessage(Localization.t("msg.no_weapon"));
            return false;
        }
        return useItem(idx);
    }

    /** Q12：L+B＝杖を切り替える（杖のアイテムはまだないためメッセージのみ）。 */
    private boolean switchStaff() {
        setMessage(Localization.t("msg.no_staff"));
        return false;
    }

    /** Q12：L+A＝ダーツを投げる。持ち物の中の最初のダーツを使う。 */
    private boolean switchArrow() {
        int idx = -1;
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.get(i).kind == Item.Kind.DARTS) {
                idx = i;
                break;
            }
        }
        // ダーツがなければ他の投擲系・転がる系を投げる（2026-12-15決定。
        // 状態異常・割合／固定ダメージ系は持ち物から選んで投げる）。
        if (idx < 0) {
            for (int i = 0; i < inventory.size(); i++) {
                Item.Kind k = inventory.get(i).kind;
                if (k.type == Item.Type.ARROW && k.statusKind == null
                        && !k.percentDamageItem && !k.fixedDamageItem) {
                    idx = i;
                    break;
                }
            }
        }
        if (!playerStatus.incapacitated() && idx < 0) {
            setMessage(Localization.t("msg.no_arrow"));
            return false;
        }
        if (!beginPlayerAction()) {
            return true;
        }
        if (throwDartAt(idx, true)) {
            turn++;
            enemyTurn();
            return true;
        }
        return false;
    }

    /**
     * ダーツを投げる（2026-12-09実装。プレイヤーの遠距離武器）。
     * 指定したインデックスのダーツを1つ消費し、向いている方向へ直線に飛ばす。
     * 1マスずつ進み、敵がいるマスで止まってダメージを与える。
     * ダメージはシレン式でプレイヤーの攻撃力で決まる（Enemy.calcDamage）。
     * 壁（歩行不可タイル）に当たるか射程（ARROW_RANGE=10マス）を超えれば消える。
     * ダーツは当たっても外れても消える（回収できない）。
     * 飛行アニメーションはなし。瞬間的に命中させる。
     * ターンの消費と enemyTurn() は呼び出し側で行う。
     * @return ダーツを投げた場合は true（投げられなかった場合は false）。
     */
    boolean throwDartAt(int index, boolean record) {
        if (gameOver || index < 0 || index >= inventory.size()) {
            return false;
        }
        Item it = inventory.get(index);
        if (it.kind.type != Item.Type.ARROW) {
            return false;
        }
        if (it.count > 1) {
            it.count--;
        } else {
            inventory.remove(index);
        }
        if (record) {
            recordRecent(it.kind);
        }
        recordRecentActivity(it.kind, "used");
        if (it.kind.category() == Item.Category.GADGET) {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().recordGadgetUse();
            syncAndSaveTitleProgress(titlesBefore);
        }
        // 混乱中は遠隔投擲もランダム方向へ逸らし、実際に投げた方向へ向きを更新する（Issue #133）。
        boolean confused = playerStatus.has(StatusEffect.Kind.CONFUSION);
        int[] dir = ProjectileAndCartLogic.resolveThrowDirection(
                playerFacing, confused, DIR_DXY, playRng);
        if (confused) {
            playerFacing = directionOf(dir[0], dir[1]);
            setMessage(Localization.t("msg.status_confused"));
        }
        triggerThrowEffect(combatEffects, sfx, false, playerX, playerY, dir[0], dir[1]);
        final Item.Kind throwKind = it.kind;
        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateThrow(
                floor, throwKind, playerX, playerY, dir[0], dir[1], enemies, playRng,
                new ProjectileAndCartLogic.ThrowHitHandler() {
                    @Override
                    public void onHit(Enemy target, int x, int y) {
                        applyThrownItemHit(throwKind, target, x, y);
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        setMessage(Localization.t("msg.roll_spin", throwKind.label()));
                        recordEvent("roll_spin");
                    }
                });
        activeThrowAnims.add(new ProjectileAndCartLogic.ThrowAnim(throwKind, res, false));
        // 敵に当たらなかった投擲アイテムは消費せず最後の歩行可能マスへ床ドロップする（トルネコ式、Issue #284）。
        if (!res.hitAny) {
            dropItemAtOrNear(throwKind, res.dropX, res.dropY);
        }
        if (res.stopReason == ProjectileAndCartLogic.ThrowStopReason.WALL) {
            if (!res.hitAny) {
                setMessage(throwKind == Item.Kind.DARTS
                        ? Localization.t("msg.dart_wall")
                        : Localization.t("msg.throw_wall", throwKind.label()));
            }
            return true;
        }
        if (res.stopReason == ProjectileAndCartLogic.ThrowStopReason.CART) {
            if (!res.hitAny) {
                setMessage(Localization.t("msg.throw_cart", throwKind.label()));
            }
            return true;
        }
        if (res.stopReason == ProjectileAndCartLogic.ThrowStopReason.BOSS_ROOM_BOUNDARY) {
            if (!res.hitAny) {
                setMessage(Localization.t("msg.throw_boss_room_boundary", throwKind.label()));
            }
            return true;
        }
        if (res.hitAny) {
            return true;
        }
        setMessage(throwKind == Item.Kind.DARTS
                ? Localization.t("msg.dart_miss")
                : Localization.t("msg.throw_miss", throwKind.label()));
        return true;
    }

    /** 遠隔投擲・転がる系アイテムが敵に命中したときの効果適用（MallScreen側の演出・状態更新）。 */
    private void applyThrownItemHit(Item.Kind kind, Enemy target, int x, int y) {
        Enemy.Part part = target.partAt(x, y);
        double partMult = Enemy.partDamageMultiplier(part);
        if (kind.percentDamageItem || kind.fixedDamageItem) {
            int fixed = kind.percentDamageItem
                    ? (int) Math.round(target.maxHp * kind.percentDamage() / 100.0)
                    : kind.fixedDamage();
            int damage = target.takeFixedDamage(fixed, partMult);
            if (target.isBoss && damage > 0) {
                addDopamine(DOPAMINE_PER_BOSS_HIT);
            }
            recordEvent("attack");
            flash(1f, 0.7f, 0.4f);
            attackFlashTimer = 0.2f;
            attackFlashX = x;
            attackFlashY = y;
            if (target.isAlive()) {
                setMessage(part == Enemy.Part.INVINCIBLE
                        ? Localization.t("msg.part_invincible", target.label())
                        : part == Enemy.Part.WEAK
                        ? Localization.t("msg.part_weak", target.label(), damage)
                        : Localization.t("msg.attacked", target.label(), damage));
                if (damage > 0 && target.status.has(StatusEffect.Kind.SLEEP)) {
                    target.status.clear(StatusEffect.Kind.SLEEP);
                    setMessage(Localization.t("msg.status_woke", target.label()));
                }
            } else {
                onEnemyDefeated(target, damage, true);
            }
            return;
        }
        if (kind.statusKind != null) {
            if (part == Enemy.Part.INVINCIBLE) {
                flash(0.8f, 0.8f, 1f);
                attackFlashTimer = 0.2f;
                attackFlashX = x;
                attackFlashY = y;
                setMessage(Localization.t("msg.part_invincible", target.label()));
                recordEvent("part_invincible");
                return;
            }
            flash(0.8f, 0.8f, 1f);
            attackFlashTimer = 0.2f;
            attackFlashX = x;
            attackFlashY = y;
            applyStatusToEnemy(target, kind.statusKind, kind.statusDuration);
            return;
        }
        damageEnemyThrown(target, x, y, kind.throwPower, true);
    }

    /** Q12：L+X＝その他のアイテムを使う（回復アイテムを 1 つ使う）。 */
    private boolean switchOther() {
        for (int i = 0; i < inventory.size(); i++) {
            Item.Kind k = inventory.get(i).kind;
            if (k.type == Item.Type.CONSUMABLE && k.heal > 0) {
                return useItem(i);
            }
        }
        setMessage(Localization.t("msg.no_consumable"));
        return false;
    }

    /** Q12：L+R＝最近使った 5 つを循環して使う・装備する。 */
    private boolean cycleRecent() {
        if (recentItems.isEmpty()) {
            setMessage(Localization.t("msg.no_recent"));
            return false;
        }
        int size = recentItems.size();
        int start = (recentIndex + 1) % size;
        for (int tries = 0; tries < size; tries++) {
            int pos = (start + tries) % size;
            Item.Kind kind = recentItems.get(pos);
            int idx = -1;
            for (int i = 0; i < inventory.size(); i++) {
                if (inventory.get(i).kind == kind) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                recentIndex = pos;
                // 循環中は並びを変えないため、最近使った記録は更新しない。
                return useItem(idx, false);
            }
        }
        setMessage(Localization.t("msg.no_recent_item"));
        return false;
    }

    /**
     * 敵のターン。敵はプレイヤーの1ターンごとに1回行動する。
     * - プレイヤーに隣接（8方向で1マス）していたら攻撃する。
     * - プレイヤーが5マス以内にいるとプレイヤーに向かって1マス近づく。
     * - それ以外はランダムな方向に1マスうろつく（壁や他の敵の方向には動かない）。
     * 移動・攻撃した方向を向く。攻撃時は突進アニメーションと斬撃を見せる。
     */
    void enemyTurn() {
        if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
            pendingTurnAction = TURN_ACTION_OTHER;
            return;
        }
        // 倍速（2026-12-13決定・Issue #388修正）：主人公が2回行動できるよう、
        // 敵ターンを隔回で省略する。スキップ回は主人公側のターン終了処理のみ進め、
        // 敵の状態異常持続・毒ダメージ・フロア滞在ターン・敵リスポーンは敵ターン実行時のみ進める。
        boolean playerHasHaste = playerStatus.has(StatusEffect.Kind.HASTE);
        playerHasteToggle = nextPlayerHasteToggle(playerHasHaste, playerHasteToggle);
        if (!shouldExecuteEnemyTurn(playerHasHaste, playerHasteToggle)) {
            onPlayerTurnEnd(false);
            return;
        }
        checkBossRoomEntry();
        if (shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
            pendingTurnAction = TURN_ACTION_OTHER;
            return;
        }
        List<Enemy> acting = new ArrayList<Enemy>(enemies);
        for (Enemy e : acting) {
            if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
                break;
            }
            if (!enemies.contains(e)) {
                continue;
            }
            // ボス部屋（2026-12-13決定）：主人公が入室するまでボスは
            // 動かない（入口の外は安全な準備空間）。
            if (e.isBoss && floor.hasBossRoom && !bossRoomActivated) {
                continue;
            }
            // どの行動経路（睡眠・麻痺／吸着床脱出失敗／逃走中盗み敵／速い敵／通常行動）でも
            // 行動後に1ターン1回だけ館内放送の残りターンを減算する（PR #567 レビュー指摘対応）。
            try {
                // 状態異常（2026-12-13決定）：睡眠・麻痺では行動できない。
                // 鈍足は隔ターン、倍速は2回行動、混乱はランダム行動。
                if (e.status.incapacitated()) {
                    continue;
                }
                // 再逃走判定は必ず吸着床の脱出判定より先に行うこと（Issue #375）。
                // 吸着床上で主人公と隣接した盗品所持中の盗み敵を先に逃走モードへ入れておかないと、
                // 隣接時の脱出判定がスキップされて fleeingThiefTurn() で移動不可のまま永久停止し
                // fleeTurns だけ加算される不具合が再発する。
                // 脱出失敗時は continue で fleeingThiefTurn() へ進まず fleeTurns も増えない
                // （fleeing フラグのみ立って次ターン以降も脱出判定対象になる）。
                if (ThiefFleeLogic.shouldResumeFleeing(e, floor, playerX, playerY, SIGHT)) {
                    // ワープ後に通常行動へ戻っていた盗品所持中の盗み敵は、
                    // 主人公を視認したら再び逃走モードへ入る（Issue #180）。
                    e.startFleeing();
                }
                // 吸着床（2026-12-13決定）：ハマっている敵は移動できない。
                // 通常敵は主人公に隣接していれば攻撃できるので非隣接時のみ脱出判定する。
                // 逃走中の盗み敵は隣接していても攻撃せず逃走するため、隣接時でも脱出判定を行い、
                // 抜けられなければこのターンは行動せず（fleeTurns も増やさない）、
                // 抜けられれば同ターンに fleeingThiefTurn() へ進む（Issue #375）。
                if (shouldAttemptAdhesiveEscape(
                        e.stuckStage, e.distanceTo(playerX, playerY), e.isFleeingThief())
                        && !tryEscapeAdhesiveEnemy(e)) {
                    continue;
                }
                if (e.isFleeingThief()) {
                    fleeingThiefTurn(e);
                    continue;
                }
                if (e.isFast()) {
                    // 速い敵（Issue #9）は専用の行動処理（2歩移動・攻撃1回）。
                    fastEnemyTurn(e);
                    continue;
                }
                int actions = e.status.actionsPerTurn();
                for (int a = 0; a < actions; a++) {
                    if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())
                            || !enemies.contains(e)) {
                        break;
                    }
                    if (a > 0 && e.stuckStage > 0
                            && e.distanceTo(playerX, playerY) > 1) {
                        break;
                    }
                    if (!e.status.consumeSpeedTurn()) {
                        break;
                    }
                    if (e.status.has(StatusEffect.Kind.CONFUSION)) {
                        confusedEnemyAct(e, true);
                    } else {
                        enemyAct(e, true);
                    }
                }
            } finally {
                if (!gameOver && !shouldSkipEnemyTurnForStory(storyManager.isShowing())
                        && e.isAlive() && enemies.contains(e)) {
                    e.tickBroadcastTurn();
                }
            }
        }
        if (shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
            pendingTurnAction = TURN_ACTION_OTHER;
            return;
        }
        onPlayerTurnEnd(true);
    }

    /** 符号（-1／0／1）。巨大ボスの突進方向などに使う。 */
    private static int sign(float v) {
        return v > 0 ? 1 : v < 0 ? -1 : 0;
    }

    /**
     * 速い敵のターン（2026-12-13決定、Issue #9）：1ターンに2歩動けるが
     * 攻撃は1回まで。ターン開始時に隣接していたら攻撃して終了し
     * （追加移動なし）、移動して隣接してもそのターンは攻撃しない。
     * 移動＋攻撃まで許すと2マス先から先制できてしまい、紙装甲でも
     * 危険度が高すぎるため。詰めてきたら主人公が先に1発入れられる
     * のが紙装甲への対抗手段になる。
     * 状態異常との相互作用（睡眠・麻痺は enemyTurn 側で行動不能）：
     * - 鈍足：歩数が2→1になる（生来の速さが打ち消される）。
     *   攻撃は元々1ターン1回なので、隣接時の攻撃頻度は変わらない。
     * - 倍速：歩数は2のまま、通常行動を1回分追加する
     *   （隣接していれば追加攻撃、していなければ追加の1歩）。
     *   4歩や移動＋2回攻撃にはならない。
     * - 混乱：2歩ともランダム移動。攻撃できるのはターン開始時に
     *   隣接していて最初の1歩が主人公のマスへ向かったときだけ。
     * 吸着床・滑る床・ギミックは各歩で処理する。途中で吸着床に
     * ハマったら残りの歩数は消え、そのターンに抜ける判定は
     * もう一度しない（判定はターン開始時の1回だけ）。
     */
    private void fastEnemyTurn(Enemy e) {
        boolean confused = e.status.has(StatusEffect.Kind.CONFUSION);
        boolean haste = e.status.has(StatusEffect.Kind.HASTE);
        int steps = e.status.has(StatusEffect.Kind.SLOW) ? 1 : 2;
        boolean adjacentAtStart = e.weaponAdjacentTo(playerX, playerY)
                && isSameBossRoomSide(floor, e, playerX, playerY);
        if (adjacentAtStart && !confused) {
            enemyAct(e, true);
        } else {
            for (int s = 0; s < steps; s++) {
                if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())
                        || !enemies.contains(e) || !e.isAlive()) {
                    break;
                }
                boolean allowAttack = confused && adjacentAtStart && s == 0;
                if (e.stuckStage > 0 && !allowAttack) {
                    // 途中で吸着床にハマった。残りの歩数は消える。
                    // ターン開始時に吸着床上で隣接していた混乱敵の1歩目だけは
                    // 攻撃判定を許す（移動は confusedEnemyAct 側で禁止）。
                    break;
                }
                boolean mayContinue = confused
                        ? confusedEnemyAct(e, allowAttack)
                        : enemyAct(e, false);
                if (!mayContinue) {
                    break;
                }
            }
        }
        // 倍速の追加行動1回分。吸着床で動けない間は、隣接時の
        // 追加攻撃だけを許す（移動はしない）。
        if (haste && !gameOver && !shouldSkipEnemyTurnForStory(storyManager.isShowing())
                && enemies.contains(e) && e.isAlive()
                && !(e.stuckStage > 0 && e.distanceTo(playerX, playerY) > 1)) {
            if (confused) {
                confusedEnemyAct(e, true);
            } else {
                enemyAct(e, true);
            }
        }
    }

    /** 混乱した敵の行動（2026-12-13決定）：ランダムな方向に移動し、
     * 主人公のいるマスなら攻撃する。allowAttack が false のときは
     * 主人公のマスへは進めず、その場に留まる（速い敵の2歩目用）。
     * 戻り値は「続けて歩いてよいか」（攻撃したら false）。 */
    private boolean confusedEnemyAct(Enemy e, boolean allowAttack) {
        int[] d = DIR_DXY[playRng.nextInt(DIR_DXY.length)];
        int nx = e.x + d[0];
        int ny = e.y + d[1];
        // 巨大ボスは武器部位が隣接しているときだけ攻撃できる。
        // 向きを先に変えると部位が回ってしまうため、判定後に変える。
        boolean attacks = allowAttack
                && isSameBossRoomSide(floor, e, playerX, playerY)
                && (e.isGiant()
                        ? e.occupiesAt(nx, ny, playerX, playerY)
                                && e.weaponAdjacentTo(playerX, playerY)
                        : nx == playerX && ny == playerY);
        if (!e.isGiant()) {
            e.facing = directionOf(d[0], d[1]);
        }
        if (attacks) {
            // 防具コンボの軽減系メッセージは被弾メッセージより後に表示するため一時保持する（Issue #213）。
            String[] armorPreComboMsg = new String[1];
            int damage = applyArmorComboPreDamage(
                    Enemy.calcDamage(e.attack, playerDefenseEffective(), playRng),
                    armorPreComboMsg);
            playerHp -= damage;
            if (damage > 0) {
                encyclopedia.titleStats().onPlayerDamaged();
            }
            if (playerHp > 0 && damage > 0) {
                wakePlayerFromSleep();
            }
            recordEvent("damaged");
            flash(1f, 0.2f, 0.2f);
            e.lungeTimer = ATTACK_LUNGE_TIME;
            e.lungeDir = e.isGiant()
                    ? directionOf(sign(playerX - e.centerX()),
                            sign(playerY - e.centerY()))
                    : e.facing;
            slashTimer = SLASH_TIME;
            slashX = playerX;
            slashY = playerY;
            combatEffects.spawnPlayerDamageEffect(playerX, playerY,
                    sign(playerX - e.centerX()), sign(playerY - e.centerY()),
                    damage, playerHp, playerMaxHp());
            setMessage(Localization.t("msg.hit_by", e.label(), damage));
            if (armorPreComboMsg[0] != null) {
                setMessage(armorPreComboMsg[0]);
            }
            if (playerHp <= 0) {
                triggerGameOver(GameOverCause.CONFUSED_ENEMY_ATTACK, e.label(), damage);
            }
            playPlayerDamageSe();
            applyArmorComboPostDamage(e, damage, true);
            return false;
        }
        // 吸着床にハマっている間は移動できない（攻撃は上の分岐で済む）。
        if (e.stuckStage == 0 && canEnemyMoveTo(e, nx, ny)) {
            e.x = nx;
            e.y = ny;
            e.facing = directionOf(d[0], d[1]);
            boolean gimmickStopped = processEnemyGimmickOnEnter(e, d[0], d[1]);
            if (!gimmickStopped
                    && e.isAlive() && enemies.contains(e)
                    && enemyOnSlippery(e)) {
                gimmickStopped = slideEnemy(e, d[0], d[1]);
            }
            // ワープ・地雷・落とし穴・吸着床などで停止したら続けて歩けない。
            return !gimmickStopped && e.isAlive() && enemies.contains(e) && e.stuckStage == 0;
        }
        // 壁・敵・主人公のマスで進めなかった場合はその場に留まる。
        // 速い敵は次の歩で別のランダム方向を試せる。
        return e.stuckStage == 0;
    }

    /** 敵1体の通常行動（enemyTurn から状態異常の判定後に呼ばれる）。
     * allowAttack が false のときは攻撃（メダル投げ・シール貼り含む）を
     * せず、隣接していたらその場で止まる（速い敵の移動歩用。Issue #9）。
     * 戻り値は「続けて歩いてよいか」（攻撃・行動消費・移動不可なら false）。 */
    private boolean enemyAct(Enemy e, boolean allowAttack) {
        int dist = e.distanceTo(playerX, playerY);
        // サボる店員：高確率でターンをスキップする（2026-12-08実装）。
        if (e.hasSkill(EnemySkill.SLACK_OFF) && playRng.nextDouble() < SLACK_SKIP_CHANCE) {
            if (enemyVisible(e)) {
                setMessage(Localization.t("msg.slacking_skip", e.label()));
            }
            return false;
        }
        // ゲームセンター店員：視界内かつ主人公が8方向直線上・メダル射程内で壁や他敵に遮られないときだけ投げる（Issue #284 / #311 / #857）。
        if (allowAttack && e.hasSkill(EnemySkill.MEDAL_THROW)
                && canUseRangedStraightSkill(
                        floor, e, playerX, playerY, Item.Kind.MEDAL.throwRange, enemies, enemyVisible(e))) {
            throwMedal(e);
            return false;
        }
        // バジリスク：視界内かつ8方向直線上・射程5マス内で遮蔽がないとき石化視線で麻痺を付与する（Issue #387 / #857）。
        if (allowAttack && e.hasSkill(EnemySkill.PETRIFY_GAZE)
                && canUseRangedStraightSkill(
                        floor, e, playerX, playerY, PETRIFY_GAZE_RANGE, enemies, enemyVisible(e))
                && playRng.nextDouble() < PETRIFY_GAZE_CHANCE) {
            e.facing = directionOf(playerX - e.x, playerY - e.y);
            triggerGazeBeamEffect(EnemySkill.PETRIFY_GAZE, combatEffects, sfx,
                    e.centerX(), e.centerY(), playerX, playerY);
            flash(0.55f, 0.85f, 0.45f);
            applyStatusToPlayer(StatusEffect.Kind.PARALYSIS,
                    StatusEffect.Kind.PARALYSIS.defaultDuration,
                    Localization.t("msg.petrify_gaze", e.label()));
            recordEvent("petrify_gaze");
            return false;
        }
        // 麒麟：視界内かつ8方向直線上・射程5マス内で遮蔽がないとき遠距離雷撃＋低確率麻痺（Issue #387 / #857 / #892）。
        if (allowAttack && e.hasSkill(EnemySkill.LIGHTNING_BOLT)
                && canUseRangedStraightSkill(
                        floor, e, playerX, playerY, LIGHTNING_BOLT_RANGE, enemies, enemyVisible(e))
                && playRng.nextDouble() < LIGHTNING_BOLT_CHANCE) {
            executeLightningBoltAttack(e);
            return false;
        }
        // 歪みクレーマー：近距離の視界内・射線内で叫び、DP減少と確率で混乱を付与する（Issue #243 / #395 / #821）。
        if (allowAttack && e.hasSkill(EnemySkill.DP_DRAIN_SHOUT)
                && canComplainerShout(floor, e.x, e.y, playerX, playerY, dist, enemyVisible(e))
                && playRng.nextDouble() < COMPLAINER_SHOUT_CHANCE) {
            e.facing = directionOf(playerX - e.x, playerY - e.y);
            triggerShoutEffect(combatEffects, sfx, e.centerX(), e.centerY(), playerX, playerY);
            flash(0.88f, 0.25f, 0.65f);
            addDopamine(-COMPLAINER_SHOUT_DP_LOSS);
            int loss = Math.round(COMPLAINER_SHOUT_DP_LOSS);
            if (playRng.nextDouble() < COMPLAINER_SHOUT_CONFUSE_CHANCE) {
                applyStatusToPlayer(StatusEffect.Kind.CONFUSION,
                        StatusEffect.Kind.CONFUSION.defaultDuration,
                        Localization.t("msg.complainer_shout_confuse", e.label(), loss));
            } else {
                setMessage(Localization.t("msg.complainer_shout", e.label(), loss));
            }
            recordEvent("complainer_shout");
            return false;
        }
        // 巨大ボス（2026-12-13決定）は武器部位が主人公に隣接しているとき
        // だけ攻撃できる。通常敵は隣接＝武器部位隣接と同じ。
        if (e.weaponAdjacentTo(playerX, playerY)
                && isSameBossRoomSide(floor, e, playerX, playerY)) {
            if (!allowAttack) {
                // 速い敵が移動して隣接したところ。そのターンは攻撃せず、
                // 主人公の周りを回り込まずにその場で止まる（Issue #9）。
                e.facing = directionOf(playerX - e.x, playerY - e.y);
                return false;
            }
            // 割引シールを貼る店員：確率で攻撃の代わりにシールを貼る（2026-12-08実装）。
            if (e.hasSkill(EnemySkill.DISCOUNT_STICKER) && tryApplySticker(e)) {
                return false;
            }
            // 防具コンボの軽減系メッセージは被弾メッセージより後に表示するため一時保持する（Issue #213）。
            String[] armorPreComboMsg = new String[1];
            int damage = applyArmorComboPreDamage(
                    Enemy.calcDamage(e.attack, playerDefenseEffective(), playRng),
                    armorPreComboMsg);
            playerHp -= damage;
            if (damage > 0) {
                encyclopedia.titleStats().onPlayerDamaged();
            }
            // 睡眠は攻撃を受けると解ける（2026-12-13決定）。
            if (playerHp > 0 && damage > 0) {
                wakePlayerFromSleep();
            }
            recordEvent("damaged");
            flash(1f, 0.2f, 0.2f);
            if (!e.isGiant()) {
                e.facing = directionOf(playerX - e.x, playerY - e.y);
            }
            e.lungeTimer = ATTACK_LUNGE_TIME;
            e.lungeDir = e.isGiant()
                    ? directionOf(sign(playerX - e.centerX()),
                            sign(playerY - e.centerY()))
                    : e.facing;
            slashTimer = SLASH_TIME;
            slashX = playerX;
            slashY = playerY;
            combatEffects.spawnPlayerDamageEffect(playerX, playerY,
                    sign(playerX - e.centerX()), sign(playerY - e.centerY()),
                    damage, playerHp, playerMaxHp());
            setMessage(Localization.t("msg.hit_by", e.label(), damage));
            if (armorPreComboMsg[0] != null) {
                setMessage(armorPreComboMsg[0]);
            }
            if (playerHp <= 0) {
                triggerGameOver(GameOverCause.ENEMY_ATTACK, e.label(), damage);
            }
            playPlayerDamageSe();
            applyArmorComboPostDamage(e, damage, true);
            if (!gameOver && e.isAlive() && e.isThief()) {
                // 盗む敵（万引き犯・スリ・歪み万引き犯）：攻撃時に確率で持ち物を1つ盗む。
                // 盗んだものはその敵が持ち歩き、倒すと必ず落として返す。
                trySteal(e);
            }
            if (!gameOver && e.isAlive()) {
                // 吸血（チュパカブラ・バンパイア）：与ダメージの半分を回復（Issue #387）。
                if (e.hasSkill(EnemySkill.LIFE_DRAIN) && damage > 0 && e.hp < e.maxHp) {
                    int heal = Math.min(e.maxHp - e.hp, Math.max(1, damage / 2));
                    e.hp += heal;
                    if (enemyVisible(e)) {
                        triggerDrainEffect(combatEffects, sfx, e.centerX(), e.centerY(), playerX, playerY);
                        setMessage(Localization.t("msg.enemy_life_drain", e.label(), heal));
                    }
                    recordEvent("enemy_life_drain");
                }
                // 状態異常付与系（毒／毒・麻痺／呪符鈍足）。
                if (e.hasSkill(EnemySkill.POISON_BITE)
                        && playRng.nextDouble() < SNAKE_POISON_CHANCE) {
                    applyStatusToPlayer(StatusEffect.Kind.POISON,
                            StatusEffect.Kind.POISON.defaultDuration,
                            Localization.t("msg.enemy_status_inflict",
                                    e.label(), StatusEffect.Kind.POISON.label()));
                } else if (e.hasSkill(EnemySkill.POISON_OR_PARALYSIS)
                        && playRng.nextDouble() < REAL_VILLAIN_STATUS_CHANCE) {
                    // 本物の怪人・コカトリス：確率で毒または麻痺付与（Issue #243 / #387 / #396）。
                    StatusEffect.Kind inflicted = playRng.nextBoolean()
                            ? StatusEffect.Kind.POISON : StatusEffect.Kind.PARALYSIS;
                    applyStatusToPlayer(inflicted, inflicted.defaultDuration,
                            Localization.t("msg.enemy_status_inflict",
                                    e.label(), inflicted.label()));
                } else if (e.hasSkill(EnemySkill.CURSE_SLOW)
                        && playRng.nextDouble() < CURSE_SLOW_CHANCE) {
                    // キョンシー：呪符による鈍足付与（Issue #387）。
                    applyStatusToPlayer(StatusEffect.Kind.SLOW,
                            StatusEffect.Kind.SLOW.defaultDuration,
                            Localization.t("msg.enemy_status_inflict",
                                    e.label(), StatusEffect.Kind.SLOW.label()));
                }
                // バンパイア：確率で魅了（混乱）させ、蝙蝠化して最大2歩離脱（Issue #387）。
                if (e.hasSkill(EnemySkill.CHARM_BAT)
                        && playRng.nextDouble() < VAMPIRE_CHARM_CHANCE) {
                    applyStatusToPlayer(StatusEffect.Kind.CONFUSION,
                            StatusEffect.Kind.CONFUSION.defaultDuration,
                            Localization.t("msg.vampire_charm", e.label()));
                    if (e.stuckStage == 0) {
                        float shiftFromX = e.centerX();
                        float shiftFromY = e.centerY();
                        boolean shifted = false;
                        boolean stoppedByGimmick = false;
                        for (int step = 0; step < 2 && !gameOver; step++) {
                            FleeStepResult result = stepFleeingThiefResult(e);
                            if (result == FleeStepResult.MOVED) {
                                shifted = true;
                            } else {
                                if (result == FleeStepResult.STOPPED_BY_GIMMICK) {
                                    stoppedByGimmick = true;
                                }
                                break;
                            }
                        }
                        if (shifted && !stoppedByGimmick && !gameOver && e.isAlive() && enemies.contains(e)
                                && e.stuckStage == 0 && enemyVisible(e)) {
                            triggerMovementEffect(combatEffects, sfx, EnemySkill.CHARM_BAT, null,
                                    shiftFromX, shiftFromY, e.centerX(), e.centerY(), true);
                            setMessage(Localization.t("msg.vampire_bat_shift", e.label()));
                        }
                    }
                    recordEvent("vampire_charm_bat");
                } else if (e.hasSkill(EnemySkill.HIT_AND_RUN) && e.stuckStage == 0) {
                    // 逃げ出した鳥・チュパカブラ：攻撃後に1歩離脱する逃走寄り行動（Issue #243 / #387）。
                    float retreatFromX = e.centerX();
                    float retreatFromY = e.centerY();
                    if (stepFleeingThief(e) && !gameOver && e.isAlive() && enemies.contains(e)
                            && e.stuckStage == 0 && enemyVisible(e)) {
                        triggerMovementEffect(combatEffects, sfx, EnemySkill.HIT_AND_RUN, null,
                                retreatFromX, retreatFromY, e.centerX(), e.centerY(), true);
                        setMessage(Localization.t("msg.bird_retreat", e.label()));
                    }
                }
            }
            return false;
        }
        // 歪んだ戦隊ヒーロー：主人公に隣接していないとき、隣接する他の通常敵を「悪」として裁く（Issue #243）。
        if (allowAttack && e.hasSkill(EnemySkill.INDISCRIMINATE_JUSTICE)) {
            Enemy otherTarget = findAdjacentNonBossEnemy(e);
            if (otherTarget != null) {
                e.facing = directionOf(otherTarget.x - e.x, otherTarget.y - e.y);
                e.lungeTimer = ATTACK_LUNGE_TIME;
                e.lungeDir = e.facing;
                int dealt = otherTarget.takeDamage(e.attack, 1.0, playRng);
                boolean visible = enemyVisible(e) || enemyVisible(otherTarget);
                if (!otherTarget.isAlive()) {
                    if (visible) {
                        spawnDeathParticles(otherTarget);
                        setMessage(Localization.t("msg.distorted_hero_judge_defeat",
                                e.label(), otherTarget.label(), dealt, otherTarget.label()));
                    }
                    recordEvent("distorted_hero_defeated");
                    enemies.remove(otherTarget);
                    returnStolenItems(otherTarget, visible);
                    if (monsterHouseMusic && !monsterHouseHasEnemies()) {
                        monsterHouseMusic = false;
                        updateMusic();
                    }
                } else {
                    if (visible) {
                        setMessage(Localization.t("msg.distorted_hero_judge",
                                e.label(), otherTarget.label(), dealt));
                    }
                    // 味方誤爆ダメージでも通常攻撃・投擲・地雷と同様に睡眠を解除する（Issue #396）。
                    if (wakeEnemyFromDamage(otherTarget, dealt) && visible) {
                        setMessage(Localization.t("msg.status_woke", otherTarget.label()));
                    }
                }
                return false;
            }
        }
        if (e.isGiant() && dist == 1) {
            // 武器部位が隣接していない巨大ボス：武器部位が隣接する
            // 位置へ回り込む。できなければ主人公の方へ向き直る
            // （そのターンは攻撃できない。背後を取る戦い方の核）。
            if (e.stuckStage == 0) {
                for (int d = 0; d < 8; d++) {
                    int ndx = DIR_DXY[d][0];
                    int ndy = DIR_DXY[d][1];
                    if (canEnemyMoveTo(e, e.x + ndx, e.y + ndy)
                            && e.weaponAdjacentAt(e.x + ndx, e.y + ndy, d,
                                    playerX, playerY)) {
                        e.x += ndx;
                        e.y += ndy;
                        e.facing = d;
                        if (!processEnemyGimmickOnEnter(e, ndx, ndy)
                                && e.isAlive() && enemies.contains(e)
                                && enemyOnSlippery(e)) {
                            slideEnemy(e, ndx, ndy);
                        }
                        return false;
                    }
                }
            }
            e.facing = directionOf(sign(playerX - e.centerX()),
                    sign(playerY - e.centerY()));
            recordEvent("giant_turn");
            return false;
        }
        if (e.stuckStage > 0) {
            return false;
        }
        int dx = 0;
        int dy = 0;
        // おせっかい店員（8）・歪み警備員（10）は通常（5）より遠くから追う。
        // サボる店員は追わずにうろつく（2026-12-08 / Issue #243）。
        // 距離だけでなく視線・同室・起動済みモンスターハウスを考慮し、
        // 壁越しや遠方からの一斉合流（袋叩き）を防ぐ（Issue #445 第1段階）。
        if (shouldEnemyChasePlayer(floor, e, playerX, playerY, dist, monsterHouseAnnounced)) {
            // 広範囲索敵モブ：通常の追跡範囲の外から追うときは分かるようにする。
            if (e.hasSkill(EnemySkill.WIDE_CHASE) && dist > CHASE_RANGE
                    && enemyVisible(e)) {
                setMessage(Localization.t("msg.meddlesome_chase", e.label()));
            } else if (e.hasSkill(EnemySkill.SUPER_WIDE_CHASE) && dist > CHASE_RANGE
                    && enemyVisible(e)) {
                setMessage(Localization.t("msg.distorted_guard_chase", e.label()));
            }
            // プレイヤーに近づく：8方向のうちチェビシェフ距離が最も縮む方向を選ぶ
            int bestDist = dist;
            for (int d = 0; d < 8; d++) {
                int ndx = DIR_DXY[d][0];
                int ndy = DIR_DXY[d][1];
                if (!canEnemyMoveTo(e, e.x + ndx, e.y + ndy)) {
                    continue;
                }
                int nd = e.distanceToAt(e.x + ndx, e.y + ndy, playerX, playerY);
                if (nd < bestDist) {
                    bestDist = nd;
                    dx = ndx;
                    dy = ndy;
                }
            }
        } else if (e.hasBroadcastTarget) {
            // 館内放送による誘導移動（Issue #559 第2弾）：目標付近に到達したら通常AIへ戻す。
            int targetDist = e.distanceTo(e.broadcastTargetX, e.broadcastTargetY);
            if (targetDist <= InfoDeskNpc.BROADCAST_ARRIVAL_DIST) {
                e.clearBroadcastTarget();
            } else {
                int bestDist = targetDist;
                for (int d = 0; d < 8; d++) {
                    int ndx = DIR_DXY[d][0];
                    int ndy = DIR_DXY[d][1];
                    if (!canEnemyMoveTo(e, e.x + ndx, e.y + ndy)) {
                        continue;
                    }
                    int nd = e.distanceToAt(e.x + ndx, e.y + ndy,
                            e.broadcastTargetX, e.broadcastTargetY);
                    if (nd < bestDist) {
                        bestDist = nd;
                        dx = ndx;
                        dy = ndy;
                    }
                }
            }
        } else {
            // うろつく：ランダムな8方向のうち進める方向を1つ選ぶ
            int start = playRng.nextInt(DIR_DXY.length);
            for (int i = 0; i < DIR_DXY.length; i++) {
                int[] d = DIR_DXY[(start + i) % DIR_DXY.length];
                if (canEnemyMoveTo(e, e.x + d[0], e.y + d[1])) {
                    dx = d[0];
                    dy = d[1];
                    break;
                }
            }
        }
        if ((dx != 0 || dy != 0) && canEnemyMoveTo(e, e.x + dx, e.y + dy)) {
            // 清掃員／歪み清掃員：移動元のタイルを滑る床にする（2026-12-08 / Issue #243）。
            // 歪み清掃員はモップ一体化により上下左右の隣接床にも滑る床を広げる。
            // 床タイルだけが対象（階段・エスカレーターは滑る床にしない）。
            if (e.kind.isSlipperyImmune()) {
                EnemySkill floorSkill = e.hasSkill(EnemySkill.SLIPPERY_SPREAD)
                        ? EnemySkill.SLIPPERY_SPREAD : EnemySkill.SLIPPERY_TRAIL;
                boolean playedFloorChangeSe = false;
                if (floor.tiles[e.x][e.y] == Floor.Tile.FLOOR) {
                    boolean wasSlippery = floor.slippery[e.x][e.y];
                    floor.markEnemySlippery(e.x, e.y);
                    if (!wasSlippery && floor.slippery[e.x][e.y]
                            && floor.visited[e.x][e.y]
                            && isTileNearPlayerView(e.x, e.y, playerX, playerY)) {
                        triggerFloorChangeEffect(
                                combatEffects, sfx, floorSkill, e.x, e.y, !playedFloorChangeSe);
                        playedFloorChangeSe = true;
                    }
                }
                if (floorSkill == EnemySkill.SLIPPERY_SPREAD) {
                    int[][] spread = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int i = 0; i < spread.length; i++) {
                        int sx = e.x + spread[i][0];
                        int sy = e.y + spread[i][1];
                        if (floor.inBounds(sx, sy)
                                && floor.tiles[sx][sy] == Floor.Tile.FLOOR) {
                            boolean wasSlippery = floor.slippery[sx][sy];
                            floor.markEnemySlippery(sx, sy);
                            if (!wasSlippery && floor.slippery[sx][sy]
                                    && floor.visited[sx][sy]
                                    && isTileNearPlayerView(sx, sy, playerX, playerY)) {
                                triggerFloorChangeEffect(
                                        combatEffects, sfx, floorSkill, sx, sy, !playedFloorChangeSe);
                                playedFloorChangeSe = true;
                            }
                        }
                    }
                }
            }
            e.x += dx;
            e.y += dy;
            e.facing = directionOf(dx, dy);
            // 移動先のギミック（2026-12-13決定）。滑る床では滑り続ける。
            // 速い敵は各歩でここを通るため、2歩ともギミックが効く。
            boolean gimmickStopped = processEnemyGimmickOnEnter(e, dx, dy);
            if (!gimmickStopped
                    && e.isAlive() && enemies.contains(e)
                    && enemyOnSlippery(e)) {
                gimmickStopped = slideEnemy(e, dx, dy);
            }
            // ワープ・地雷・落とし穴・吸着床などで停止したら続けて歩けない。
            return !gimmickStopped && e.isAlive() && enemies.contains(e) && e.stuckStage == 0;
        }
        // 進める方向がなかった（壁・敵に囲まれている等）。
        return false;
    }

    /**
     * 主人公の倍速（HASTE）トグルを1行動ぶん進める（Issue #388）。
     * 非倍速時は常に false へリセットし、倍速時はトグルを反転する。
     */
    static boolean nextPlayerHasteToggle(boolean playerHasHaste, boolean currentToggle) {
        return playerHasHaste && !currentToggle;
    }

    /**
     * 更新後の倍速トグルから、この行動で敵ターンを実行するかを判定する（Issue #388）。
     * 非倍速時は常に true、倍速時は nextToggle が true の回だけ敵ターンを実行する。
     */
    static boolean shouldExecuteEnemyTurn(boolean playerHasHaste, boolean nextToggle) {
        return !playerHasHaste || nextToggle;
    }

    /**
     * 敵ターン実行有無に応じたフロア滞在ターン更新（Issue #388）。
     * 敵ターンがスキップされた倍速行動では turnsOnFloor を進めない。
     */
    static int advanceTurnsOnFloor(int turnsOnFloor, boolean enemyTurnExecuted) {
        return enemyTurnExecuted ? turnsOnFloor + 1 : turnsOnFloor;
    }

    /**
     * 敵1体の状態異常ターン経過（毒ダメージ＋持続減算）結果（Issue #388）。
     */
    static final class EnemyStatusTickResult {
        final int poisonDamage;
        final boolean defeatedByPoison;
        final List<StatusEffect.Kind> expired;

        EnemyStatusTickResult(int poisonDamage, boolean defeatedByPoison,
                List<StatusEffect.Kind> expired) {
            this.poisonDamage = poisonDamage;
            this.defeatedByPoison = defeatedByPoison;
            this.expired = expired;
        }
    }

    /**
     * 敵1体の毒ダメージと状態異常持続を1ターン分進める（Issue #388）。
     */
    static EnemyStatusTickResult tickEnemyStatusOnce(Enemy e) {
        int damage = 0;
        if (e.status.has(StatusEffect.Kind.POISON)) {
            damage = StatusEffect.poisonDamage(e.maxHp);
            e.hp -= damage;
            if (!e.isAlive()) {
                return new EnemyStatusTickResult(damage, true,
                        java.util.Collections.<StatusEffect.Kind>emptyList());
            }
        }
        return new EnemyStatusTickResult(damage, false, e.status.tick());
    }

    /**
     * 主人公の1行動分の状態異常ターン経過結果（Issue #388）。
     */
    static final class PlayerStatusTickResult {
        final int poisonDamage;
        final int nextHp;
        final boolean fatalPoison;
        final List<StatusEffect.Kind> expired;
        final boolean nextHasteToggle;

        PlayerStatusTickResult(int poisonDamage, int nextHp, boolean fatalPoison,
                List<StatusEffect.Kind> expired, boolean nextHasteToggle) {
            this.poisonDamage = poisonDamage;
            this.nextHp = nextHp;
            this.fatalPoison = fatalPoison;
            this.expired = expired;
            this.nextHasteToggle = nextHasteToggle;
        }
    }

    /**
     * 麒麟の遠距離雷撃（{@link EnemySkill#LIGHTNING_BOLT}）を実行する（Issue #387 / #466 / #892）。
     * {@link #throwMedal(Enemy, int[])} と同様に防具コンボ（軽減系・被弾後発動系）を適用し、
     * 遠距離攻撃のためカウンターは対象外（{@code adjacent = false}）とする。
     */
    void executeLightningBoltAttack(Enemy e) {
        e.facing = directionOf(playerX - e.x, playerY - e.y);
        triggerGazeBeamEffect(EnemySkill.LIGHTNING_BOLT, combatEffects, sfx,
                e.centerX(), e.centerY(), playerX, playerY);
        // 防具コンボの軽減系メッセージは被弾メッセージより後に表示するため一時保持する（Issue #213 / #892）。
        String[] armorPreComboMsg = new String[1];
        int dmg = applyArmorComboPreDamage(
                Enemy.calcDamage(e.attack * LIGHTNING_BOLT_ATK_SCALE,
                        playerDefenseEffective(), playRng),
                armorPreComboMsg);
        playerHp -= dmg;
        recordLightningBoltDamage(dmg, playerX, playerY, e.centerX(), e.centerY(),
                playerHp, playerMaxHp(), encyclopedia.titleStats(), combatEffects);
        if (playerHp > 0 && dmg > 0) {
            wakePlayerFromSleep();
        }
        recordEvent("lightning_bolt");
        flash(1f, 0.9f, 0.25f);
        setMessage(Localization.t("msg.lightning_bolt", e.label(), dmg));
        if (armorPreComboMsg[0] != null) {
            setMessage(armorPreComboMsg[0]);
        }
        if (playerHp <= 0) {
            triggerGameOver(GameOverCause.LIGHTNING, e.label(), dmg);
        } else if (playRng.nextDouble() < LIGHTNING_BOLT_PARALYSIS_CHANCE) {
            applyStatusToPlayer(StatusEffect.Kind.PARALYSIS, 2,
                    Localization.t("msg.lightning_bolt_paralyze", e.label()));
        }
        playPlayerDamageSe();
        applyArmorComboPostDamage(e, dmg, false);
    }

    /**
     * 麒麟の遠距離雷撃ダメージを受けた際の称号被弾フラグおよび戦闘被弾エフェクトを記録する（Issue #466）。
     */
    static void recordLightningBoltDamage(int damage, float px, float py,
            float enemyCenterX, float enemyCenterY, int hpAfter, int maxHp,
            TitleStats titleStats, CombatEffectSystem combatEffects) {
        if (damage <= 0) {
            return;
        }
        if (titleStats != null) {
            titleStats.onPlayerDamaged();
        }
        if (combatEffects != null) {
            combatEffects.spawnPlayerDamageEffect(px, py,
                    sign(px - enemyCenterX), sign(py - enemyCenterY),
                    damage, hpAfter, maxHp);
        }
    }

    /**
     * 主人公の毒ダメージ・状態異常持続・倍速解除時のトグルリセットを1行動分進める（Issue #388）。
     */
    static PlayerStatusTickResult tickPlayerStatusOnce(
            StatusEffect.Holder status, int currentHp, int maxHp, boolean currentHasteToggle) {
        return tickPlayerStatusOnce(status, currentHp, maxHp, currentHasteToggle, null);
    }

    /**
     * 主人公の毒ダメージ・状態異常持続・倍速解除時のトグルリセットを1行動分進め、
     * 毒ダメージ発生時は {@link TitleStats#onPlayerDamaged()} を記録する（Issue #388 / #466）。
     */
    static PlayerStatusTickResult tickPlayerStatusOnce(
            StatusEffect.Holder status, int currentHp, int maxHp, boolean currentHasteToggle,
            TitleStats titleStats) {
        int damage = 0;
        int hp = currentHp;
        if (status.has(StatusEffect.Kind.POISON)) {
            damage = StatusEffect.poisonDamage(maxHp);
            hp -= damage;
            if (damage > 0 && titleStats != null) {
                titleStats.onPlayerDamaged();
            }
            if (hp <= 0) {
                return new PlayerStatusTickResult(damage, hp, true,
                        java.util.Collections.<StatusEffect.Kind>emptyList(),
                        currentHasteToggle);
            }
        }
        List<StatusEffect.Kind> expired = status.tick();
        boolean nextToggle = currentHasteToggle;
        for (int i = 0; i < expired.size(); i++) {
            if (expired.get(i) == StatusEffect.Kind.HASTE) {
                nextToggle = false;
                break;
            }
        }
        return new PlayerStatusTickResult(damage, hp, false, expired, nextToggle);
    }

    /**
     * 敵側の状態異常ターン経過（2026-12-13決定・Issue #388分離）。
     * 敵ターンが実際に実行されたターンでのみ呼ばれる。
     */
    private void tickEnemyStatusEffects() {
        for (Enemy e : new ArrayList<Enemy>(enemies)) {
            if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
                break;
            }
            if (!enemies.contains(e)) {
                continue;
            }
            boolean visible = enemyVisible(e);
            EnemyStatusTickResult result = tickEnemyStatusOnce(e);
            if (result.poisonDamage > 0 && visible) {
                setMessage(Localization.t("msg.status_poison", e.label(), result.poisonDamage));
            }
            if (result.defeatedByPoison) {
                onEnemyDefeated(e, result.poisonDamage);
                if (shouldSkipEnemyTurnForStory(storyManager.isShowing())) {
                    break;
                }
                continue;
            }
            for (StatusEffect.Kind expired : result.expired) {
                if (visible) {
                    setMessage(Localization.t("msg.status_expired_enemy",
                            e.label(), expired.label()));
                }
            }
        }
    }

    static String formatConsumableUsedMessage(String label, int effectiveHeal,
                                              int hpRecovered, int dopamineRecovered) {
        if (effectiveHeal == 0) {
            return Localization.t("msg.used_dopamine_only", label, dopamineRecovered);
        }
        return Localization.t("msg.used_dopamine", label, hpRecovered, dopamineRecovered);
    }

    /**
     * 主人公側の状態異常ターン経過（2026-12-13決定・Issue #388分離）。
     * 毒はターンごとに最大HPの2%（最低1）ダメージ。倍速解除時は playerHasteToggle もリセットする。
     */
    private void tickPlayerStatusEffects() {
        PlayerStatusTickResult result = tickPlayerStatusOnce(
                playerStatus, playerHp, playerMaxHp(), playerHasteToggle,
                encyclopedia.titleStats());
        playerHp = result.nextHp;
        playerHasteToggle = result.nextHasteToggle;
        if (result.poisonDamage > 0) {
            setMessage(Localization.t("msg.status_poison_player", result.poisonDamage));
        }
        if (result.fatalPoison) {
            triggerGameOver(GameOverCause.POISON, "", result.poisonDamage);
            playGameOverSeIfNeeded();
            return;
        }
        for (StatusEffect.Kind expired : result.expired) {
            setRecoveryMessage(Localization.t("msg.status_expired", expired.label()));
        }
    }

    /**
     * プレイヤーの1ターン分のドーパミン・自然回復処理（2026-12-13決定・Issue #388分離）。
     * enemyTurn の最後に1回だけ呼ばれる（全てのターン消費行動が enemyTurn を通るため）。
     * - 敵ターン実行時（enemyTurnExecuted == true）のみ、フロア滞在ターン加算・敵リスポーン・敵側状態異常・敵の回復床回復・一時滑る床カウントダウンを進める。
     * - 主人公側の状態異常・回復/DP床・ドーパミン減衰・HP自然回復は毎行動ごとに進める。
     * - ドーパミンは毎ターン減る。0%になると警告を出す。
     * - HP自然回復は歩行・待機のときだけ緩やかに進む（ドーパミン0%では停止）。
     * - ドーパミン0%で歩行するとHPが減る（シレン準拠。攻撃力ペナルティなし）。
     */
    void onPlayerTurnEnd(boolean enemyTurnExecuted) {
        int action = pendingTurnAction;
        pendingTurnAction = TURN_ACTION_OTHER;
        if (gameOver) {
            return;
        }
        if (enemyTurnExecuted) {
            turnsOnFloor = advanceTurnsOnFloor(turnsOnFloor, true);
            maybeRespawnEnemy();
            tickEnemyStatusEffects();
            if (shouldStopTurnEndAfterEnemyStatusForStory(storyManager.isShowing())) {
                return;
            }
        }
        tickPlayerStatusEffects();
        if (gameOver) {
            return;
        }
        // 回復床・DP床（2026-12-13決定）：乗って待機すると
        // ターンごとに回復する（ドーパミン減少より先に回復分を入れる）。
        tickFloorGimmicks(enemyTurnExecuted);
        // 敵移動・撃破や倍速スキップターン・カート移動でボス部屋入口ドアの占有が
        // 解消された場合、そのターン終了時点で即座に封鎖と通知・ミニマップ更新を反映する（Issue #808）。
        syncBossDoors();
        float before = dopamine;
        addDopamine(-GameRules.dopamineDecayPerTurn(dopamine));
        if (dopamine <= 0f) {
            if (before > 0f) {
                setMessage(Localization.t("msg.dopamine_zero"));
                recordEvent("dopamine_zero");
            }
            hpRegenProgress = 0f;
            if (action == TURN_ACTION_WALK) {
                playerHp -= DOPAMINE_ZERO_WALK_HP_LOSS;
                encyclopedia.titleStats().onPlayerDamaged();
                if (playerHp <= 0) {
                    triggerGameOver(GameOverCause.DOPAMINE_DEPLETED, "", DOPAMINE_ZERO_WALK_HP_LOSS);
                    playGameOverSeIfNeeded();
                }
            }
            return;
        }
        int warnStage = dopamineWarningStage();
        if (warnStage > dopamineLowWarnedStage) {
            dopamineLowWarnedStage = warnStage;
            String key = warnStage >= 3 ? "msg.dopamine_low5"
                    : warnStage == 2 ? "msg.dopamine_low10" : "msg.dopamine_low";
            setMessage(Localization.t(key));
            recordEvent("dopamine_low");
            sfx.play(SoundEffects.Se.DOPAMINE_WARNING);
        }
        if ((action == TURN_ACTION_WALK || action == TURN_ACTION_WAIT)
                && playerHp < playerMaxHp()) {
            hpRegenProgress += playerMaxHp() * HP_REGEN_FRACTION_PER_TURN;
            while (hpRegenProgress >= 1f && playerHp < playerMaxHp()) {
                hpRegenProgress -= 1f;
                playerHp++;
            }
            if (playerHp >= playerMaxHp()) {
                hpRegenProgress = 0f;
            }
        }
    }

    /**
     * 敵の追加出現（2026-12-13決定）。RESPAWN_INTERVAL_TURNS ごとに、
     * 主人公の視界外（マンハッタン距離 SIGHT 超）の歩行可能マスへ
     * そのフロアの通常出現テーブルから1体追加する。
     * ボスフロアでは追加しない。敵が上限数以上なら追加しない。
     */
    private void maybeRespawnEnemy() {
        if (isBossFloor || turnsOnFloor % RESPAWN_INTERVAL_TURNS != 0) {
            return;
        }
        if (enemies.size() >= RESPAWN_ENEMY_CAP) {
            return;
        }
        for (int tries = 0; tries < 100; tries++) {
            int x = 1 + playRng.nextInt(floor.w - 2);
            int y = 1 + playRng.nextInt(floor.h - 2);
            if (!floor.isWalkable(x, y)) {
                continue;
            }
            if (Math.abs(x - playerX) + Math.abs(y - playerY) <= SIGHT) {
                continue;
            }
            if ((x == floor.escX && y == floor.escY)
                    || (x == floor.stairX && y == floor.stairY)) {
                continue;
            }
            if (floor.isInBossRoom(x, y) || floor.isInBossExitRoom(x, y)
                    || floor.isBossDoor(x, y)
                    || floor.gimmickAt(x, y) != null
                    || floor.cartAt(x, y) != null
                    || depositNpcs.npcAt(x, y) != null) {
                continue;
            }
            boolean occupied = enemyAt(x, y) != null;
            if (occupied) {
                continue;
            }
            enemies.add(Enemy.spawnMob(Enemy.pickKind(floorNumber, playRng),
                    x, y, floorNumber, playRng));
            recordEvent("respawn");
            return;
        }
    }

    /**
     * ゲームセンター店員のメダル投げ（2026-12-08実装）。
     * 隣接攻撃の代わりに、射程内・射線が通るときに攻撃力分のダメージを
     * 遠距離から与える。被弾時の画面フラッシュとメッセージは通常攻撃と同じ。
     */
    private void throwMedal(Enemy clerk) {
        int[] dir = ProjectileAndCartLogic.alignedEightDirection(
                clerk.x, clerk.y, playerX, playerY);
        if (dir == null) {
            return;
        }
        clerk.facing = directionOf(dir[0], dir[1]);
        triggerThrowEffect(combatEffects, sfx, true,
                clerk.centerX(), clerk.centerY(), dir[0], dir[1]);
        ProjectileAndCartLogic.ThrowResult res = ProjectileAndCartLogic.simulateEnemyThrow(
                floor, Item.Kind.MEDAL, clerk, playerX, playerY,
                dir[0], dir[1], enemies, playRng);
        activeThrowAnims.add(new ProjectileAndCartLogic.ThrowAnim(Item.Kind.MEDAL, res, true));
        if (!res.hitAny) {
            dropItemAtOrNear(Item.Kind.MEDAL, res.dropX, res.dropY);
            setMessage(Localization.t("msg.arcade_throw_miss", clerk.label()));
            return;
        }
        // 防具コンボの軽減系メッセージは被弾メッセージより後に表示するため一時保持する（Issue #213）。
        String[] armorPreComboMsg = new String[1];
        int damage = applyArmorComboPreDamage(
                Enemy.calcDamage(clerk.attack, playerDefenseEffective(), playRng),
                armorPreComboMsg);
        playerHp -= damage;
        if (damage > 0) {
            encyclopedia.titleStats().onPlayerDamaged();
        }
        if (playerHp > 0 && damage > 0) {
            wakePlayerFromSleep();
        }
        recordEvent("damaged");
        flash(1f, 0.2f, 0.2f);
        slashTimer = SLASH_TIME;
        slashX = playerX;
        slashY = playerY;
        combatEffects.spawnPlayerDamageEffect(playerX, playerY,
                Integer.compare(playerX, clerk.x), Integer.compare(playerY, clerk.y),
                damage, playerHp, playerMaxHp());
        setMessage(Localization.t("msg.arcade_throw", clerk.label(), damage));
        if (armorPreComboMsg[0] != null) {
            setMessage(armorPreComboMsg[0]);
        }
        if (playerHp <= 0) {
            triggerGameOver(GameOverCause.MEDAL_THROW, clerk.label(), damage);
        }
        playPlayerDamageSe();
        applyArmorComboPostDamage(clerk, damage, false);
    }

    /**
     * 割引シールを貼る店員のシール貼り（2026-12-08実装）。
     * 隣接時、攻撃の代わりに持ち物からランダムに1つ選び、割引シール付きにする。
     * シール付きのアイテムは効果が弱くなる（消耗品は回復量が半分、
     * 武器・防具はボーナスが1減る）。貼る対象がない（持ち物が空か、
     * 全てシール付き）ときや確率で外れたときは false を返し、通常攻撃に進む。
     * 装備中のアイテムや、矢系アイテム（ダーツ等、割引シールの効果がないもの）は対象外。
     * 盗まれて返却されたアイテムも、割引シールの状態はそのまま維持される。
     */
    private boolean tryApplySticker(Enemy clerk) {
        if (playRng.nextDouble() >= STICKER_CHANCE) {
            return false;
        }
        int slot = Item.selectDegradeSlot(equippedWeapon, equippedArmor, lastStickerSlot, playRng);
        if (slot < 0) {
            return false;
        }
        if (tryArmorAntiTheft(clerk)) {
            return true;
        }
        Item target = slot == 0 ? equippedWeapon : equippedArmor;
        int before = target.enhanceLevel;
        int step = Item.degradeStepForFloor(floorNumber);
        int after = Item.clampEnhance(before - step);
        target.enhanceLevel = after;
        lastStickerSlot = slot;
        clerk.facing = directionOf(playerX - clerk.x, playerY - clerk.y);
        triggerStickerEffect(combatEffects, sfx, playerX, playerY);
        if (flashTimer <= 0f) {
            flash(1.0f, 0.48f, 0.20f);
        }
        String msg = Localization.t("msg.discount_sticker",
                target.kind.label(),
                Item.formatEnhanceSigned(before),
                Item.formatEnhanceSigned(after));
        if (after < 0) {
            setMessage(msg, 1.0f, 0.35f, 0.35f);
        } else {
            setImportantMessage(msg);
        }
        recordEvent("discount_sticker");
        return true;
    }

    /**
     * 2タイル間の射線が通っているか（壁・家具などの歩けないタイルで遮断）。
     * ブレゼンハムの直線で中間のタイルを調べる。始点・終点は調べない。
     * 敵やプレイヤーのいるマスは遮らない（ゆるめの仮仕様）。
     */
    /** 視線が遮られていても気配で気づく至近距離（チェビシェフ距離、Issue #445 第1段階）。 */
    static final int ENEMY_PROXIMITY_ALERT_DIST = 2;

    /** 起動済みモンスターハウス内にいる敵かどうかを判定する（Issue #445 第1段階）。 */
    static boolean isEnemyInActiveMonsterHouse(Floor floor, Enemy e,
                                               boolean monsterHouseAnnounced) {
        return monsterHouseAnnounced && floor != null && floor.hasMonsterHouse && e != null
                && e.x >= floor.mhX0 && e.x <= floor.mhX1
                && e.y >= floor.mhY0 && e.y <= floor.mhY1;
    }

    /**
     * 敵がプレイヤーを追跡すべきかを判定する（Issue #445 第1段階：袋叩き対策）。
     * - サボる店員（SLACK_OFF）は追わない。
     * - 起動済みモンスターハウス内の敵は意図的な大勢戦として視線・部屋制限を免除する。
     * - ボスは chaseRange 内なら常に追跡する。
     * - 通常敵・広範囲索敵敵は chaseRange 内で、至近距離（<= 2）・同室・視線通過の
     *   いずれかを満たす場合のみ追跡し、壁・棚越しの一斉合流を抑える。
     */
    static boolean shouldEnemyChasePlayer(Floor floor, Enemy e, int playerX, int playerY,
                                          int dist, boolean monsterHouseAnnounced) {
        if (floor == null || e == null || e.hasSkill(EnemySkill.SLACK_OFF)) {
            return false;
        }
        if (isEnemyInActiveMonsterHouse(floor, e, monsterHouseAnnounced)) {
            return true;
        }
        if (dist > e.kind.chaseRange()) {
            return false;
        }
        if (e.bossRank != Enemy.BossRank.NONE) {
            return true;
        }
        if (dist <= ENEMY_PROXIMITY_ALERT_DIST) {
            return true;
        }
        if (floor.inBounds(e.x, e.y) && floor.inBounds(playerX, playerY)
                && floor.roomId[e.x][e.y] >= 0
                && floor.roomId[e.x][e.y] == floor.roomId[playerX][playerY]) {
            return true;
        }
        return GimmickLogic.hasLineOfSight(floor, e.x, e.y, playerX, playerY);
    }

    private boolean hasLineOfSight(int x0, int y0, int x1, int y1) {
        return GimmickLogic.hasLineOfSight(floor, x0, y0, x1, y1);
    }

    /**
     * 盗品所持中の盗み敵の逃走ターン（Issue #180）。
     * 既存の速い敵と同じ2歩/ターン（鈍足時は1歩、倍速時は+1歩）で主人公から離れ、
     * 逃走終了時にワープ条件を満たせば遠い通常部屋へワープして通常行動に戻る。
     */
    private void fleeingThiefTurn(Enemy e) {
        boolean confused = e.status.has(StatusEffect.Kind.CONFUSION);
        boolean haste = e.status.has(StatusEffect.Kind.HASTE);
        int steps = e.status.has(StatusEffect.Kind.SLOW) ? 1 : e.kind.fleeSteps();
        if (haste) {
            steps += 1;
        }
        e.fleeTurns++;
        for (int s = 0; s < steps; s++) {
            if (gameOver || shouldSkipEnemyTurnForStory(storyManager.isShowing())
                    || !enemies.contains(e) || !e.isAlive() || e.stuckStage > 0) {
                break;
            }
            boolean mayContinue = confused
                    ? confusedEnemyAct(e, false)
                    : stepFleeingThief(e);
            if (!mayContinue) {
                break;
            }
        }
        if (!gameOver && !shouldSkipEnemyTurnForStory(storyManager.isShowing())
                && enemies.contains(e) && e.isAlive()
                && ThiefFleeLogic.shouldWarpAfterFleeTurn(e, floor, playerX, playerY, SIGHT)) {
            tryWarpFleeingThief(e);
        }
    }

    private enum FleeStepResult {
        MOVED,
        BLOCKED,
        STOPPED_BY_GIMMICK
    }

    /** 逃走中の盗み敵を主人公から離れる方向へ1歩動かす（Issue #180）。 */
    private boolean stepFleeingThief(final Enemy e) {
        return stepFleeingThiefResult(e) == FleeStepResult.MOVED;
    }

    /** 逃走1歩の結果を返す。通常移動・移動不可・ギミック停止を区別する（Issue #907）。 */
    private FleeStepResult stepFleeingThiefResult(final Enemy e) {
        int[] step = ThiefFleeLogic.chooseFleeStep(e, playerX, playerY, DIR_DXY,
                new ThiefFleeLogic.TilePredicate() {
                    @Override
                    public boolean test(int x, int y) {
                        return canEnemyMoveTo(e, x, y);
                    }
                });
        if (step == null) {
            return FleeStepResult.BLOCKED;
        }
        int dx = step[0];
        int dy = step[1];
        e.x += dx;
        e.y += dy;
        e.facing = directionOf(dx, dy);
        boolean gimmickStopped = processEnemyGimmickOnEnter(e, dx, dy);
        if (!gimmickStopped
                && e.isAlive() && enemies.contains(e)
                && enemyOnSlippery(e)) {
            gimmickStopped = slideEnemy(e, dx, dy);
        }
        if (gimmickStopped || !e.isAlive() || !enemies.contains(e) || e.stuckStage > 0) {
            return FleeStepResult.STOPPED_BY_GIMMICK;
        }
        return FleeStepResult.MOVED;
    }

    /** 逃走中の盗み敵を遠い通常部屋（なければ通路）へワープさせて通常行動へ戻す（Issue #180）。 */
    private void tryWarpFleeingThief(final Enemy e) {
        boolean wasVisible = ThiefFleeLogic.isInPlayerSight(
                floor, playerX, playerY, e.x, e.y, SIGHT);
        int[] dest = ThiefFleeLogic.findWarpDestination(
                floor, playerX, playerY, SIGHT, playRng,
                new ThiefFleeLogic.TilePredicate() {
                    @Override
                    public boolean test(int x, int y) {
                        return !(x == e.x && y == e.y)
                                && canEnemyMoveTo(e, x, y)
                                && floor.cartAt(x, y) == null
                                && depositNpcs.npcAt(x, y) == null;
                    }
                });
        if (dest == null) {
            return;
        }
        e.x = dest[0];
        e.y = dest[1];
        e.rx = e.x;
        e.ry = e.y;
        e.vx = 0f;
        e.vy = 0f;
        e.renderWaypoints.clear();
        e.stopFleeing();
        if (wasVisible) {
            setMessage(Localization.t("msg.thief_warped", e.label()));
        }
        recordEvent("thief_warp");
    }

    /**
     * 盗む敵（万引き犯・スリ）の盗みを試みる。攻撃が当たった直後に呼ぶ。
     * 盗品未所持のときのみ、確率で持ち物（装備中を除く）から1枠まるごと盗み、
     * 直後に逃走モードへ移行する（Issue #180）。
     * 盗品はその敵を倒すと必ず落として返す（アイテムドロップの仕様）。
     */
    /**
     * 攻撃結果 {@code outcome} の命中ヒット（{@code hit.damage > 0}）ごとに武器の組み合わせ効果を判定・適用し、
     * 追加で敵へ与えたダメージ合計を返す（Issue #201 / #521 / #537）。
     * 発動メッセージは再利用バッファ {@link #weaponComboMessages} に全件蓄積する。
     */
    int applyWeaponComboEffects(WeaponCombat.ActionOutcome outcome, Enemy target, double partMult) {
        weaponComboMessages.clear();
        if (outcome == null || outcome.hits == null || outcome.hits.isEmpty()) {
            return 0;
        }
        int totalBonus = 0;
        for (int i = 0; i < outcome.hits.size(); i++) {
            WeaponCombat.HitOutcome hit = outcome.hits.get(i);
            if (hit == null || hit.damage <= 0) {
                continue;
            }
            totalBonus += applyWeaponComboEffect(target, partMult, hit.damage, weaponComboMessages);
        }
        return totalBonus;
    }

    /**
     * {@link #applyWeaponComboEffects} で蓄積した武器組み合わせ効果の発動メッセージを
     * すべて順にメッセージログ・バナーへ出力する（Issue #537）。
     */
    void flushWeaponComboMessages() {
        for (int i = 0; i < weaponComboMessages.size(); i++) {
            setMessage(weaponComboMessages.get(i));
        }
    }

    /**
     * 武器の組み合わせ効果（Issue #201 / #521 / #537）を1命中ヒット分だけ判定・適用する。
     * @return 追加で敵へ与えたダメージ量
     */
    private int applyWeaponComboEffect(Enemy target, double partMult, int dealtDamage, List<String> msgOut) {
        if (equippedWeapon == null || equippedWeapon.comboEffect == null || target == null) {
            return 0;
        }
        ComboEffect ce = equippedWeapon.comboEffect;
        int bonus = equippedWeapon.comboBonusPercent;
        switch (ce.kind) {
            case WEAPON_FOLLOW_UP:
                // 連続攻撃は WeaponCombat.resolveAttackAction 側で攻撃回数として解決済み（Issue #521）。
                return 0;
            case WEAPON_GUARD_BREAK:
                if (!target.isAlive() || partMult <= 0.0) {
                    return 0;
                }
                if (ce.rollTrigger(bonus, playRng)) {
                    int extra = ComboEffect.calcGuardBreakBonus(target.defense);
                    target.hp = Math.max(0, target.hp - extra);
                    msgOut.add(Localization.t("msg.combo_guard_break", extra));
                    recordEvent("combo_guard_break");
                    return extra;
                }
                return 0;
            case WEAPON_VAMPIRISM:
                if (dealtDamage <= 0) {
                    return 0;
                }
                if (ce.rollTrigger(bonus, playRng)) {
                    int heal = ComboEffect.calcVampirismHeal(dealtDamage);
                    if (heal > 0) {
                        playerHp = Math.min(playerMaxHp(), playerHp + heal);
                        msgOut.add(Localization.t("msg.combo_vampirism", heal));
                        recordEvent("combo_vampirism");
                    }
                }
                return 0;
            case WEAPON_ELATION:
                if (ce.rollTrigger(bonus, playRng)) {
                    addDopamine(ComboEffect.ELATION_DP_GAIN);
                    msgOut.add(Localization.t("msg.combo_elation", ComboEffect.ELATION_DP_GAIN));
                    recordEvent("combo_elation");
                }
                return 0;
            case WEAPON_SHOCKWAVE:
                if (!target.isAlive() || partMult <= 0.0) {
                    return 0;
                }
                if (ce.rollTrigger(bonus, playRng)) {
                    int extra = ComboEffect.rollShockwaveDamage(playRng);
                    target.hp = Math.max(0, target.hp - extra);
                    msgOut.add(Localization.t("msg.combo_shockwave", target.label(), extra));
                    recordEvent("combo_shockwave");
                    return extra;
                }
                return 0;
            case WEAPON_PARALYZE:
                if (!target.isAlive() || !ComboEffect.canTriggerParalyzeOn(target, turn)) {
                    return 0;
                }
                double rate = ce.effectiveParalyzeRatePercent(bonus, target.isBoss);
                if (ComboEffect.rollWithRate(rate, playRng)) {
                    target.status.apply(StatusEffect.Kind.PARALYSIS, ComboEffect.PARALYZE_DURATION, false);
                    if (enemyVisible(target)) {
                        triggerStatusResultEffect(combatEffects, sfx,
                                target.centerX(), target.centerY(), StatusEffect.Kind.PARALYSIS);
                    }
                    target.lastComboStunTurn = turn;
                    msgOut.add(Localization.t("msg.combo_paralyze", target.label()));
                    recordEvent("combo_paralyze");
                }
                return 0;
            case WEAPON_GOLD_DROP:
                if (!ComboEffect.canTriggerStealOn(target)) {
                    return 0;
                }
                if (ce.rollTrigger(bonus, playRng)) {
                    int gold = ComboEffect.rollGoldDrop(playRng);
                    playerGold += gold;
                    target.comboStealCount++;
                    recordTitleGoldGained(gold);
                    msgOut.add(Localization.t("msg.combo_gold_drop", Localization.formatCurrency(gold)));
                    recordEvent("combo_gold_drop");
                }
                return 0;
            default:
                return 0;
        }
    }

    /**
     * 防具の組み合わせ効果のうち被ダメージ軽減系（鉄壁・緊急回避）を判定・適用する（1ターン最大1回）。
     * 発動メッセージは被弾メッセージより後に出力するため {@code msgOut[0]} へ書き戻す（Issue #213）。
     */
    private int applyArmorComboPreDamage(int rawDamage, String[] msgOut) {
        int[] turnRef = {lastArmorComboTurn};
        String[] eventOut = new String[1];
        int result = resolveArmorComboPreDamage(
                equippedArmor, rawDamage, turn, turnRef, playRng, msgOut, eventOut);
        lastArmorComboTurn = turnRef[0];
        if (eventOut[0] != null) {
            recordEvent(eventOut[0]);
        }
        return result;
    }

    /**
     * 防具コンボ被ダメージ軽減系（鉄壁・緊急回避）の純粋判定ヘルパー（Issue #213 / #522）。
     * 防御系のため1ターン制限を設けず被弾ごとに抽選し、段階別の軽減率を適用する。
     */
    static int resolveArmorComboPreDamage(Item armor, int rawDamage, int currentTurn,
            int[] lastArmorComboTurnRef, Random rng, String[] msgOut, String[] eventOut) {
        if (rawDamage <= 0 || armor == null || armor.comboEffect == null) {
            return rawDamage;
        }
        ComboEffect ce = armor.comboEffect;
        if (ce.kind != ComboEffect.Kind.ARMOR_IRON_WALL
                && ce.kind != ComboEffect.Kind.ARMOR_EMERGENCY_DODGE) {
            return rawDamage;
        }
        if (!ce.rollTrigger(armor.comboBonusPercent, rng)) {
            return rawDamage;
        }
        if (ce.kind == ComboEffect.Kind.ARMOR_IRON_WALL) {
            if (msgOut != null && msgOut.length > 0) {
                msgOut[0] = Localization.t("msg.combo_iron_wall");
            }
            if (eventOut != null && eventOut.length > 0) {
                eventOut[0] = "combo_iron_wall";
            }
            return ComboEffect.calcIronWallDamage(rawDamage, ce.effectiveTier());
        }
        if (msgOut != null && msgOut.length > 0) {
            msgOut[0] = Localization.t("msg.combo_emergency_dodge");
        }
        if (eventOut != null && eventOut.length > 0) {
            eventOut[0] = "combo_emergency_dodge";
        }
        return ComboEffect.calcEmergencyDodgeDamage(rawDamage);
    }

    /**
     * 防具コンボ被弾後発動系（カウンター・自動再生・興奮防御・トゲ反射）のトリガー判定純粋ヘルパー（Issue #890）。
     * 1ターン最大1回制限の対象（自動再生・興奮防御）は発動確定時（{@code rollTrigger} 成功時）のみ
     * {@code lastArmorComboTurnRef[0]} を {@code currentTurn} へ更新する。
     */
    static boolean tryTriggerArmorComboPostDamage(
            Item armor, int currentTurn, int[] lastArmorComboTurnRef, Random rng) {
        if (armor == null || armor.comboEffect == null) {
            return false;
        }
        ComboEffect ce = armor.comboEffect;
        if (ce.kind != ComboEffect.Kind.ARMOR_COUNTER
                && ce.kind != ComboEffect.Kind.ARMOR_AUTO_REGEN
                && ce.kind != ComboEffect.Kind.ARMOR_ADRENALINE
                && ce.kind != ComboEffect.Kind.ARMOR_THORNS) {
            return false;
        }
        boolean turnLimited = ComboEffect.isArmorTurnLimited(ce.kind);
        if (turnLimited && lastArmorComboTurnRef != null && lastArmorComboTurnRef.length > 0
                && lastArmorComboTurnRef[0] == currentTurn) {
            return false;
        }
        if (!ce.rollTrigger(armor.comboBonusPercent, rng)) {
            return false;
        }
        if (turnLimited && lastArmorComboTurnRef != null && lastArmorComboTurnRef.length > 0) {
            lastArmorComboTurnRef[0] = currentTurn;
        }
        return true;
    }

    /**
     * 防具の組み合わせ効果のうち被弾後発動系（カウンター・自動再生・興奮防御・トゲ反射）を判定・適用する（Issue #522）。
     * 回復系（自動再生・興奮防御）は1ターン最大1回、反撃系（カウンター・トゲ反射）は被弾ごと抽選。
     */
    private void applyArmorComboPostDamage(Enemy attacker, int incomingDamage, boolean adjacent) {
        if (playerHp <= 0 || equippedArmor == null || equippedArmor.comboEffect == null) {
            return;
        }
        ComboEffect ce = equippedArmor.comboEffect;
        if (ce.kind != ComboEffect.Kind.ARMOR_COUNTER
                && ce.kind != ComboEffect.Kind.ARMOR_AUTO_REGEN
                && ce.kind != ComboEffect.Kind.ARMOR_ADRENALINE
                && ce.kind != ComboEffect.Kind.ARMOR_THORNS) {
            return;
        }
        if (ce.kind == ComboEffect.Kind.ARMOR_COUNTER
                && (!adjacent || attacker == null || !attacker.isAlive())) {
            return;
        }
        if (ce.kind == ComboEffect.Kind.ARMOR_THORNS
                && (incomingDamage <= 0 || attacker == null || !attacker.isAlive())) {
            return;
        }
        int[] turnRef = {lastArmorComboTurn};
        if (!tryTriggerArmorComboPostDamage(equippedArmor, turn, turnRef, playRng)) {
            return;
        }
        lastArmorComboTurn = turnRef[0];
        ComboEffect.EffectTier effTier = ce.effectiveTier();
        switch (ce.kind) {
            case ARMOR_COUNTER: {
                int dmg = ComboEffect.calcCounterDamage(
                        playerAttackEffective(), attacker.defense, effTier, playRng);
                attacker.hp = Math.max(0, attacker.hp - dmg);
                setMessage(Localization.t("msg.combo_counter", attacker.label(), dmg));
                recordEvent("combo_counter");
                if (!attacker.isAlive()) {
                    onEnemyDefeated(attacker, dmg);
                }
                break;
            }
            case ARMOR_AUTO_REGEN: {
                int heal = ComboEffect.autoRegenHp(effTier);
                playerHp = Math.min(playerMaxHp(), playerHp + heal);
                setMessage(Localization.t("msg.combo_auto_regen", heal));
                recordEvent("combo_auto_regen");
                break;
            }
            case ARMOR_ADRENALINE: {
                int dp = ComboEffect.adrenalineDpGain(effTier);
                addDopamine(dp);
                setMessage(Localization.t("msg.combo_adrenaline", dp));
                recordEvent("combo_adrenaline");
                break;
            }
            case ARMOR_THORNS: {
                int dmg = ComboEffect.calcThornsDamage(incomingDamage, effTier);
                attacker.hp = Math.max(0, attacker.hp - dmg);
                setMessage(Localization.t("msg.combo_thorns", attacker.label(), dmg));
                recordEvent("combo_thorns");
                if (!attacker.isAlive()) {
                    onEnemyDefeated(attacker, dmg);
                }
                break;
            }
            default:
                break;
        }
    }

    /**
     * 防具＋その他の「盗難防止」（Issue #201 / #522）：盗難・割引シール貼付を段階別確率で防ぐ（盗難発生時ごと判定）。
     */
    private boolean tryArmorAntiTheft(Enemy actor) {
        if (equippedArmor == null || equippedArmor.comboEffect == null
                || equippedArmor.comboEffect.kind != ComboEffect.Kind.ARMOR_ANTI_THEFT) {
            return false;
        }
        if (equippedArmor.comboEffect.rollTrigger(equippedArmor.comboBonusPercent, playRng)) {
            setMessage(Localization.t("msg.combo_anti_theft", actor != null ? actor.label() : ""));
            recordEvent("combo_anti_theft");
            return true;
        }
        return false;
    }

    /** 歪んだ戦隊ヒーロー用：隣接する他の非ボス通常敵を1体返す（いなければ null）。 */
    private Enemy findAdjacentNonBossEnemy(Enemy self) {
        for (Enemy other : enemies) {
            if (other == self || other.isBoss || !other.isAlive()) {
                continue;
            }
            if (self.distanceTo(other.x, other.y) == 1) {
                return other;
            }
        }
        return null;
    }

    private void trySteal(Enemy thief) {
        if (inventory.isEmpty() || thief.hasStolenItems()) {
            return;
        }
        double chance = thief.kind.stealChance();
        if (chance <= 0.0 || playRng.nextDouble() >= chance) {
            return;
        }
        if (tryArmorAntiTheft(thief)) {
            return;
        }
        int index = playRng.nextInt(inventory.size());
        Item stolen = inventory.remove(index);
        thief.stolenItems.add(stolen);
        thief.startFleeing();
        EnemySkill stealSkill = thief.hasSkill(EnemySkill.STEAL_AND_FLEE_ENHANCED)
                ? EnemySkill.STEAL_AND_FLEE_ENHANCED
                : EnemySkill.STEAL_AND_FLEE;
        triggerStealEffect(combatEffects, sfx, stealSkill,
                playerX, playerY, thief.centerX(), thief.centerY());
        setMessage(Localization.t("msg.stolen", thief.label(), stolen.kind.label()));
        recordEvent("stolen");
    }

    /** 敵がそのタイルに移動できるか（歩行可能・他の敵なし・プレイヤーの位置でない）。
     * ボス部屋の境界（2026-12-13決定）：ボスは部屋から出られず、
     * 通常敵は部屋に入れない。体当たりの吹き飛ばし・滑りも同じ判定を使う。 */
    private boolean canEnemyMoveTo(Enemy self, int x, int y) {
        // 巨大ボス（2026-12-13決定）は体全体（2×2）が収まること。
        // 体当たりの吹き飛ばし・滑り・ワープも同じ判定で全体が動く。
        for (int dy = 0; dy < self.tileHeight(); dy++) {
            for (int dx = 0; dx < self.tileWidth(); dx++) {
                int tx = x + dx;
                int ty = y + dy;
                if (!floor.isWalkable(tx, ty)) {
                    return false;
                }
                if (tx == playerX && ty == playerY) {
                    return false;
                }
                if (floor.hasBossRoom) {
                    boolean targetInBossRoom = floor.isInBossRoom(tx, ty);
                    if (self.isBoss && !targetInBossRoom) {
                        return false;
                    }
                    if (!self.isBoss && targetInBossRoom) {
                        return false;
                    }
                }
                Enemy other = enemyAt(tx, ty);
                if (other != null && other != self) {
                    return false;
                }
                // ショッピングカートや預かりNPCのあるマスには敵は入れない。
                if (floor.cartAt(tx, ty) != null || depositNpcs.npcAt(tx, ty) != null) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Issue #821（第2段階）：叫び・威嚇系スキル（{@link EnemySkill#DP_DRAIN_SHOUT}）の
     * 視覚効果（音波リング＋指向性火花）とSEを {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerShoutEffect(
            CombatEffectSystem effects, SoundEffects sfx,
            float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(EnemySkill.DP_DRAIN_SHOUT);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnShoutEffect(sx, sy, tx, ty, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playSkillShout();
        }
        return plan;
    }

    /**
     * Issue #821（第3段階）：状態異常付与の結果演出（頭上形状アイコン＋カラーフラッシュ＋SE）を
     * {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerStatusResultEffect(
            CombatEffectSystem effects, SoundEffects sfx,
            float tx, float ty, StatusEffect.Kind kind) {
        if (kind == null) {
            return null;
        }
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(kind);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnStatusResultEffect(tx, ty, kind, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playStatusApplied(kind);
        }
        return plan;
    }

    /**
     * Issue #821（第4段階）：視線・光線系スキル（{@link SkillEffectCatalog.TriggerCategory#GAZE_BEAM}）の
     * 視覚効果（直線型：{@link EnemySkill#PETRIFY_GAZE}／落下・柱型：{@link EnemySkill#LIGHTNING_BOLT}）と
     * SEを {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerGazeBeamEffect(
            EnemySkill skill, CombatEffectSystem effects, SoundEffects sfx,
            float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(skill);
        if (profile == null || profile.trigger != SkillEffectCatalog.TriggerCategory.GAZE_BEAM) {
            return null;
        }
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        boolean isPillarDrop = profile.variant == SkillEffectCatalog.TriggerVariant.PILLAR_DROP;
        if (effects != null) {
            if (isPillarDrop) {
                effects.spawnLightningPillarEffect(sx, sy, tx, ty, plan);
            } else {
                effects.spawnGazeBeamEffect(sx, sy, tx, ty, plan);
            }
        }
        if (sfx != null && plan != null && plan.playSound) {
            if (isPillarDrop) {
                sfx.playSkillLightning();
            } else {
                sfx.playSkillGaze();
            }
        }
        return plan;
    }

    /**
     * Issue #821（第5段階）：吸収・回復系スキル（{@link EnemySkill#LIFE_DRAIN}）の
     * 視覚効果（対象から発動者への吸収粒＋発動者のHP回復演出）とSEを
     * {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerDrainEffect(
            CombatEffectSystem effects, SoundEffects sfx,
            float sx, float sy, float tx, float ty) {
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(EnemySkill.LIFE_DRAIN);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnDrainEffect(sx, sy, tx, ty, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playSkillDrain();
        }
        return plan;
    }

    /**
     * 指定タイルがプレイヤー周辺の画面可視範囲内にあるかを判定する（Issue #821 第6段階）。
     * 画面外の遠い探索済みエリアで清掃員が歩くたびに床変化SE・粒子が鳴り続けるのを防ぐ。
     */
    static boolean isTileNearPlayerView(int tx, int ty, int playerX, int playerY) {
        return Math.abs(tx - playerX) <= 7 && Math.abs(ty - playerY) <= 4;
    }

    /**
     * Issue #821（第6段階）：床変化系スキル（{@link EnemySkill#SLIPPERY_TRAIL}／{@link EnemySkill#SLIPPERY_SPREAD}）の
     * 視覚効果（床面のきらめき）とSEを {@link SkillEffectCatalog} の計画に従って再生する。
     *
     * @param effects 戦闘・スキルエフェクト管理（{@code null} 可）
     * @param sfx 効果音管理（{@code null} 可）
     * @param skill 発動した床変化スキル（{@code null} 時は {@link EnemySkill#SLIPPERY_TRAIL} 扱い）
     * @param tx 変化した床タイルのX座標
     * @param ty 変化した床タイルのY座標
     * @param playSound 1行動につき1回だけSEを鳴らすための制御フラグ（2タイル目以降は {@code false}）
     */
    static SkillEffectCatalog.EffectPlan triggerFloorChangeEffect(
            CombatEffectSystem effects, SoundEffects sfx, EnemySkill skill,
            float tx, float ty, boolean playSound) {
        EnemySkill resolvedSkill = skill != null ? skill : EnemySkill.SLIPPERY_TRAIL;
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(resolvedSkill);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnFloorChangeEffect(tx, ty, plan);
        }
        if (playSound && sfx != null && plan != null && plan.playSound) {
            sfx.playSkillFloorChange(resolvedSkill == EnemySkill.SLIPPERY_SPREAD);
        }
        return plan;
    }

    /**
     * Issue #821（第7段階）：盗み・付与系スキル（{@link EnemySkill#STEAL_AND_FLEE}／
     * {@link EnemySkill#STEAL_AND_FLEE_ENHANCED}）の盗難瞬間演出（バッグアイコン＋スパーク＋SE）を
     * {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerStealEffect(
            CombatEffectSystem effects, SoundEffects sfx, EnemySkill skill,
            float px, float py, float thiefX, float thiefY) {
        EnemySkill resolvedSkill = skill != null ? skill : EnemySkill.STEAL_AND_FLEE;
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(resolvedSkill);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnStealEffect(px, py, thiefX, thiefY, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playSkillSteal();
        }
        return plan;
    }

    /**
     * Issue #821（第7段階）：盗み・付与系スキル（{@link EnemySkill#DISCOUNT_STICKER}）の
     * 割引シール貼付演出（タグアイコン＋衝撃波紋＋スパーク＋SE）を
     * {@link SkillEffectCatalog} の計画に従って再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerStickerEffect(
            CombatEffectSystem effects, SoundEffects sfx,
            float tx, float ty) {
        SkillEffectCatalog.Profile profile = SkillEffectCatalog.profileOf(EnemySkill.DISCOUNT_STICKER);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnStickerEffect(tx, ty, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playSkillSticker();
        }
        return plan;
    }

    /**
     * Issue #821（第8段階）：投擲系（{@link EnemySkill#MEDAL_THROW}／
     * {@link SkillEffectCatalog.PlayerAction#THROW}）の発射時補完演出とSEを
     * {@link SkillEffectCatalog} の計画に従って共通再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerThrowEffect(
            CombatEffectSystem effects, SoundEffects sfx, boolean enemyThrow,
            float sx, float sy, float dx, float dy) {
        SkillEffectCatalog.Profile profile = enemyThrow
                ? SkillEffectCatalog.profileOf(EnemySkill.MEDAL_THROW)
                : SkillEffectCatalog.profileOf(SkillEffectCatalog.PlayerAction.THROW);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        if (effects != null) {
            effects.spawnThrowLaunchEffect(sx, sy, dx, dy, enemyThrow, plan);
        }
        if (sfx != null && plan != null && plan.playSound) {
            sfx.playSkillThrow(enemyThrow);
        }
        return plan;
    }

    /**
     * Issue #821（第8段階）：移動・離脱系（{@link EnemySkill#HIT_AND_RUN}／
     * {@link EnemySkill#CHARM_BAT}／{@link SkillEffectCatalog.PlayerAction#DP_HIT_AND_AWAY}／
     * {@link SkillEffectCatalog.PlayerAction#DP_TACKLE} 等）の残像・風切り軌跡とSEを
     * {@link SkillEffectCatalog} の計画に従って共通再生する。
     */
    static SkillEffectCatalog.EffectPlan triggerMovementEffect(
            CombatEffectSystem effects, SoundEffects sfx,
            EnemySkill enemySkill, SkillEffectCatalog.PlayerAction playerAction,
            float sx, float sy, float tx, float ty, boolean playSound) {
        SkillEffectCatalog.Profile profile = enemySkill != null
                ? SkillEffectCatalog.profileOf(enemySkill)
                : SkillEffectCatalog.profileOf(playerAction != null
                        ? playerAction
                        : SkillEffectCatalog.PlayerAction.DP_HIT_AND_AWAY);
        SkillEffectCatalog.EffectPlan plan = SkillEffectCatalog.resolve(profile, effects);
        boolean batShift = enemySkill == EnemySkill.CHARM_BAT;
        if (effects != null) {
            effects.spawnMovementTrailEffect(sx, sy, tx, ty, batShift, plan);
        }
        if (playSound && sfx != null && plan != null && plan.playSound) {
            sfx.playSkillMovement(batShift);
        }
        return plan;
    }

    /** 攻撃・被弾時の画面フラッシュを設定する。 */
    private void flash(float r, float g, float b) {
        flashTimer = 0.18f;
        flashR = r;
        flashG = g;
        flashB = b;
    }

    /** フロアアップ時のきらめき：プレイヤーの周りに金色の点を散らす。 */
    private void spawnSparkles() {
        for (int i = 0; i < 24; i++) {
            Particle p = new Particle();
            p.x = playerX + (float) (Math.random() * 12 - 6) + 0.5f;
            p.y = playerY + (float) (Math.random() * 12 - 6) + 0.5f;
            p.vx = (float) (Math.random() * 0.2 - 0.1);
            p.vy = (float) (Math.random() * 0.4 + 0.1);
            p.maxLife = p.life = 1.2f + (float) Math.random() * 1.3f;
            p.size = 3f + (float) Math.random() * 4f;
            p.r = 1f;
            p.g = 0.9f;
            p.b = 0.4f;
            particles.add(p);
        }
    }

    /** 敵撃破時のパーティクル：固定容量プールでピクセル破片・煙・解散光を発生させる（Issue #450）。 */
    private void spawnDeathParticles(Enemy e) {
        combatEffects.spawnEnemyDefeatEffect(e.centerX(), e.centerY(),
                e.kind.r, e.kind.g, e.kind.b, e.isBoss);
    }

    /** 地雷爆発時の炎・煙パーティクルを発生させる（Issue #160）。 */
    private void spawnMineExplosionParticles(int mx, int my) {
        // 炎・火花パーティクル：爆発中心から周囲8マス方向へ勢いよく飛び散る
        for (int i = 0; i < 18; i++) {
            Particle p = new Particle();
            p.x = mx + (float) (Math.random() * 0.4 - 0.2);
            p.y = my + (float) (Math.random() * 0.4 - 0.2);
            double angle = Math.random() * Math.PI * 2;
            double speed = 1.6 + Math.random() * 2.8;
            p.vx = (float) (Math.cos(angle) * speed);
            p.vy = (float) (Math.sin(angle) * speed);
            p.maxLife = p.life = 0.28f + (float) Math.random() * 0.24f;
            p.size = 3.5f + (float) Math.random() * 4.5f;
            int tone = i % 3;
            if (tone == 0) {
                p.r = 1.0f;
                p.g = 0.94f;
                p.b = 0.45f;
            } else if (tone == 1) {
                p.r = 1.0f;
                p.g = 0.52f;
                p.b = 0.10f;
            } else {
                p.r = 0.95f;
                p.g = 0.24f;
                p.b = 0.06f;
            }
            p.alpha = 0.95f;
            particles.add(p);
        }
        // 煙パーティクル：やや遅れて上方向へ漂いながら消える
        for (int i = 0; i < 10; i++) {
            Particle p = new Particle();
            p.x = mx + (float) (Math.random() * 0.7 - 0.35);
            p.y = my + (float) (Math.random() * 0.7 - 0.35);
            p.vx = (float) (Math.random() * 1.4 - 0.7);
            p.vy = -(float) (0.35 + Math.random() * 0.95);
            p.maxLife = p.life = 0.55f + (float) Math.random() * 0.40f;
            p.size = 6.5f + (float) Math.random() * 5.5f;
            float shade = 0.26f + (float) Math.random() * 0.20f;
            p.r = shade + 0.06f;
            p.g = shade + 0.02f;
            p.b = shade;
            p.alpha = 0.62f;
            particles.add(p);
        }
    }

    /** 地雷爆発の3x3被害範囲フラッシュと衝撃波を描く（ShapeRenderer.Filled 中に呼ぶ）。 */
    private void drawMineExplosions() {
        if (!hasActiveMineExplosions()) {
            return;
        }
        int rad = MineExplosionEffect.BLAST_RADIUS;
        for (MineExplosionEffect.BlastFlash fx : mineExplosions.activeFlashes()) {
            for (int dy = -rad; dy <= rad; dy++) {
                for (int dx = -rad; dx <= rad; dx++) {
                    int tx = fx.centerX + dx;
                    int ty = fx.centerY + dy;
                    if (!floor.inBounds(tx, ty)) {
                        continue;
                    }
                    boolean isCenter = (dx == 0 && dy == 0);
                    if (!isCenter && floor.tiles[tx][ty] == Floor.Tile.WALL) {
                        continue;
                    }
                    float a = fx.tileAlpha(isCenter);
                    if (a <= 0.005f) {
                        continue;
                    }
                    float pad = isCenter ? 1f : 2f;
                    if (isCenter) {
                        shapes.setColor(1f, 0.78f, 0.22f, a);
                    } else {
                        shapes.setColor(1f, 0.36f, 0.08f, a);
                    }
                    shapes.rect(tileX(tx) - TILE / 2f + pad, tileY(ty) - TILE / 2f + pad,
                            TILE - pad * 2f, TILE - pad * 2f);
                }
            }
            float cx = tileX(fx.centerX);
            float cy = tileY(fx.centerY);
            float shockAlpha = fx.remainingRatio() * 0.30f;
            if (shockAlpha > 0.005f) {
                shapes.setColor(1f, 0.55f, 0.12f, shockAlpha);
                shapes.circle(cx, cy, fx.shockwaveRadiusTiles() * TILE);
            }
            float coreAlpha = fx.coreAlpha();
            if (coreAlpha > 0.005f) {
                shapes.setColor(1f, 0.96f, 0.65f, coreAlpha);
                shapes.circle(cx, cy, (0.28f + 0.32f * fx.progress()) * TILE);
            }
        }
    }

    /** パーティクルを1フレーム分進める。 */
    private void updateParticles(float delta) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= delta;
            if (p.life <= 0) {
                particles.remove(i);
                continue;
            }
            p.x += p.vx * delta;
            p.y += p.vy * delta;
            p.vy -= 0.42f * delta;
        }
    }

    /** アイテム拾得演出を登録する（Issue #104）。 */
    private void addPickupEffect(Item.Kind kind, int tx, int ty) {
        PickupEffect fx = new PickupEffect();
        fx.kind = kind;
        fx.tileX = tx;
        fx.tileY = ty;
        float dx = playerRx - tx;
        float dy = playerRy - ty;
        if ((float) Math.sqrt(dx * dx + dy * dy) <= PICKUP_TRIGGER_DIST) {
            fx.collecting = true;
            spawnPickupParticles(tx, ty);
        }
        pickupEffects.add(fx);
    }

    /** アイテム拾得時のきらめきパーティクルを散らす（Issue #104）。 */
    private void spawnPickupParticles(int tx, int ty) {
        for (int i = 0; i < 6; i++) {
            Particle p = new Particle();
            p.x = tx;
            p.y = ty;
            double angle = Math.random() * Math.PI * 2;
            double speed = 0.6 + Math.random() * 1.1;
            p.vx = (float) (Math.cos(angle) * speed);
            p.vy = (float) (Math.sin(angle) * speed) + 0.4f;
            p.maxLife = p.life = 0.25f + (float) Math.random() * 0.15f;
            p.size = 2.5f + (float) Math.random() * 2.5f;
            p.r = 1f;
            p.g = 0.94f;
            p.b = 0.55f;
            particles.add(p);
        }
    }

    /** アイテム拾得演出を1フレーム分進める（Issue #104）。 */
    private void updatePickupEffects(float delta) {
        for (int i = pickupEffects.size() - 1; i >= 0; i--) {
            PickupEffect fx = pickupEffects.get(i);
            if (!fx.collecting) {
                fx.waitElapsed += delta;
                float dx = playerRx - fx.tileX;
                float dy = playerRy - fx.tileY;
                if ((float) Math.sqrt(dx * dx + dy * dy) <= PICKUP_TRIGGER_DIST
                        || fx.waitElapsed >= PICKUP_MAX_WAIT) {
                    fx.collecting = true;
                    spawnPickupParticles(fx.tileX, fx.tileY);
                }
            } else {
                fx.animElapsed += delta;
                if (fx.animElapsed >= PICKUP_ANIM_DURATION) {
                    pickupEffects.remove(i);
                }
            }
        }
    }

    /** アイテム拾得演出を描画する（Issue #104）。 */
    private void drawPickupEffects() {
        if (pickupEffects.isEmpty()) {
            return;
        }
        for (int i = 0; i < pickupEffects.size(); i++) {
            PickupEffect fx = pickupEffects.get(i);
            TextureRegion tex = sprites.itemTexture(fx.kind);
            float baseH = 28 * TILE / 64f;
            float baseW = baseH * tex.getRegionWidth() / (float) tex.getRegionHeight();
            if (!fx.collecting) {
                float px = tileX(fx.tileX);
                float py = tileY(fx.tileY);
                batch.setColor(1f, 1f, 1f, 1f);
                batch.draw(tex, px - baseW / 2f, py, baseW, baseH);
            } else {
                float t = Math.min(1f, fx.animElapsed / PICKUP_ANIM_DURATION);
                float easeOut = 1f - (1f - t) * (1f - t);
                float scale = t < 0.35f
                        ? 1f + 0.18f * (t / 0.35f)
                        : 1.18f - 0.43f * ((t - 0.35f) / 0.65f);
                float alpha = 1f - t * t;
                float w = baseW * scale;
                float h = baseH * scale;
                float cx = tileX(fx.tileX + (playerRx - fx.tileX) * easeOut);
                float cy = tileY(fx.tileY + (playerRy - fx.tileY) * easeOut)
                        + TILE * 0.65f * easeOut;
                batch.setColor(1f, 1f, 1f, alpha);
                batch.draw(tex, cx - w / 2f, cy, w, h);
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** ゲームオーバーからのタイトル復帰（次回開始に向けて1F・新しいシードへ初期化、Issue #289）。 */
    private void returnToTitle() {
        restartWithMasterSeed(new Random().nextLong(), true);
        updateMusic();
    }

    /** マスターシードを指定して最初から開始する（デバッグの再現用。
     * DebugActions から使うためパッケージ可視）。 */
    void restartWithMasterSeed(long seed) {
        restartWithMasterSeed(seed, false);
    }

    private void restartWithMasterSeed(long seed, boolean goToTitle) {
        floorNumber = 1;
        masterSeed = seed;
        playRng = new Random(masterSeed ^ PLAY_RNG_SALT);
        titleScreen = goToTitle;
        turn = 0;
        lastArmorComboTurn = -1;
        lastStickerSlot = -1;
        playerLevel = 1;
        playerExp = 0;
        runTitle = encyclopedia.selectedTitle();
        playerGold = runTitle.bonusStartGold;
        playerHp = playerMaxHp();
        dopamine = Math.min(DOPAMINE_MAX, DOPAMINE_INITIAL + runTitle.bonusStartDopamine);
        playerStatus.clearAll();
        notificationBanner.clearAll();
        playerHasteToggle = false;
        hpRegenProgress = 0f;
        dopamineLowWarnedStage = 0;
        pendingTurnAction = TURN_ACTION_OTHER;
        gameOver = false;
        gameOverElapsed = 0f;
        gameOverOverlayElapsed = 0f;
        gameOverOverlayShown = false;
        gameOverCause = GameOverCause.UNKNOWN;
        gameOverSourceName = "";
        gameOverDamage = 0;
        if (goToTitle) {
            encyclopedia.titleStats().resetRunState();
        } else {
            encyclopedia.titleStats().onRunStarted();
        }
        runRecord.resetRun();
        clearMessage();
        inventory = new ArrayList<Item>();
        equippedWeapon = null;
        equippedArmor = null;
        logScrollTop = 0;
        selectedItem = 0;
        selectedShopItem = 0;
        depositNpcs.reset();
        infoDeskNpc.reset();
        npcDialog.clearDone();
        selectedNpcItem = 0;
        lastAction = "";
        lastActionAccepted = false;
        recentEvents.clear();
        recentItems.clear();
        recentIndex = -1;
        recentActivityKinds.clear();
        recentActivityActions.clear();
        // デバッグ用の上書きも解除する（最初からやり直すため）。メニュー・画面状態も閉じる。
        debugAttackOverride = null;
        debugDefenseOverride = null;
        closeAllModalsOnScreenReset();
        clearStoryStateOnScreenReset(true);
        selectedSetting = 0;
        pauseMenuIndex = MallOverlayRenderer.PAUSE_ROW_RESUME;
        runPlayTimeSeconds = 0f;
        hasSuspendSave = false;
        faceReserved = false;
        holdMoveBlocked = false;
        resetHoldWait();
        dashDoneDx = 0;
        dashDoneDy = 0;
        loadFloor();
    }

    @Override
    public boolean keyDown(int keycode) {
        // OS／ブラウザのキーリピートを無視する。キーがすでに押されている
        // （heldKeys にある）状態での keyDown はリピートなので、移動・
        // 切り替え等のアクションを繰り返さない。基本の移動は1回押すごとに
        // 1マスだけ（シレン／トルネコ式）。B＋方向のダッシュだけが
        // updateHeldInput のポーリングで連続する。
        // （2026-11-30、にゅーいちの指摘）
        if (heldKeys.contains(Integer.valueOf(keycode))) {
            return true;
        }
        heldKeys.add(Integer.valueOf(keycode));
        if (isDirectionKey(keycode)) {
            lastDirectionKey = keycode;
        } else {
            // 方向以外のキーを押したら、連打の溜めは破棄する（Issue #15。
            // 待機・攻撃・持ち物・ダッシュ修飾などで止まれるようにする）。
            bufferedMoves.clear();
        }
        // 方向転換の予約（Fキー。タスク43）：予約中に方向キーを押すと向きだけ変える。
        // 予約は次のキーで必ず消費される。方向キー以外なら予約をキャンセルして
        // そのキーを通常通り処理する。Fの2回目はキャンセルだけ（改めて予約しない）。
        if (faceReserved) {
            faceReserved = false;
            boolean gameplayBlocked = isGameplayInputBlocked();
            boolean quickOpen = quickActionSelector.isOpen();
            if (canConsumeFaceReserveDirection(isDirectionKey(keycode), gameplayBlocked, quickOpen)) {
                int[] d = directionDelta(keycode);
                changeFacing(d[0], d[1]);
                return true;
            }
            if (keycode == Input.Keys.F && !gameplayBlocked && !quickOpen) {
                recordLastAction("face_reserve_cancel", true);
                return true;
            }
            // それ以外のキーは通常通り処理する（下へ抜ける）。
        }
        // コナミコマンド（上上下下左右左右NM）でデバッグメニューを開く（Q30(b)）。
        // 受け身の判定：入力は通常通り処理し、同時にコナミの並びとして追跡する。
        // 1〜9番目の入力は消費しない（通常プレイで上を押しても移動する）。
        // 10番目（最後）の入力（M）だけは例外。Mを押して並びが完成したとき、
        // そのMは通常処理しない（タイトル画面ではゲームを開始しない、
        // ゲーム内では移動・攻撃しない）で、代わりにデバッグメニューを開く。
        // Mを押しても並びが完成しなかったときは、Mを通常通り処理する。
        // デバッグメニューやスプライト確認が開いているときは判定しない。
        // （2026-12-03 修正：消費する方式だと通常プレイの「上」が
        // コナミ入力として消費されて北へ移動できなくなる不具合があった）
        if (!debugMenu && !spriteDebug) {
            int konami = konamiInput(keycode);
            if (konami >= 0 && konami == KONAMI_SEQUENCE[konamiIndex]) {
                konamiIndex++;
                if (konamiIndex == KONAMI_SEQUENCE.length) {
                    konamiIndex = 0;
                    openDebugMenu();
                    return true; // 最後の A だけ消費する
                }
                // 1〜9番目は消費しない：下へ抜けて通常処理する
            } else {
                // 一致しなかったらリセットする。ただしそのキーが並びの1文字目（上）なら
                // 新しい並びの1文字目として数える（重なり対応）。
                konamiIndex = (konami == KONAMI_SEQUENCE[0]) ? 1 : 0;
                // 通常処理へ抜ける
            }
        }
        // 操作説明のヘルプオーバーレイ（Tab。タスク45）。
        // 開いているときは閉じるキー（Tab／N／Esc／ゲームパッドB）以外を
        // 受け付けない（他の入力は通さない）。閉じるキー以外を押しても
        // ターンは消費しない。タイトル画面・ダンジョン内・ゲームオーバー・
        // デバッグ画面のどこでも開ける。
        // （2026-12-08 キーボード配置変更：H キー → Tab キー、閉じる B キー → N キー）
        // ダンジョン内でStartメニュー（持ち物/ログ/図鑑/ヘルプ）が開いているときの共通タブ切替（Issue #177）。
        // Startボタン専用ポーズ画面（Issue #326）。
        if (showPauseMenu) {
            return handlePauseMenuKey(keycode);
        }
        if (isStartMenuOpen() && handleStartMenuSharedKey(keycode)) {
            return true;
        }
        // 設定画面（スタートメニュー「設定」タブ、Issue #240 / #246）。
        // 全項目の値切替は左右キー（＋十字キー左右）で統一し、B/Esc 等は閉じる操作とする。
        // A（決定）等は値切替には使わず、設定画面表示中は他入力をゲーム側へ通さない。
        if (showSettings) {
            if (isSettingsCloseKey(keycode)) {
                showSettings = false;
                sfx.playCancel();
                recordLastAction("close_settings", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                selectedSetting = (selectedSetting + MallOverlayRenderer.SETTINGS_ROW_COUNT - 1)
                        % MallOverlayRenderer.SETTINGS_ROW_COUNT;
                sfx.playSelect();
                recordLastAction("settings_up", true);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                selectedSetting = (selectedSetting + 1) % MallOverlayRenderer.SETTINGS_ROW_COUNT;
                sfx.playSelect();
                recordLastAction("settings_down", true);
                return true;
            }
            if (isSettingsToggleKey(keycode)) {
                toggleSettingRow(selectedSetting);
                return true;
            }
            return true;
        }
        if (showHelp) {
            if (isStartKey(keycode) || isStartMenuCommonCloseKey(keycode)) {
                showHelp = false;
                sfx.playCancel();
                recordLastAction("close_help", true);
                return true;
            }
            if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) {
                helpSection = MallOverlayRenderer.cycleHelpSection(helpSection, -1);
                sfx.playSelect();
                recordLastAction("help_section", true);
                return true;
            }
            if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                helpSection = MallOverlayRenderer.cycleHelpSection(helpSection, 1);
                sfx.playSelect();
                recordLastAction("help_section", true);
                return true;
            }
            return true;
        }
        if (storyManager.isShowing()) {
            if (storyManager.isBrowsing()) {
                // デバッグ用ストーリー一気通貫閲覧（Issue #323）：
                // B/Esc/N で中断、左右/L1/R1 で場面ジャンプ、A/Enter/Space で1行送り・次場面へ遷移。
                if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                        || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    if (storyManager.browseIndex() >= 0) {
                        debugStoryIndex = storyManager.browseIndex();
                    }
                    storyManager.stopBrowse();
                    if (returnToDebugMenuAfterStoryBrowse) {
                        returnToDebugMenuAfterStoryBrowse = false;
                        debugMenu = true;
                    }
                    sfx.playCancel();
                    recordLastAction("close_story_browse", true);
                    return true;
                }
                if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A
                        || keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y) {
                    storyManager.jumpBrowse(-1);
                    debugStoryIndex = Math.max(0, storyManager.browseIndex());
                    sfx.playSelect();
                    recordLastAction("story_browse_prev", true);
                    return true;
                }
                if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D
                        || keycode == Input.Keys.BUTTON_R1 || keycode == Input.Keys.U) {
                    storyManager.jumpBrowse(1);
                    debugStoryIndex = Math.max(0, storyManager.browseIndex());
                    sfx.playSelect();
                    recordLastAction("story_browse_next", true);
                    return true;
                }
                if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                        || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE
                        || keycode == Input.Keys.DPAD_CENTER || keycode == Input.Keys.Z) {
                    boolean stillShowing = storyManager.advanceBrowse();
                    if (stillShowing) {
                        debugStoryIndex = Math.max(0, storyManager.browseIndex());
                    } else if (returnToDebugMenuAfterStoryBrowse) {
                        returnToDebugMenuAfterStoryBrowse = false;
                        debugMenu = true;
                    }
                    sfx.playSelect();
                    recordLastAction(stillShowing ? "advance_story_browse" : "close_story_browse", true);
                    return true;
                }
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.BUTTON_B
                    || keycode == Input.Keys.BUTTON_X || keycode == Input.Keys.BUTTON_Y
                    || keycode == Input.Keys.BUTTON_START || keycode == Input.Keys.BUTTON_SELECT
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE
                    || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK
                    || keycode == Input.Keys.DPAD_CENTER
                    || keycode == Input.Keys.M || keycode == Input.Keys.N
                    || keycode == Input.Keys.Z || keycode == Input.Keys.X) {
                boolean stillShowing = storyManager.advance();
                sfx.playSelect();
                recordLastAction(stillShowing ? "advance_story" : "close_story", true);
            }
            return true;
        }
        // 会話モード終了のフェードアウト中はキー入力を受け付けない（貫通防止）
        if (overlayRenderer != null && overlayRenderer.isStoryExiting()) {
            return true;
        }
        if (isStartKey(keycode)) {
            TabKeyAction tabAction = resolveTabKeyAction(
                    titleScreen, gameOver, debugMenu, spriteDebug,
                    showStairsConfirm, showShopMenu, showNpcMenu, showInfoDeskMenu);
            if (tabAction == TabKeyAction.OPEN_PAUSE) {
                openPauseMenu();
                sfx.playSelect();
                recordLastAction("open_pause", true);
                return true;
            }
            if (tabAction == TabKeyAction.OPEN_HELP) {
                showHelp = true;
                sfx.playSelect();
                recordLastAction("open_help", true);
                return true;
            }
            return true;
        }
        // __gameState の画面オーバーレイ表示の切替（O）。全画面で有効。
        // デバッグ用の表示切替なので lastAction には記録せず、recentEvents にも
        // 追加しない。クラウドのブラウザはファンクションキーを送れないため、
        // 文字キーの O を使う（2026-12-01、にゅーいちの決定。F2 は使わない）。
        if (keycode == Input.Keys.O) {
            showStateOverlay = !showStateOverlay;
            return true;
        }
        // スプライト確認デバッグモード：左右で種別切替、上下でアクション切替（主人公のみ）、
        // N／Back／Esc／F1 で戻る。
        // デバッグメニューから開いた場合はデバッグメニューへ、F1 で開いた場合は
        // タイトル画面へ戻る（デバッグメニューが開いたままかどうかで決まる）。
        // （2026-12-08 キーボード配置変更：戻る B キー → N キー、言語 L キー → Y キー）
        if (spriteDebug) {
            if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) {
                moveDebugKind(-1);
                return true;
            }
            if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                moveDebugKind(1);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                moveDebugAction(-1);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.S) {
                moveDebugAction(1);
                return true;
            }
            if (keycode == Input.Keys.N || keycode == Input.Keys.BACK
                    || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.F1
                    || keycode == Input.Keys.BUTTON_B) {
                spriteDebug = false;
                return true;
            }
            if (keycode == Input.Keys.Y) {
                toggleLanguage();
                return true;
            }
            return true;
        }
        // デバッグメニューが開いているとき：上下で項目移動、左右で値を変更、
        // Enter／M（Aボタン等価）で適用する。N／Back／Esc で閉じる。
        // Web版ゲームパッドは決定を M キーとして送るため M が必須（2026-12-19）。
        // ゲーム本体への入力は通さない。
        // （2026-12-08 キーボード配置変更：閉じる B キー → N キー）
        if (debugMenu) {
            if (keycode == Input.Keys.N || keycode == Input.Keys.BACK
                    || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BUTTON_B) {
                closeDebugMenu();
                sfx.playCancel();
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                debugMenuIndex = (debugMenuIndex + debugMenuRowCount() - 1)
                        % debugMenuRowCount();
                resetDebugMenuHold();
                sfx.playSelect();
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                debugMenuIndex = (debugMenuIndex + 1) % debugMenuRowCount();
                resetDebugMenuHold();
                sfx.playSelect();
                return true;
            }
            if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) {
                adjustDebugRow(-1);
                if (isDebugNumericRow(debugMenuIndex)) {
                    resetDebugMenuHold();
                    debugHoldDir = heldDebugHorizontalDir();
                } else {
                    resetDebugMenuHold();
                }
                sfx.playSelect();
                return true;
            }
            if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                adjustDebugRow(1);
                if (isDebugNumericRow(debugMenuIndex)) {
                    resetDebugMenuHold();
                    debugHoldDir = heldDebugHorizontalDir();
                } else {
                    resetDebugMenuHold();
                }
                sfx.playSelect();
                return true;
            }
            if (keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.SPACE
                    || keycode == Input.Keys.DPAD_CENTER) {
                activateDebugRow();
                sfx.playSelect();
                return true;
            }
            return true;
        }
        // 図鑑・称号オーバーレイ（タイトル画面・ダンジョン内共通、Issue #150）。
        if (showEncyclopedia) {
            if (keycode == Input.Keys.K || isStartMenuCommonCloseKey(keycode)) {
                showEncyclopedia = false;
                sfx.playCancel();
                recordLastAction("close_encyclopedia", true);
                return true;
            }
            if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) {
                moveEncyclopediaPage(-1);
                sfx.playSelect();
                recordLastAction("encyclopedia_page_prev", true);
                return true;
            }
            if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                moveEncyclopediaPage(1);
                sfx.playSelect();
                recordLastAction("encyclopedia_page_next", true);
                return true;
            }
            if (titleScreen && (keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y
                    || keycode == Input.Keys.MEDIA_REWIND
                    || keycode == Input.Keys.BUTTON_R1 || keycode == Input.Keys.U
                    || keycode == Input.Keys.MEDIA_FAST_FORWARD)) {
                encyclopediaTab = 1 - encyclopediaTab;
                encyclopediaCursor = 0;
                sfx.playSelect();
                recordLastAction("encyclopedia_tab", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                moveEncyclopediaCursor(-1);
                sfx.playSelect();
                recordLastAction("encyclopedia_up", true);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                moveEncyclopediaCursor(1);
                sfx.playSelect();
                recordLastAction("encyclopedia_down", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.DPAD_CENTER
                    || keycode == Input.Keys.CENTER || keycode == Input.Keys.ENTER) {
                if (encyclopediaTab == 1) {
                    equipEncyclopediaTitle(encyclopediaCursor);
                }
                return true;
            }
            return true;
        }
        // タイトル画面：メニューはゲーム開始／図鑑・称号／操作説明／言語切り替えの4項目。
        // 上下で選択、決定（A/B）で実行。F1キーで直接スプライト確認を開く。
        if (titleScreen) {
            if (keycode == Input.Keys.Y) {
                toggleLanguage();
                sfx.playSelect();
                recordLastAction("toggle_language", true);
                return true;
            }
            if (keycode == Input.Keys.F1) {
                openSpriteDebug();
                recordLastAction("open_debug", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                titleMenuIndex = (titleMenuIndex + TITLE_MENU_COUNT - 1) % TITLE_MENU_COUNT;
                sfx.playSelect();
                recordLastAction("menu_up", true);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                titleMenuIndex = (titleMenuIndex + 1) % TITLE_MENU_COUNT;
                sfx.playSelect();
                recordLastAction("menu_down", true);
                return true;
            }
            if (keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.BUTTON_B
                    || keycode == Input.Keys.M || keycode == Input.Keys.N
                    || keycode == Input.Keys.SPACE) {
                if (titleMenuIndex == 0) {
                    startGame();
                } else if (titleMenuIndex == 1) {
                    openEncyclopedia();
                } else if (titleMenuIndex == 2) {
                    showHelp = true;
                } else {
                    toggleLanguage();
                }
                sfx.playSelect();
                recordLastAction("menu_confirm", true);
            }
            return true;
        }
        if (gameOver) {
            if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE
                    || keycode == Input.Keys.M
                    || keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.BUTTON_B
                    || keycode == Input.Keys.DPAD_CENTER || keycode == Input.Keys.CENTER) {
                if (!gameOverOverlayShown) {
                    if (gameOverElapsed >= GAME_OVER_INPUT_LOCK_SECONDS) {
                        gameOverOverlayShown = true;
                        gameOverOverlayElapsed = 0f;
                        sfx.playSelect();
                    }
                    return true;
                }
                returnToTitle();
                sfx.playSelect();
                recordLastAction("return_to_title", true);
                return true;
            }
            return true;
        }
        // スキル一覧（Xメニュー「スキル」タブ）が開いているとき（Issue #330）。
        if (showSkills) {
            if (isStartMenuCommonCloseKey(keycode)) {
                showSkills = false;
                sfx.playCancel();
                recordLastAction("close_skills", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                selectedSkill = (selectedSkill - 1 + QuickActionSelector.DP_SKILL_COUNT)
                        % QuickActionSelector.DP_SKILL_COUNT;
                sfx.playSelect();
                recordLastAction("skill_up", true);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                selectedSkill = (selectedSkill + 1) % QuickActionSelector.DP_SKILL_COUNT;
                sfx.playSelect();
                recordLastAction("skill_down", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                if (QuickActionSelector.isDpSkillUsable(
                        selectedSkill, dopamine, hasHitAndAwayTarget(), hasTackleTarget())) {
                    showSkills = false;
                    boolean ok = executeDpSkill(selectedSkill);
                    recordLastAction("use_dp_skill", ok);
                } else {
                    sfx.playCancel();
                    recordLastAction("use_dp_skill", false);
                }
                return true;
            }
            return true;
        }
        // ログ履歴画面が開いているとき（Issue #177 / #260）：上下で1行、左右/PageUp/PageDownでページスクロール。
        // タブ切替は L1/R1（handleStartMenuSharedKey）に統一し、左右入力ではタブ移動しない。
        if (showLog) {
            if (keycode == Input.Keys.L || isStartMenuCommonCloseKey(keycode)) {
                showLog = false;
                sfx.playCancel();
                recordLastAction("close_log", true);
                return true;
            }
            int scrollDelta = logScrollDeltaForKey(keycode);
            if (scrollDelta != 0) {
                int next = MessageLog.clampScrollTop(logScrollTop + scrollDelta,
                        messageLog.size(), MallOverlayRenderer.LOG_VISIBLE_ROWS);
                boolean moved = next != logScrollTop;
                logScrollTop = next;
                if (moved) {
                    sfx.playSelect();
                }
                String action = scrollDelta == -1 ? "log_up"
                        : scrollDelta == 1 ? "log_down"
                        : scrollDelta < 0 ? "log_page_up" : "log_page_down";
                recordLastAction(action, moved);
                return true;
            }
            return true;
        }
        // 持ち物一覧が開いているとき：開閉・項目移動はターンを消費しない。
        // 数字キーでの直接選択も残す（キーボード操作）。
        if (showInventory) {
            if (showInventoryStatus) {
                if (isInventoryStatusKey(keycode)
                        || keycode == Input.Keys.I
                        || isStartMenuCommonCloseKey(keycode)
                        || keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                        || keycode == Input.Keys.DPAD_CENTER
                        || keycode == Input.Keys.CENTER || keycode == Input.Keys.ENTER) {
                    showInventoryStatus = false;
                    sfx.playCancel();
                    recordLastAction("close_inventory_status", true);
                }
                return true;
            }
            if (keycode == Input.Keys.I || isStartMenuCommonCloseKey(keycode)) {
                showInventory = false;
                showInventoryStatus = false;
                sfx.playCancel();
                recordLastAction("close_inventory", true);
                return true;
            }
            if (isInventoryStatusKey(keycode)) {
                showInventoryStatus = true;
                sfx.playSelect();
                recordLastAction("open_inventory_status", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                boolean moved = moveSelection(-1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("menu_up", moved);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                boolean moved = moveSelection(1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("menu_down", moved);
                return true;
            }
            if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) {
                boolean moved = moveSelectionColumn();
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("menu_left", moved);
                return true;
            }
            if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                boolean moved = moveSelectionColumn();
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("menu_right", moved);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.DPAD_CENTER
                    || keycode == Input.Keys.CENTER || keycode == Input.Keys.ENTER) {
                recordLastAction("use_item", activateInventoryMenuItem(selectedItem));
                clampSelectedItem();
                return true;
            }
            int index = numberKeyIndex(keycode);
            if (index >= 0) {
                selectedItem = index;
                recordLastAction("use_item", activateInventoryMenuItem(index));
                clampSelectedItem();
            }
            return true;
        }
        // 案内所メニュー（フロア情報／館内放送／やめる、Issue #559 第2弾）：
        if (showInfoDeskMenu) {
            if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                    || keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE
                    || keycode == Input.Keys.BUTTON_SELECT || keycode == Input.Keys.SPACE) {
                showInfoDeskMenu = false;
                npcDialog.triggerReceptionistDone(NpcDialog.Stage.RECEPTION_CLOSE);
                sfx.playCancel();
                recordLastAction("close_info_desk", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                infoDeskMenuIndex = (infoDeskMenuIndex + INFO_DESK_MENU_COUNT - 1) % INFO_DESK_MENU_COUNT;
                sfx.playSelect();
                recordLastAction("info_desk_up", true);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                infoDeskMenuIndex = (infoDeskMenuIndex + 1) % INFO_DESK_MENU_COUNT;
                sfx.playSelect();
                recordLastAction("info_desk_down", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                recordLastAction("info_desk_confirm", confirmInfoDeskMenu());
                return true;
            }
            return true;
        }
        // NPCメニュー（カスタム屋即時カスタム・転売ヤー預かり、Issue #151 / #198 / #200 / #498）：
        if (showNpcMenu) {
            if (isNpcSelectCloseKey(keycode)) {
                closeNpcMenuDirectly();
                recordLastAction("close_npc_select", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                    || keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE
                    || keycode == Input.Keys.I) {
                backOrCloseNpcMenu();
                recordLastAction("close_npc", true);
                return true;
            }
            if (activeNpc != null && activeNpc.returning) {
                if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                        || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                        || keycode == Input.Keys.DPAD_CENTER) {
                    recordLastAction("npc_claim", confirmNpcClaim());
                }
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                boolean moved = moveNpcSelection(-1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("npc_up", moved);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                boolean moved = moveNpcSelection(1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("npc_down", moved);
                return true;
            }
            if ((keycode == Input.Keys.LEFT || keycode == Input.Keys.RIGHT
                    || keycode == Input.Keys.A || keycode == Input.Keys.D)
                    && isCustomShopOpen()) {
                int hDelta = (keycode == Input.Keys.LEFT || keycode == Input.Keys.A) ? -1 : 1;
                if (customShop.moveHorizontal(hDelta, currentCustomPreview())) {
                    sfx.playSelect();
                    recordLastAction("custom_horizontal", true);
                    return true;
                }
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                if (isCustomShopOpen()) {
                    recordLastAction("custom_shop", confirmCustomShop());
                } else {
                    recordLastAction("npc_deposit", confirmNpcDeposit(selectedNpcItem));
                }
                return true;
            }
            int index = numberKeyIndex(keycode);
            int npcItemCount = npcMenuItems().size();
            if (isCustomShopOpen()) {
                CustomShopSession.Screen cs = customShop.screen();
                if (cs == CustomShopSession.Screen.ENTRY && index >= 0
                        && index < CustomShopSession.ENTRY_OPTION_COUNT) {
                    customShop.setEntryCursor(index);
                    recordLastAction("custom_shop", confirmCustomShop());
                } else if (cs == CustomShopSession.Screen.STEP1_BASE
                        || cs == CustomShopSession.Screen.STEP2_MATERIAL) {
                    int selectableCount = customShop.collectSelectableItems(npcMenuItems()).size();
                    if (index >= 0 && index < selectableCount) {
                        customShop.setItemCursor(index, selectableCount);
                        recordLastAction("custom_shop", confirmCustomShop());
                    }
                } else if (cs == CustomShopSession.Screen.STEP4_EFFECTS
                        && index >= 0 && index < customShop.effectMask().length) {
                    customShop.setEffectCursor(index);
                    customShop.toggleEffect(index);
                    sfx.playSelect();
                    recordLastAction("custom_effect_toggle", true);
                }
            } else if (index >= 0 && index < npcItemCount) {
                selectedNpcItem = index;
                recordLastAction("npc_deposit", confirmNpcDeposit(index));
            }
            return true;
        }
        // ショップメニュー（自販機・食券機、Issue #149）：
        // 持ち物画面と同じ操作（上下／数字キーで選択、A／Enterで購入、B／Esc／Iで閉じる）。
        if (showShopMenu) {
            if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                    || keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE
                    || keycode == Input.Keys.I) {
                showShopMenu = false;
                sfx.playCancel();
                recordLastAction("close_shop", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
                boolean moved = moveShopSelection(-1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("shop_up", moved);
                return true;
            }
            if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                boolean moved = moveShopSelection(1);
                if (moved) {
                    sfx.playSelect();
                }
                recordLastAction("shop_down", moved);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                recordLastAction("shop_buy", buyShopItem(selectedShopItem));
                return true;
            }
            int index = numberKeyIndex(keycode);
            if (index >= 0 && index < ShopMenu.entriesFor(activeShopKind).size()) {
                selectedShopItem = index;
                recordLastAction("shop_buy", buyShopItem(index));
            }
            return true;
        }
        // 階段確認ダイアログ（2026-12-14決定）：上下・左右で選択、
        // Aボタン（M／Enter）で決定、Bボタン（N／Esc）でキャンセル。
        // 開いている間は他の入力を通さず、ターンは消費しない。
        if (showStairsConfirm) {
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W
                    || keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S
                    || keycode == Input.Keys.LEFT || keycode == Input.Keys.A
                    || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D) {
                stairsConfirmIndex = 1 - stairsConfirmIndex;
                sfx.playSelect();
                recordLastAction("stairs_confirm_select", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                    || keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                showStairsConfirm = false;
                sfx.playCancel();
                recordLastAction("stairs_confirm_cancel", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                if (stairsConfirmIndex == 0) {
                    recordLastAction("stairs_confirm_yes", true);
                    ascendStairs();
                } else {
                    showStairsConfirm = false;
                    sfx.playCancel();
                    recordLastAction("stairs_confirm_no", true);
                }
                return true;
            }
            return true;
        }
        // ---- クイックアクション：L1集約（方向=アイテム／X・Y=DPスキル／A=使用／離す=キャンセル。Issue #330） ----
        if (keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y) {
            if (!quickActionSelector.isOpen() && quickActionSelector.open()) {
                sfx.playSelect();
                recordLastAction("quick_open", true);
            }
            return true;
        }
        if (quickActionSelector.isOpen()) {
            // 選択モード中は他操作を遮断。BとR1は不使用、キャンセルはL1離しのみ。
            if (isDirectionKey(keycode)) {
                int[] d = directionDelta(keycode);
                if (quickActionSelector.onDirection(d[0], d[1], inventory, equippedWeapon)) {
                    sfx.playSelect();
                    recordLastAction("quick_select_item", true);
                }
                return true;
            }
            if (keycode == Input.Keys.BUTTON_X || keycode == Input.Keys.J) {
                if (quickActionSelector.onCycleDpSkill(1)) {
                    sfx.playSelect();
                    recordLastAction("quick_select_dp_next", true);
                }
                return true;
            }
            if (keycode == Input.Keys.BUTTON_Y || keycode == Input.Keys.H) {
                if (quickActionSelector.onCycleDpSkill(-1)) {
                    sfx.playSelect();
                    recordLastAction("quick_select_dp_prev", true);
                }
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                    || keycode == Input.Keys.DPAD_CENTER) {
                recordLastAction("quick_confirm", executeQuickActionSelection());
                return true;
            }
            return true;
        }
        // ---- 単押しエイリアス（キーボード補助） ----
        if (keycode == Input.Keys.NUM_1) {
            recordLastAction("switch_weapon", switchWeapon());
            return true;
        }
        if (keycode == Input.Keys.NUM_2) {
            recordLastAction("switch_staff", switchStaff());
            return true;
        }
        if (keycode == Input.Keys.NUM_3) {
            recordLastAction("switch_arrow", switchArrow());
            return true;
        }
        if (keycode == Input.Keys.NUM_4) {
            recordLastAction("switch_other", switchOther());
            return true;
        }
        if (keycode == Input.Keys.NUM_6) {
            recordLastAction("hit_and_away", hitAndAway());
            return true;
        }
        if (keycode == Input.Keys.NUM_7) {
            recordLastAction("tackle", tackle());
            return true;
        }
        // A＋B 同時押し（トルネコ式足踏み）で1ターン待機（Issue #250 / #314）。
        // B押下中のA、または同フレームでBが押されている場合は攻撃を出さず足踏みへ直行する。
        if (isGamepadWaitCombo(keycode, isAHeldForWaitCombo(), isBHeldForWaitCombo())) {
            recordLastAction("wait", waitTurn());
            return true;
        }
        // Aボタン（キーボードはM／Enter、Fire TVは中央ボタン）：決定／攻撃／話す／待機に一本化（Issue #314, #327, #332, #666）。
        // 優先順位：メッセージ送り → 階段確認 → 正面の敵への攻撃 → 正面NPCと話す → 正面カートへの攻撃 → ショップ → 1ターン待機。
        if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                || keycode == Input.Keys.ENTER || keycode == Input.Keys.CENTER
                || keycode == Input.Keys.DPAD_CENTER) {
            ConfirmAction action = resolveConfirmAction(
                    notificationBanner.hasPendingMessages(),
                    onStairsTile(),
                    enemyInFrontOfPlayer(),
                    npcInFrontOfPlayer() != null || isReceptionistInFrontOfPlayer(),
                    activeShopKindAtPlayer() != null,
                    cartInFrontOfPlayer());
            switch (action) {
                case MESSAGE_ADVANCE:
                    // 3行以上たまって▼送り待ちがあるときはA/決定で1行送る（ターン非消費、Issue #251）。
                    notificationBanner.advanceStatus();
                    sfx.playSelect();
                    recordLastAction("message_advance", true);
                    break;
                case STAIRS:
                    recordLastAction("stairs_confirm_open", openStairsConfirm());
                    break;
                case NPC:
                    recordLastAction("npc_open", openNpcMenuInFront());
                    break;
                case SHOP:
                    recordLastAction("shop_open", openShopMenu());
                    break;
                case ATTACK:
                    recordLastAction("attack", attackFacing());
                    break;
                case WAIT:
                default:
                    recordLastAction("wait", waitTurnWithFeedback());
                    break;
            }
            return true;
        }
        // Kキーで図鑑・称号オーバーレイを開く（Issue #150。ターン消費なし）。
        if (keycode == Input.Keys.K) {
            openStartMenuTab(MallOverlayRenderer.TAB_ENCYCLOPEDIA);
            sfx.playSelect();
            recordLastAction("open_encyclopedia", true);
            return true;
        }
        // Lキーでログ履歴タブを直接開く（Issue #177。ターン消費なし）。
        if (keycode == Input.Keys.L) {
            openStartMenuTab(MallOverlayRenderer.TAB_LOG);
            sfx.playSelect();
            recordLastAction("open_log", true);
            return true;
        }
        // Vキーで向いている方向に瞬間移動ダッシュする（N＋方向のエイリアス）。
        // 同じ dash を呼ぶので、停止条件もターン消費も同じ。
        // （2026-12-08 キーボード配置変更：B＋方向 → N＋方向）
        if (keycode == Input.Keys.V) {
            int[] d = DIR_DXY[playerFacing];
            recordLastAction("dash:" + dirName(d[0], d[1]), dash(d[0], d[1]));
            return true;
        }
        // Fキーで方向転換を予約する（H＋方向のエイリアス）。
        // 次に押した方向キーで向きだけ変える。詳しくは keyDown 冒頭の予約処理を参照。
        // （2026-12-08 キーボード配置変更：Y＋方向 → H＋方向。予約後に押す方向キーは
        // 新配置の方向キー（Q/W/E/A/D/Z/X/C＋矢印キー）。Xで下を向ける。Sは待機であって
        // 方向キーではないので、Fの後にSを押した場合は予約をキャンセルする）
        if (keycode == Input.Keys.F) {
            faceReserved = true;
            setMessage(Localization.t("msg.face_reserve"));
            recordLastAction("face_reserve", true);
            return true;
        }
        // H＋方向キーで向きだけ変える（Q9）。H は Yボタン（向き変更の修飾ボタン）。
        // ゲームパッドの斜めは上＋右等の組み合わせで届くため、単キーでなく
        // 押下中の方向を合成する（2026-12-19。後から押した方向で上書きされ
        // 斜め向きにならない不具合の修正）。
        if (isYHeld() && isDirectionKey(keycode)) {
            int[] d = heldFacingDirection();
            if (d == null) {
                d = directionDelta(keycode);
            }
            changeFacing(d[0], d[1]);
            return true;
        }
        // 修飾ボタン単独の押下はなにもしない（向き・ダッシュ・切り替えの修飾用）。
        if (keycode == Input.Keys.BUTTON_Y || keycode == Input.Keys.H
                || keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                || keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y
                || keycode == Input.Keys.BUTTON_R1 || keycode == Input.Keys.U) {
            clearPendingCardinalMove();
            return true;
        }
        // B（Nキー）＋方向：瞬間移動ダッシュ。方向キーの keyDown で
        // 通常移動の1歩が先に出ないよう、ここで処理して消費する。
        // 方向を先に押してからBを押した場合は updateHeldInput が拾う。
        if (isBHeld() && isDirectionKey(keycode)) {
            clearPendingCardinalMove();
            int[] dir = heldDirection();
            if (dir != null) {
                dashDoneDx = dir[0];
                dashDoneDy = dir[1];
                dashLastDx = dir[0];
                dashLastDy = dir[1];
                recordLastAction("dash:" + dirName(dir[0], dir[1]),
                        dash(dir[0], dir[1]));
            }
            return true;
        }
        // Xボタン（キーボードは J / I キー、Fire TVはメニューボタン）でメニューを開く（Issue #314）。
        if (keycode == Input.Keys.BUTTON_X || keycode == Input.Keys.J) {
            openStartMenuTab(MallOverlayRenderer.TAB_ITEMS);
            selectedItem = 0;
            sfx.playSelect();
            recordLastAction("open_inventory", true);
            return true;
        }
        switch (keycode) {
            // 矢印キー／W・X・A・D は画面の方向に進む（上＝北、下＝南、左＝西、右＝東）。
            case Input.Keys.UP:
            case Input.Keys.W:
                recordLastAction("move:north", moveInDirection(0, -1));
                return true;
            case Input.Keys.DOWN:
            case Input.Keys.X:
                recordLastAction("move:south", moveInDirection(0, 1));
                return true;
            case Input.Keys.LEFT:
            case Input.Keys.A:
                recordLastAction("move:west", moveInDirection(-1, 0));
                return true;
            case Input.Keys.RIGHT:
            case Input.Keys.D:
                recordLastAction("move:east", moveInDirection(1, 0));
                return true;
            // 残りの4方向は Q／E／Z／C キー（Q＝北西、E＝北東、Z＝南西、C＝南東）。
            case Input.Keys.Q:
                clearPendingCardinalMove();
                recordLastAction("move:northwest", requestMove(-1, -1));
                return true;
            case Input.Keys.E:
                clearPendingCardinalMove();
                recordLastAction("move:northeast", requestMove(1, -1));
                return true;
            case Input.Keys.Z:
                clearPendingCardinalMove();
                recordLastAction("move:southwest", requestMove(-1, 1));
                return true;
            case Input.Keys.C:
                clearPendingCardinalMove();
                recordLastAction("move:southeast", requestMove(1, 1));
                return true;
            case Input.Keys.S:
            case Input.Keys.PERIOD:
                clearPendingCardinalMove();
                recordLastAction("wait", waitTurn());
                return true;
            case Input.Keys.SPACE:
            case Input.Keys.BUTTON_SELECT:
                toggleMinimapMode();
                return true;
            case Input.Keys.I:
            case Input.Keys.MENU:
                openStartMenuTab(MallOverlayRenderer.TAB_ITEMS);
                selectedItem = 0;
                sfx.playSelect();
                recordLastAction("open_inventory", true);
                return true;
            default:
                return false;
        }
    }

    /** 持ち物一覧の選択項目を移動する（端で折り返す。空なら何もしない）。 */
    private boolean moveSelection(int delta) {
        int size = inventoryMenuItems().size();
        if (size <= 0) {
            return false;
        }
        selectedItem = (selectedItem + delta + size) % size;
        return true;
    }

    /**
     * 持ち物一覧の2列表示時（11個以上）に左右の列間でカーソルを移動する（Issue #130）。
     * 1列表示（10個以下）のときは移動せず false を返す。
     */
    private boolean moveSelectionColumn() {
        int size = inventoryMenuItems().size();
        if (size <= 0) {
            return false;
        }
        int next = MallOverlayRenderer.moveInventoryColumn(selectedItem, size);
        if (next == selectedItem) {
            return false;
        }
        selectedItem = next;
        return true;
    }

    /** 選択項目が持ち物一覧（統合ビュー）の範囲に収まるようにする（使って減ったあと用）。 */
    void clampSelectedItem() {
        int size = inventoryMenuItems().size();
        if (size <= 0) {
            selectedItem = 0;
        } else if (selectedItem >= size) {
            selectedItem = size - 1;
        }
    }

    /** 図鑑・称号オーバーレイを開く（Issue #150 / #326）。 */
    private void openEncyclopedia() {
        openEncyclopedia(0);
    }

    private void openEncyclopedia(int initialTab) {
        showEncyclopedia = true;
        encyclopediaTab = (initialTab == 1) ? 1 : 0;
        encyclopediaCursor = 0;
    }

    /** Start ボタン（Web/Desktop の Tab および Android ゲームパッドの BUTTON_START）かを判定する（Issue #426）。 */
    static boolean isStartKey(int keycode) {
        return keycode == Input.Keys.TAB || keycode == Input.Keys.BUTTON_START;
    }

    /** Start キー統一テスト用のモーダル状態設定ヘルパー（Issue #426）。 */
    void setModalStatesForStartKeyTest(
            boolean spriteDebug, boolean showStairsConfirm, boolean showShopMenu, boolean showNpcMenu) {
        this.spriteDebug = spriteDebug;
        this.showStairsConfirm = showStairsConfirm;
        this.showShopMenu = showShopMenu;
        this.showNpcMenu = showNpcMenu;
    }

    boolean isPauseMenuOpenForTest() {
        return showPauseMenu;
    }

    boolean isHelpOpenForTest() {
        return showHelp;
    }

    boolean isShopMenuOpenForTest() {
        return showShopMenu;
    }

    boolean isNpcMenuOpenForTest() {
        return showNpcMenu;
    }

    boolean isStairsConfirmOpenForTest() {
        return showStairsConfirm;
    }

    boolean isSpriteDebugOpenForTest() {
        return spriteDebug;
    }

    /** Start（Tab / BUTTON_START）押下時の遷移先（Issue #346 / #426）。 */
    enum TabKeyAction {
        /** ダンジョン通常操作中：ポーズメニューを開く。 */
        OPEN_PAUSE,
        /** タイトル・ゲームオーバー・デバッグ画面：ヘルプを開く。 */
        OPEN_HELP,
        /** ショップ・NPC・階段確認モーダル表示中：多重オープン防止のため無効化。 */
        IGNORE
    }

    /**
     * モーダル／画面状態に応じた Tab キー押下時の挙動を返す（Issue #346 / #579）。
     * ショップ・NPC・案内所・階段確認の表示中は多重オープン防止のため無効化し、
     * タイトル／ゲームオーバー／デバッグ画面では従来通りヘルプを開く。
     */
    static TabKeyAction resolveTabKeyAction(
            boolean titleScreen, boolean gameOver, boolean debugMenu, boolean spriteDebug,
            boolean showStairsConfirm, boolean showShopMenu, boolean showNpcMenu,
            boolean showInfoDeskMenu) {
        if (showStairsConfirm || showShopMenu || showNpcMenu || showInfoDeskMenu) {
            return TabKeyAction.IGNORE;
        }
        if (titleScreen || gameOver || debugMenu || spriteDebug) {
            return TabKeyAction.OPEN_HELP;
        }
        return TabKeyAction.OPEN_PAUSE;
    }

    /**
     * ポーズ画面／Xメニュー起動時に一時的な入力状態（展開中クイックアクション・先行移動バッファ）をクリアする（Issue #346）。
     */
    static void clearMenuOpenInputState(QuickActionSelector selector, List<int[]> bufferedMoves) {
        if (selector != null && selector.isOpen()) {
            selector.cancel();
        }
        if (bufferedMoves != null) {
            bufferedMoves.clear();
        }
    }

    /** Startボタン専用ポーズ画面を開く（Issue #326 / #346）。 */
    private void openPauseMenu() {
        clearMenuOpenInputState(quickActionSelector, bufferedMoves);
        showInventory = false;
        showInventoryStatus = false;
        showSkills = false;
        showLog = false;
        showEncyclopedia = false;
        showHelp = false;
        showSettings = false;
        showInfoDeskMenu = false;
        showPauseMenu = true;
        pauseMenuIndex = MallOverlayRenderer.PAUSE_ROW_RESUME;
        pauseConfirmQuit = false;
        pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
        pauseNotice = null;
    }

    /** Startボタン専用ポーズ画面を閉じる（Issue #326）。 */
    private void closePauseMenu() {
        showPauseMenu = false;
        pauseConfirmQuit = false;
        pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
        pauseNotice = null;
    }

    /** ポーズ画面のキー入力を処理する（Issue #326）。 */
    private boolean handlePauseMenuKey(int keycode) {
        if (pauseConfirmQuit) {
            if (isStartKey(keycode)) {
                closePauseMenu();
                sfx.playCancel();
                recordLastAction("close_pause", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                    || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                pauseConfirmQuit = false;
                pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
                sfx.playCancel();
                recordLastAction("pause_quit_cancel", true);
                return true;
            }
            if (keycode == Input.Keys.UP || keycode == Input.Keys.W
                    || keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
                pauseConfirmIndex = (pauseConfirmIndex + 1) % MallOverlayRenderer.PAUSE_CONFIRM_COUNT;
                sfx.playSelect();
                recordLastAction("pause_confirm_select", true);
                return true;
            }
            if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                    || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE
                    || keycode == Input.Keys.DPAD_CENTER || keycode == Input.Keys.CENTER) {
                activatePauseConfirmChoice(pauseConfirmIndex);
                return true;
            }
            return true;
        }
        if (isStartKey(keycode)
                || keycode == Input.Keys.BUTTON_B || keycode == Input.Keys.N
                || keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
            closePauseMenu();
            sfx.playCancel();
            recordLastAction("close_pause", true);
            return true;
        }
        if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
            pauseMenuIndex = (pauseMenuIndex + MallOverlayRenderer.PAUSE_ROW_COUNT - 1)
                    % MallOverlayRenderer.PAUSE_ROW_COUNT;
            pauseNotice = null;
            sfx.playSelect();
            recordLastAction("pause_up", true);
            return true;
        }
        if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
            pauseMenuIndex = (pauseMenuIndex + 1) % MallOverlayRenderer.PAUSE_ROW_COUNT;
            pauseNotice = null;
            sfx.playSelect();
            recordLastAction("pause_down", true);
            return true;
        }
        if (keycode == Input.Keys.BUTTON_A || keycode == Input.Keys.M
                || keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE
                || keycode == Input.Keys.DPAD_CENTER || keycode == Input.Keys.CENTER) {
            activatePauseMenuRow(pauseMenuIndex);
            return true;
        }
        return true;
    }

    private void activatePauseMenuRow(int row) {
        if (row == MallOverlayRenderer.PAUSE_ROW_RESUME) {
            closePauseMenu();
            sfx.playSelect();
            recordLastAction("pause_resume", true);
        } else if (row == MallOverlayRenderer.PAUSE_ROW_SUSPEND) {
            pauseNotice = Localization.t("pause.suspend_unavailable");
            sfx.playCancel();
            recordLastAction("pause_suspend_unavailable", false);
        } else if (row == MallOverlayRenderer.PAUSE_ROW_QUIT) {
            pauseConfirmQuit = true;
            pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
            pauseNotice = null;
            sfx.playSelect();
            recordLastAction("pause_quit_prompt", true);
        }
    }

    private void activatePauseConfirmChoice(int choice) {
        if (choice == MallOverlayRenderer.PAUSE_CONFIRM_YES) {
            closePauseMenu();
            sfx.playSelect();
            recordLastAction("pause_return_title", true);
            returnToTitle();
        } else {
            pauseConfirmQuit = false;
            pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
            sfx.playCancel();
            recordLastAction("pause_quit_cancel", true);
        }
    }

    /**
     * ダンジョン内でXメニュー集約タブが開いているかを判定する純粋関数（Issue #177 / #326 / #346 / #579）。
     * ショップ・NPC・案内所・階段確認モーダル表示中は多重オープン防止のため常に false とする。
     */
    static boolean isStartMenuOpenState(
            boolean titleScreen, boolean gameOver, boolean debugMenu, boolean spriteDebug,
            boolean showPauseMenu, boolean showStairsConfirm, boolean showShopMenu, boolean showNpcMenu,
            boolean showInfoDeskMenu,
            boolean showInventory, boolean showSkills, boolean showLog,
            boolean showEncyclopedia, boolean showHelp, boolean showSettings) {
        return !titleScreen && !gameOver && !debugMenu && !spriteDebug && !showPauseMenu
                && !showStairsConfirm && !showShopMenu && !showNpcMenu && !showInfoDeskMenu
                && (showInventory || showSkills || showLog || showEncyclopedia || showHelp || showSettings);
    }

    /** ダンジョン内でXメニュー集約タブのいずれかが開いているか（Issue #177 / #326 / #346 / #579）。 */
    private boolean isStartMenuOpen() {
        return isStartMenuOpenState(
                titleScreen, gameOver, debugMenu, spriteDebug,
                showPauseMenu, showStairsConfirm, showShopMenu, showNpcMenu, showInfoDeskMenu,
                showInventory, showSkills, showLog, showEncyclopedia, showHelp, showSettings);
    }

    /** 現在開いているXメニュータブ番号（0..6、閉じていれば -1。Issue #177 / #240 / #326 / #330）。 */
    private int activeStartMenuTab() {
        if (showInventory) {
            return MallOverlayRenderer.TAB_ITEMS;
        }
        if (showSkills) {
            return MallOverlayRenderer.TAB_SKILLS;
        }
        if (showLog) {
            return MallOverlayRenderer.TAB_LOG;
        }
        if (showEncyclopedia) {
            return encyclopediaTab == 1
                    ? MallOverlayRenderer.TAB_TITLES
                    : MallOverlayRenderer.TAB_ENCYCLOPEDIA;
        }
        if (showHelp) {
            return MallOverlayRenderer.TAB_HELP;
        }
        if (showSettings) {
            return MallOverlayRenderer.TAB_SETTINGS;
        }
        return -1;
    }

    /** 指定したXメニュータブを開く（ログタブ時は最下端へ自動スクロール。Issue #177 / #240 / #326 / #330 / #346）。 */
    private void openStartMenuTab(int tab) {
        clearMenuOpenInputState(quickActionSelector, bufferedMoves);
        showPauseMenu = false;
        pauseConfirmQuit = false;
        pauseNotice = null;
        showInventory = false;
        showInventoryStatus = false;
        showSkills = false;
        showLog = false;
        showEncyclopedia = false;
        showHelp = false;
        showSettings = false;
        switch (tab) {
            case MallOverlayRenderer.TAB_SKILLS:
                showSkills = true;
                selectedSkill = Math.max(0, Math.min(selectedSkill, QuickActionSelector.DP_SKILL_COUNT - 1));
                break;
            case MallOverlayRenderer.TAB_LOG:
                showLog = true;
                logScrollTop = MessageLog.bottomScrollTop(
                        messageLog.size(), MallOverlayRenderer.LOG_VISIBLE_ROWS);
                break;
            case MallOverlayRenderer.TAB_ENCYCLOPEDIA:
                openEncyclopedia(0);
                break;
            case MallOverlayRenderer.TAB_TITLES:
                openEncyclopedia(1);
                break;
            case MallOverlayRenderer.TAB_HELP:
                showHelp = true;
                break;
            case MallOverlayRenderer.TAB_SETTINGS:
                showSettings = true;
                selectedSetting = Math.max(0, Math.min(selectedSetting,
                        MallOverlayRenderer.SETTINGS_ROW_COUNT - 1));
                break;
            case MallOverlayRenderer.TAB_ITEMS:
            default:
                showInventory = true;
                clampSelectedItem();
                break;
        }
    }

    /** ログタブの1ページ移動行数（左右 / PageUp / PageDown 共通。Issue #260）。 */
    static final int LOG_PAGE_SCROLL_STEP = 6;

    /**
     * ログタブのスクロール量（行単位）を返す（Issue #260）。
     * 上下は1行、左右および PageUp/PageDown はページ移動（タブ移動は L1/R1 に統一）。
     */
    static int logScrollDeltaForKey(int keycode) {
        if (keycode == Input.Keys.UP || keycode == Input.Keys.W) {
            return -1;
        }
        if (keycode == Input.Keys.DOWN || keycode == Input.Keys.X || keycode == Input.Keys.S) {
            return 1;
        }
        if (keycode == Input.Keys.LEFT || keycode == Input.Keys.A || keycode == Input.Keys.PAGE_UP) {
            return -LOG_PAGE_SCROLL_STEP;
        }
        if (keycode == Input.Keys.RIGHT || keycode == Input.Keys.D || keycode == Input.Keys.PAGE_DOWN) {
            return LOG_PAGE_SCROLL_STEP;
        }
        return 0;
    }

    /** 設定画面で項目値を切り替えるキー（左右／A・D のみ、Issue #246）。 */
    static boolean isSettingsToggleKey(int keycode) {
        return keycode == Input.Keys.LEFT || keycode == Input.Keys.A
                || keycode == Input.Keys.RIGHT || keycode == Input.Keys.D;
    }

    /** 設定画面を閉じるキー（Startメニュー共通の閉じるキー＋I、Issue #246）。 */
    static boolean isSettingsCloseKey(int keycode) {
        return isStartMenuCommonCloseKey(keycode) || keycode == Input.Keys.I;
    }

    /** 設定画面の指定行を切り替えて Preferences へ保存する（Issue #240 / #246）。 */
    private void toggleSettingRow(int row) {
        switch (row) {
            case 0:
                gamepadLayout = gamepadLayout.toggle();
                GamepadSettings.saveLayout(gamepadLayout);
                sfx.playSelect();
                recordLastAction("settings_gamepad_layout:" + gamepadLayout.prefValue(), true);
                break;
            case 1:
                storyManager.setSkipRead(!storyManager.isSkipRead());
                sfx.playSelect();
                recordLastAction("settings_skip_read:" + storyManager.isSkipRead(), true);
                break;
            case 2:
                toggleMusic();
                break;
            case 3:
                toggleLanguage();
                sfx.playSelect();
                recordLastAction("settings_language:" + (Localization.isJapanese() ? "ja" : "en"), true);
                break;
            case 4:
                setReducedEffects(!reducedEffects, true);
                sfx.playSelect();
                recordLastAction("settings_reduced_effects:" + reducedEffects, true);
                break;
            default:
                break;
        }
    }

    /** Startメニュータブを相対移動する（Issue #177）。 */
    private void switchStartMenuTab(int delta) {
        int next = MallOverlayRenderer.cycleStartMenuTab(activeStartMenuTab(), delta);
        openStartMenuTab(next);
        sfx.playSelect();
        recordLastAction("menu_tab", true);
    }

    /** メニュー各タブ（持ち物・ログ・図鑑・ヘルプ・設定）に共通の閉じるキーかどうか（Issue #191 / #314）。 */
    static boolean isStartMenuCommonCloseKey(int keycode) {
        return keycode == Input.Keys.N
                || keycode == Input.Keys.BACK
                || keycode == Input.Keys.ESCAPE
                || keycode == Input.Keys.BUTTON_B
                || keycode == Input.Keys.BUTTON_X
                || keycode == Input.Keys.J
                || keycode == Input.Keys.MENU;
    }

    /** ミニマップ表示モードを切り替えるキー（Select／Space）かどうか（Issue #191）。 */
    static boolean isMinimapToggleKey(int keycode) {
        return keycode == Input.Keys.SPACE || keycode == Input.Keys.BUTTON_SELECT;
    }

    /** ミニマップ表示モード（0:OFF / 1:小 / 2:大）の次の値を返す（Issue #191）。 */
    static int nextMinimapMode(int currentMode) {
        return (currentMode + 1) % 3;
    }

    /** ミニマップ表示モードを 3 段階（OFF→小→大）で切り替え、設定を保存する（Issue #177 / #191）。 */
    private void toggleMinimapMode() {
        minimapMode = nextMinimapMode(minimapMode);
        saveMinimapModePreference();
        recordLastAction("toggle_minimap", true);
    }

    /**
     * Startメニュー表示中の共通キー（ミニマップ切替・L1/R1・Fire TVリモコン早戻し/早送り・直接ショートカット）を処理する（Issue #177 / #191）。
     */
    private boolean handleStartMenuSharedKey(int keycode) {
        if (isMinimapToggleKey(keycode)) {
            toggleMinimapMode();
            return true;
        }
        if (keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y
                || keycode == Input.Keys.MEDIA_REWIND) {
            switchStartMenuTab(-1);
            return true;
        }
        if (keycode == Input.Keys.BUTTON_R1 || keycode == Input.Keys.U
                || keycode == Input.Keys.MEDIA_FAST_FORWARD) {
            switchStartMenuTab(1);
            return true;
        }
        if (keycode == Input.Keys.I && !showInventory) {
            openStartMenuTab(MallOverlayRenderer.TAB_ITEMS);
            sfx.playSelect();
            recordLastAction("open_inventory", true);
            return true;
        }
        if (keycode == Input.Keys.L && !showLog) {
            openStartMenuTab(MallOverlayRenderer.TAB_LOG);
            sfx.playSelect();
            recordLastAction("open_log", true);
            return true;
        }
        if (keycode == Input.Keys.K && !showEncyclopedia) {
            openStartMenuTab(MallOverlayRenderer.TAB_ENCYCLOPEDIA);
            sfx.playSelect();
            recordLastAction("open_encyclopedia", true);
            return true;
        }
        if (isStartKey(keycode)) {
            openPauseMenu();
            sfx.playSelect();
            recordLastAction("open_pause", true);
            return true;
        }
        return false;
    }

    /** 図鑑・称号のページ送り先カーソルを計算する（端でクランプ、循環なし。Issue #714）。 */
    static int computeEncyclopediaPageCursor(int currentCursor, int pageDelta, int listSize, int pageRows) {
        if (listSize <= 0) {
            return 0;
        }
        int step = Math.max(1, pageRows);
        int target = currentCursor + pageDelta * step;
        return Math.max(0, Math.min(listSize - 1, target));
    }

    private void moveEncyclopediaPage(int pageDelta) {
        int size = encyclopediaTab == 0
                ? Encyclopedia.activeEnemyKinds().length
                : encyclopedia.visibleTitles().size();
        int pageRows = MallOverlayRenderer.encyclopediaVisibleRowsForTab(encyclopediaTab);
        encyclopediaCursor = computeEncyclopediaPageCursor(encyclopediaCursor, pageDelta, size, pageRows);
    }

    private void moveEncyclopediaCursor(int delta) {
        int size = encyclopediaTab == 0
                ? Encyclopedia.activeEnemyKinds().length
                : encyclopedia.visibleTitles().size();
        if (size <= 0) {
            encyclopediaCursor = 0;
            return;
        }
        encyclopediaCursor = (encyclopediaCursor + delta + size) % size;
    }

    private void equipEncyclopediaTitle(int index) {
        List<Encyclopedia.Title> titles = encyclopedia.visibleTitles();
        if (index < 0 || index >= titles.size()) {
            return;
        }
        Encyclopedia.Title chosen = titles.get(index);
        if (encyclopedia.selectTitle(chosen)) {
            encyclopedia.saveToPreferences();
            if (titleScreen) {
                runTitle = chosen;
                playerHp = playerMaxHp();
            }
            sfx.playSelect();
            if (!titleScreen) {
                setMessage(chosen == Encyclopedia.Title.NONE
                        ? Localization.t("enc.title_cleared_msg")
                        : Localization.t("enc.title_equipped_msg", chosen.label()));
            }
            recordLastAction("encyclopedia_equip", true);
        } else {
            sfx.playCancel();
            if (!titleScreen) {
                setMessage(Localization.t("enc.title_locked_msg"));
            }
            recordLastAction("encyclopedia_equip", false);
        }
    }

    /** タイトル画面からゲームを開始する（ダンジョンの BGM に切り替わる）。 */
    private void startGame() {
        titleScreen = false;
        gameOver = false;
        gameOverElapsed = 0f;
        gameOverOverlayElapsed = 0f;
        gameOverOverlayShown = false;
        gameOverCause = GameOverCause.UNKNOWN;
        gameOverSourceName = "";
        gameOverDamage = 0;
        runRecord.resetRun();
        showEncyclopedia = false;
        showLog = false;
        showSkills = false;
        showSettings = false;
        showPauseMenu = false;
        pauseMenuIndex = MallOverlayRenderer.PAUSE_ROW_RESUME;
        pauseConfirmQuit = false;
        pauseConfirmIndex = MallOverlayRenderer.PAUSE_CONFIRM_NO;
        pauseNotice = null;
        runPlayTimeSeconds = 0f;
        hasSuspendSave = false;
        showNpcMenu = false;
        showInfoDeskMenu = false;
        infoDeskMenuIndex = 0;
        activeNpc = null;
        customShop.reset();
        inventoryDisplayOrder.clear();
        npcDialog.clearDone();
        runTitle = encyclopedia.selectedTitle();
        playerGold = runTitle.bonusStartGold;
        playerHp = playerMaxHp();
        dopamine = Math.min(DOPAMINE_MAX, DOPAMINE_INITIAL + runTitle.bonusStartDopamine);
        {
            boolean[] titlesBefore = captureTitleUnlockSnapshot();
            encyclopedia.titleStats().onRunStarted();
            encyclopedia.titleStats().onFloorEntered(floorNumber, dopamine);
            syncAndSaveTitleProgress(titlesBefore);
        }
        clearMessage();
        if (floor != null && floor.event == FloorEvent.SALE) {
            setImportantMessage(Localization.t("announce.event_sale", floorNumber));
        } else if (floor != null && floor.event == FloorEvent.BLACKOUT) {
            setImportantMessage(Localization.t("announce.event_blackout", floorNumber));
        }
        storyManager.triggerGameStart();
        updateMusic();
        showFloorBanner();
    }

    /** 言語を切り替え、フォントを作り直す（タイトル画面・スプライト確認画面の Y キー用）。 */
    private void toggleLanguage() {
        Localization.toggleLanguage();
        Fonts.reload();
        font = Fonts.font;
        hudFont = Fonts.hudFont;
    }

    /** スプライト確認デバッグモードを開く（デバッグメニューまたは F1 キーから）。 */
    private void openSpriteDebug() {
        spriteDebug = true;
        debugTime = 0f;
        debugActionIndex = 0;
    }

    /** デバッグモードで表示するキャラクター種別を移動する（端で折り返す）。 */
    private void moveDebugKind(int delta) {
        int count = debugEntryCount();
        debugKindIndex = (debugKindIndex + delta + count) % count;
        debugActionIndex = 0;
    }

    /** デバッグモードで表示するアクション種別を移動する（主人公のみ有効）。 */
    void moveDebugAction(int delta) {
        if (!debugIsHero()) {
            debugActionIndex = 0;
            return;
        }
        int count = HERO_DEBUG_ACTIONS.length;
        debugActionIndex = (debugActionIndex + delta + count) % count;
        debugTime = 0f;
    }

    /** 現在表示中のアクション名（歩行のときは null）。 */
    private String debugCurrentAction() {
        if (!debugIsHero()) {
            return null;
        }
        return HERO_DEBUG_ACTIONS[debugActionIndex];
    }

    /** 現在表示中の種別ラベル（歩行／飲む／食べる／罠）。 */
    private String debugActionLabel() {
        String action = debugCurrentAction();
        if (action == null) {
            return Localization.t("debug.walk");
        }
        return Localization.t("debug.action." + action);
    }

    /** デバッグモードの表示対象の数（主人公＋敵14種）。 */
    private int debugEntryCount() {
        return 1 + Enemy.Kind.values().length;
    }

    /** デバッグモードで主人公を表示しているかどうか。 */
    private boolean debugIsHero() {
        return debugKindIndex == 0;
    }

    /** デバッグモードで表示中の敵の種類（主人公のときは null）。 */
    private Enemy.Kind debugKind() {
        if (debugIsHero()) {
            return null;
        }
        return Enemy.Kind.values()[debugKindIndex - 1];
    }

    /** デバッグモードで表示中のキャラクター名（現在の言語）。 */
    private String debugName() {
        if (debugIsHero()) {
            return Localization.t("debug.hero");
        }
        return debugKind().label();
    }

    /** デバッグモードで表示中のキャラクターの歩行フレーム数。 */
    private int debugFrameCount() {
        if (debugIsHero()) {
            return sprites.heroFrameCount();
        }
        return sprites.enemyFrameCount(debugKind(), isBossKind(debugKind()));
    }

    /** スプライト確認画面の歩行基準高さ（通常／ボス）。
     * ゲーム内基準 TILE=102f を上回り、ボスとの相対比（1.4倍）もほぼ維持する（Issue #731）。 */
    static final float DEBUG_WALK_NORMAL_HEIGHT = 108f;
    static final float DEBUG_WALK_BOSS_HEIGHT = 148f;

    /** スプライト確認画面の歩行基準高さを返す。 */
    static float debugWalkHeight(boolean boss) {
        return boss ? DEBUG_WALK_BOSS_HEIGHT : DEBUG_WALK_NORMAL_HEIGHT;
    }

    /** デバッグモードで表示中のキャラクターの描画基準高さ（ボスは大きく）。 */
    private float debugBaseHeight() {
        return debugWalkHeight(!debugIsHero() && isBossKind(debugKind()));
    }

    /** ボスの種類かどうか（下層・中層・上層のボス全種）。 */
    private static boolean isBossKind(Enemy.Kind kind) {
        switch (kind) {
            case MANAGER:
            case GIANT_MASCOT:
            case ARCHANGEL:
            case PART_TIMER:
            case SHIFT_LEADER:
            case ELITE_EMPLOYEE:
            case ASSISTANT_MANAGER:
            case MAD_PART_TIMER:
            case MAD_SHIFT_LEADER:
            case MAD_ELITE_EMPLOYEE:
            case MAD_ASSISTANT_MANAGER:
            case MAD_MANAGER:
                return true;
            default:
                return false;
        }
    }

    /** デバッグモードで表示中のキャラクターの、向きと行に応じたスプライト名。
     * row は 0=停止、1=歩行、2=武器使用。歩行は frame で切り替える。
     * 主人公は停止・武器使用の行に静止フレーム（idle）を使い、歩行の行だけ
     * 歩行フレームを使う。 */
    /** デバッグモードで表示するスプライト名（歩行8方向または主人公アクション）。 */
    private String debugSpriteName(int dir, int frame) {
        if (debugIsHero()) {
            String action = debugCurrentAction();
            if (action != null) {
                return sprites.heroActionSpriteName(action, frame % 8);
            }
            return sprites.heroSpriteName(dir, frame % sprites.heroFrameCount(dir));
        }
        Enemy.Kind kind = debugKind();
        return sprites.enemySpriteName(kind, dir, frame, isBossKind(kind));
    }

    /** 数字キー（1〜9、0）に対応する持ち物の番号を返す。数字キーでなければ -1。 */
    private int numberKeyIndex(int keycode) {
        switch (keycode) {
            case Input.Keys.NUM_1: return 0;
            case Input.Keys.NUM_2: return 1;
            case Input.Keys.NUM_3: return 2;
            case Input.Keys.NUM_4: return 3;
            case Input.Keys.NUM_5: return 4;
            case Input.Keys.NUM_6: return 5;
            case Input.Keys.NUM_7: return 6;
            case Input.Keys.NUM_8: return 7;
            case Input.Keys.NUM_9: return 8;
            case Input.Keys.NUM_0: return 9;
            default: return -1;
        }
    }

    /** touchDown() のモーダル優先順位を表す判定レイヤー（keyDown()/render() と統一、Issue #352）。 */
    enum TouchModalLayer {
        PAUSE_MENU,
        SETTINGS,
        HELP,
        STORY,
        DEBUG,
        ENCYCLOPEDIA,
        TITLE,
        GAME_OVER,
        SKILLS,
        LOG,
        INFO_DESK_MENU,
        NPC_MENU,
        SHOP_MENU,
        STAIRS_CONFIRM,
        INVENTORY,
        QUICK_ACTION,
        DUNGEON
    }

    /**
     * touchDown() で最前面として入力を受け取るモーダル層を返す純粋判定ヘルパー（Issue #352 / #579）。
     * showSkills / showLog は story / debug / encyclopedia / title / gameOver より後ろのダンジョン内モーダル層に位置する。
     */
    static TouchModalLayer resolveTouchModalLayer(
            boolean showPauseMenu, boolean showSettings, boolean showHelp,
            boolean storyActive, boolean spriteDebug, boolean debugMenu,
            boolean showEncyclopedia, boolean titleScreen, boolean gameOver,
            boolean showSkills, boolean showLog,
            boolean showInfoDeskMenu, boolean showNpcMenu, boolean showShopMenu, boolean showStairsConfirm,
            boolean showInventory, boolean quickActionOpen) {
        if (showPauseMenu) {
            return TouchModalLayer.PAUSE_MENU;
        }
        if (showSettings) {
            return TouchModalLayer.SETTINGS;
        }
        if (showHelp) {
            return TouchModalLayer.HELP;
        }
        if (storyActive) {
            return TouchModalLayer.STORY;
        }
        if (spriteDebug || debugMenu) {
            return TouchModalLayer.DEBUG;
        }
        if (showEncyclopedia) {
            return TouchModalLayer.ENCYCLOPEDIA;
        }
        if (titleScreen) {
            return TouchModalLayer.TITLE;
        }
        if (gameOver) {
            return TouchModalLayer.GAME_OVER;
        }
        if (showSkills) {
            return TouchModalLayer.SKILLS;
        }
        if (showLog) {
            return TouchModalLayer.LOG;
        }
        if (showInfoDeskMenu) {
            return TouchModalLayer.INFO_DESK_MENU;
        }
        if (showNpcMenu) {
            return TouchModalLayer.NPC_MENU;
        }
        if (showShopMenu) {
            return TouchModalLayer.SHOP_MENU;
        }
        if (showStairsConfirm) {
            return TouchModalLayer.STAIRS_CONFIRM;
        }
        if (showInventory) {
            return TouchModalLayer.INVENTORY;
        }
        if (shouldBlockDungeonTouchForQuickAction(quickActionOpen)) {
            return TouchModalLayer.QUICK_ACTION;
        }
        return TouchModalLayer.DUNGEON;
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        // Startボタン専用ポーズ画面のタップ処理（Issue #326）。
        if (showPauseMenu) {
            Vector3 pv = new Vector3(screenX, screenY, 0);
            viewport.unproject(pv);
            float[] pg = overlayRenderer.pauseMenuGeometry();
            if (pv.x < pg[0] || pv.x > pg[0] + pg[2] || pv.y < pg[1] - pg[3] || pv.y > pg[1]) {
                closePauseMenu();
                sfx.playCancel();
                recordLastAction("close_pause", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            if (pauseConfirmQuit) {
                for (int i = 0; i < MallOverlayRenderer.PAUSE_CONFIRM_COUNT; i++) {
                    float baseline = MallOverlayRenderer.pauseConfirmRowBaseline(pg[1], pg[4], i);
                    float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, pg[4]);
                    if (pv.y >= ry && pv.y < ry + pg[4]) {
                        pauseConfirmIndex = i;
                        activatePauseConfirmChoice(i);
                        return true;
                    }
                }
            } else {
                for (int i = 0; i < MallOverlayRenderer.PAUSE_ROW_COUNT; i++) {
                    float baseline = MallOverlayRenderer.pauseRowBaseline(pg[1], pg[4], i);
                    float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, pg[4]);
                    if (pv.y >= ry && pv.y < ry + pg[4]) {
                        pauseMenuIndex = i;
                        activatePauseMenuRow(i);
                        return true;
                    }
                }
            }
            return true;
        }
        // Xメニュー上部タブバーのタップでタブを直接切り替える（Issue #177 / #326 / #352）。
        // ストーリー表示中／退場フェード中は上位のストーリー処理を優先する。
        if (!storyManager.isShowing()
                && (overlayRenderer == null || !overlayRenderer.isStoryExiting())
                && isStartMenuOpen()) {
            Vector3 tv = new Vector3(screenX, screenY, 0);
            viewport.unproject(tv);
            int tappedTab = overlayRenderer.hitTestStartMenuTab(tv.x, tv.y);
            if (tappedTab >= 0) {
                if (tappedTab != activeStartMenuTab()) {
                    openStartMenuTab(tappedTab);
                    sfx.playSelect();
                    recordLastAction("menu_tab", true);
                }
                return true;
            }
        }
        // 設定画面のタップ処理（枠外で閉じる、行タップで即切替。Issue #240）。
        if (showSettings) {
            Vector3 sv = new Vector3(screenX, screenY, 0);
            viewport.unproject(sv);
            float[] sg = overlayRenderer.settingsMenuGeometry();
            if (sv.x < sg[0] || sv.x > sg[0] + sg[2] || sv.y < sg[1] - sg[3] || sv.y > sg[1]) {
                showSettings = false;
                sfx.playCancel();
                recordLastAction("close_settings", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int i = 0; i < MallOverlayRenderer.SETTINGS_ROW_COUNT; i++) {
                float baseline = MallOverlayRenderer.settingsRowBaseline(sg[1], sg[4], i);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, sg[4]);
                if (sv.y >= ry && sv.y < ry + sg[4]) {
                    selectedSetting = i;
                    toggleSettingRow(i);
                    return true;
                }
            }
            return true;
        }
        // ヘルプ表示中のタップ処理（セクションバーで切替、枠外タップで閉じる。Issue #241）。
        if (showHelp) {
            Vector3 hv = new Vector3(screenX, screenY, 0);
            viewport.unproject(hv);
            boolean withTabs = isStartMenuOpen();
            int tappedSec = overlayRenderer.hitTestHelpSection(hv.x, hv.y, withTabs);
            if (tappedSec >= 0) {
                if (tappedSec != helpSection) {
                    helpSection = tappedSec;
                    sfx.playSelect();
                    recordLastAction("help_section", true);
                }
                return true;
            }
            float[] hg = overlayRenderer.helpPanelGeometry(withTabs);
            if (hv.x < hg[0] || hv.x > hg[0] + hg[2] || hv.y < hg[1] - hg[3] || hv.y > hg[1]) {
                showHelp = false;
                sfx.playCancel();
                recordLastAction("close_help", true);
                return true;
            }
            return true;
        }
        // ストーリー表示中は画面タップで1行送り／最終行で閉じる（Issue #169 / #238 / #323）。
        if (storyManager.isShowing()) {
            boolean wasBrowsing = storyManager.isBrowsing();
            boolean stillShowing = storyManager.advance();
            if (wasBrowsing) {
                if (stillShowing) {
                    debugStoryIndex = Math.max(0, storyManager.browseIndex());
                } else if (returnToDebugMenuAfterStoryBrowse) {
                    returnToDebugMenuAfterStoryBrowse = false;
                    debugMenu = true;
                }
                sfx.playSelect();
                recordLastAction(stillShowing ? "advance_story_browse" : "close_story_browse", true);
            } else {
                sfx.playSelect();
                recordLastAction(stillShowing ? "advance_story" : "close_story", true);
            }
            return true;
        }
        // 会話モード終了のフェードアウト中はタップ入力を受け付けない（貫通防止）
        if (overlayRenderer != null && overlayRenderer.isStoryExiting()) {
            return true;
        }
        // デバッグメニュー／スプライト確認画面の表示中は、背後（タイトル画面／
        // ゲームオーバー画面／マップ移動など）へタップ入力が貫通しないように消費する（Issue #75）。
        if (spriteDebug || debugMenu) {
            return true;
        }
        // 図鑑・称号オーバーレイのタップ処理（タイトル・ダンジョン共通、Issue #150）。
        if (showEncyclopedia) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            float[] g = overlayRenderer.encyclopediaGeometry();
            float x0 = g[0];
            float y0 = g[1];
            float panelW = g[2];
            float panelH = g[3];
            float lineH = g[4];
            if (v.x < x0 || v.x > x0 + panelW || v.y < y0 - panelH || v.y > y0) {
                showEncyclopedia = false;
                sfx.playCancel();
                recordLastAction("close_encyclopedia", true);
                return true;
            }
            // ヘッダ行タップでタブ切替（タイトル画面のみ。Start/Xメニュー経由時はL1/R1に一本化。Issue #227 / #714）
            if (v.y >= y0 - 58f) {
                if (titleScreen) {
                    int hitTab = MallOverlayRenderer.encyclopediaTabAtX(x0, v.x);
                    int nextTab = hitTab >= 0 ? hitTab : (1 - encyclopediaTab);
                    if (nextTab != encyclopediaTab) {
                        encyclopediaTab = nextTab;
                        encyclopediaCursor = 0;
                        sfx.playSelect();
                        recordLastAction("encyclopedia_tab", true);
                    }
                }
                return true;
            }
            int listSize = encyclopediaTab == 0
                    ? Encyclopedia.activeEnemyKinds().length
                    : encyclopedia.visibleTitles().size();
            int maxRows = MallOverlayRenderer.encyclopediaVisibleRowsForTab(encyclopediaTab);
            int windowStart = 0;
            if (listSize > maxRows) {
                int clamped = Math.max(0, Math.min(encyclopediaCursor, listSize - 1));
                windowStart = Math.max(0, Math.min(
                        clamped - maxRows / 2,
                        listSize - maxRows));
            }
            if (!MallOverlayRenderer.isInEncyclopediaListColumn(x0, panelW, encyclopediaTab, v.x)) {
                return true;
            }
            int visibleCount = Math.min(maxRows, Math.max(0, listSize - windowStart));
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int r = 0; r < visibleCount; r++) {
                float baseline = MallOverlayRenderer.encyclopediaRowBaselineForTab(
                        y0, lineH, encyclopediaTab, r);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, lineH);
                if (v.y >= ry && v.y < ry + lineH) {
                    int idx = windowStart + r;
                    if (encyclopediaTab == 1 && idx == encyclopediaCursor) {
                        equipEncyclopediaTitle(idx);
                    } else {
                        encyclopediaCursor = idx;
                        sfx.playSelect();
                        recordLastAction("encyclopedia_select", true);
                    }
                    return true;
                }
            }
            return true;
        }
        // タイトル画面：メニュー4項目（ゲーム開始／図鑑・称号／操作説明／言語切り替え）の
        // 該当行タップで選択・実行する（Issue #30・Issue #150）。
        if (titleScreen) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            float[] g = titleMenuGeometry();
            float panelX = g[0];
            float panelY = g[1];
            float panelW = g[2];
            float panelH = g[3];
            float rowStep = g[4];
            if (v.x >= panelX && v.x <= panelX + panelW
                    && v.y >= panelY && v.y <= panelY + panelH) {
                for (int i = 0; i < TITLE_MENU_COUNT; i++) {
                    float rowTop = panelY + panelH - 18f - i * rowStep;
                    if (v.y >= rowTop - rowStep && v.y < rowTop) {
                        titleMenuIndex = i;
                        if (i == 0) {
                            startGame();
                        } else if (i == 1) {
                            openEncyclopedia();
                        } else if (i == 2) {
                            showHelp = true;
                        } else {
                            toggleLanguage();
                        }
                        sfx.playSelect();
                        recordLastAction("menu_confirm", true);
                        return true;
                    }
                }
            }
            return true;
        }
        // ゲームオーバー画面：タップでタイトル画面へ戻る（Issue #289 / #710）。
        if (gameOver) {
            if (!gameOverOverlayShown) {
                if (gameOverElapsed >= GAME_OVER_INPUT_LOCK_SECONDS) {
                    gameOverOverlayShown = true;
                    gameOverOverlayElapsed = 0f;
                    sfx.playSelect();
                }
                return true;
            }
            returnToTitle();
            sfx.playSelect();
            recordLastAction("return_to_title", true);
            return true;
        }
        // スキル画面のタップ処理（枠外で閉じる、1回目選択・2回目発動。Issue #330）。
        if (showSkills) {
            Vector3 skv = new Vector3(screenX, screenY, 0);
            viewport.unproject(skv);
            float[] skg = overlayRenderer.skillsMenuGeometry();
            if (skv.x < skg[0] || skv.x > skg[0] + skg[2] || skv.y < skg[1] - skg[3] || skv.y > skg[1]) {
                showSkills = false;
                sfx.playCancel();
                recordLastAction("close_skills", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int i = 0; i < QuickActionSelector.DP_SKILL_COUNT; i++) {
                float baseline = MallOverlayRenderer.skillsRowBaseline(skg[1], skg[4], i);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, skg[4] - 4f);
                if (skv.y >= ry && skv.y < ry + skg[4] - 4f) {
                    if (i == selectedSkill) {
                        if (QuickActionSelector.isDpSkillUsable(
                                selectedSkill, dopamine, hasHitAndAwayTarget(), hasTackleTarget())) {
                            showSkills = false;
                            recordLastAction("use_dp_skill", executeDpSkill(selectedSkill));
                        } else {
                            sfx.playCancel();
                            recordLastAction("use_dp_skill", false);
                        }
                    } else {
                        selectedSkill = i;
                        sfx.playSelect();
                        recordLastAction("select_dp_skill", true);
                    }
                    return true;
                }
            }
            return true;
        }
        // ログ履歴画面のタップ処理（枠外で閉じる、上半分/下半分タップでスクロール。Issue #177）。
        if (showLog) {
            Vector3 lv = new Vector3(screenX, screenY, 0);
            viewport.unproject(lv);
            float[] lg = overlayRenderer.logHistoryGeometry();
            if (lv.x < lg[0] || lv.x > lg[0] + lg[2] || lv.y < lg[1] - lg[3] || lv.y > lg[1]) {
                showLog = false;
                sfx.playCancel();
                recordLastAction("close_log", true);
                return true;
            }
            float midY = lg[1] - lg[3] / 2f;
            int delta = lv.y >= midY ? -3 : 3;
            int next = MessageLog.clampScrollTop(logScrollTop + delta,
                    messageLog.size(), MallOverlayRenderer.LOG_VISIBLE_ROWS);
            if (next != logScrollTop) {
                logScrollTop = next;
                sfx.playSelect();
                recordLastAction(delta < 0 ? "log_up" : "log_down", true);
            }
            return true;
        }
        if (showInfoDeskMenu) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            float[] g = overlayRenderer.infoDeskMenuGeometry();
            if (v.x < g[0] || v.x > g[0] + g[2] || v.y < g[1] - g[3] || v.y > g[1]) {
                showInfoDeskMenu = false;
                npcDialog.triggerReceptionistDone(NpcDialog.Stage.RECEPTION_CLOSE);
                sfx.playCancel();
                recordLastAction("close_info_desk", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            float lineH = g[4];
            for (int i = 0; i < INFO_DESK_MENU_COUNT; i++) {
                float rowY = MallOverlayRenderer.infoDeskMenuRowBaseline(g[1], lineH, i);
                float rowBottom = MallOverlayRenderer.selectionRowBottomY(rowY, capH, lineH);
                if (v.y >= rowBottom && v.y <= rowBottom + lineH) {
                    infoDeskMenuIndex = i;
                    recordLastAction("info_desk_confirm", confirmInfoDeskMenu());
                    return true;
                }
            }
            return true;
        }
        if (showNpcMenu) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            if (activeNpc != null && activeNpc.returning) {
                float[] g = overlayRenderer.customShopPanelGeometry();
                if (v.x < g[0] || v.x > g[0] + g[2] || v.y < g[1] - g[3] || v.y > g[1]) {
                    showNpcMenu = false;
                    activeNpc = null;
                    sfx.playCancel();
                    recordLastAction("close_npc", true);
                    return true;
                }
                MallOverlayRenderer.customSingleButtonBounds(g[0], g[1], g[2], g[3], customTouchBtnGeom);
                if (MallOverlayRenderer.isPointInRect(v.x, v.y,
                        customTouchBtnGeom[0], customTouchBtnGeom[1],
                        customTouchBtnGeom[2], customTouchBtnGeom[3])) {
                    recordLastAction("npc_claim", confirmNpcClaim());
                }
                return true;
            }
            if (isCustomShopOpen()) {
                return handleCustomShopTouch(v.x, v.y);
            }
            java.util.List<Item> npcItems = npcMenuItems();
            float[] g = overlayRenderer.customShopPanelGeometry();
            if (v.x < g[0] || v.x > g[0] + g[2] || v.y < g[1] - g[3] || v.y > g[1]) {
                backOrCloseNpcMenu();
                recordLastAction("close_npc", true);
                return true;
            }
            int start = MallOverlayRenderer.customShopWindowStart(
                    selectedNpcItem, npcItems.size(), MallOverlayRenderer.RESELLER_DEPOSIT_VISIBLE_ROWS);
            int end = Math.min(npcItems.size(), start + MallOverlayRenderer.RESELLER_DEPOSIT_VISIBLE_ROWS);
            for (int i = start; i < end; i++) {
                int visIdx = i - start;
                float ry = MallOverlayRenderer.resellerDepositRowY(g[1], visIdx);
                if (v.y >= ry && v.y < ry + MallOverlayRenderer.RESELLER_LIST_ROW_H) {
                    if (i == selectedNpcItem) {
                        recordLastAction("npc_deposit", confirmNpcDeposit(selectedNpcItem));
                    } else {
                        selectedNpcItem = i;
                        sfx.playSelect();
                        recordLastAction("npc_select", true);
                    }
                    return true;
                }
            }
            return true;
        }
        if (showShopMenu) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            java.util.List<ShopMenu.Entry> entries = ShopMenu.entriesFor(activeShopKind);
            float[] g = overlayRenderer.shopMenuGeometry(entries.size());
            float x0 = g[0];
            float y0 = g[1];
            float panelW = g[2];
            float panelH = g[3];
            float lineH = g[4];
            if (v.x < x0 || v.x > x0 + panelW
                    || v.y < y0 - panelH || v.y > y0) {
                showShopMenu = false;
                sfx.playCancel();
                recordLastAction("close_shop", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int i = 0; i < entries.size(); i++) {
                float baseline = MallOverlayRenderer.shopMenuRowBaseline(y0, lineH, i);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, lineH);
                if (v.y >= ry && v.y < ry + lineH) {
                    if (i == selectedShopItem) {
                        recordLastAction("shop_buy", buyShopItem(selectedShopItem));
                    } else {
                        selectedShopItem = i;
                        sfx.playSelect();
                        recordLastAction("shop_select", true);
                    }
                    return true;
                }
            }
            return true;
        }
        if (showStairsConfirm) {
            // 階段確認中はタップで選択・キャンセルできる（Issue #21）。
            // 「はい」「いいえ」の行タップで決定、パネル外タップでキャンセル。
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            float[] g = stairsConfirmGeometry();
            float x0 = g[0];
            float topY = g[1];
            float panelW = g[2];
            float panelH = g[3];
            float lineH = g[4];
            if (v.x < x0 || v.x > x0 + panelW
                    || v.y < topY - panelH || v.y > topY) {
                showStairsConfirm = false;
                sfx.playCancel();
                recordLastAction("stairs_confirm_cancel", true);
                return true;
            }
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int i = 0; i < 2; i++) {
                float baseline = MallOverlayRenderer.stairsConfirmRowBaseline(topY, lineH, i);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, lineH);
                if (v.y >= ry && v.y < ry + lineH) {
                    stairsConfirmIndex = i;
                    if (i == 0) {
                        recordLastAction("stairs_confirm_yes", true);
                        ascendStairs();
                    } else {
                        showStairsConfirm = false;
                        sfx.playCancel();
                        recordLastAction("stairs_confirm_no", true);
                    }
                    return true;
                }
            }
            return true;
        }
        // 持ち物画面：パネル外タップで閉じる。項目行は1回目タップで選択、
        // 選択中の行を2回目タップで使用／装備する（Issue #30）。
        if (showInventory) {
            Vector3 v = new Vector3(screenX, screenY, 0);
            viewport.unproject(v);
            float[] g = inventoryGeometry();
            float x0 = g[0];
            float y0 = g[1];
            float panelW = g[2];
            float panelH = g[3];
            float lineH = g[4];
            int columns = (int) g[5];
            int itemRows = (int) g[6];
            float colW = g[7];
            if (showInventoryStatus) {
                showInventoryStatus = false;
                sfx.playCancel();
                recordLastAction("close_inventory_status", true);
                return true;
            }
            if (v.x < x0 || v.x > x0 + panelW
                    || v.y < y0 - panelH || v.y > y0) {
                showInventory = false;
                showInventoryStatus = false;
                sfx.playCancel();
                recordLastAction("close_inventory", true);
                return true;
            }
            float[] sb = overlayRenderer.inventoryStatusButtonBounds(
                    inventoryMenuItems().size(), playerHp, playerMaxHp());
            if (v.x >= sb[0] && v.x <= sb[0] + sb[2]
                    && v.y >= sb[1] && v.y <= sb[1] + sb[3]) {
                showInventoryStatus = true;
                sfx.playSelect();
                recordLastAction("open_inventory_status", true);
                return true;
            }
            List<Item> displayItems = inventoryMenuItems();
            float capH = hudFont != null ? hudFont.getCapHeight() : 18f;
            for (int i = 0; i < displayItems.size(); i++) {
                int col = columns == 2 && i >= itemRows ? 1 : 0;
                int row = col == 1 ? i - itemRows : i;
                float rx = x0 + 12f + col * colW;
                float baseline = MallOverlayRenderer.inventoryRowBaseline(y0, lineH, row);
                float ry = MallOverlayRenderer.selectionRowBottomY(baseline, capH, lineH);
                if (v.x >= rx && v.x < rx + colW - 8
                        && v.y >= ry && v.y < ry + lineH) {
                    if (i == selectedItem) {
                        recordLastAction("use_item", activateInventoryMenuItem(selectedItem));
                        clampSelectedItem();
                    } else {
                        selectedItem = i;
                        sfx.playSelect();
                        recordLastAction("select_item", true);
                    }
                    return true;
                }
            }
            return true;
        }
        // クイックアクション展開中は画面タップが背後のダンジョン移動・施設起動へ貫通しないように消費する（Issue #348）。
        if (shouldBlockDungeonTouchForQuickAction(quickActionSelector.isOpen())) {
            return true;
        }
        // タップした方向へ1マス進む（斜めは横方向を優先）
        Vector3 v = new Vector3(screenX, screenY, 0);
        viewport.unproject(v);
        float[] tile = screenToTile(v.x, v.y);
        int tx = (int) Math.floor(tile[0] + 0.5f);
        int ty = (int) Math.floor(tile[1] + 0.5f);
        if (!floor.inBounds(tx, ty)) {
            return true;
        }
        int dx = Integer.compare(tx, playerX);
        int dy = Integer.compare(ty, playerY);
        if (dx != 0 && dy != 0) {
            dy = 0;
        }
        if (dx == 0 && dy == 0) {
            // 自分のマスをタップしたら、階段の上では確認ダイアログ、正面の預かりNPCや自販機／フードコートではメニューを開く。
            if (onStairsTile()) {
                recordLastAction("stairs_confirm_open", openStairsConfirm());
            } else if (openNpcMenuInFront()) {
                recordLastAction("npc_open", true);
            } else if (openShopMenu()) {
                recordLastAction("shop_open", true);
            } else {
                recordLastAction("stairs_confirm_open", false);
            }
            return true;
        }
        recordLastAction("move:" + dirName(dx, dy), requestMove(dx, dy));
        return true;
    }

    @Override
    public boolean keyUp(int keycode) {
        heldKeys.remove(Integer.valueOf(keycode));
        if (pendingCardinalActive && isDirectionKey(keycode)) {
            if (isGameplayInputBlocked()
                    || isBHeld() || isYHeld() || isLHeld() || quickActionSelector.isOpen()
                    || isR1Held()) {
                clearPendingCardinalMove();
            } else {
                int[] dir = heldDirection();
                if (dir == null) {
                    int commitDx = pendingCardinalDx;
                    int commitDy = pendingCardinalDy;
                    clearPendingCardinalMove();
                    if (commitDx != 0 || commitDy != 0) {
                        requestMove(commitDx, commitDy);
                    }
                } else if (dir[0] != 0 && dir[1] != 0) {
                    clearPendingCardinalMove();
                    boolean bossDoorWarnedBefore = bossDoorWarned;
                    requestMove(dir[0], dir[1]);
                    seedHoldMoveAfterGrace(dir[0], dir[1], 0f, !bossDoorWarnedBefore && bossDoorWarned);
                } else {
                    pendingCardinalDx = dir[0];
                    pendingCardinalDy = dir[1];
                }
            }
        }
        if (isDashKey(keycode)) {
            dashDoneDx = 0;
            dashDoneDy = 0;
        }
        if (quickActionSelector.isOpen()
                && (keycode == Input.Keys.BUTTON_L1 || keycode == Input.Keys.Y)
                && !isLHeld()) {
            quickActionSelector.cancel();
            sfx.playCancel();
        }
        quickActionSelector.updateReleaseLock(isLHeld(), isAHeld());
        return false;
    }

    @Override
    public boolean keyTyped(char character) {
        return false;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchCancelled(int screenX, int screenY, int pointer, int button) {
        return false;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        return false;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return false;
    }

    /** マウスホイール縦回転量からスクロール方向（+1: 下 / -1: 上 / 0: なし）を返す（Issue #233）。 */
    static int wheelScrollDirection(float amountY) {
        if (amountY > 0f) {
            return 1;
        }
        if (amountY < 0f) {
            return -1;
        }
        return 0;
    }

    /** マウスホイール操作向けにインデックスを [0, size - 1] の範囲へクランプ移動する（ループしない、Issue #233）。 */
    static int clampScrollIndex(int current, int delta, int size) {
        if (size <= 0) {
            return 0;
        }
        int next = current + delta;
        if (next < 0) {
            return 0;
        }
        if (next >= size) {
            return size - 1;
        }
        return next;
    }

    /** クイックアクション展開中にダンジョンタップ移動・施設起動への貫通を遮断すべきか（Issue #348）。 */
    static boolean shouldBlockDungeonTouchForQuickAction(boolean quickActionOpen) {
        return quickActionOpen;
    }

    /** Fキー方向転換予約の直後に押した方向キーで向き変更を実行してよいか（Issue #348）。 */
    static boolean canConsumeFaceReserveDirection(
            boolean isDirectionKey, boolean gameplayInputBlocked, boolean quickActionOpen) {
        return isDirectionKey && !gameplayInputBlocked && !quickActionOpen;
    }

    /** マウスホイール入力の振り分け先モーダル（Issue #348）。 */
    enum WheelScrollTarget {
        NONE,
        ENCYCLOPEDIA,
        LOG,
        NPC_MENU
    }

    /** マウスホイール入力を受け取るべき最前面モーダルを判定する（Issue #348）。 */
    static WheelScrollTarget resolveWheelScrollTarget(
            boolean showPauseMenu,
            boolean showSettings,
            boolean showHelp,
            boolean storyActiveOrExiting,
            boolean spriteDebug,
            boolean debugMenu,
            boolean showEncyclopedia,
            boolean titleScreen,
            boolean gameOver,
            boolean showSkills,
            boolean showLog,
            boolean showInventory,
            boolean showNpcMenu,
            boolean showShopMenu,
            boolean showInfoDeskMenu,
            boolean showStairsConfirm,
            boolean quickActionOpen) {
        if (showPauseMenu || showSettings || showHelp
                || storyActiveOrExiting || spriteDebug || debugMenu || quickActionOpen) {
            return WheelScrollTarget.NONE;
        }
        if (showEncyclopedia) {
            return WheelScrollTarget.ENCYCLOPEDIA;
        }
        if (titleScreen || gameOver || showSkills) {
            return WheelScrollTarget.NONE;
        }
        if (showLog) {
            return WheelScrollTarget.LOG;
        }
        if (showInventory) {
            return WheelScrollTarget.NONE;
        }
        if (showNpcMenu) {
            return WheelScrollTarget.NPC_MENU;
        }
        if (showShopMenu || showInfoDeskMenu || showStairsConfirm) {
            return WheelScrollTarget.NONE;
        }
        return WheelScrollTarget.NONE;
    }

    /** 預かりNPCの完了ダイアログバーを他モーダルと重ならずに描画してよいか判定する（Issue #613）。 */
    static boolean shouldDrawNpcDoneDialogBar(
            boolean doneShowing,
            boolean showPauseMenu,
            boolean showShopMenu,
            boolean showInfoDeskMenu,
            boolean showEncyclopedia,
            boolean showSettings,
            boolean showInventory,
            boolean showSkills,
            boolean showHelp,
            boolean showLog,
            boolean showStairsConfirm) {
        return doneShowing
                && !showPauseMenu && !showShopMenu && !showInfoDeskMenu
                && !showEncyclopedia && !showSettings
                && !showInventory && !showSkills && !showHelp && !showLog && !showStairsConfirm;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        int dir = wheelScrollDirection(amountY);
        if (dir == 0) {
            return false;
        }
        WheelScrollTarget target = resolveWheelScrollTarget(
                showPauseMenu, showSettings, showHelp,
                storyManager.isShowing()
                        || (overlayRenderer != null && overlayRenderer.isStoryExiting()),
                spriteDebug, debugMenu, showEncyclopedia,
                titleScreen, gameOver, showSkills, showLog,
                showInventory, showNpcMenu, showShopMenu, showInfoDeskMenu, showStairsConfirm,
                quickActionSelector.isOpen());
        if (target == WheelScrollTarget.LOG) {
            int delta = dir * 3;
            int next = MessageLog.clampScrollTop(logScrollTop + delta,
                    messageLog.size(), MallOverlayRenderer.LOG_VISIBLE_ROWS);
            if (next != logScrollTop) {
                logScrollTop = next;
                sfx.playSelect();
                recordLastAction(dir < 0 ? "log_up" : "log_down", true);
            }
            return true;
        }
        if (target == WheelScrollTarget.ENCYCLOPEDIA) {
            int size = encyclopediaTab == 0
                    ? Encyclopedia.activeEnemyKinds().length
                    : encyclopedia.visibleTitles().size();
            int next = clampScrollIndex(encyclopediaCursor, dir, size);
            if (next != encyclopediaCursor) {
                encyclopediaCursor = next;
                sfx.playSelect();
                recordLastAction(dir < 0 ? "encyclopedia_up" : "encyclopedia_down", true);
            }
            return true;
        }
        if (target == WheelScrollTarget.NPC_MENU) {
            if (activeNpc != null && activeNpc.returning) {
                return true;
            }
            if (isCustomShopOpen()) {
                boolean moved = moveNpcSelection(dir);
                if (moved) {
                    sfx.playSelect();
                    recordLastAction(dir < 0 ? "npc_up" : "npc_down", true);
                }
                return true;
            }
            int next = clampScrollIndex(selectedNpcItem, dir, npcMenuItems().size());
            if (next != selectedNpcItem) {
                selectedNpcItem = next;
                sfx.playSelect();
                recordLastAction(dir < 0 ? "npc_up" : "npc_down", true);
            }
            return true;
        }
        return false;
    }

    @Override
    public void render(float delta) {
        updateFps(delta);
        Gdx.gl.glClearColor(0.02f, 0.02f, 0.03f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        viewport.apply();
        followCamera();

        // デバッグメニュー数値行の左右長押し・加速増減（タイトル・ゲームオーバー経由でも動作、Issue #772）。
        if (debugMenu) {
            updateDebugMenuHold(delta);
        } else if (debugHoldDir != 0 || debugHoldRepeating || debugHoldTimer != 0f) {
            resetDebugMenuHold();
        }

        // ゲーム状態のスナップショットを Web 版に公開する（読み取り専用）。
        // 状態変化時は即時公開し、静止中は FPS 指標更新のため一定間隔で間引く（Issue #88）。
        publishStateSnapshot(delta);

        // スプライト確認デバッグモード：ダンジョンは描かず、確認画面だけ表示する。
        if (spriteDebug) {
            drawSpriteDebug(delta);
            drawSpriteDebugOverlays(delta);
            return;
        }

        // タイトル画面：ダンジョンは描かず、タイトルだけ表示する。
        if (titleScreen) {
            drawTitle();
            drawTitleOverlays(delta);
            return;
        }

        // ゲームオーバー画面：致命傷直後は一拍だけ盤面・被ダメージ演出・メッセージを残し、
        // その後は完全ブラックアウトして死因と戦績を表示する（Issue #289 / #710）。
        if (gameOver) {
            if (!gameOverOverlayShown) {
                gameOverElapsed += delta;
                if (gameOverElapsed >= GAME_OVER_HOLD_SECONDS) {
                    gameOverOverlayShown = true;
                    gameOverOverlayElapsed = 0f;
                }
            }
            if (gameOverOverlayShown) {
                gameOverOverlayElapsed += delta;
                Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
                drawGameOver();
                drawGameOverOverlays(delta);
                return;
            }
        }

        // プレイ時間を計測する（ポーズ・デバッグ中は停止、タブ切替等の異常deltaは除外。Issue #326）。
        if (!showPauseMenu && !debugMenu && !storyManager.isBrowsing() && delta > 0f && delta <= 0.5f) {
            runPlayTimeSeconds += delta;
        }
        // 演出のタイマーを進める（戦闘ヒットストップは視覚演出のみに適用し入力を止めない、Issue #450）。
        float visualDelta = combatEffects.update(delta);
        if (flashTimer > 0) {
            flashTimer -= delta;
        }
        if (attackFlashTimer > 0) {
            attackFlashTimer -= visualDelta;
        }
        if (defeatMoveGuardTimer > 0) {
            defeatMoveGuardTimer -= delta;
        }
        notificationBanner.update(delta);
        updateParticles(delta);
        mineExplosions.update(delta);
        updatePickupEffects(delta);
        updateCartPushAnims(delta);
        updateThrowAnims(delta);
        // 入力を先に処理してから補間を進める。逆順だと、そのフレームで
        // 出した一歩が次のフレームまで描画に現れず、1マスごとに
        // 1フレーム止まって見える（2026-12-13指摘）。
        updateBufferedMove(delta);
        updateHeldInput(delta);
        updateAnimation(delta, visualDelta);
        updateFog(delta);
        // カメラは描画位置（playerRx/playerRy）の更新後に合わせる。
        // render冒頭のfollowCameraだけだと1フレーム前の位置にカメラが残り、
        // 移動開始・停止時に主人公だけが画面上でがくっとずれて見える
        // （2026-12-13、にゅーいちの指摘）。
        followCamera();

        // 3/4見下ろし描画（2026-11-28）：床を全部先に描き、壁・家具・小物・
        // アイテム・敵・プレイヤーを足元の前後位置で奥から手前に描く。
        // 行単位のペインター法はやめ、1つのリストに集めて足元Yでソートする。
        float bob = playerBob();
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // (a) 床パス：壁タイルの下には床を描かない（現行通り）。
        // 画面外のタイルは描かない（カリング）。画面は約20x13タイルで、
        // フロア全体（約30x30）を毎フレーム描くのは無駄が多い。
        // （高速化、2026-11-30、にゅーいちの指摘：表示改善後にカクカクになった）
        int x0 = Math.max(0, (int) ((camera.position.x - VIEW_W / 2f) / TILE) - 2);
        int x1 = Math.min(floor.w - 1, (int) ((camera.position.x + VIEW_W / 2f) / TILE) + 2);
        int y0 = Math.max(0, (int) ((-camera.position.y - VIEW_H / 2f) / TILE) - 2);
        int y1 = Math.min(floor.h - 1, (int) ((-camera.position.y + VIEW_H / 2f) / TILE) + 2);
        // 床本体パスをテクスチャ種別ごとに2パス分離する（Issue #573 / #454 / #312）。
        // パス1: 通常床（tilesAtlas）。店内床が視界内にあればフラグを立て、
        // パス2: 店内床（shopInteriorFloorAtlas）をまとめて描画する（最大2フラッシュ）。
        drawFloorBasePasses(x0, x1, y0, y1);
        // 滑る床の光沢オーバーレイ（床本体パスと分けて描画順を保つ）。
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                drawFloorSlipperyOverlay(x, y, floorVariant(x, y));
            }
        }
        // (a1.5) 床ギミックパス：床本体と分離し、テクスチャ往復をなくす（Issue #84）。
        drawFloorGimmicks(x0, x1, y0, y1);
        drawSwitchFloorLabels(x0, x1, y0, y1);
        // (a2) 床の影パス：壁際の影だけをまとめて描く。床パスと分けることで、
        // 床テクスチャと影アトラスの往復（バッチのフラッシュ）がなくなる。
        // 影は1枚のアトラスなので、このパス全体でテクスチャ切替は起きない。
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                drawFloorWallShadow(x, y);
            }
        }
        // (a3) 出入口の目印と壁／床の境界ライン（Issue #148 / #312）。
        // 同一の SpriteBatch パス内で描画し、ShapeRenderer へのシェーダー・ブレンド切替をなくす。
        drawFloorVisualGuides(x0, x1, y0, y1);
        // (b) オブジェクトパス：カメラ表示範囲内のみ集めてソートして描く（Issue #85）。
        collectRenderables(x0, x1, y0, y1);
        sortRenderables();
        // (a4) キャラ足元影パス：敵・NPC・主人公の足元影を sprites.shadow 1回のバッチでまとめて描く（Issue #354）。
        drawRenderableShadows();
        drawRenderables(bob);
        // (b2) 店舗の袖看板上層オーバーレイパス（Issue #481）：
        // 入口脇の壁から入口開口の上部へ横突出させ、壁・キャラより後に描く。
        drawProjectingShopSigns();
        drawPickupEffects();
        // 斬撃エフェクト（白い弧）とヒット時の星（攻撃したタイルに描く）。
        // 直前のオブジェクトパスと同一のワールド座標 SpriteBatch に統合し、不要なフラッシュを省く（Issue #219）。
        if (slashTimer > 0 || attackFlashTimer > 0) {
            if (slashTimer > 0) {
                float alpha = slashTimer / SLASH_TIME;
                batch.setColor(1f, 1f, 1f, alpha);
                float sx = tileX(slashX);
                float sy = tileY(slashY);
                batch.draw(sprites.slash, sx - TILE / 2f, sy - TILE / 2f, TILE, TILE);
            }
            if (attackFlashTimer > 0) {
                float alpha = attackFlashTimer / 0.2f;
                batch.setColor(1f, 1f, 1f, alpha);
                float fx = tileX(attackFlashX);
                float fy = tileY(attackFlashY);
                batch.draw(sprites.hitstar, fx - TILE * 0.375f, fy - TILE * 0.375f,
                        TILE * 0.75f, TILE * 0.75f);
            }
            batch.setColor(1f, 1f, 1f, 1f);
        }
        drawCartImpactBatchEffects();
        drawThrowAnimBatchEffects();
        combatEffects.render(batch, sprites.whitePixel, TILE);
        batch.end();

        // 階層別の雰囲気オーバーレイ＋パーティクル（空フレームは ShapeRenderer パス自体をスキップ、Issue #432）
        drawWorldShapePass();
        float pcx = tileX(playerRx);
        float pcy = tileY(playerRy) + bob;

        // 霧テクスチャパーティクル・敵状態異常ラベル・NPCラベルを同一ワールド座標バッチへ統合（Issue #216）。
        drawWorldOverlaySpritesAndLabels();
        // 停電フロア用の暗転マスク（HUD・ミニマップより下に描画し、点滅は入れない。Issue #266）。
        drawBlackoutOverlay(pcx, pcy);
        boolean showPlayOverlays = !showPauseMenu && !showInventory && !showSkills && !showLog && !showStairsConfirm
                && !showShopMenu && !showNpcMenu && !showInfoDeskMenu && !showEncyclopedia
                && !storyManager.isShowing() && !gameOver && !showHelp && !showSettings;
        drawHud(showPlayOverlays);
        if (minimapMode != 0) {
            drawMinimap();
        }
        if (showPlayOverlays && quickActionSelector.isOpen()) {
            overlayRenderer.drawCenterBanner(notificationBanner);
            overlayRenderer.drawStatusMessageBox(notificationBanner);
            overlayRenderer.drawQuickActionSelector(
                    quickActionSelector, inventory, equippedWeapon, dopamine,
                    hasAdjacentAttackTarget(), hasHitAndAwayTarget(), hasTackleTarget(), delta);
        } else {
            if (showPlayOverlays) {
                overlayRenderer.drawCenterBanner(notificationBanner);
                overlayRenderer.drawStatusMessageBox(notificationBanner);
            }
            overlayRenderer.resetQuickActionAnimState();
        }
        if (showInventory) {
            drawInventory();
        }
        if (showSkills) {
            overlayRenderer.drawSkillsMenu(selectedSkill, dopamine,
                    hasHitAndAwayTarget(), hasTackleTarget());
        }
        if (showLog) {
            overlayRenderer.drawLogHistory(messageLog, logScrollTop);
        }
        if (showStairsConfirm) {
            drawStairsConfirm();
        }
        if (showShopMenu) {
            overlayRenderer.drawShopMenu(activeShopKind, ShopMenu.entriesFor(activeShopKind),
                    selectedShopItem, floor != null ? floor.event : FloorEvent.NONE,
                    playerGold, inventory.size());
        }
        npcDialog.update(delta);
        if (storyManager.isShowing() || gameOver || titleScreen) {
            npcDialog.clearDone();
        }
        if (showInfoDeskMenu) {
            overlayRenderer.drawReceptionistDialogBar(
                    NpcDialog.Stage.RECEPTION_ENTRY, sprites, true, 1f);
            overlayRenderer.drawInfoDeskMenu(infoDeskMenuIndex, infoDeskNpc.isBroadcastUsed());
        }
        if (showNpcMenu && activeNpc != null) {
            NpcDialog.Stage dialogStage = activeNpc.kind == DepositNpc.NpcKind.BLACKSMITH
                    ? NpcDialog.resolveCustomShopStage(customShop.screen(), customShop.lastDoneStage())
                    : NpcDialog.resolveMenuStage(activeNpc.kind, activeNpc.returning, 0, false);
            overlayRenderer.drawNpcDialogBar(activeNpc.kind, dialogStage, null, sprites, true, 1f);
            FloorEvent ev = floor != null ? floor.event : FloorEvent.NONE;
            if (activeNpc.kind == DepositNpc.NpcKind.BLACKSMITH) {
                overlayRenderer.drawCustomShopMenu(inventory, equippedWeapon, equippedArmor,
                        customShop, ev, playerGold);
            } else if (activeNpc.returning) {
                DepositNpc.DepositOrder order = depositNpcs.getOrder(activeNpc.kind);
                ShopMenu.PurchaseStatus claimFit = (order != null && order.resultItem != null)
                        ? ShopMenu.checkInventoryFit(inventory, order.resultItem.kind,
                                order.resultItem.count, MAX_INVENTORY)
                        : ShopMenu.PurchaseStatus.OK;
                overlayRenderer.drawNpcClaimMenu(order, claimFit);
            } else {
                overlayRenderer.drawNpcDepositMenu(activeNpc.kind, inventory,
                        equippedWeapon, equippedArmor, selectedNpcItem,
                        ev, playerGold);
            }
        } else if (shouldDrawNpcDoneDialogBar(
                npcDialog.isDoneShowing(),
                showPauseMenu, showShopMenu, showInfoDeskMenu, showEncyclopedia, showSettings,
                showInventory, showSkills, showHelp, showLog, showStairsConfirm)) {
            if (npcDialog.isDoneReceptionist()) {
                overlayRenderer.drawReceptionistDialogBar(
                        npcDialog.doneStage(), npcDialog.doneTextOverride(), sprites, false, npcDialog.doneAlpha());
            } else {
                overlayRenderer.drawNpcDialogBar(
                        npcDialog.doneKind(), npcDialog.doneStage(), npcDialog.doneTextOverride(),
                        sprites, false, npcDialog.doneAlpha());
            }
        }
        if (showEncyclopedia) {
            overlayRenderer.drawEncyclopedia(encyclopedia, encyclopediaTab, encyclopediaCursor, true, runTitle, sprites);
        }
        // 非表示中も呼ぶ（閉じたときにフェード状態を初期化するため）
        drawStoryOverlay(delta);
        // 攻撃・被弾時の画面フラッシュ（全体にかかる薄い色）
        if (flashTimer > 0) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.setProjectionMatrix(camera.combined);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(flashR, flashG, flashB, (flashTimer / 0.18f) * combatEffects.flashMaxAlpha());
            shapes.rect(camera.position.x - VIEW_W / 2f, camera.position.y - VIEW_H / 2f,
                    VIEW_W, VIEW_H);
            shapes.end();
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }

        // __gameState の画面オーバーレイ（O で切替）。デバッグメニューはその上に描く。
        if (showStateOverlay) {
            drawStateOverlay();
        }
        if (debugMenu) {
            drawDebugMenu();
        }
        if (showSettings) {
            overlayRenderer.drawSettingsMenu(selectedSetting, gamepadLayout,
                    storyManager.isSkipRead(), music.isMuted(), Localization.isJapanese(),
                    reducedEffects);
        }
        if (showHelp) {
            overlayRenderer.drawHelp(isStartMenuOpen(), helpSection, gamepadLayout);
        }
        if (isStartMenuOpen()) {
            overlayRenderer.drawStartMenuTabBar(activeStartMenuTab());
        }
        if (showPauseMenu) {
            overlayRenderer.drawPauseMenu(floorNumber, runPlayTimeSeconds, playerGold,
                    pauseMenuIndex, pauseConfirmQuit, pauseConfirmIndex, hasSuspendSave, pauseNotice);
        }
    }

    /** ゲーム状態のスナップショットを JSON にして Web 版に公開する（読み取り専用）。
     * 橋が未登録のプラットフォーム（Android／デスクトップ）では何もしない。
     * JSON.parse で毎回新しいプレーンな JS オブジェクトが作られるので、
     * 公開先で書き換えてもゲーム本体の状態には触れない。 */
    /** FPS 計測の更新（render の冒頭で毎フレーム呼ぶ）。
     * 直近 FPS_WINDOW_FRAMES フレーム（60fps で約5秒）のフレーム時間を
     * リングバッファに保持し、平均 FPS と最低 FPS（最遅フレーム）を出す。
     * タブ切替などの異常に長い delta（0.5秒超）は計測から除外する。 */
    private void updateFps(float delta) {
        if (delta <= 0f || delta > 0.5f) {
            return;
        }
        frameTimes[frameTimeIndex] = delta;
        frameTimeIndex = (frameTimeIndex + 1) % FPS_WINDOW_FRAMES;
        if (frameTimeCount < FPS_WINDOW_FRAMES) {
            frameTimeCount++;
        }
        float sum = 0f;
        float max = 0f;
        for (int i = 0; i < frameTimeCount; i++) {
            sum += frameTimes[i];
            if (frameTimes[i] > max) {
                max = frameTimes[i];
            }
        }
        fpsAvg = frameTimeCount / sum;
        fpsMin = 1f / max;
        frameMsMax = max * 1000f;
    }

    private final GameStateSerializer gameStateSerializer = new GameStateSerializer();
    private final GameStateSerializer.Snapshot gameStateSnapshot = new GameStateSerializer.Snapshot();
    private static final float STATE_PUBLISH_IDLE_INTERVAL = 0.25f;
    private boolean stateSnapshotPublished = false;
    private long lastPublishedStateSig = 0L;
    private float statePublishIdleTimer = 0f;

    /** ゲーム状態の主要フィールドから軽量な変化検知シグネチャを計算する（Issue #88）。 */
    private long computeStateSignature() {
        long h = 1469598103934665603L;
        h = (h ^ (titleScreen ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (gameOver ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (Localization.isJapanese() ? 1L : 0L)) * 1099511628211L;
        h = (h ^ gamepadLayout.ordinal()) * 1099511628211L;
        h = (h ^ (storyManager.isSkipRead() ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (music.isMuted() ? 1L : 0L)) * 1099511628211L;
        h = (h ^ subScreenName().hashCode()) * 1099511628211L;
        h = (h ^ currentMenuFocus()) * 1099511628211L;
        h = (h ^ (playerMoving() ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (floor != null ? floor.seed : 0L)) * 1099511628211L;
        h = (h ^ masterSeed) * 1099511628211L;
        h = (h ^ (lastAction != null ? lastAction.hashCode() : 0)) * 1099511628211L;
        h = (h ^ (lastActionAccepted ? 1L : 0L)) * 1099511628211L;
        h = (h ^ recentEvents.size()) * 1099511628211L;
        h = (h ^ floorNumber) * 1099511628211L;
        h = (h ^ turn) * 1099511628211L;
        h = (h ^ playerX) * 1099511628211L;
        h = (h ^ playerY) * 1099511628211L;
        h = (h ^ playerFacing) * 1099511628211L;
        h = (h ^ playerHp) * 1099511628211L;
        h = (h ^ playerLevel) * 1099511628211L;
        h = (h ^ playerExp) * 1099511628211L;
        h = (h ^ playerGold) * 1099511628211L;
        h = (h ^ Math.round(dopamine * 10f)) * 1099511628211L;
        h = (h ^ playerStuckStage) * 1099511628211L;
        h = (h ^ (heroActionTimer > 0f && heroAction != null ? heroAction.hashCode() : 0)) * 1099511628211L;
        h = (h ^ enemies.size()) * 1099511628211L;
        h = (h ^ items.size()) * 1099511628211L;
        h = (h ^ inventory.size()) * 1099511628211L;
        h = (h ^ (equippedWeapon != null ? equippedWeapon.kind.ordinal() + 1 : 0)) * 1099511628211L;
        h = (h ^ (equippedArmor != null ? equippedArmor.kind.ordinal() + 1 : 0)) * 1099511628211L;
        h = (h ^ (showInventory ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (showSkills ? (selectedSkill + 1L) : 0L)) * 1099511628211L;
        h = (h ^ (showLog ? (logScrollTop + 1L) : 0L)) * 1099511628211L;
        h = (h ^ (showHelp ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (showPauseMenu ? (1L + pauseMenuIndex * 4L + (pauseConfirmQuit ? 16L + pauseConfirmIndex : 0L)) : 0L)) * 1099511628211L;
        h = (h ^ (showStairsConfirm ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (showEncyclopedia ? (encyclopediaTab + 1L) : 0L)) * 1099511628211L;
        h = (h ^ (storyManager.isShowing() ? ((storyManager.activeEvent().ordinal() + 1L) * 16L + storyManager.currentLineIndex()) : 0L)) * 1099511628211L;
        h = (h ^ (storyManager.isBrowsing() ? (storyManager.browseIndex() + 1L) : 0L)) * 1099511628211L;
        h = (h ^ (bossRoomActivated ? 1L : 0L)) * 1099511628211L;
        h = (h ^ (message != null ? message.hashCode() : 0)) * 1099511628211L;
        h = (h ^ (debugAttackOverride != null ? debugAttackOverride.intValue() + 1 : 0)) * 1099511628211L;
        h = (h ^ (debugDefenseOverride != null ? debugDefenseOverride.intValue() + 1 : 0)) * 1099511628211L;
        return h;
    }

    private void publishStateSnapshot(float delta) {
        if (!DopamineMallGame.hasGameStateBridge()) {
            return;
        }
        statePublishIdleTimer += delta;
        long sig = computeStateSignature();
        if (stateSnapshotPublished && sig == lastPublishedStateSig
                && statePublishIdleTimer < STATE_PUBLISH_IDLE_INTERVAL) {
            return;
        }
        stateSnapshotPublished = true;
        lastPublishedStateSig = sig;
        statePublishIdleTimer = 0f;
        GameStateSerializer.Snapshot s = gameStateSnapshot;
        s.buildVersion = buildVersion;
        s.titleScreen = titleScreen;
        s.gameOver = gameOver;
        s.japanese = Localization.isJapanese();
        s.gamepadLayout = gamepadLayout.prefValue();
        s.subScreen = subScreenName();
        s.menuOptions = currentMenuOptions();
        s.focusedIndex = currentMenuFocus();
        s.fpsAvg = fpsAvg;
        s.fpsMin = fpsMin;
        s.frameMsMax = frameMsMax;
        s.animating = playerMoving();
        s.floor = floor;
        s.masterSeed = masterSeed;
        s.lastAction = lastAction;
        s.lastActionAccepted = lastActionAccepted;
        s.recentEvents = recentEvents;
        s.floorNumber = floorNumber;
        s.turn = turn;
        s.playerX = playerX;
        s.playerY = playerY;
        s.playerFacing = playerFacing;
        s.playerHp = playerHp;
        s.playerMaxHp = playerMaxHp();
        s.playerLevel = playerLevel;
        s.playerExp = playerExp;
        s.expForNextLevel = expForLevel(playerLevel + 1);
        s.playerAttack = playerAttack();
        s.playerDefense = playerDefense();
        s.playerGold = playerGold;
        s.dopamine = dopamine;
        s.dopamineMax = DOPAMINE_MAX;
        s.playerStatusSummary = playerStatus.summary();
        s.playerStuckStage = playerStuckStage;
        s.heroAction = heroActionTimer > 0 && heroAction != null ? heroAction : "";
        s.enemies = enemies;
        s.inventory = inventory;
        s.equippedWeapon = equippedWeapon;
        s.equippedArmor = equippedArmor;
        s.showInventory = showInventory;
        s.showLog = showLog;
        s.logCount = messageLog.size();
        s.showHelp = showHelp;
        s.showStairsConfirm = showStairsConfirm;
        s.bossRoomActivated = bossRoomActivated;
        s.message = message;
        s.announcement = "";
        DopamineMallGame.publishGameState(gameStateSerializer.serialize(s));
    }

    // ============ デバッグメニュー（テスト用） ============

    /** キーをコナミコマンドの入力種別に変換する（上・下・左・右・B・A）。
     * libGDX では十字キー（DPAD_UP 等）は矢印キー（UP 等）と
     * 同じキーコードのため、矢印キーを受けるだけでゲームパッドの十字キーも
     * 同じ入力として扱われる。文字キーとボタン（N/BUTTON_B、M/BUTTON_A）も
     * 同じ入力として扱う。QWE/ASD/ZXC はコナミ入力ではない。コナミ入力でなければ -1。
     * （2026-12-08 キーボード配置変更：B キー → N キー、A キー → M キー） */
    private static int konamiInput(int keycode) {
        switch (keycode) {
            case Input.Keys.UP:
                return KONAMI_UP;
            case Input.Keys.DOWN:
                return KONAMI_DOWN;
            case Input.Keys.LEFT:
                return KONAMI_LEFT;
            case Input.Keys.RIGHT:
                return KONAMI_RIGHT;
            case Input.Keys.N:
            case Input.Keys.BUTTON_B:
                return KONAMI_B;
            case Input.Keys.M:
            case Input.Keys.BUTTON_A:
                return KONAMI_A;
            default:
                return -1;
        }
    }

    /** デバッグメニューを開く。指定値は現在の状態で初期化する。
     * 開閉自体は状態を変えないので lastAction には記録しない。 */
    void openDebugMenu() {
        debugMenu = true;
        debugMenuIndex = 0;
        resetDebugMenuHold();
        debugFloorValue = floorNumber;
        debugItemIndex = 0;
        debugHpValue = playerHp;
        debugAttackValue = playerAttack();
        debugDefenseValue = playerDefense();
        debugLevelValue = playerLevel;
        Encyclopedia.Stage uniformStage = encyclopedia.uniformStageOrNull();
        debugEncyclopediaStage = uniformStage != null ? uniformStage.code : 0;
        debugStoryIndex = Math.max(0, Math.min(StoryManager.browseCount() - 1, debugStoryIndex));
    }

    /** デバッグメニューを閉じる。 */
    void closeDebugMenu() {
        debugMenu = false;
        resetDebugMenuHold();
    }

    /** デバッグメニューで左右長押し加速の対象となる数値行か（Issue #772）。
     * 0=Floor, 2=HP, 3=ATK, 4=DEF, 5=Level。 */
    static boolean isDebugNumericRow(int rowIndex) {
        return rowIndex == 0 || rowIndex == 2 || rowIndex == 3
                || rowIndex == 4 || rowIndex == 5;
    }

    /**
     * デバッグメニュー数値行の長押し継続時間と行の値域に応じた1回あたりの増減量を返す（Issue #772）。
     * Level行や値域の小さい行（低レベル時のHP等）は行き過ぎを防ぐため最大ステップを抑える。
     */
    static int debugHoldStepFor(int rowIndex, float repeatElapsed, int rowRange) {
        int baseStep;
        if (repeatElapsed < 0.6f) {
            baseStep = 1;
        } else if (repeatElapsed < 1.3f) {
            baseStep = 2;
        } else if (repeatElapsed < 2.1f) {
            baseStep = 5;
        } else {
            baseStep = 10;
        }
        int maxStep = 10;
        if (rowIndex == 5) {
            maxStep = 5;
        }
        if (rowRange <= 20) {
            maxStep = Math.min(maxStep, 2);
        } else if (rowRange <= 60) {
            maxStep = Math.min(maxStep, 5);
        }
        return Math.min(baseStep, maxStep);
    }

    private int debugNumericRowRange(int rowIndex) {
        if (rowIndex == 0) {
            return DebugActions.MAX_FLOOR - DebugActions.MIN_FLOOR;
        } else if (rowIndex == 2) {
            return Math.max(0, playerMaxHp());
        } else if (rowIndex == 3 || rowIndex == 4) {
            return DebugActions.MAX_STAT;
        } else if (rowIndex == 5) {
            return MAX_LEVEL - 1;
        }
        return 0;
    }

    private int currentDebugNumericValue(int rowIndex) {
        if (rowIndex == 0) {
            return debugFloorValue;
        } else if (rowIndex == 2) {
            return debugHpValue;
        } else if (rowIndex == 3) {
            return debugAttackValue;
        } else if (rowIndex == 4) {
            return debugDefenseValue;
        } else if (rowIndex == 5) {
            return debugLevelValue;
        }
        return 0;
    }

    /** デバッグメニューで押下中の左右方向（-1=左, +1=右, 0=なし／相殺、Issue #772）。
     * キーボード（左右・A/D）とゲームパッド相当入力（LEFT/RIGHT）の両方を扱う。 */
    private int heldDebugHorizontalDir() {
        boolean left = isHeld(Input.Keys.LEFT) || isHeld(Input.Keys.A);
        boolean right = isHeld(Input.Keys.RIGHT) || isHeld(Input.Keys.D);
        if (left == right) {
            return 0;
        }
        return left ? -1 : 1;
    }

    /** デバッグメニュー数値行の長押し・加速状態をリセットする（Issue #772）。 */
    void resetDebugMenuHold() {
        debugHoldDir = 0;
        debugHoldTimer = 0f;
        debugHoldRepeatElapsed = 0f;
        debugHoldRepeating = false;
        debugHoldRepeatTicks = 0;
    }

    /** デバッグメニュー数値行の左右長押し・加速増減を更新する（Issue #772）。 */
    void updateDebugMenuHold(float delta) {
        if (!debugMenu || !isDebugNumericRow(debugMenuIndex)) {
            resetDebugMenuHold();
            return;
        }
        int dir = heldDebugHorizontalDir();
        if (dir == 0) {
            resetDebugMenuHold();
            return;
        }
        if (dir != debugHoldDir) {
            resetDebugMenuHold();
            debugHoldDir = dir;
        }
        if (delta <= 0f) {
            return;
        }
        debugHoldTimer += delta;
        float threshold = debugHoldRepeating ? DEBUG_HOLD_REPEAT_INTERVAL : DEBUG_HOLD_INITIAL_DELAY;
        if (debugHoldTimer < threshold) {
            if (debugHoldRepeating) {
                debugHoldRepeatElapsed += delta;
            }
            return;
        }
        if (!debugHoldRepeating) {
            debugHoldRepeating = true;
            debugHoldRepeatElapsed = 0f;
            debugHoldTimer = 0f;
        } else {
            debugHoldRepeatElapsed += delta;
            debugHoldTimer = Math.min(debugHoldTimer - threshold, DEBUG_HOLD_REPEAT_INTERVAL * 0.99f);
        }
        int step = debugHoldStepFor(debugMenuIndex, debugHoldRepeatElapsed,
                debugNumericRowRange(debugMenuIndex));
        int before = currentDebugNumericValue(debugMenuIndex);
        adjustDebugRow(dir * step);
        int after = currentDebugNumericValue(debugMenuIndex);
        debugHoldRepeatTicks++;
        if (after != before && (debugHoldRepeatTicks % DEBUG_HOLD_SFX_INTERVAL == 1)) {
            sfx.playSelect();
            debugHoldSfxPlayedCount++;
        }
    }

    /** デバッグメニューの行数。 */
    private int debugMenuRowCount() {
        return debugMenuOptions().size();
    }

    /** デバッグメニューの行（表示用。__gameState の menuOptions と共用）。
     * 行は英語ラベル（O オーバーレイと同じデバッグ表示の方針）。
     * 0=階、1=アイテムを渡す、2=HP、3=攻撃力、4=防御力、5=レベル、
     * 6=上書き解除、7=スプライト確認、8=ストーリー閲覧（一気通貫、Issue #323）、
     * 9=図鑑詳細度一律設定（0〜3）、10=音楽、11=巨大ボス部位表示（Issue #775）、12=閉じる。
     * （2026-12-08 キーボード配置変更：音楽のオン／オフを N キーから
     * デバッグメニューへ移した。N は Bボタンになったため） */
    java.util.List<String> debugMenuOptions() {
        java.util.List<String> rows = new java.util.ArrayList<String>();
        rows.add("Floor: " + debugFloorValue);
        rows.add("Give item: " + Item.Kind.values()[debugItemIndex].label());
        rows.add("HP: " + pendingValueText(debugHpValue, playerHp));
        rows.add("ATK: " + pendingValueText(debugAttackValue, playerAttack()));
        rows.add("DEF: " + pendingValueText(debugDefenseValue, playerDefense()));
        rows.add("Level: " + pendingValueText(debugLevelValue, playerLevel));
        rows.add("Reset ATK/DEF overrides");
        rows.add("Sprite viewer");
        rows.add("Story viewer: " + StoryManager.formatBrowseLabel(debugStoryIndex));
        Encyclopedia.Stage uniformStage = encyclopedia.uniformStageOrNull();
        String encLabel = Encyclopedia.debugStageLabel(debugEncyclopediaStage);
        if (uniformStage == null) {
            rows.add("Encyclopedia: " + encLabel + " (now mixed)");
        } else if (uniformStage.code != debugEncyclopediaStage) {
            rows.add("Encyclopedia: " + encLabel + " (now " + uniformStage.code + ")");
        } else {
            rows.add("Encyclopedia: " + encLabel);
        }
        rows.add("Music: " + (music.isMuted() ? "OFF" : "ON"));
        rows.add("Giant part markers: " + (showGiantPartMarkers ? "ON" : "OFF"));
        rows.add("Close");
        return rows;
    }

    /** 指定値と現在値の表示（同じなら指定値だけ、違えば「指定値 (now 現在値)」）。 */
    private String pendingValueText(int pending, int current) {
        if (pending == current) {
            return String.valueOf(pending);
        }
        return pending + " (now " + current + ")";
    }

    /** 音楽のオン／オフを切り替える（デバッグメニューの項目用。
     * 2026-12-08 キーボード配置変更で N キーから移した）。 */
    private void toggleMusic() {
        music.setMuted(!music.isMuted());
        sfx.setMuted(music.isMuted());
        saveMutedPreference(music.isMuted());
        setMessage(Localization.t(music.isMuted() ? "hud.music_off" : "hud.music_on"));
        recordLastAction("toggle_music", true);
    }

    /** 巨大ボス部位色分け表示のオン／オフを切り替える（デバッグメニュー用、Issue #775）。
     * セッション内のみ保持し、Preferences には保存しない。 */
    private void toggleGiantPartMarkers() {
        showGiantPartMarkers = !showGiantPartMarkers;
        recordLastAction("debug:giant_part_markers_" + (showGiantPartMarkers ? "on" : "off"), true);
    }

    /** 前回終了時のミュート設定・ミニマップ表示モードを Preferences から復元する（Issue #55）。 */
    private void loadUserPreferences() {
        try {
            com.badlogic.gdx.Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            boolean muted = prefs.getBoolean(PREFS_KEY_MUTED, false);
            music.setMuted(muted);
            sfx.setMuted(muted);
            int savedMinimap = prefs.getInteger(PREFS_KEY_MINIMAP_MODE, minimapMode);
            if (savedMinimap >= 0 && savedMinimap <= 2) {
                minimapMode = savedMinimap;
            }
            gamepadLayout = GamepadSettings.loadLayout();
            setReducedEffects(prefs.getBoolean(PREFS_KEY_REDUCED_EFFECTS, false), false);
        } catch (Exception e) {
            Gdx.app.log("MallScreen", "Could not load user preferences: " + e.getMessage());
        }
    }

    private void saveMutedPreference(boolean muted) {
        try {
            com.badlogic.gdx.Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putBoolean(PREFS_KEY_MUTED, muted);
            prefs.flush();
        } catch (Exception e) {
            Gdx.app.log("MallScreen", "Could not save muted preference: " + e.getMessage());
        }
    }

    private void saveMinimapModePreference() {
        try {
            com.badlogic.gdx.Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putInteger(PREFS_KEY_MINIMAP_MODE, minimapMode);
            prefs.flush();
        } catch (Exception e) {
            Gdx.app.log("MallScreen", "Could not save minimap preference: " + e.getMessage());
        }
    }

    /** 演出軽減モードを切り替える（Issue #450）。 */
    void setReducedEffects(boolean enabled, boolean persist) {
        this.reducedEffects = enabled;
        this.combatEffects.setReducedEffects(enabled);
        if (persist && Gdx.app != null) {
            try {
                com.badlogic.gdx.Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
                prefs.putBoolean(PREFS_KEY_REDUCED_EFFECTS, enabled);
                prefs.flush();
            } catch (Exception e) {
                Gdx.app.log("MallScreen", "Could not save reducedEffects preference: " + e.getMessage());
            }
        }
    }

    /** 選んでいる行の指定値を左右キーで変更する（Enter で適用するまでは反映しない）。
     * 音楽の行（10）と巨大ボス部位表示の行（11）は左右キーでも切り替える。 */
    private void adjustDebugRow(int delta) {
        if (debugMenuIndex == 0) {
            debugFloorValue = Math.max(DebugActions.MIN_FLOOR,
                    Math.min(DebugActions.MAX_FLOOR, debugFloorValue + delta));
        } else if (debugMenuIndex == 1) {
            int count = Item.Kind.values().length;
            debugItemIndex = (debugItemIndex + delta + count) % count;
        } else if (debugMenuIndex == 2) {
            debugHpValue = Math.max(0, Math.min(playerMaxHp(), debugHpValue + delta));
        } else if (debugMenuIndex == 3) {
            debugAttackValue = Math.max(0,
                    Math.min(DebugActions.MAX_STAT, debugAttackValue + delta));
        } else if (debugMenuIndex == 4) {
            debugDefenseValue = Math.max(0,
                    Math.min(DebugActions.MAX_STAT, debugDefenseValue + delta));
        } else if (debugMenuIndex == 5) {
            debugLevelValue = Math.max(1,
                    Math.min(MAX_LEVEL, debugLevelValue + delta));
        } else if (debugMenuIndex == 8) {
            int count = StoryManager.browseCount();
            debugStoryIndex = ((debugStoryIndex + delta) % count + count) % count;
        } else if (debugMenuIndex == 9) {
            debugEncyclopediaStage = Math.max(DebugActions.MIN_ENCYCLOPEDIA_STAGE,
                    Math.min(DebugActions.MAX_ENCYCLOPEDIA_STAGE, debugEncyclopediaStage + delta));
        } else if (debugMenuIndex == 10) {
            toggleMusic();
        } else if (debugMenuIndex == 11) {
            toggleGiantPartMarkers();
        }
    }

    /** 選んでいる行を Enter で実行する（指定値を適用する）。 */
    private void activateDebugRow() {
        if (debugMenuIndex == 0) {
            debugActions.setFloor(debugFloorValue);
        } else if (debugMenuIndex == 1) {
            debugActions.giveItem(Item.Kind.values()[debugItemIndex].name());
        } else if (debugMenuIndex == 2) {
            debugActions.setHp(debugHpValue);
        } else if (debugMenuIndex == 3) {
            debugActions.setAttack(debugAttackValue);
        } else if (debugMenuIndex == 4) {
            debugActions.setDefense(debugDefenseValue);
        } else if (debugMenuIndex == 5) {
            debugActions.setLevel(debugLevelValue);
        } else if (debugMenuIndex == 6) {
            debugActions.resetDebug();
        } else if (debugMenuIndex == 7) {
            openSpriteDebug();
        } else if (debugMenuIndex == 8) {
            startDebugStoryBrowse(debugStoryIndex);
        } else if (debugMenuIndex == 9) {
            debugActions.setEncyclopediaStage(debugEncyclopediaStage);
        } else if (debugMenuIndex == 10) {
            toggleMusic();
        } else if (debugMenuIndex == 11) {
            toggleGiantPartMarkers();
        } else if (debugMenuIndex == 12) {
            closeDebugMenu();
        }
    }

    /** ストーリーオーバーレイを描画・退場フェード更新する（非表示中も呼ぶ、Issue #349）。 */
    void drawStoryOverlay(float delta) {
        if (overlayRenderer != null) {
            overlayRenderer.drawStory(storyManager, sprites, delta);
        }
    }

    /** スプライトデバッグ画面のオーバーレイ描画（入力側と整合させストーリー描画も含める、Issue #349）。 */
    void drawSpriteDebugOverlays(float delta) {
        if (showStateOverlay) {
            drawStateOverlay();
        }
        if (showHelp) {
            drawHelp();
        }
        drawStoryOverlay(delta);
    }

    /** タイトル画面のオーバーレイ描画（デバッグのストーリー閲覧描画を含む、Issue #349）。 */
    void drawTitleOverlays(float delta) {
        if (showStateOverlay) {
            drawStateOverlay();
        }
        if (debugMenu) {
            drawDebugMenu();
        }
        if (showEncyclopedia) {
            overlayRenderer.drawEncyclopedia(encyclopedia, encyclopediaTab, encyclopediaCursor, false, runTitle, sprites);
        }
        if (showHelp) {
            drawHelp();
        }
        drawStoryOverlay(delta);
    }

    /** ゲームオーバー画面のオーバーレイ描画（デバッグのストーリー閲覧描画を含む、Issue #349）。 */
    void drawGameOverOverlays(float delta) {
        if (showStateOverlay) {
            drawStateOverlay();
        }
        if (debugMenu) {
            drawDebugMenu();
        }
        if (showHelp) {
            drawHelp();
        }
        drawStoryOverlay(delta);
    }

    /** デバッグメニューからストーリー一気通貫閲覧を開始する（Issue #323）。 */
    void startDebugStoryBrowse(int startIndex) {
        debugMenu = false;
        resetDebugMenuHold();
        returnToDebugMenuAfterStoryBrowse = true;
        storyManager.startBrowseAll(startIndex);
        debugStoryIndex = Math.max(0, storyManager.browseIndex());
        recordLastAction("debug:story_browse", true);
    }

    /** 操作説明のヘルプオーバーレイ（Tab で開く・閉じる。タスク45）。
     * N/H の同時押し操作も含め、全操作のキーマッピングを表示する。
     * ターンは消費しない。暗い背景に明るい文字で、画面中央にパネルを出す。
     * デバッグメニューの表示（コナミコマンド）は載せない。プレイヤー向けの
     * ヘルプなので、デバッグ用の情報は出さない。 */
    private void drawHelp() {
        overlayRenderer.drawHelp(false, helpSection, gamepadLayout);
    }

    /** デバッグメニューの描画（MallDebugRenderer へ委譲）。 */
    private void drawDebugMenu() {
        MallDebugRenderer.DebugMenuState s = debugMenuState;
        s.rows = debugMenuOptions();
        s.debugMenuIndex = debugMenuIndex;
        s.floorNumber = floorNumber;
        s.turn = turn;
        s.inventorySize = inventory.size();
        s.masterSeed = masterSeed;
        s.floor = floor;
        s.dopamine = dopamine;
        s.dopamineBoostPercent = dopamineBoostPercent();
        s.fpsAvg = fpsAvg;
        s.fpsMin = fpsMin;
        s.frameMsMax = frameMsMax;
        debugRenderer.drawDebugMenu(s);
    }

    /** __gameState の画面オーバーレイ（MallDebugRenderer へ委譲）。 */
    private void drawStateOverlay() {
        MallDebugRenderer.StateOverlayData s = stateOverlayData;
        s.buildVersion = buildVersion;
        s.titleScreen = titleScreen;
        s.gameOver = gameOver;
        s.subScreen = subScreenName();
        s.japanese = Localization.isJapanese();
        s.floorNumber = floorNumber;
        s.turn = turn;
        s.floor = floor;
        s.masterSeed = masterSeed;
        s.playerX = playerX;
        s.playerY = playerY;
        s.playerFacing = playerFacing;
        s.playerLevel = playerLevel;
        s.playerExp = playerExp;
        s.playerHp = playerHp;
        s.playerMaxHp = playerMaxHp();
        s.playerAttack = playerAttack();
        s.playerDefense = playerDefense();
        s.playerGold = playerGold;
        s.dopamine = dopamine;
        s.enemies = enemies;
        s.inventorySize = inventory.size();
        s.equippedWeapon = equippedWeapon;
        s.equippedArmor = equippedArmor;
        s.menuOptions = currentMenuOptions();
        s.menuFocus = currentMenuFocus();
        s.animating = playerMoving();
        s.lastAction = lastAction;
        s.lastActionAccepted = lastActionAccepted;
        s.recentEvents = recentEvents;
        s.message = message;
        debugRenderer.drawStateOverlay(s);
    }

    /** 現在開いているメニューの選択肢（タイトルメニューまたは持ち物一覧）。
     * デバッグメニューが開いているときはその行を返す。
     * メニューが開いていなければ空。__gameState 公開用とオーバーレイ表示で共用。 */
    java.util.List<String> currentMenuOptions() {
        java.util.List<String> opts = new java.util.ArrayList<String>();
        // subScreenName() と優先順位を揃える（pause / settings / help / debug / debugmenu / gameover / encyclopedia / title ...）。
        if (showPauseMenu) {
            if (pauseConfirmQuit) {
                opts.add(Localization.t("pause.confirm_yes"));
                opts.add(Localization.t("pause.confirm_no"));
            } else {
                opts.add(Localization.t("pause.resume"));
                opts.add(Localization.t("pause.suspend_save"));
                opts.add(Localization.t("pause.return_title"));
            }
            return opts;
        }
        if (showSettings) {
            opts.add(Localization.t("settings.gamepad_layout"));
            opts.add(Localization.t("settings.skip_read_story"));
            opts.add(Localization.t("settings.sound"));
            opts.add(Localization.t("settings.language"));
            opts.add(Localization.t("settings.reduced_effects"));
            return opts;
        }
        if (showHelp || spriteDebug) {
            return opts;
        }
        if (debugMenu) {
            return debugMenuOptions();
        }
        if (gameOver) {
            return opts;
        }
        if (showEncyclopedia) {
            return encyclopedia.menuOptionsForTab(encyclopediaTab);
        }
        if (titleScreen) {
            opts.add(Localization.t("title.menu_start"));
            opts.add(Localization.t("title.menu_encyclopedia"));
            opts.add(Localization.t("title.menu_help"));
            opts.add(Localization.t("title.menu_language"));
        } else if (storyManager.isShowing()) {
            return opts;
        } else if (showStairsConfirm) {
            opts.add(Localization.t("stairs.yes"));
            opts.add(Localization.t("stairs.no"));
        } else if (showShopMenu) {
            for (ShopMenu.Entry entry : ShopMenu.entriesFor(activeShopKind)) {
                opts.add(entry.label());
            }
        } else if (showNpcMenu) {
            if (activeNpc != null && activeNpc.returning) {
                DepositNpc.DepositOrder order = depositNpcs.getOrder(activeNpc.kind);
                if (order != null) {
                    opts.add(DepositNpc.formatItemName(order.resultItem));
                }
            } else {
                for (Item it : npcMenuItems()) {
                    opts.add(DepositNpc.formatItemName(it));
                }
            }
        } else if (showInfoDeskMenu) {
            opts.add(Localization.t("info_desk.menu_info"));
            opts.add(Localization.t(infoDeskNpc.isBroadcastUsed()
                    ? "info_desk.menu_broadcast_used" : "info_desk.menu_broadcast"));
            opts.add(Localization.t("info_desk.menu_cancel"));
        } else if (showLog) {
            return opts;
        } else if (showSkills) {
            opts.add(Localization.t("quick.dp.hit_and_away"));
            opts.add(Localization.t("quick.dp.tackle"));
        } else if (showInventory) {
            for (Item it : inventoryMenuItems()) {
                opts.add(it.kind.label());
            }
        }
        return opts;
    }

    /** 現在開いているメニューで選んでいる位置（一覧サイズでクランプ）。メニューがなければ -1。 */
    int currentMenuFocus() {
        // subScreenName() と優先順位を揃える。
        if (showPauseMenu) {
            if (pauseConfirmQuit) {
                return Math.max(0, Math.min(pauseConfirmIndex, MallOverlayRenderer.PAUSE_CONFIRM_COUNT - 1));
            }
            return Math.max(0, Math.min(pauseMenuIndex, MallOverlayRenderer.PAUSE_ROW_COUNT - 1));
        }
        if (showSettings) {
            return Math.max(0, Math.min(selectedSetting, MallOverlayRenderer.SETTINGS_ROW_COUNT - 1));
        }
        if (showHelp || spriteDebug) {
            return -1;
        }
        if (debugMenu) {
            java.util.List<String> debugOpts = debugMenuOptions();
            return debugOpts.isEmpty() ? -1 : Math.max(0, Math.min(debugMenuIndex, debugOpts.size() - 1));
        }
        if (gameOver) {
            return -1;
        }
        if (showEncyclopedia) {
            return Encyclopedia.clampCursorForTab(encyclopediaTab, encyclopediaCursor);
        }
        if (titleScreen) {
            return Math.max(0, Math.min(titleMenuIndex, TITLE_MENU_COUNT - 1));
        }
        if (storyManager.isShowing()) {
            return -1;
        }
        if (showStairsConfirm) {
            return Math.max(0, Math.min(stairsConfirmIndex, 1));
        }
        if (showShopMenu) {
            int size = ShopMenu.entriesFor(activeShopKind).size();
            return size <= 0 ? -1 : Math.max(0, Math.min(selectedShopItem, size - 1));
        }
        if (showNpcMenu) {
            if (activeNpc != null && activeNpc.returning) {
                return depositNpcs.getOrder(activeNpc.kind) != null ? 0 : -1;
            }
            int npcCount = npcMenuItems().size();
            return npcCount <= 0 ? -1 : Math.max(0, Math.min(selectedNpcItem, npcCount - 1));
        }
        if (showInfoDeskMenu) {
            return Math.max(0, Math.min(infoDeskMenuIndex, INFO_DESK_MENU_COUNT - 1));
        }
        if (showLog) {
            return -1;
        }
        if (showSkills) {
            return Math.max(0, Math.min(selectedSkill, QuickActionSelector.DP_SKILL_COUNT - 1));
        }
        if (showInventory) {
            int invCount = inventoryMenuItems().size();
            return invCount <= 0 ? -1 : Math.max(0, Math.min(selectedItem, invCount - 1));
        }
        return -1;
    }

    /** タイトル画面（2026-12-13 レイアウト決定）。
     * 背景はルナのタイトル画像、ロゴはネオン横1行の透過画像（上寄せ、
     * 主人公との空間を広く取る）。メニューは左下・左寄せ・上下パディング
     * 均等で、ゲーム開始／操作説明／言語切り替えの3項目。
     * build情報は右下端に黒文字で小さく表示する。サブタイトルなし。 */
    private void drawTitle() {
        overlayRenderer.drawTitle(sprites, titleMenuIndex, buildVersion, masterSeed);
    }

    /** ビルドのバージョン文字列を version.txt から読む。
     * CI がビルド時に git の短いハッシュとビルド日時（UTC）を2行で書き出す。
     * ファイルがない場合（ローカル開発ビルド）は "dev" を返す。 */
    private String loadBuildVersion() {
        try {
            if (Gdx.files.internal("version.txt").exists()) {
                String text = Gdx.files.internal("version.txt").readString("UTF-8").trim();
                if (!text.isEmpty()) {
                    return text.replace("\n", " ").replace("\r", "");
                }
            }
        } catch (Exception e) {
            // 読めなければ "dev" のまま（クラッシュしない）。
        }
        return "dev";
    }

    private final MallDebugRenderer.SpriteNameProvider debugSpriteNameProvider =
            new MallDebugRenderer.SpriteNameProvider() {
                @Override
                public String spriteName(int dir, int frame) {
                    return debugSpriteName(dir, frame);
                }
            };

    /** スプライト確認デバッグモードの画面（MallDebugRenderer へ委譲）。 */
    private void drawSpriteDebug(float delta) {
        debugTime += delta;
        String action = debugCurrentAction();
        boolean actionView = action != null;
        int frames = actionView ? 8 : debugFrameCount();
        debugRenderer.drawSpriteDebug(sprites, debugTime, debugBaseHeight(),
                frames, debugName(), debugActionLabel(), actionView,
                debugIsHero(), debugKindIndex, debugEntryCount(),
                debugSpriteNameProvider);
    }

    /** スプライトを足元中心 (cx, baseY) に、高さ height で描く。 */
    private void drawAnchored(TextureRegion tex, float cx, float baseY, float height) {
        drawAnchored(tex, cx, baseY, height, false);
    }

    private void drawAnchored(TextureRegion tex, float cx, float baseY, float height, boolean flipX) {
        float w = height * tex.getRegionWidth() / (float) tex.getRegionHeight();
        if (flipX) {
            batch.draw(tex, cx + w / 2f, baseY, -w, height);
        } else {
            batch.draw(tex, cx - w / 2f, baseY, w, height);
        }
    }

    /** 横向き1方向ショッピングカートを左右反転併用で描画する（Issue #249）。 */
    private void drawCart(Floor.Cart cart, float px, float py) {
        if (cart == null) {
            return;
        }
        ProjectileAndCartLogic.CartPushAnim anim = findCartAnim(cart);
        boolean flipLeft = anim != null ? anim.facingLeft() : cart.facingLeft;
        drawAnchored(sprites.cartTexture(), px, py, 53f * TILE / 102f, flipLeft);
    }

    private ProjectileAndCartLogic.CartPushAnim findCartAnim(Floor.Cart cart) {
        for (int i = 0; i < activeCartAnims.size(); i++) {
            ProjectileAndCartLogic.CartPushAnim a = activeCartAnims.get(i);
            if (a.cart == cart) {
                return a;
            }
        }
        return null;
    }

    private void updateCartPushAnims(float delta) {
        for (int i = activeCartAnims.size() - 1; i >= 0; i--) {
            ProjectileAndCartLogic.CartPushAnim a = activeCartAnims.get(i);
            a.update(delta);
            int hits = a.consumeNewlyReachedEnemyHits(cartHitBufX, cartHitBufY);
            for (int h = 0; h < hits; h++) {
                cartImpactEffects.add(new CartImpactEffect(
                        cartHitBufX[h], cartHitBufY[h], true, 0.24f));
                sfx.play(SoundEffects.Se.DAMAGE);
            }
            if (a.consumeWallImpactTriggered()) {
                float ix = (a.pathX[a.pathX.length - 1] + a.impactX) * 0.5f;
                float iy = (a.pathY[a.pathY.length - 1] + a.impactY) * 0.5f;
                cartImpactEffects.add(new CartImpactEffect(ix, iy, false, 0.22f));
                sfx.playBump();
            }
            if (a.isFinished()) {
                activeCartAnims.remove(i);
            }
        }
        for (int i = cartImpactEffects.size() - 1; i >= 0; i--) {
            CartImpactEffect ef = cartImpactEffects.get(i);
            ef.timer -= delta;
            if (ef.timer <= 0f) {
                cartImpactEffects.remove(i);
            }
        }
    }

    /** カート敵衝突時のヒットスター演出（SpriteBatch パス、Issue #249）。 */
    private void drawCartImpactBatchEffects() {
        if (cartImpactEffects.isEmpty()) {
            return;
        }
        for (int i = 0; i < cartImpactEffects.size(); i++) {
            CartImpactEffect ef = cartImpactEffects.get(i);
            if (!ef.enemyHit) {
                continue;
            }
            float t = Math.max(0f, ef.timer / ef.duration);
            float scale = 0.65f + (1f - t) * 0.45f;
            float size = TILE * scale;
            float fx = tileX(ef.x);
            float fy = tileY(ef.y);
            batch.setColor(1f, 0.88f, 0.35f, t);
            batch.draw(sprites.hitstar, fx - size / 2f, fy - size / 2f, size, size);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** カートの敵衝突・壁衝突の衝撃リング演出（ShapeRenderer パス、Issue #249）。 */
    private void drawCartImpactShapeEffects() {
        if (!hasActiveCartImpactShapeEffects()) {
            return;
        }
        for (int i = 0; i < cartImpactEffects.size(); i++) {
            CartImpactEffect ef = cartImpactEffects.get(i);
            float t = Math.max(0f, ef.timer / ef.duration);
            float progress = 1f - t;
            float cx = tileX(ef.x);
            float cy = tileY(ef.y);
            if (ef.enemyHit) {
                shapes.setColor(1f, 0.65f, 0.20f, 0.55f * t);
                shapes.circle(cx, cy, TILE * (0.20f + progress * 0.48f), 18);
            } else {
                // 壁衝突の砂埃・衝撃波リング
                shapes.setColor(0.95f, 0.90f, 0.72f, 0.60f * t);
                shapes.circle(cx, cy, TILE * (0.14f + progress * 0.38f), 16);
                shapes.setColor(1f, 0.85f, 0.45f, 0.45f * t);
                shapes.circle(cx, cy, TILE * (0.08f + progress * 0.20f), 14);
            }
        }
    }

    /** 投擲アニメーションと命中・壁衝突エフェクトの更新（Issue #284）。 */
    private void updateThrowAnims(float delta) {
        for (int i = activeThrowAnims.size() - 1; i >= 0; i--) {
            ProjectileAndCartLogic.ThrowAnim a = activeThrowAnims.get(i);
            a.update(delta);
            int hits = a.consumeNewlyReachedHits(throwHitBufX, throwHitBufY);
            for (int h = 0; h < hits; h++) {
                throwImpactEffects.add(new ThrowImpactEffect(
                        throwHitBufX[h], throwHitBufY[h], true, 0.20f));
            }
            if (a.consumeWallImpactTriggered()) {
                float lastX = a.pathX.length > 0 ? a.pathX[a.pathX.length - 1] : a.impactX;
                float lastY = a.pathY.length > 0 ? a.pathY[a.pathY.length - 1] : a.impactY;
                float ix = (lastX + a.impactX) * 0.5f;
                float iy = (lastY + a.impactY) * 0.5f;
                throwImpactEffects.add(new ThrowImpactEffect(ix, iy, false, 0.18f));
                sfx.playBump();
            }
            if (a.isFinished()) {
                activeThrowAnims.remove(i);
            }
        }
        for (int i = throwImpactEffects.size() - 1; i >= 0; i--) {
            ThrowImpactEffect ef = throwImpactEffects.get(i);
            ef.timer -= delta;
            if (ef.timer <= 0f) {
                throwImpactEffects.remove(i);
            }
        }
    }

    /** 投擲アニメのアイテム描画サイズを返す（Issue #354）。 */
    static float throwAnimDrawSize(boolean rolling) {
        return TILE * (rolling ? 0.56f : 0.48f);
    }

    /** 投擲アニメの足元影幅を返す（Issue #354）。 */
    static float throwAnimShadowWidth(boolean rolling) {
        return throwAnimDrawSize(rolling) * 0.72f;
    }

    /** 飛行中・転がり中の投擲アイテムと命中ヒットスターの描画（SpriteBatch パス、Issue #284 / #354）。 */
    private void drawThrowAnimBatchEffects() {
        if (activeThrowAnims.isEmpty() && throwImpactEffects.isEmpty()) {
            return;
        }
        if (!activeThrowAnims.isEmpty()) {
            // (1) 全投擲物の影を sprites.shadow でまとめて描き、world.atlas との往復フラッシュを防ぐ（Issue #354）。
            batch.setColor(1f, 1f, 1f, 1f);
            for (int i = 0; i < activeThrowAnims.size(); i++) {
                ProjectileAndCartLogic.ThrowAnim a = activeThrowAnims.get(i);
                float cx = tileX(a.renderX());
                float groundY = tileY(a.renderY());
                sprites.drawShadow(batch, cx, groundY - TILE * 0.18f,
                        throwAnimShadowWidth(a.kind.rolling));
            }
            // (2) 全投擲物のアイテム本体を world.atlas でまとめて描く。
            batch.setColor(1f, 1f, 1f, 1f);
            for (int i = 0; i < activeThrowAnims.size(); i++) {
                ProjectileAndCartLogic.ThrowAnim a = activeThrowAnims.get(i);
                TextureRegion tex = sprites.itemTexture(a.kind);
                if (tex != null) {
                    float cx = tileX(a.renderX());
                    float groundY = tileY(a.renderY());
                    float size = throwAnimDrawSize(a.kind.rolling);
                    float lift = TILE * (a.kind.rolling ? 0.10f : 0.26f);
                    batch.draw(tex, cx - size / 2f, groundY + lift - size / 2f,
                            size / 2f, size / 2f, size, size, 1f, 1f, a.rotationDegrees());
                }
            }
        }
        for (int i = 0; i < throwImpactEffects.size(); i++) {
            ThrowImpactEffect ef = throwImpactEffects.get(i);
            if (!ef.targetHit) {
                continue;
            }
            float t = Math.max(0f, ef.timer / ef.duration);
            float scale = 0.55f + (1f - t) * 0.40f;
            float size = TILE * scale;
            float fx = tileX(ef.x);
            float fy = tileY(ef.y);
            batch.setColor(1f, 0.90f, 0.40f, t);
            batch.draw(sprites.hitstar, fx - size / 2f, fy - size / 2f, size, size);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** 投擲の命中・壁衝突時の衝撃波リング演出（ShapeRenderer パス、Issue #284）。 */
    private void drawThrowImpactShapeEffects() {
        if (!hasActiveThrowImpactShapeEffects()) {
            return;
        }
        for (int i = 0; i < throwImpactEffects.size(); i++) {
            ThrowImpactEffect ef = throwImpactEffects.get(i);
            float t = Math.max(0f, ef.timer / ef.duration);
            float progress = 1f - t;
            float cx = tileX(ef.x);
            float cy = tileY(ef.y);
            if (ef.targetHit) {
                shapes.setColor(1f, 0.70f, 0.25f, 0.52f * t);
                shapes.circle(cx, cy, TILE * (0.16f + progress * 0.38f), 16);
            } else {
                shapes.setColor(0.95f, 0.92f, 0.76f, 0.58f * t);
                shapes.circle(cx, cy, TILE * (0.12f + progress * 0.30f), 14);
                shapes.setColor(1f, 0.88f, 0.50f, 0.42f * t);
                shapes.circle(cx, cy, TILE * (0.06f + progress * 0.16f), 12);
            }
        }
    }

    /** 下層・中層・上層ごとのエスカレーター色味（Issue #455、ゼロGC定数）。 */
    private static final float[] ESCALATOR_TINT_LOWER = {1f, 1f, 1f};
    private static final float[] ESCALATOR_TINT_MID = {0.86f, 0.84f, 0.78f};
    private static final float[] ESCALATOR_TINT_UPPER = {0.84f, 0.78f, 0.96f};
    /** ボス未撃破で停止中のエスカレーター色味（Issue #487、ゼロGC定数）。 */
    private static final float[] ESCALATOR_TINT_LOCKED = {0.48f, 0.48f, 0.54f};

    /**
     * 階層に応じたエスカレーターの雰囲気ティント（RGB）を返す（Issue #455）。
     * 下層（1〜50F）は通常色、中層（51〜80F）は古びた停止調、上層（81F〜）は歪み調。
     */
    static float[] escalatorTierTint(int floorNumber) {
        if (floorNumber >= 81) {
            return ESCALATOR_TINT_UPPER;
        }
        if (floorNumber >= 51) {
            return ESCALATOR_TINT_MID;
        }
        return ESCALATOR_TINT_LOWER;
    }

    /**
     * エスカレーターの描画ティント（RGB）を返す（Issue #455 / #487）。
     * ボス未撃破による停止中は暗めの停止ティントを返す。
     */
    static float[] escalatorRenderTint(int floorNumber, boolean lockedByBoss) {
        if (lockedByBoss) {
            return ESCALATOR_TINT_LOCKED;
        }
        return escalatorTierTint(floorNumber);
    }

    /**
     * 案内所用：フロア内の2か所のエスカレーター（esc / stair 座標）のうち
     * 現在位置から最も近い方への差分 {dx, dy} を返す（Issue #455）。
     */
    static int[] nearestEscalatorOffset(Floor floor, int px, int py) {
        // Issue #800: ボス部屋の奥に出口がある階では、案内は奥の扉の方向を指す
        // （エスカレーター自体は扉の先にあるため、扉までの案内が導線になる）。
        if (floor.hasBossExitRoom) {
            return new int[]{floor.bossExitDoorX - px, floor.bossExitDoorY - py};
        }
        int dx1 = floor.escX - px;
        int dy1 = floor.escY - py;
        int cheb1 = Math.max(Math.abs(dx1), Math.abs(dy1));
        int manh1 = Math.abs(dx1) + Math.abs(dy1);

        int dx2 = floor.stairX - px;
        int dy2 = floor.stairY - py;
        int cheb2 = Math.max(Math.abs(dx2), Math.abs(dy2));
        int manh2 = Math.abs(dx2) + Math.abs(dy2);

        if (cheb2 < cheb1 || (cheb2 == cheb1 && manh2 < manh1)) {
            return new int[]{dx2, dy2};
        }
        return new int[]{dx1, dy1};
    }

    /** 地形スプライトをタイルの位置に描く（高さつきの立体物として）。 */
    private void drawTerrain(Floor.Tile t, int x, int y, float px, float py, float shade) {
        switch (t) {
            case WALL:
                // 壁は drawRenderable から1チップで描く（ここには来ない）
                break;
            case SHELF:
                // 書店は本棚、ブティック・雑貨屋・スーパー・施設は商品棚で使い分け（Issue #454）。
                // 家具は幅を1タイル（TILE px）に収める。高さは TILE=64 時代の
                // 値を TILE/64 で拡大したもの（本棚160x139→55、商品棚160x158→63）。
                // 幅がタイルをはみ出すと壁にめり込んだ不自然な表示になる
                // （2026-11-30、にゅーいちの指摘：描画を原理に沿って見直し）。
                if (LowerMallStyle.isVerticalSupermarketShelf(floor, x, y)) {
                    // 縦島は上から見下ろした棚（上面＋側面の商品）でタイル全面に描く（Issue #920）。
                    // 偶奇で上下反転し、同一商品列の繰り返し感を弱める（継ぎ目は鏡像でつながる）。
                    if ((y & 1) == 0) {
                        batch.draw(sprites.shelfVertical, px - TILE / 2f, py, TILE, TILE);
                    } else {
                        batch.draw(sprites.shelfVertical, px - TILE / 2f, py + TILE, TILE, -TILE);
                    }
                } else if (LowerMallStyle.isSupermarketShelf(floor, x, y)) {
                    // スーパー横島はハナ作専用棚（Issue #848）。幅1タイル・高さ76px。
                    drawAnchored(sprites.shelfSupermarket, px, py, 76 * TILE / 102f);
                } else if (LowerMallStyle.usesBookshelfForShelfTile(floor, x, y)) {
                    // シオリ新作（2026-12-14）、幅1タイル上限（高さ68px）
                    drawAnchored(sprites.bookshelf, px, py, 68 * TILE / 102f);
                } else {
                    drawAnchored(sprites.shelf, px, py, 63 * TILE / 102f); // シオリ新作、幅1タイル上限
                }
                break;
            case MACHINE:
                // Issue #695 中庸案A: ゲーム筐体を 0.87T(89px) → 0.95T(97px) に調整（幅約51px）。
                drawAnchored(sprites.arcade, px, py, 97 * TILE / 102f); // 案A: 0.95T
                break;
            case TABLE:
                // Issue #695 中庸案A: テーブルを 0.36T(37px) → 0.45T(46px) に調整（幅約62px）。
                // ※table単独のさらなる見直しは別比較で判断する。
                drawAnchored(sprites.table, px, py, 46 * TILE / 102f); // 案A: 0.45T
                break;
            case COUNTER:
                // Issue #716: 案内所の受付嬢が立っているマスだけテーブルを描画しない（COUNTER の通行不可判定は維持）。
                if (infoDeskNpc.isAt(x, y)) {
                    break;
                }
                // Issue #695 中庸案A: カウンターを 0.46T(47px) → 0.55T(56px) に調整（幅約90px）。
                drawAnchored(sprites.counter, px, py, 56 * TILE / 102f); // 案A: 0.55T
                break;
            case STAGE:
                // ステージ160x115→46（幅64.0、TILE=64時代の値）
                drawAnchored(sprites.stage, px, py, 45 * TILE / 102f); // 幅2タイル
                break;
            case SEAT:
                // ベンチはカナタ描き直し（2026-12-12）で横長（219x79）に
                // なったため、幅が1タイルに収まる高さに調整。
                drawAnchored(sprites.bench, px, py, 42 * TILE / 102f); // 背もたれ80cm
                break;
            case ESCALATOR:
            case STAIRS: {
                // Issue #455 / #487: 2か所ともエスカレーターへ統一し、ボス未撃破停止中または中層・上層で色味を変える
                float[] tint = escalatorRenderTint(floorNumber, isExitLockedByBoss());
                boolean tinted = tint != ESCALATOR_TINT_LOWER;
                if (tinted) {
                    batch.setColor(tint[0] * shade, tint[1] * shade, tint[2] * shade, 1f);
                }
                drawAnchored(sprites.escalator, px, py, 115 * TILE / 102f);
                if (tinted) {
                    batch.setColor(shade, shade, shade, 1f);
                }
                break;
            }
            case FLOOR:
            default:
                break;
        }
    }

    /** 床パス：タイルの床テクスチャだけを描く（batch.begin() の中で呼ぶこと）。
     * 壁タイルの下には床を描かない。未入室の部屋は暗色化し、それ以外は
     * 明るく描く。FLOORタイルのみに floorTint を掛ける
     * （地形タイルの床には掛けない。現行通り）。 */
    /** 床タイルのバリアント（0/1）。階シードと座標のハッシュで決める。
     * 階ごとにパターンが変わり、同じ階ではセルごとに安定する。
     * （2026-12-06、コード生成タイル v2。2バリアントを混ぜて
     * 床の繰り返し感を減らす） */
    private int floorVariant(int x, int y) {
        long h = floor.seed + (long) x * 0x9E3779B97F4A7C5L
                + (long) y * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return (int) (h & 1L);
    }

    /**
     * タイルの明るさ（2026-12-13決定）：画面に収まる領域は、到達済み
     * エリアについてはすべて明るく表示する。未到達タイルが距離に応じて
     * 徐々に暗くなるフェード（2026-12-12実装）は廃止した。
     * まだ入ったことのない部屋だけは暗くして、中身（敵・アイテム・家具）
     * が分からないようにする。ただし部屋を囲む壁タイル自体（外側の前面と
     * 上面）は明るく描く（2026-12-13指摘。壁の shade は collectRenderables
     * で 1.0 に固定）。敵・アイテム・小物は visited でも隠れる
     * （updateVisibility が未入室の部屋を記録しないため）。
     */
    private float roomShade(int x, int y) {
        return floor.isInUnenteredRoom(x, y) ? 0.05f : 1f;
    }

    /**
     * 暗いフロア用の画面端フェード（将来用・デフォルト無効）。
     * 現在左右のサイドUIにかかっている暗闇グラデーションを、暗い
     * フロアではより中央まで広げるイメージ（2026-12-13補足）。
     * 上下は暗くするか未決定のため実装しない。左右の広がり具合は
     * darkFloorEdgeFadeTiles（タイル数）で調整できる。中層以上の
     * 暗いフロアを作る場合は、このフラグ（またはフロア種別による
     * 判定）を有効にする。
     */
    private boolean darkFloorEdgeFade = false;
    private float darkFloorEdgeFadeTiles = 2f;

    /** 階層オーバーレイが描画対象を持つか判定する（単一ソース、Issue #432）。 */
    static boolean hasThemeOverlay(float[] overlay) {
        return overlay != null && overlay.length > 3 && overlay[3] > 0f;
    }

    /** 暗いフロア端フェードが描画対象を持つか判定する（単一ソース、Issue #432）。 */
    boolean hasDarkFloorEdgeFade() {
        return darkFloorEdgeFade;
    }

    /** 巨大ボス部位マーカーを描画すべき敵か判定する（単一ソース、Issue #432 / #775）。 */
    boolean isGiantPartMarkerVisible(Enemy e) {
        return showGiantPartMarkers && e != null && e.isGiant() && enemyVisible(e);
    }

    /** 可視状態の巨大ボスが1体以上いるか判定する（Issue #432）。 */
    boolean hasVisibleGiantPartMarker() {
        for (int i = 0; i < enemies.size(); i++) {
            if (isGiantPartMarkerVisible(enemies.get(i))) {
                return true;
            }
        }
        return false;
    }

    /** 地雷爆発の ShapeRenderer 演出がアクティブか判定する（単一ソース、Issue #432）。 */
    boolean hasActiveMineExplosions() {
        return !mineExplosions.isEmpty();
    }

    /** カート衝撃波の ShapeRenderer 演出がアクティブか判定する（単一ソース、Issue #432）。 */
    boolean hasActiveCartImpactShapeEffects() {
        return !cartImpactEffects.isEmpty();
    }

    /** 投擲衝撃波の ShapeRenderer 演出がアクティブか判定する（単一ソース、Issue #432）。 */
    boolean hasActiveThrowImpactShapeEffects() {
        return !throwImpactEffects.isEmpty();
    }

    /** ShapeRenderer で描く無テクスチャパーティクルか判定する（単一ソース、Issue #432）。 */
    static boolean isUntexturedParticle(Particle p) {
        return p != null && p.tex == null;
    }

    /** 無テクスチャパーティクルが1件以上あるか判定する（Issue #432）。 */
    boolean hasUntexturedParticles() {
        for (int i = 0; i < particles.size(); i++) {
            if (isUntexturedParticle(particles.get(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * ワールド ShapeRenderer パスの実行要否を判定する純粋ヘルパー（Issue #432）。
     * 全7要素のいずれかが有効な場合のみ true を返す。
     */
    static boolean needsWorldShapePass(boolean hasThemeOverlay,
            boolean hasDarkFloorEdgeFade,
            boolean hasVisibleGiantPartMarker,
            boolean hasActiveMineExplosions,
            boolean hasActiveCartImpactShapeEffects,
            boolean hasActiveThrowImpactShapeEffects,
            boolean hasUntexturedParticles) {
        return hasThemeOverlay
                || hasDarkFloorEdgeFade
                || hasVisibleGiantPartMarker
                || hasActiveMineExplosions
                || hasActiveCartImpactShapeEffects
                || hasActiveThrowImpactShapeEffects
                || hasUntexturedParticles;
    }

    /** 現在のワールド状態でワールド ShapeRenderer パスが必要か判定する（Issue #432）。 */
    boolean needsWorldShapePass() {
        return needsWorldShapePass(
                hasThemeOverlay(themeOverlay()),
                hasDarkFloorEdgeFade(),
                hasVisibleGiantPartMarker(),
                hasActiveMineExplosions(),
                hasActiveCartImpactShapeEffects(),
                hasActiveThrowImpactShapeEffects(),
                hasUntexturedParticles());
    }

    /**
     * ワールド ShapeRenderer パスを実行する（Issue #288 / Issue #432）。
     * 下層（1〜50F）の通常探索時など描画対象が1件もない空フレームでは、
     * GL ブレンド状態切替と ShapeRenderer の begin/end を丸ごとスキップする。
     *
     * @return ShapeRenderer パスを実行した場合 true、空フレームでスキップした場合 false
     */
    boolean drawWorldShapePass() {
        float[] ov = themeOverlay();
        boolean drawOverlay = hasThemeOverlay(ov);
        boolean drawEdgeFade = hasDarkFloorEdgeFade();
        boolean drawGiant = hasVisibleGiantPartMarker();
        boolean drawMines = hasActiveMineExplosions();
        boolean drawCartImpact = hasActiveCartImpactShapeEffects();
        boolean drawThrowImpact = hasActiveThrowImpactShapeEffects();
        boolean drawUntexturedParticles = hasUntexturedParticles();
        if (!needsWorldShapePass(drawOverlay, drawEdgeFade, drawGiant,
                drawMines, drawCartImpact, drawThrowImpact, drawUntexturedParticles)) {
            return false;
        }
        // 階層別の雰囲気オーバーレイ＋パーティクル（主人公中心の同心円状の光は廃止、Issue #288）
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        if (drawOverlay) {
            shapes.setColor(ov[0], ov[1], ov[2], ov[3]);
            shapes.rect(camera.position.x - VIEW_W / 2f, camera.position.y - VIEW_H / 2f,
                    VIEW_W, VIEW_H);
        }
        // 暗いフロア用の左右画面端フェード（将来用・デフォルト無効）
        if (drawEdgeFade) {
            drawDarkFloorEdgeFade();
        }
        if (drawGiant) {
            drawGiantPartMarkers();
        }
        // 地雷爆発の3x3範囲フラッシュ（Issue #160）
        if (drawMines) {
            drawMineExplosions();
        }
        // カートの敵衝突・壁衝突リング演出（Issue #249）
        if (drawCartImpact) {
            drawCartImpactShapeEffects();
        }
        if (drawThrowImpact) {
            drawThrowImpactShapeEffects();
        }
        // パーティクル（きらめき・撃破時の破片。霧はテクスチャ付きなので後で描く）
        if (drawUntexturedParticles) {
            for (int i = 0; i < particles.size(); i++) {
                Particle p = particles.get(i);
                if (!isUntexturedParticle(p)) {
                    continue;
                }
                float alpha = Math.max(0f, p.life / p.maxLife) * p.alpha;
                shapes.setColor(p.r, p.g, p.b, alpha);
                shapes.circle(tileX(p.x), tileY(p.y), p.size);
            }
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
        return true;
    }

    /** テスト用：暗いフロア端フェードフラグを切り替える（Issue #432）。 */
    void setDarkFloorEdgeFadeForTest(boolean enabled) {
        this.darkFloorEdgeFade = enabled;
    }

    /** テスト用：地雷爆発エフェクトを1件発生させる（Issue #432）。 */
    void triggerMineExplosionForTest(int x, int y) {
        this.mineExplosions.trigger(x, y);
    }

    /** テスト用：カート衝撃波エフェクトを1件追加する（Issue #432）。 */
    void addCartImpactEffectForTest(float x, float y, boolean enemyHit, float duration) {
        this.cartImpactEffects.add(new CartImpactEffect(x, y, enemyHit, duration));
    }

    /** テスト用：投擲衝撃波エフェクトを1件追加する（Issue #432）。 */
    void addThrowImpactEffectForTest(float x, float y, boolean targetHit, float duration) {
        this.throwImpactEffects.add(new ThrowImpactEffect(x, y, targetHit, duration));
    }

    /** テスト用：パーティクルを1件追加する（tex == null なら無テクスチャ、Issue #432）。 */
    void addParticleForTest(float x, float y, TextureRegion tex) {
        Particle p = new Particle();
        p.x = x;
        p.y = y;
        p.life = 0.5f;
        p.maxLife = 0.5f;
        p.size = 4f;
        p.r = 1f;
        p.g = 1f;
        p.b = 1f;
        p.alpha = 1f;
        p.tex = tex;
        this.particles.add(p);
    }

    /** テスト用：ワールド ShapeRenderer 対象エフェクトを一括クリアする（Issue #432）。 */
    void clearWorldShapeEffectsForTest() {
        this.darkFloorEdgeFade = false;
        this.mineExplosions.clear();
        this.cartImpactEffects.clear();
        this.throwImpactEffects.clear();
        this.particles.clear();
    }

    /** 左右の画面端フェードを描く（shapes.begin() の中で呼ぶこと）。
     * 無効時は何もしない。 */
    private void drawDarkFloorEdgeFade() {
        if (!hasDarkFloorEdgeFade()) {
            return;
        }
        float fade = darkFloorEdgeFadeTiles * TILE;
        float left = camera.position.x - DUNGEON_COLS * TILE / 2f;
        float right = camera.position.x + DUNGEON_COLS * TILE / 2f;
        float bottom = camera.position.y - VIEW_H / 2f;
        // 左・右の順に、端が濃く中央側が透明なグラデーション帯を描く。
        // ShapeRenderer.rect の頂点色は左下・右下・右上・左上の順。
        shapes.rect(left, bottom, fade, VIEW_H,
                FLOOR_EDGE_DARK, FLOOR_EDGE_CLEAR, FLOOR_EDGE_CLEAR, FLOOR_EDGE_DARK);
        shapes.rect(right - fade, bottom, fade, VIEW_H,
                FLOOR_EDGE_CLEAR, FLOOR_EDGE_DARK, FLOOR_EDGE_DARK, FLOOR_EDGE_CLEAR);
    }

    /**
     * 床本体をテクスチャ種別ごとに2パス分離して描画する（Issue #573 / #454 / #312）。
     * 床タイル同士は重ならないため描画結果は単一走査と完全一致し、
     * tilesAtlas と shopInteriorFloorAtlas の往復を最大2フラッシュへ削減する。
     */
    private void drawFloorBasePasses(int x0, int x1, int y0, int y1) {
        ensureLowerMallStyleCache();
        boolean hasShopInteriorFloor = false;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                Floor.Tile t = floor.tiles[x][y];
                if (t == Floor.Tile.WALL) {
                    continue;
                }
                if (lowerMallStyleCache.floorShopStyleAt(x, y) != null) {
                    hasShopInteriorFloor = true;
                    continue;
                }
                drawRegularFloorBase(x, y, t, floorVariant(x, y));
            }
        }
        if (!hasShopInteriorFloor) {
            return;
        }
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                Floor.Tile t = floor.tiles[x][y];
                if (t == Floor.Tile.WALL) {
                    continue;
                }
                LowerMallStyle.ShopInteriorStyle shopFloorStyle =
                        lowerMallStyleCache.floorShopStyleAt(x, y);
                if (shopFloorStyle == null) {
                    continue;
                }
                drawShopInteriorFloorBase(x, y, t, floorVariant(x, y), shopFloorStyle);
            }
        }
    }

    private void drawRegularFloorBase(int x, int y, Floor.Tile t, int variant) {
        float px = tileX(x);
        float py = tileY(y);
        LowerMallStyle.FloorZone zone = null;
        if (LowerMallStyle.isLowerTier(floorNumber)) {
            ensureLowerMallStyleCache();
            zone = lowerMallStyleCache.floorZoneAt(x, y);
        }
        TextureRegion floorTex = sprites.floorTexture(
                LowerMallStyle.floorTextureKind(floor, floorNumber, zone), variant);
        applyFloorBaseColor(x, y, t, false, zone);
        batch.draw(floorTex, px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private void drawShopInteriorFloorBase(int x, int y, Floor.Tile t, int variant,
                                           LowerMallStyle.ShopInteriorStyle shopFloorStyle) {
        float px = tileX(x);
        float py = tileY(y);
        TextureRegion floorTex = sprites.shopInteriorFloorTexture(shopFloorStyle.shopType, variant);
        applyFloorBaseColor(x, y, t, true, null);
        batch.draw(floorTex, px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private void applyFloorBaseColor(int x, int y, Floor.Tile t, boolean isShopInterior,
                                     LowerMallStyle.FloorZone zone) {
        if (floor.isInUnenteredRoom(x, y)) {
            // 未入室の部屋は暗くして中身を見せない（2026-12-13決定）。
            float shade = roomShade(x, y);
            batch.setColor(shade, shade, shade * 1.3f, 1f);
            return;
        }
        // 到達済みエリアは画面内すべて明るく表示する（未踏の廊下も明るい。
        // 敵・アイテム等の表示は visited で別途制御する）。
        if (t == Floor.Tile.FLOOR && floor.isSealedBossDoor(x, y)) {
            // Issue #800 / #801：封鎖・施錠中のボス部屋の扉は暗い赤灰色で
            // 「閉まっている」ことを見た目でも伝える。
            batch.setColor(0.42f, 0.30f, 0.34f, 1f);
        } else if (t == Floor.Tile.FLOOR && floor.doors[x][y]) {
            // 下層は場所カテゴリごとに床材・色調を差別化（Issue #454）
            // タスク44／Issue #148：ドアのタイルは金色の敷居色で目立たせる
            // （廊下側にあるため未入室の部屋の暗闇表示とは干渉しない）。
            float[] c = DOOR_FLOOR_TINT;
            batch.setColor(c[0], c[1], c[2], 1f);
        } else if (isShopInterior) {
            batch.setColor(1f, 1f, 1f, 1f);
        } else {
            float[] c = LowerMallStyle.floorTint(floor, floorNumber, zone);
            batch.setColor(c[0], c[1], c[2], 1f);
        }
    }

    /**
     * 出入口の目印（敷居ライン＋中央アクセント）と、壁／床の境界ラインを描く（Issue #148）。
     * 未入室の部屋（isInUnenteredRoom）は対象外とし、現行の暗闇表示と干渉しないようにする。
     */
    private void drawFloorVisualGuides(int x0, int x1, int y0, int y1) {
        Texture white = sprites.whitePixel;
        float half = TILE / 2f;
        float edge = 2.5f;
        float diamondRadius = 5f;
        float diamondSize = diamondRadius * 1.41421356f;
        float diamondHalf = diamondSize / 2f;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                if ((!floor.isWalkable(x, y) && !floor.isSealedBossDoor(x, y))
                        || floor.isInUnenteredRoom(x, y)) {
                    continue;
                }
                float px = tileX(x);
                float py = tileY(y);
                float left = px - half;
                float bottom = py - half;

                // 1. 壁に面する床タイルの辺へ細い暗色境界ラインを引き、壁／床の境目を明瞭にする。
                batch.setColor(0.05f, 0.06f, 0.14f, 0.52f);
                if (isWallOrOutside(x, y - 1)) {
                    batch.draw(white, left, py + half - edge, TILE, edge);
                }
                if (isWallOrOutside(x, y + 1)) {
                    batch.draw(white, left, bottom, TILE, edge);
                }
                if (isWallOrOutside(x - 1, y)) {
                    batch.draw(white, left, bottom, edge, TILE);
                }
                if (isWallOrOutside(x + 1, y)) {
                    batch.draw(white, px + half - edge, bottom, edge, TILE);
                }

                // 1b. 下層モールの床材境界トリム（通路↔店舗・施設などの床種切替をさりげなく明瞭化、Issue #454 / #586）。
                if (LowerMallStyle.isLowerTier(floorNumber) && !floor.doors[x][y]) {
                    ensureLowerMallStyleCache();
                    LowerMallStyle.FloorZone zone = lowerMallStyleCache.floorZoneAt(x, y);
                    batch.setColor(0.18f, 0.16f, 0.14f, 0.22f);
                    if (y > 0 && floor.isWalkable(x, y - 1) && !floor.isInUnenteredRoom(x, y - 1)
                            && lowerMallStyleCache.floorZoneAt(x, y - 1) != zone) {
                        batch.draw(white, left, py + half - 2f, TILE, 2f);
                    }
                    if (y + 1 < floor.h && floor.isWalkable(x, y + 1) && !floor.isInUnenteredRoom(x, y + 1)
                            && lowerMallStyleCache.floorZoneAt(x, y + 1) != zone) {
                        batch.draw(white, left, bottom, TILE, 2f);
                    }
                    if (x > 0 && floor.isWalkable(x - 1, y) && !floor.isInUnenteredRoom(x - 1, y)
                            && lowerMallStyleCache.floorZoneAt(x - 1, y) != zone) {
                        batch.draw(white, left, bottom, 2f, TILE);
                    }
                    if (x + 1 < floor.w && floor.isWalkable(x + 1, y) && !floor.isInUnenteredRoom(x + 1, y)
                            && lowerMallStyleCache.floorZoneAt(x + 1, y) != zone) {
                        batch.draw(white, px + half - 2f, bottom, 2f, TILE);
                    }
                }

                // 2. 出入口の目印：金色マット＋敷居バー＋中央ひし形アクセント。
                // 封鎖・施錠中のボス部屋の扉（#800 / #801）は灰色の横バーを
                // 3本描いてシャッターらしく見せる。
                if (floor.isSealedBossDoor(x, y)) {
                    batch.setColor(0.62f, 0.62f, 0.68f, 0.95f);
                    for (int bar = 0; bar < 3; bar++) {
                        float barY = bottom + TILE * (0.22f + 0.28f * bar);
                        batch.draw(white, left + 5f, barY, TILE - 10f, 4f);
                    }
                } else if (floor.doors[x][y]) {
                    boolean verticalPassage = isWallOrOutside(x - 1, y) && isWallOrOutside(x + 1, y);
                    batch.setColor(1f, 0.86f, 0.36f, 0.28f);
                    batch.draw(white, left + 4f, bottom + 4f, TILE - 8f, TILE - 8f);
                    batch.setColor(1f, 0.92f, 0.52f, 0.85f);
                    if (verticalPassage) {
                        batch.draw(white, left + 6f, py + half - 5f, TILE - 12f, 3f);
                        batch.draw(white, left + 6f, bottom + 2f, TILE - 12f, 3f);
                    } else {
                        batch.draw(white, left + 2f, bottom + 6f, 3f, TILE - 12f);
                        batch.draw(white, px + half - 5f, bottom + 6f, 3f, TILE - 12f);
                    }
                    // 中央アクセント（小さな金色マーカー：半径5pxのひし形を45度回転正方形で描画）
                    batch.setColor(1f, 0.96f, 0.72f, 0.90f);
                    batch.draw(white, px - diamondHalf, py - diamondHalf,
                            diamondHalf, diamondHalf, diamondSize, diamondSize,
                            1f, 1f, 45f, 0, 0, 1, 1, false, false);
                }
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private boolean isWallOrOutside(int x, int y) {
        if (x < 0 || x >= floor.w || y < 0 || y >= floor.h) {
            return true;
        }
        return floor.tiles[x][y] == Floor.Tile.WALL;
    }

    /** 滑る床の光沢オーバーレイ（床本体パスと分けてバッチ切替を減らす）。 */
    private void drawFloorSlipperyOverlay(int x, int y, int variant) {
        if (floor.tiles[x][y] != Floor.Tile.FLOOR
                || floor.isInUnenteredRoom(x, y)
                || !floor.slippery[x][y] || !floor.visited[x][y]) {
            return;
        }
        float px = tileX(x);
        float py = tileY(y);
        LowerMallStyle.FloorZone zone = null;
        if (LowerMallStyle.isLowerTier(floorNumber)) {
            ensureLowerMallStyleCache();
            zone = lowerMallStyleCache.floorZoneAt(x, y);
        }
        batch.setColor(0.65f, 0.85f, 1.0f, 0.45f);
        batch.draw(sprites.floorTexture(
                LowerMallStyle.floorTextureKind(floor, floorNumber, zone), variant),
                px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** 床ギミックのタイル画像描画（floor.gimmicks を直接走査し、床パスから分離）。 */
    private void drawFloorGimmicks(int x0, int x1, int y0, int y1) {
        for (int i = 0; i < floor.gimmicks.size(); i++) {
            Floor.Gimmick gimmick = floor.gimmicks.get(i);
            if (!gimmick.active) {
                continue;
            }
            int x = gimmick.x;
            int y = gimmick.y;
            if (x < x0 || x > x1 || y < y0 || y > y1) {
                continue;
            }
            if (floor.tiles[x][y] != Floor.Tile.FLOOR
                    || floor.isInUnenteredRoom(x, y) || !floor.visited[x][y]) {
                continue;
            }
            float px = tileX(x);
            float py = tileY(y);
            if (gimmick.kind == Floor.GimmickKind.SWITCH) {
                // スイッチ床の仮描画（2026-12-14決定）：色付き床。
                // 「？」記号はフォントテクスチャ切替を避けるため別パスでまとめて描く。
                float[] sc = switchColorRgb(gimmick.switchColor);
                LowerMallStyle.FloorZone zone = null;
                if (LowerMallStyle.isLowerTier(floorNumber)) {
                    ensureLowerMallStyleCache();
                    zone = lowerMallStyleCache.floorZoneAt(x, y);
                }
                TextureRegion floorTex = sprites.floorTexture(
                        LowerMallStyle.floorTextureKind(floor, floorNumber, zone), floorVariant(x, y));
                batch.setColor(sc[0], sc[1], sc[2], 0.85f);
                batch.draw(floorTex, px - TILE / 2f, py - TILE / 2f, TILE, TILE);
                batch.setColor(1f, 1f, 1f, 0.35f);
                batch.draw(floorTex, px - TILE * 0.32f, py - TILE * 0.32f,
                        TILE * 0.64f, TILE * 0.64f);
            } else {
                if (gimmick.kind == Floor.GimmickKind.WARP_ONEWAY) {
                    batch.setColor(0.55f, 1f, 0.75f, 1f);
                } else if (gimmick.kind == Floor.GimmickKind.WARP_RANDOM) {
                    batch.setColor(1f, 0.7f, 0.45f, 1f);
                } else {
                    batch.setColor(1f, 1f, 1f, 1f);
                }
                batch.draw(sprites.gimmickTexture(gimmick.kind),
                        px - TILE / 2f, py - TILE / 2f, TILE, TILE);
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    private final SwitchFloorLabelCache switchFloorLabelCache = new SwitchFloorLabelCache();

    /** スイッチ床の「？」記号の幅・高さをフォント参照ごとにキャッシュする（Issue #692）。 */
    static final class SwitchFloorLabelCache {
        private BitmapFont cachedFont;
        private float width;
        private float height;
        private boolean valid;

        void ensureMeasured(BitmapFont font, GlyphLayout layout) {
            if (valid && cachedFont == font) {
                return;
            }
            layout.setText(font, "?");
            cachedFont = font;
            width = layout.width;
            height = layout.height;
            valid = true;
        }

        float width() {
            return width;
        }

        float height() {
            return height;
        }
    }

    /** スイッチ床の「？」記号をまとめて描画する（フォントテクスチャ切替を1回に集約）。 */
    private void drawSwitchFloorLabels(int x0, int x1, int y0, int y1) {
        boolean colorReady = false;
        for (int i = 0; i < floor.gimmicks.size(); i++) {
            Floor.Gimmick gimmick = floor.gimmicks.get(i);
            if (!gimmick.active || gimmick.kind != Floor.GimmickKind.SWITCH) {
                continue;
            }
            int x = gimmick.x;
            int y = gimmick.y;
            if (x < x0 || x > x1 || y < y0 || y > y1) {
                continue;
            }
            if (floor.tiles[x][y] != Floor.Tile.FLOOR
                    || floor.isInUnenteredRoom(x, y) || !floor.visited[x][y]) {
                continue;
            }
            if (!colorReady) {
                switchFloorLabelCache.ensureMeasured(font, layout);
                font.setColor(Color.WHITE);
                colorReady = true;
            }
            font.draw(batch, "?", tileX(x) - switchFloorLabelCache.width() / 2f,
                    tileY(y) + switchFloorLabelCache.height() / 2f);
        }
    }

    private static final float[] SWITCH_COLOR_BLUE = {0.25f, 0.5f, 1f};
    private static final float[] SWITCH_COLOR_GREEN = {0.25f, 0.85f, 0.4f};
    private static final float[] SWITCH_COLOR_YELLOW = {0.95f, 0.85f, 0.2f};
    private static final float[] SWITCH_COLOR_PURPLE = {0.65f, 0.35f, 0.95f};
    private static final float[] SWITCH_COLOR_RED = {0.95f, 0.25f, 0.25f};

    private static final float[] GIMMICK_COLOR_SLIPPERY = {0.45f, 0.85f, 1f};
    private static final float[] GIMMICK_COLOR_ADHESIVE = {0.95f, 0.65f, 0.15f};
    private static final float[] GIMMICK_COLOR_MINE = {0.95f, 0.2f, 0.2f};
    private static final float[] GIMMICK_COLOR_SPIN = {0.7f, 0.4f, 0.95f};
    private static final float[] GIMMICK_COLOR_HEAL = {0.25f, 0.9f, 0.4f};
    private static final float[] GIMMICK_COLOR_DP = {1f, 0.45f, 0.8f};
    private static final float[] GIMMICK_COLOR_PITFALL = {0.1f, 0.1f, 0.15f};
    private static final float[] GIMMICK_COLOR_LAUNCH = {0.2f, 0.9f, 0.9f};
    private static final float[] GIMMICK_COLOR_WARP = {0.6f, 0.35f, 1f};

    /** スイッチ床の色（仮描画とミニマップで共通）。 */
    private static float[] switchColorRgb(Floor.SwitchColor color) {
        if (color == null) {
            return SWITCH_COLOR_YELLOW;
        }
        switch (color) {
            case BLUE:
                return SWITCH_COLOR_BLUE;
            case GREEN:
                return SWITCH_COLOR_GREEN;
            case YELLOW:
                return SWITCH_COLOR_YELLOW;
            case PURPLE:
                return SWITCH_COLOR_PURPLE;
            case RED:
            default:
                return SWITCH_COLOR_RED;
        }
    }

    /** 床ギミックのミニマップ表示色（タイル画像とは別に維持）。
     * スイッチ床は色そのものを表示する。 */
    static float[] gimmickColor(Floor.Gimmick gimmick) {
        if (gimmick.kind == Floor.GimmickKind.SWITCH) {
            return switchColorRgb(gimmick.switchColor);
        }
        switch (gimmick.kind) {
            case SLIPPERY:
                return GIMMICK_COLOR_SLIPPERY;
            case ADHESIVE:
                return GIMMICK_COLOR_ADHESIVE;
            case MINE:
                return GIMMICK_COLOR_MINE;
            case SPIN:
                return GIMMICK_COLOR_SPIN;
            case HEAL:
                return GIMMICK_COLOR_HEAL;
            case DP:
                return GIMMICK_COLOR_DP;
            case PITFALL:
                return GIMMICK_COLOR_PITFALL;
            case LAUNCH:
                return GIMMICK_COLOR_LAUNCH;
            case WARP:
            case WARP_ONEWAY:
            case WARP_RANDOM:
            default:
                return GIMMICK_COLOR_WARP;
        }
    }


    /** 壁に面する床タイルの辺に壁の影を描く（第2段階：床のオートタイル）。
     * 隣が壁（または範囲外）の辺だけに影を落とす。隣が床・家具・階段など
     * の辺には影を落とさない。角は2方向の影が重なって濃くなる。
     * 明るく表示される FLOOR タイルが対象（未入室の部屋の中は暗いので
     * 影は描かない）。影は1枚のアトラスから描くため、テクスチャ切替が
     * なくバッチが1回で済む（高速化、2026-11-30）。 */
    private void drawFloorWallShadow(int x, int y) {
        if (floor.tiles[x][y] != Floor.Tile.FLOOR
                || floor.isInUnenteredRoom(x, y)) {
            return;
        }
        float px = tileX(x);
        float py = tileY(y);
        if (isWallTile(x, y - 1)) {
            batch.draw(sprites.floorShadowRegion(0),
                    px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        }
        if (isWallTile(x + 1, y)) {
            batch.draw(sprites.floorShadowRegion(1),
                    px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        }
        if (isWallTile(x, y + 1)) {
            batch.draw(sprites.floorShadowRegion(2),
                    px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        }
        if (isWallTile(x - 1, y)) {
            batch.draw(sprites.floorShadowRegion(3),
                    px - TILE / 2f, py - TILE / 2f, TILE, TILE);
        }
    }

    /** renderables の startIndex 以降に同座標 (x, y) の要素が既に追加されているか。 */
    private boolean hasRenderableAt(int startIndex, int x, int y) {
        for (int i = startIndex; i < renderables.size(); i++) {
            Renderable existing = renderables.get(i);
            if (existing.x == x && existing.y == y) {
                return true;
            }
        }
        return false;
    }

    /** オブジェクトパス：壁・家具・小物・アイテム・敵・プレイヤーを
     * Renderable として1つの再利用リストに集める。描画位置・サイズ・色の
     * 見た目は現行と同一。未踏タイルの小物・アイテム・敵は描かない
     * （現行通り）。プレイヤーは常に描く。 */
    void collectRenderables(int x0, int x1, int y0, int y1) {
        renderables.clear();
        renderablePoolUsed = 0;
        ensureWallDeco();
        // 背の高い壁・家具・巨大ボスが画面端で欠けないよう余白を取ってカリングする。
        int rx0 = Math.max(0, x0 - 1);
        int rx1 = Math.min(floor.w - 1, x1 + 1);
        int ry0 = Math.max(0, y0 - 1);
        int ry1 = Math.min(floor.h - 1, y1 + 2);
        for (int y = ry0; y <= ry1; y++) {
            for (int x = rx0; x <= rx1; x++) {
                Floor.Tile t = floor.tiles[x][y];
                boolean visited = floor.visited[x][y];
                if (t == Floor.Tile.WALL) {
                    Renderable r = obtainRenderable();
                    r.kind = Renderable.KIND_WALL;
                    r.footX = tileX(x);
                    // 壁の足元はタイル中心。描画矩形の下端（タイル南縁）にすると
                    // 同じ行の壁が家具より後に描かれて（手前に来て）家具の
                    // はみ出し部分を覆い、壁にめり込んで見えるため。
                    // 家具・小物・敵・プレイヤーと同じくタイル中心を基準にする。
                    r.footY = tileY(y);
                    r.x = x;
                    r.y = y;
                    r.id = y * 10000 + x;
                    // 壁タイル自体は明るく描く（2026-12-13指摘）：未入室の
                    // 部屋でも、壁の外側（廊下側の前面）と上面は明るくて
                    // よい。暗くするのは部屋内部のタイルのみ。
                    r.shade = 1f;
                    renderables.add(r);
                } else if (t != Floor.Tile.FLOOR) {
                    // 家具・地形（SHELF/MACHINE/TABLE/COUNTER/STAGE/SEAT/ESCALATOR/STAIRS）
                    // 第3段階（マルチタイル、2026-11-30）：ステージは12x3の塊だが、
                    // ステージの絵は前面（赤い幕＋木のパネル）の1枚絵。3行すべてに
                    // 描くと幕が縦に3回並んでおかしい。南端の行だけが前面なので、
                    // 南隣がステージでないタイルだけを描く。北側の行は床
                    // （ステージの上面）が見えるだけで正しい。
                    if (t == Floor.Tile.STAGE && y + 1 < floor.h
                            && floor.tiles[x][y + 1] == Floor.Tile.STAGE) {
                        // 前面でない（北側の）ステージ行は描かない。
                    } else {
                        Renderable r = obtainRenderable();
                    r.kind = Renderable.KIND_TERRAIN;
                    r.footX = tileX(x);
                    // 家具の描画基準はタイル中心（drawAnchored の baseY）
                    r.footY = tileY(y);
                    r.x = x;
                    r.y = y;
                    r.id = y * 10000 + x;
                    r.shade = roomShade(x, y);
                    renderables.add(r);
                    }
                }
            }
        }
        // 装飾小物（床タイル＋探索済みのみ。タイル二重ループ外の直接走査で線形探索とイテレータ確保を削減）
        int propStart = renderables.size();
        for (int i = 0; i < props.size(); i++) {
            Prop prop = props.get(i);
            if (prop.x < rx0 || prop.x > rx1 || prop.y < ry0 || prop.y > ry1) {
                continue;
            }
            if (!floor.inBounds(prop.x, prop.y)
                    || floor.tiles[prop.x][prop.y] != Floor.Tile.FLOOR
                    || !floor.visited[prop.x][prop.y]) {
                continue;
            }
            if (hasRenderableAt(propStart, prop.x, prop.y)) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_TERRAIN;
            r.footX = tileX(prop.x);
            r.footY = tileY(prop.y);
            r.x = prop.x;
            r.y = prop.y;
            r.id = prop.y * 10000 + prop.x;
            r.prop = prop;
            renderables.add(r);
        }
        // アイテム（タイル種別問わず探索済みのみ。ショッピングカートは下の専用ループで追加する／Issue #249）
        // 同座標重複時（placeItemAtOrNear の満杯フォールバック）は現行の先頭1件返却と等価に1件のみ描画する。
        int itemStart = renderables.size();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (it.x < rx0 || it.x > rx1 || it.y < ry0 || it.y > ry1) {
                continue;
            }
            if (!floor.inBounds(it.x, it.y) || !floor.visited[it.x][it.y]) {
                continue;
            }
            if (hasRenderableAt(itemStart, it.x, it.y)) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_ITEM;
            r.footX = tileX(it.x);
            r.footY = tileY(it.y);
            r.x = it.x;
            r.y = it.y;
            r.id = it.y * 10000 + it.x;
            r.item = it;
            renderables.add(r);
        }
        for (int i = 0; i < floor.spanningSprites.size(); i++) {
            Floor.SpanningSprite s = floor.spanningSprites.get(i);
            if (s == null || s.layer != Floor.SpanningLayer.OBJECT) {
                continue;
            }
            if (!isSpanningSpriteInView(s, rx0, rx1, ry0, ry1)) {
                continue;
            }
            if (!isSpanningSpriteVisited(floor, s)) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_SPANNING_SPRITE;
            r.footX = spanningSpriteFootX(s);
            r.footY = spanningSpriteFootY(s);
            r.x = s.x;
            r.y = s.southY();
            r.id = 300000 + i;
            r.shade = spanningSpriteRoomShade(floor, s);
            r.spanningSprite = s;
            renderables.add(r);
        }
        for (int i = 0; i < floor.carts.size(); i++) {
            Floor.Cart c = floor.carts.get(i);
            ProjectileAndCartLogic.CartPushAnim anim = findCartAnim(c);
            float crx = anim != null ? anim.renderX() : c.x;
            float cry = anim != null ? anim.renderY() : c.y;
            int tx = Math.max(0, Math.min(floor.w - 1, Math.round(crx)));
            int ty = Math.max(0, Math.min(floor.h - 1, Math.round(cry)));
            if (!floor.visited[tx][ty] && !floor.visited[c.x][c.y]) {
                continue;
            }
            if (tx < rx0 - 1 || tx > rx1 + 1 || ty < ry0 - 1 || ty > ry1 + 1) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_CART;
            r.footX = tileX(crx);
            r.footY = tileY(cry);
            r.x = tx;
            r.y = ty;
            r.id = 200000 + i;
            r.shade = roomShade(tx, ty);
            r.cart = c;
            renderables.add(r);
        }
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (!enemyVisible(e)) {
                continue;
            }
            if (e.x + e.tileWidth() - 1 < rx0 || e.x > rx1
                    || e.y + e.tileHeight() - 1 < ry0 || e.y > ry1) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_ENEMY;
            r.footX = tileX(e.rx + (e.tileWidth() - 1) / 2f);
            r.footY = tileY(e.ry + e.tileHeight() - 1);
            r.x = e.x;
            r.y = e.y + e.tileHeight() - 1;
            r.id = i;
            r.enemy = e;
            renderables.add(r);
        }
        List<DepositNpc.FloorNpc> npcs = depositNpcs.floorNpcs();
        for (int i = 0; i < npcs.size(); i++) {
            DepositNpc.FloorNpc npc = npcs.get(i);
            if (!floor.inBounds(npc.x, npc.y) || !floor.visited[npc.x][npc.y]) {
                continue;
            }
            if (npc.x < rx0 || npc.x > rx1 || npc.y < ry0 || npc.y > ry1) {
                continue;
            }
            Renderable r = obtainRenderable();
            r.kind = Renderable.KIND_NPC;
            r.footX = tileX(npc.x);
            r.footY = tileY(npc.y);
            r.x = npc.x;
            r.y = npc.y;
            r.id = i;
            r.npc = npc;
            renderables.add(r);
        }
        if (infoDeskNpc.isPresent()) {
            int rcx = infoDeskNpc.x();
            int rcy = infoDeskNpc.y();
            if (floor.inBounds(rcx, rcy) && floor.visited[rcx][rcy]
                    && rcx >= rx0 && rcx <= rx1 && rcy >= ry0 && rcy <= ry1) {
                Renderable r = obtainRenderable();
                r.kind = Renderable.KIND_RECEPTIONIST;
                r.footX = tileX(rcx);
                r.footY = tileY(rcy);
                r.x = rcx;
                r.y = rcy;
                r.id = 0;
                renderables.add(r);
            }
        }
        Renderable p = obtainRenderable();
        p.kind = Renderable.KIND_PLAYER;
        p.footX = tileX(playerRx);
        p.footY = tileY(playerRy);
        p.x = playerX;
        p.y = playerY;
        p.id = 0;
        renderables.add(p);
    }

    /** Renderable 1つに対応する足元影の幅を返す。影を描かない種別は 0f（Issue #354）。 */
    static float shadowWidthForRenderable(Renderable r) {
        if (r == null) {
            return 0f;
        }
        switch (r.kind) {
            case Renderable.KIND_ENEMY:
                if (r.enemy == null) {
                    return 0f;
                }
                return r.enemy.isGiant() ? TILE * 1.6f
                        : r.enemy.isBoss ? TILE * 0.875f : TILE * 0.625f;
            case Renderable.KIND_NPC:
                return r.npc != null ? TILE * 0.625f : 0f;
            case Renderable.KIND_PLAYER:
                return TILE * 0.625f;
            default:
                return 0f;
        }
    }

    /**
     * (a4) キャラ足元影パス（Issue #354）：
     * {@code collectRenderables()} で収集した敵・NPC・主人公の足元影を
     * {@code sprites.shadow} 1枚でまとめて描画し、キャラ1体ごとのテクスチャ切替フラッシュを削減する。
     */
    void drawRenderableShadows() {
        batch.setColor(1f, 1f, 1f, 1f);
        for (int i = 0; i < renderables.size(); i++) {
            Renderable r = renderables.get(i);
            float shadowW = shadowWidthForRenderable(r);
            if (shadowW > 0f) {
                sprites.drawShadow(batch, r.footX, r.footY, shadowW);
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** 複数マス画像の描画矩形計算用バッファ（フレーム内GC回避、Issue #534）。 */
    private final float[] spanningDrawRectBuf = new float[4];

    /** 複数マス画像の占有矩形がカリング範囲 [rx0..rx1] x [ry0..ry1] と交差するか（Issue #534）。 */
    static boolean isSpanningSpriteInView(Floor.SpanningSprite s, int rx0, int rx1, int ry0, int ry1) {
        return s != null
                && s.x + s.tileW - 1 >= rx0 && s.x <= rx1
                && s.y + s.tileH - 1 >= ry0 && s.y <= ry1;
    }

    /** 複数マス画像の占有マスのうち1マスでも既踏なら true（Issue #534）。 */
    static boolean isSpanningSpriteVisited(Floor floor, Floor.SpanningSprite s) {
        if (floor == null || s == null) {
            return false;
        }
        for (int ty = s.y; ty < s.y + s.tileH; ty++) {
            for (int tx = s.x; tx < s.x + s.tileW; tx++) {
                if (floor.inBounds(tx, ty) && floor.visited[tx][ty]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 複数マス画像の明度。全マスが未入室部屋のときのみ暗色（0.05f）、1マスでも入室済み／廊下なら通常（1f）（Issue #534）。 */
    static float spanningSpriteRoomShade(Floor floor, Floor.SpanningSprite s) {
        if (floor == null || s == null) {
            return 1f;
        }
        boolean anyInBounds = false;
        for (int ty = s.y; ty < s.y + s.tileH; ty++) {
            for (int tx = s.x; tx < s.x + s.tileW; tx++) {
                if (floor.inBounds(tx, ty)) {
                    anyInBounds = true;
                    if (!floor.isInUnenteredRoom(tx, ty)) {
                        return 1f;
                    }
                }
            }
        }
        return anyInBounds ? 0.05f : 1f;
    }

    /** 複数マス画像の足元X（フットプリント横中央、Issue #534）。 */
    static float spanningSpriteFootX(Floor.SpanningSprite s) {
        return tileX(s.x + (s.tileW - 1) / 2f);
    }

    /** 複数マス画像の足元Y（フットプリント南端行＋footOffsetY、Issue #534）。 */
    static float spanningSpriteFootY(Floor.SpanningSprite s) {
        return tileY(s.y + s.tileH - 1) + s.footOffsetY;
    }

    /**
     * SpanningSprite 描画時の高さ上限倍率（TILE 比、Issue #695 中庸案A）。
     * 0f 以下は上限なし（未知キー・テスト用スプライト等）。
     * 主人公・敵の 1.00T 基準を維持し、ブティック以外の店舗（書店・雑貨・カフェ）も含む
     * 全14種で店舗間のスケール感を揃える。
     */
    static float spanningSpriteMaxHeightFactor(String spriteKey) {
        if (spriteKey == null) {
            return 0f;
        }
        switch (spriteKey) {
            // 試着室カーテン（案A: 1.25T）
            case "boutique_curtain":
                return 1.25f;
            // 棚・ラック・マネキン・雑誌・文具・ぬいぐるみ系（案A: 1.05T）
            case "boutique_mannequin":
            case "boutique_rack":
            case "boutique_bag_shelf":
            case "boutique_shoe_shelf":
            case "bookstore_shelf":
            case "bookstore_magazine":
            case "general_plush":
            case "general_stationery":
            case "general_shelf":
                return 1.05f;
            // 2タイル幅ショーケース（低くしすぎると幅が痩せすぎるため 0.95T）
            case "cafe_cake_case":
                return 0.95f;
            // 2タイル幅カウンター（通常カウンター0.55Tより大きく2Tの厚み感を保つ 0.85T）
            case "cafe_counter":
                return 0.85f;
            // 2タイル幅テーブル（案A: 0.80T）
            case "cafe_table":
            case "bookstore_table":
                return 0.80f;
            // スーパー棚系（エンドキャップ・冷蔵ケース）は棚系と同じ1.05T。
            case "supermarket_endcap":
            case "supermarket_fridge":
                return 1.05f;
            // 青果平台（2タイル）はショーケースと同じ0.95T。
            case "supermarket_produce":
                return 0.95f;
            // 洗面台（鏡付き）は試着室カーテンと同じ1.25T、便器は0.85T。
            case "toilet_sink":
                return 1.25f;
            case "toilet_bowl":
                return 0.85f;
            // ゲームセンター筐体3種は筐体らしく1.15T。
            case "gamecenter_crane":
            case "gamecenter_medal":
            case "gamecenter_purikura":
                return 1.15f;
            default:
                return 0f;
        }
    }

    /**
     * 複数マス画像のワールド描画矩形 [x, y, w, h] を計算して {@code outRect} に書き込む（Issue #534 / #695）。
     * 幅は {@code tileW * TILE} を上限とし、{@link #spanningSpriteMaxHeightFactor(String)} による高さ上限を
     * アスペクト比維持のまま適用し、南端行の下辺を基準に上方へ伸ばす。
     */
    static boolean computeSpanningSpriteDrawRect(Floor.SpanningSprite s, int regionW, int regionH, float[] outRect) {
        if (s == null || regionW <= 0 || regionH <= 0 || outRect == null || outRect.length < 4) {
            return false;
        }
        float drawW = s.tileW * TILE;
        float drawH = drawW * regionH / (float) regionW;
        float maxHeightFactor = spanningSpriteMaxHeightFactor(s.spriteKey);
        if (maxHeightFactor > 0f) {
            float maxH = maxHeightFactor * TILE;
            if (drawH > maxH) {
                drawH = maxH;
                drawW = drawH * regionW / (float) regionH;
            }
        }
        float footX = spanningSpriteFootX(s);
        float footY = spanningSpriteFootY(s);
        outRect[0] = footX - drawW / 2f;
        outRect[1] = footY - TILE / 2f;
        outRect[2] = drawW;
        outRect[3] = drawH;
        return true;
    }

    /** 複数マス画像を描画する（単純上書き・カリングなし、未入室暗色化・色リセット付き、Issue #534）。 */
    private void drawSpanningSprite(Floor.SpanningSprite s, float shade) {
        if (s == null || sprites == null) {
            return;
        }
        TextureRegion tex = sprites.spanningSpriteTexture(s.spriteKey);
        if (tex == null) {
            return;
        }
        if (computeSpanningSpriteDrawRect(
                s, tex.getRegionWidth(), tex.getRegionHeight(), spanningDrawRectBuf)) {
            if (shade < 1f) {
                batch.setColor(shade, shade, shade * 1.3f, 1f);
            } else {
                batch.setColor(1f, 1f, 1f, 1f);
            }
            batch.draw(tex, spanningDrawRectBuf[0], spanningDrawRectBuf[1],
                    spanningDrawRectBuf[2], spanningDrawRectBuf[3]);
            batch.setColor(1f, 1f, 1f, 1f);
        }
    }

    /**
     * ソート済み renderables の start 位置から始まる「同一 footY の連続 KIND_WALL ラン」の
     * 排他的終端インデックスを返す（Issue #927）。
     * 異なる footY（別タイル行）の壁は前後関係（Yソート）を保つため別ランに分ける。
     */
    static int findWallRunEnd(java.util.List<Renderable> list, int start) {
        float runFootY = list.get(start).footY;
        int end = start + 1;
        int n = list.size();
        while (end < n) {
            Renderable next = list.get(end);
            if (next.kind != Renderable.KIND_WALL || Float.compare(next.footY, runFootY) != 0) {
                break;
            }
            end++;
        }
        return end;
    }

    /**
     * ソート済み renderables を描画する（batch.begin() の中で呼ぶこと）。
     * 同一 Y 行の連続する壁（KIND_WALL）は {@link #drawWallRun(int, int)} でまとめて描き、
     * 店舗内壁の tilesAtlas ⇔ shopInteriorWallAtlas テクスチャ往復（flush）を圧縮する（Issue #927）。
     */
    void drawRenderables(float bob) {
        int n = renderables.size();
        int i = 0;
        while (i < n) {
            Renderable r = renderables.get(i);
            if (r.kind == Renderable.KIND_WALL) {
                int end = findWallRunEnd(renderables, i);
                drawWallRun(i, end);
                i = end;
            } else {
                drawRenderable(r, bob);
                i++;
            }
        }
    }

    /** Renderable 1つを既存の描画メソッドで描く（batch.begin() の中で呼ぶこと）。
     * 未入室の部屋の家具は暗色化する（壁は明るいまま）。 */
    private void drawRenderable(Renderable r, float bob) {
        if (r.shade < 1f) {
            batch.setColor(r.shade, r.shade, r.shade * 1.3f, 1f);
        }
        switch (r.kind) {
            case Renderable.KIND_ITEM:
                drawItem(r.item);
                break;
            case Renderable.KIND_WALL:
                drawWall(r.x, r.y, tileX(r.x), tileY(r.y));
                break;
            case Renderable.KIND_TERRAIN:
                if (r.prop != null) {
                    drawProp(r.prop, tileX(r.x), tileY(r.y));
                } else {
                    drawTerrain(floor.tiles[r.x][r.y], r.x, r.y, tileX(r.x), tileY(r.y), r.shade);
                }
                break;
            case Renderable.KIND_SPANNING_SPRITE:
                drawSpanningSprite(r.spanningSprite, r.shade);
                break;
            case Renderable.KIND_ENEMY:
                drawCharacter(r.enemy);
                break;
            case Renderable.KIND_NPC:
                drawNpc(r.npc);
                break;
            case Renderable.KIND_RECEPTIONIST:
                drawReceptionist();
                break;
            case Renderable.KIND_CART:
                drawCart(r.cart, r.footX, r.footY);
                break;
            case Renderable.KIND_PLAYER:
            default:
                drawPlayer(bob);
                break;
        }
        if (r.shade < 1f) {
            batch.setColor(1f, 1f, 1f, 1f);
        }
    }

    /** 壁を描く（batch.begin() の中で呼ぶこと）。
     * 壁は常に「高い壁」として、上面64px＋前面48pxの全112pxを描く。
     * 壁チップはタイルより背が高く（幅64×高さ112）、下端をタイルの
     * 下端に合わせて上に48pxはみ出す。チップの上部が壁の上面
     * （薄茶タイル）、下部が壁の前面（赤レンガ）。3/4 view では
     * 「立つものは上面＋前面に分けて設計する」のが共通の定石
     * （Gridwright「3/4 View」、RPGツクールMZ A4壁チップ、
     * research_notes/top-down-oblique-perspective-20261127-1629/report.md §3.2）。
     * 壁の比率は Q4・決定54（2026-11-29）で代替案（前面48px・上面64px）。
     * 壁は床より高い。3/4見下ろしでは、高い物は手前の物に重なって
     * 描かれるのが正しい。壁の上面は北隣のタイルに48pxはみ出し、
     * その床の上に描かれる。ドアの開口部（北隣が床の壁）も同じで、
     * 上面が開口部の床の下部を覆うが、通行可能で、開口部として
     * 読める。前面だけを描いて上面を切り詰めると、壁の断面が床より
     * 後ろに描かれる不自然な表示になる。旧front-only（北隣が通路・
     * 階段のとき上面を描かない）と16px継ぎ足しは帳尻合わせだった
     * ため廃止した（2026-11-30、にゅーいちの指摘：描画を原理に
     * 沿って見直し）。床は先に描き終わっているため、はみ出し部分が
     * 北隣の床の上に描かれても問題ない。
     * 壁の北側に立つキャラの下半身が壁の上面に隠れるのは、壁が手前に
     * あるための正しい結果（足元Yソートで壁がキャラより後に描かれる）。 */
    /** 壁タイルが壁かどうか（範囲外は壁とみなす。地図の端で上面に
     * 偽の露出辺を作らないため）。 */
    private boolean isWallTile(int x, int y) {
        return !floor.inBounds(x, y) || floor.tiles[x][y] == Floor.Tile.WALL;
    }

    /** 壁のオートタイル用マスク。上面の露出辺をビットで表す。
     * ビット0=北が露出、ビット1=東が露出、ビット2=西が露出。
     * 南は上面と前面の色の境目で既に分かるため使わない。
     * （2026-11-30、第1段階：壁のオートタイル。Wang 4-bit の考え方。
     * 隣が壁なら上面はつながるため暗くしない。隣が床なら露出辺を暗くする） */
    private int wallAutoMask(int x, int y) {
        int mask = 0;
        if (!isWallTile(x, y - 1)) {
            mask |= 1;
        }
        if (!isWallTile(x + 1, y)) {
            mask |= 2;
        }
        if (!isWallTile(x - 1, y)) {
            mask |= 4;
        }
        return mask;
    }

    /**
     * 同一 Y 行の連続する壁ラン [start, end) をテクスチャ種別ごとに最大3パスで描く（Issue #927）。
     * 同一 Y 行の壁タイル同士は横幅 TILE 内に収まり互いに重ならないため、
     * 「パス1: 通常壁(本体+装飾+デカール)＋店舗内壁の上面（tilesAtlas）」
     * →「パス2: 店舗内壁の前面（shopInteriorWallAtlas）」
     * →「パス3: 店舗内壁の装飾+デカール（tilesAtlas）」
     * の順に分離しても見た目は 1px も変わらず、1行あたり 2×N 回のテクスチャ切替を最大 2〜3 回へ圧縮できる。
     */
    private void drawWallRun(int start, int end) {
        ensureLowerMallStyleCache();
        ensureWallDeco();
        float[] topTint = LowerMallStyle.wallTopTint(floorNumber);
        boolean hasShopWall = false;
        boolean hasShopWallOverlay = false;

        // パス1: tilesAtlas（通常壁の本体＋装飾＋デカール、および店舗内壁の上面）
        for (int i = start; i < end; i++) {
            Renderable r = renderables.get(i);
            int x = r.x;
            int y = r.y;
            float px = tileX(x);
            float py = tileY(y);
            if (floor.tiles[x][y] == Floor.Tile.WALL) {
                int mask = wallAutoMask(x, y);
                float left = px - TILE / 2f;
                float bottom = py - TILE / 2f;
                LowerMallStyle.ShopInteriorStyle shopWallStyle = lowerMallStyleCache.wallShopStyleAt(x, y);
                if (shopWallStyle != null) {
                    hasShopWall = true;
                    batch.setColor(topTint[0], topTint[1], topTint[2], 1f);
                    batch.draw(sprites.wallAutoTopTexture(mask),
                            left, bottom + WALL_FRONT_H, TILE, WALL_TOP_H);
                    if (hasWallOverlay(x, y, shopWallStyle)) {
                        hasShopWallOverlay = true;
                    }
                } else {
                    drawRegularWallBase(x, y, mask, left, bottom, topTint);
                    batch.setColor(Color.WHITE);
                    drawWallOverlay(x, y, px, py, null);
                }
            } else {
                batch.setColor(Color.WHITE);
                drawWallOverlay(x, y, px, py, null);
            }
        }
        batch.setColor(Color.WHITE);

        if (!hasShopWall) {
            return;
        }

        // パス2: shopInteriorWallAtlas（店舗内壁の前面をまとめて描画）
        for (int i = start; i < end; i++) {
            Renderable r = renderables.get(i);
            int x = r.x;
            int y = r.y;
            if (floor.tiles[x][y] != Floor.Tile.WALL) {
                continue;
            }
            LowerMallStyle.ShopInteriorStyle shopWallStyle = lowerMallStyleCache.wallShopStyleAt(x, y);
            if (shopWallStyle == null) {
                continue;
            }
            float left = tileX(x) - TILE / 2f;
            float bottom = tileY(y) - TILE / 2f;
            batch.draw(sprites.shopInteriorWallTexture(shopWallStyle.shopType),
                    left, bottom, TILE, WALL_FRONT_H);
        }

        if (!hasShopWallOverlay) {
            return;
        }

        // パス3: tilesAtlas（店舗内壁の装飾・デカールを前面の上に重ねて描画）
        for (int i = start; i < end; i++) {
            Renderable r = renderables.get(i);
            int x = r.x;
            int y = r.y;
            if (floor.tiles[x][y] != Floor.Tile.WALL) {
                continue;
            }
            LowerMallStyle.ShopInteriorStyle shopWallStyle = lowerMallStyleCache.wallShopStyleAt(x, y);
            if (shopWallStyle == null) {
                continue;
            }
            drawWallOverlay(x, y, tileX(x), tileY(y), shopWallStyle);
        }
    }

    /** 通常壁（非店舗内壁）の本体を tilesAtlas で描く。 */
    private void drawRegularWallBase(int x, int y, int mask, float left, float bottom, float[] topTint) {
        LowerMallStyle.WallZone wallZone = lowerMallStyleCache.wallZoneAt(x, y);
        float[] frontTint = LowerMallStyle.wallTint(floorNumber, wallZone);
        if (topTint == frontTint) {
            batch.setColor(topTint[0], topTint[1], topTint[2], 1f);
            batch.draw(sprites.wallAutoTexture(mask), left, bottom, TILE, WALL_H);
        } else {
            batch.setColor(topTint[0], topTint[1], topTint[2], 1f);
            batch.draw(sprites.wallAutoTopTexture(mask),
                    left, bottom + WALL_FRONT_H, TILE, WALL_TOP_H);
            batch.setColor(frontTint[0], frontTint[1], frontTint[2], 1f);
            batch.draw(sprites.wallAutoFrontTexture(mask),
                    left, bottom, TILE, WALL_FRONT_H);
        }
    }

    /** 指定壁タイルに装飾または通常パスデカール（袖看板オーバーレイ除く）が描かれるかを返す。 */
    boolean hasWallOverlay(int x, int y, LowerMallStyle.ShopInteriorStyle shopWallStyle) {
        int kind = wallDecoKind[x][y];
        if (shouldDrawWallDeco(shopWallStyle, kind)) {
            return true;
        }
        int decal = wallDecalKind[x][y];
        return decal >= 0 && !shouldDrawShopSignAsOverlay(floor, x, y, decal);
    }

    /** 壁の装飾帯および通常パスデカールを tilesAtlas で描く（batch color は WHITE 前提）。 */
    private void drawWallOverlay(int x, int y, float px, float py,
            LowerMallStyle.ShopInteriorStyle shopWallStyle) {
        int kind = wallDecoKind[x][y];
        if (shouldDrawWallDeco(shopWallStyle, kind)) {
            batch.draw(sprites.wallDecoTexture(kind, wallDecoSlice[x][y]),
                    px - TILE / 2f, py - TILE / 2f, TILE, WALL_DECO_H);
        }
        // 壁デカール（ポスター等）。下層は現代版、中層以上は旧版。
        // 壁は未入室の部屋でも明るいため、デカールも暗闇に追従して明るい。
        int decal = wallDecalKind[x][y];
        if (decal >= 0 && !shouldDrawShopSignAsOverlay(floor, x, y, decal)) {
            computeWallDecalBounds(decal, px, py, tmpWallDecalRect);
            batch.draw(sprites.wallDecalTexture(floorNumber <= 50, decal),
                    tmpWallDecalRect[0], tmpWallDecalRect[1],
                    tmpWallDecalRect[2], tmpWallDecalRect[3]);
        }
    }

    /** 壁を描く。隣で変わる上面バリアント（オートタイル）を選ぶ。
     * 壁装飾のある壁では、通常壁の上に装飾帯（下端76px＝前面全体）を重ねる。
     * 装飾帯だけだと上面が欠けて浮いて見えるため、上面は通常壁を残す。
     * 壁は未入室の部屋でも明るく描く（shade は常に1.0）。 */
    private void drawWall(int x, int y, float px, float py) {
        LowerMallStyle.ShopInteriorStyle shopWallStyle = null;
        if (floor.tiles[x][y] == Floor.Tile.WALL) {
            // 下層は上面（基礎部分）をフロア共通の wallAuto＋基本tintに統一し、
            // 前面のみ店種別／区画別で描き分ける2層描画（Issue #148, #454, #586, #705）。
            ensureLowerMallStyleCache();
            int mask = wallAutoMask(x, y);
            float left = px - TILE / 2f;
            float bottom = py - TILE / 2f;
            float[] topTint = LowerMallStyle.wallTopTint(floorNumber);
            shopWallStyle = lowerMallStyleCache.wallShopStyleAt(x, y);
            if (shopWallStyle != null) {
                batch.setColor(topTint[0], topTint[1], topTint[2], 1f);
                batch.draw(sprites.wallAutoTopTexture(mask),
                        left, bottom + WALL_FRONT_H, TILE, WALL_TOP_H);
                batch.setColor(Color.WHITE);
                batch.draw(sprites.shopInteriorWallTexture(shopWallStyle.shopType),
                        left, bottom, TILE, WALL_FRONT_H);
            } else {
                drawRegularWallBase(x, y, mask, left, bottom, topTint);
                batch.setColor(Color.WHITE);
            }
        }
        ensureWallDeco();
        drawWallOverlay(x, y, px, py, shopWallStyle);
    }

    /**
     * 壁装飾（商品棚）を描画するか判定する（Issue #583）。
     * 下層テナント店舗の店種別壁紙が描かれる北側内壁では、全面を覆ってしまう
     * DECO_SUPERMARKET（商品棚セット絵）のみ描画をスキップする。
     * 配置データ自体は残すため computeWallDecals() の汎用デカール流入も防げる。
     */
    static boolean shouldDrawWallDeco(LowerMallStyle.ShopInteriorStyle shopWallStyle, int decoKind) {
        return decoKind >= 0 && !(shopWallStyle != null && decoKind == DECO_SUPERMARKET);
    }

    /**
     * 壁デカールの描画矩形（{x, y, width, height}）を計算する（Issue #477, #815, #896）。
     * 店種別看板（DECAL_SIGN_BOUTIQUE〜BOOKSTORE）は半分サイズ（0.5倍）で壁前面の上端・横中央、
     * 全ポスター系（DECAL_POSTER, DECAL_POSTER_BOUTIQUE〜BOOKSTORE）は POSTER_DECAL_SCALE（0.75倍）、
     * 汎用看板（DECAL_SIGN）は GENERIC_SIGN_DECAL_SCALE（0.45倍）で壁前面の横中央・中央〜やや上、
     * それ以外（ショーウィンドウ・窓等）は全面（TILE × WALL_DECO_H）に配置する。
     */
    static void computeWallDecalBounds(int decalKind, float px, float py, float[] outRect) {
        float baseX = px - TILE / 2f;
        float baseY = py - TILE / 2f;
        if (LowerMallStyle.isShopSignDecal(decalKind)) {
            float w = TILE * SHOP_SIGN_DECAL_SCALE;
            float h = WALL_DECO_H * SHOP_SIGN_DECAL_SCALE;
            outRect[0] = baseX + (TILE - w) * 0.5f;
            outRect[1] = baseY + WALL_DECO_H - h;
            outRect[2] = w;
            outRect[3] = h;
        } else if (LowerMallStyle.isPosterDecal(decalKind)) {
            float w = TILE * POSTER_DECAL_SCALE;
            float h = WALL_DECO_H * POSTER_DECAL_SCALE;
            outRect[0] = baseX + (TILE - w) * 0.5f;
            outRect[1] = baseY + (WALL_DECO_H - h) * POSTER_AND_SIGN_DECAL_Y_ANCHOR;
            outRect[2] = w;
            outRect[3] = h;
        } else if (decalKind == DECAL_SIGN) {
            float w = TILE * GENERIC_SIGN_DECAL_SCALE;
            float h = WALL_DECO_H * GENERIC_SIGN_DECAL_SCALE;
            outRect[0] = baseX + (TILE - w) * 0.5f;
            outRect[1] = baseY + (WALL_DECO_H - h) * POSTER_AND_SIGN_DECAL_Y_ANCHOR;
            outRect[2] = w;
            outRect[3] = h;
        } else {
            outRect[0] = baseX;
            outRect[1] = baseY;
            outRect[2] = TILE;
            outRect[3] = WALL_DECO_H;
        }
    }

    /** 描画ループ内で使い回す壁デカール矩形バッファ（GC削減）。 */
    private final float[] tmpWallDecalRect = new float[4];

    /**
     * 袖看板のブラケット（足）を壁端へ寄せる取付マージン（px, Issue #481 / #914）。
     * 204x152 アセットは 0.25 倍（w=51, h=38）で描画され、PR #913 の正面見下ろし版4種の
     * 左透明余白（4〜7px）は描画換算 1.00〜1.75px。最小余白（1.00px）に合わせて
     * 壁へめり込まず接する位置に揃える。
     */
    static final float SHOP_SIGN_BRACKET_INSET = 1.0f;

    /**
     * 店舗看板の突出方向を返す（Issue #481）。
     * <ul>
     *   <li>{@code +1}: 東隣（{@code x + 1}）が入口ドア → 壁右端から右方向へ突出（元絵そのまま）</li>
     *   <li>{@code -1}: 西隣（{@code x - 1}）が入口ドア → 壁左端から左方向へ突出（左右反転）</li>
     *   <li>{@code 0}: 隣接ドアなし（フォールバックで壁面貼り描画）</li>
     * </ul>
     * <p>アセットレギュレーション（Issue #481 合意）:
     * 店舗の袖看板アセット（{@code wall_decal/sign_*_modern}）はすべて「左足（右突出）」で統一する。</p>
     */
    static int shopSignProjectDirection(Floor targetFloor, int x, int y) {
        if (targetFloor == null || !targetFloor.inBounds(x, y)) {
            return 0;
        }
        if (x + 1 < targetFloor.w && targetFloor.doors[x + 1][y]) {
            return 1;
        }
        if (x > 0 && targetFloor.doors[x - 1][y]) {
            return -1;
        }
        return 0;
    }

    /**
     * 指定壁タイルのデカールを袖看板の上層オーバーレイパスで描くべきか返す（Issue #481）。
     */
    static boolean shouldDrawShopSignAsOverlay(Floor targetFloor, int x, int y, int decalKind) {
        return LowerMallStyle.isShopSignDecal(decalKind)
                && shopSignProjectDirection(targetFloor, x, y) != 0;
    }

    /**
     * 入口開口の上部へ横突出する袖看板の描画矩形（{@code {x, y, width, height}}）を計算する（Issue #481）。
     * 壁前面の上半分（{@code baseY + WALL_DECO_H - h}）の高さで、壁の開口側エッジに足（ブラケット）を
     * {@link #SHOP_SIGN_BRACKET_INSET} 分だけ食い込ませ、入口開口側へ本体を突き出す。
     * {@code projectDir < 0}（左突出）の場合は描画側で左右反転（{@code flipX}）して描く。
     */
    static void computeProjectingShopSignBounds(float px, float py, int projectDir, float[] outRect) {
        float w = TILE * SHOP_SIGN_DECAL_SCALE;
        float h = WALL_DECO_H * SHOP_SIGN_DECAL_SCALE;
        float baseY = py - TILE / 2f;
        float y = baseY + WALL_DECO_H - h;
        float x;
        if (projectDir < 0) {
            x = (px - TILE / 2f) - w + SHOP_SIGN_BRACKET_INSET;
        } else {
            x = (px + TILE / 2f) - SHOP_SIGN_BRACKET_INSET;
        }
        outRect[0] = x;
        outRect[1] = y;
        outRect[2] = w;
        outRect[3] = h;
    }

    /**
     * (b2) 店舗袖看板の上層オーバーレイパス（Issue #481）：
     * {@code renderables} に収集済みの可視壁タイルから店種別看板のみを抽出し、
     * 入口開口の上部へ横突出させた状態で壁・キャラクターより前面に描画する（フレーム内GCなし）。
     */
    void drawProjectingShopSigns() {
        ensureWallDeco();
        batch.setColor(1f, 1f, 1f, 1f);
        for (int i = 0; i < renderables.size(); i++) {
            Renderable r = renderables.get(i);
            if (r.kind != Renderable.KIND_WALL) {
                continue;
            }
            int decal = wallDecalKind[r.x][r.y];
            if (decal < 0 || !LowerMallStyle.isShopSignDecal(decal)) {
                continue;
            }
            int dir = shopSignProjectDirection(floor, r.x, r.y);
            if (dir == 0) {
                continue;
            }
            computeProjectingShopSignBounds(tileX(r.x), tileY(r.y), dir, tmpWallDecalRect);
            TextureRegion tex = sprites.wallDecalTexture(floorNumber <= 50, decal);
            if (dir < 0) {
                batch.draw(tex,
                        tmpWallDecalRect[0] + tmpWallDecalRect[2], tmpWallDecalRect[1],
                        -tmpWallDecalRect[2], tmpWallDecalRect[3]);
            } else {
                batch.draw(tex,
                        tmpWallDecalRect[0], tmpWallDecalRect[1],
                        tmpWallDecalRect[2], tmpWallDecalRect[3]);
            }
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** 壁装飾の配置（フロアごとに1回計算してキャッシュ）。
     * wallDecoKind: -1=なし、0=スーパー。
     * wallDecoSlice: セット絵のスライス番号0〜3（長さ調整は循環）。 */
    private int[][] wallDecoKind;
    private int[][] wallDecoSlice;
    /** 壁デカールの配置。-1=なし、0〜13=DECAL_*。 */
    private int[][] wallDecalKind;
    private Floor wallDecoFloor;
    private final LowerMallStyleCache lowerMallStyleCache = new LowerMallStyleCache();

    /**
     * 下層描画ホットパス用のフロア単位スタイルキャッシュ（Issue #586）。
     * フロア生成後にタイル配置・部屋割り・施設配置が不変である前提で、
     * {@code floor} 参照と {@code isLowerTier(floorNumber)} をキーに保持する。
     * 注意: 将来プレイ中に {@code floor.tiles} を書き換えるギミック（壁破壊等）を
     * 追加する場合は、本キャッシュの無効化フックを必ず呼び出すこと。
     */
    static final class LowerMallStyleCache {
        private Floor cachedFloor;
        private boolean cachedLowerTier;
        private LowerMallStyle.FloorZone[][] floorZones;
        private LowerMallStyle.ShopInteriorStyle[][] floorShopStyles;
        private LowerMallStyle.ShopInteriorStyle[][] wallShopStyles;
        private LowerMallStyle.WallZone[][] wallZones;

        boolean matches(Floor targetFloor, int floorNumber) {
            return cachedFloor == targetFloor
                    && cachedLowerTier == LowerMallStyle.isLowerTier(floorNumber);
        }

        void ensure(Floor targetFloor, int floorNumber) {
            if (matches(targetFloor, floorNumber)) {
                return;
            }
            rebuild(targetFloor, floorNumber);
        }

        void rebuild(Floor targetFloor, int floorNumber) {
            cachedFloor = targetFloor;
            cachedLowerTier = LowerMallStyle.isLowerTier(floorNumber);
            if (targetFloor == null || !cachedLowerTier) {
                floorZones = null;
                floorShopStyles = null;
                wallShopStyles = null;
                wallZones = null;
                return;
            }
            int w = targetFloor.w;
            int h = targetFloor.h;
            floorZones = new LowerMallStyle.FloorZone[w][h];
            floorShopStyles = new LowerMallStyle.ShopInteriorStyle[w][h];
            wallShopStyles = new LowerMallStyle.ShopInteriorStyle[w][h];
            wallZones = new LowerMallStyle.WallZone[w][h];
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    floorZones[x][y] = LowerMallStyle.resolveFloorZone(targetFloor, x, y);
                    if (targetFloor.tiles[x][y] == Floor.Tile.WALL) {
                        LowerMallStyle.ShopInteriorStyle shopStyle =
                                LowerMallStyle.shopInteriorStyleForWall(targetFloor, floorNumber, x, y);
                        wallShopStyles[x][y] = shopStyle;
                        if (shopStyle == null) {
                            wallZones[x][y] = LowerMallStyle.resolveWallZone(targetFloor, x, y);
                        }
                    } else {
                        floorShopStyles[x][y] =
                                LowerMallStyle.shopInteriorStyleForFloor(targetFloor, floorNumber, x, y);
                    }
                }
            }
        }

        LowerMallStyle.FloorZone floorZoneAt(int x, int y) {
            if (floorZones == null || cachedFloor == null
                    || x < 0 || x >= cachedFloor.w || y < 0 || y >= cachedFloor.h) {
                return LowerMallStyle.FloorZone.CORRIDOR;
            }
            return floorZones[x][y];
        }

        LowerMallStyle.ShopInteriorStyle floorShopStyleAt(int x, int y) {
            if (floorShopStyles == null || cachedFloor == null
                    || x < 0 || x >= cachedFloor.w || y < 0 || y >= cachedFloor.h) {
                return null;
            }
            return floorShopStyles[x][y];
        }

        LowerMallStyle.ShopInteriorStyle wallShopStyleAt(int x, int y) {
            if (wallShopStyles == null || cachedFloor == null
                    || x < 0 || x >= cachedFloor.w || y < 0 || y >= cachedFloor.h) {
                return null;
            }
            return wallShopStyles[x][y];
        }

        LowerMallStyle.WallZone wallZoneAt(int x, int y) {
            if (wallZones == null || cachedFloor == null
                    || x < 0 || x >= cachedFloor.w || y < 0 || y >= cachedFloor.h) {
                return LowerMallStyle.WallZone.DEFAULT_WALL;
            }
            LowerMallStyle.WallZone zone = wallZones[x][y];
            return zone != null ? zone : LowerMallStyle.WallZone.DEFAULT_WALL;
        }
    }

    private void ensureLowerMallStyleCache() {
        lowerMallStyleCache.ensure(floor, floorNumber);
    }

    /** 壁のすぐ手前（南側）に置かれたとき、壁装飾デカールと視覚的に重なる大型家具かどうか（Issue #244）。 */
    static boolean isTallWallFrontFurniture(Floor.Tile tile) {
        return tile == Floor.Tile.MACHINE || tile == Floor.Tile.SHELF || tile == Floor.Tile.COUNTER;
    }

    /** フロア最外周の壁座標かどうか（Issue #258）。 */
    static boolean isOuterPerimeterWall(Floor targetFloor, int x, int y) {
        return x <= 0 || x >= targetFloor.w - 1 || y <= 0 || y >= targetFloor.h - 1;
    }

    /**
     * 店舗区画（部屋）の北側内壁かどうかを判定する（Issue #258）。
     * マップ外周壁・通路側外壁・ボス部屋・施設区画に接する壁は除外する。
     */
    static boolean isShopRoomInteriorNorthWall(Floor targetFloor, int x, int y) {
        if (targetFloor == null || isOuterPerimeterWall(targetFloor, x, y)) {
            return false;
        }
        if (targetFloor.tiles[x][y] != Floor.Tile.WALL) {
            return false;
        }
        int southY = y + 1;
        if (southY >= targetFloor.h || targetFloor.tiles[x][southY] == Floor.Tile.WALL) {
            return false;
        }
        if (targetFloor.roomId[x][southY] < 0 || targetFloor.isInBossRoom(x, southY)
                || targetFloor.isInBossExitRoom(x, southY)) {
            return false;
        }
        for (FacilityPlacement p : targetFloor.facilities) {
            if (x >= p.x0 && x <= p.x1 && southY >= p.y0 && southY <= p.y1) {
                return false;
            }
        }
        return true;
    }

    /**
     * フロアの壁装飾（商品棚・ゲームセンター筐体セット絵）の配置を計算する（Issue #244, #258）。
     * <ul>
     *   <li>壁装飾は必ず {@link Floor.Tile#WALL} タイルにのみ設定し、開けた区画（島配置）の
     *       床・家具行へのフォールバック描画は行わない。</li>
     *   <li>商品棚装飾（{@link #DECO_SUPERMARKET}）はフロア外周壁・通路側外壁には置かず、
     *       店舗区画（部屋）に面した北側内壁にのみ配置する（Issue #258）。</li>
     *   <li>壁のすぐ手前（{@code y + 1}）に大型家具（筐体・棚・カウンター）がある壁には
     *       壁装飾を重ねない。</li>
     * </ul>
     */
    static void computeWallDeco(Floor targetFloor, int[][] outKind, int[][] outSlice) {
        for (int x = 0; x < targetFloor.w; x++) {
            for (int y = 0; y < targetFloor.h; y++) {
                outKind[x][y] = -1;
                outSlice[x][y] = 0;
            }
        }
        // 店舗区画（部屋）の北側内壁にのみ商品棚セット絵を配置する（Issue #258）。
        // マップ外周壁（y=0, y=h-1）や通路に面した外壁には商品棚を並べない。
        for (int y = 1; y < targetFloor.h - 1; y++) {
            int runIndex = 0;
            for (int x = 1; x < targetFloor.w - 1; x++) {
                if (isShopRoomInteriorNorthWall(targetFloor, x, y)) {
                    decorateWall(targetFloor, outKind, outSlice, x, y, DECO_SUPERMARKET, runIndex % 4);
                    runIndex++;
                } else {
                    runIndex = 0;
                }
            }
        }
    }

    private void ensureWallDeco() {
        if (wallDecoFloor == floor && wallDecoKind != null) {
            return;
        }
        wallDecoFloor = floor;
        wallDecoKind = new int[floor.w][floor.h];
        wallDecoSlice = new int[floor.w][floor.h];
        wallDecalKind = new int[floor.w][floor.h];
        computeWallDeco(floor, wallDecoKind, wallDecoSlice);
        computeWallDecals(floor, wallDecoKind, wallDecalKind);
    }

    /** 壁デカール（ポスター・ドア・シャッター・看板・窓）を配置する（Issue #258）。
     * 南側が床で前面が見える壁のうち、セット絵装飾や手前の大型家具がない場所に、
     * フロアシードで決定的に数枚貼る（同じ階に入り直しても同じ配置）。
     * 外周壁はポスター・案内表示のみ、通路側外壁もポスター・案内表示寄りにし、
     * 隣り合う壁やボス部屋に面する壁は避ける。 */
    static void computeWallDecals(Floor targetFloor, int[][] decoKind, int[][] outDecalKind) {
        for (int x = 0; x < targetFloor.w; x++) {
            for (int y = 0; y < targetFloor.h; y++) {
                outDecalKind[x][y] = -1;
            }
        }
        // Issue #454 / #477：テナント店舗の通路側外壁（南壁・店構え）へ
        // 先に「1店舗につき入口脇へ看板1枚のみ」を確定配置し、残りの店構え壁へ
        // ショーウィンドウ・ポスターを決定的に配置する（4店種共通ルール）。
        // 既存ポリシー（隣接デカール禁止・手前大型家具重複禁止・壁タイルのみ）を厳守。
        Set<Integer> signPlacedRooms = new HashSet<Integer>();
        for (int y = 1; y < targetFloor.h - 1; y++) {
            for (int x = 1; x < targetFloor.w - 1; x++) {
                if (decoKind[x][y] >= 0) {
                    continue;
                }
                RoomInfo shopRoom = LowerMallStyle.shopFacadeRoomAt(targetFloor, x, y);
                if (shopRoom == null || signPlacedRooms.contains(shopRoom.roomId)) {
                    continue;
                }
                Floor.Tile south = targetFloor.tiles[x][y + 1];
                if (south == Floor.Tile.WALL
                        || isTallWallFrontFurniture(south)
                        || targetFloor.isInBossRoom(x, y + 1)
                        || targetFloor.isInBossExitRoom(x, y + 1)) {
                    continue;
                }
                if ((x > 0 && outDecalKind[x - 1][y] >= 0)
                        || (x < targetFloor.w - 1 && outDecalKind[x + 1][y] >= 0)) {
                    continue;
                }
                boolean nearDoor = (x > 0 && targetFloor.doors[x - 1][y])
                        || (x < targetFloor.w - 1 && targetFloor.doors[x + 1][y]);
                if (nearDoor) {
                    outDecalKind[x][y] = LowerMallStyle.shopSignDecalKind(shopRoom.shopType);
                    signPlacedRooms.add(shopRoom.roomId);
                }
            }
        }
        for (int y = 1; y < targetFloor.h - 1; y++) {
            for (int x = 1; x < targetFloor.w - 1; x++) {
                if (decoKind[x][y] >= 0 || outDecalKind[x][y] >= 0) {
                    continue;
                }
                RoomInfo shopRoom = LowerMallStyle.shopFacadeRoomAt(targetFloor, x, y);
                if (shopRoom == null) {
                    continue;
                }
                Floor.Tile south = targetFloor.tiles[x][y + 1];
                if (south == Floor.Tile.WALL
                        || isTallWallFrontFurniture(south)
                        || targetFloor.isInBossRoom(x, y + 1)
                        || targetFloor.isInBossExitRoom(x, y + 1)) {
                    continue;
                }
                if ((x > 0 && outDecalKind[x - 1][y] >= 0)
                        || (x < targetFloor.w - 1 && outDecalKind[x + 1][y] >= 0)) {
                    continue;
                }
                if ((x - shopRoom.x0) % 2 == 1) {
                    outDecalKind[x][y] = LowerMallStyle.shopFacadeNonSignDecalKind(shopRoom, x);
                }
            }
        }
        // Issue #813 Phase 1: ゲームセンターの北壁には通常壁紙＋ポスターデカールを配置する。
        for (FacilityPlacement p : targetFloor.facilities) {
            if (p.kind != Facility.GAME_CENTER) {
                continue;
            }
            int wallY = p.y0 - 1;
            if (wallY < 0 || wallY >= targetFloor.h - 1) {
                continue;
            }
            for (int x = p.x0; x <= p.x1; x++) {
                if (!targetFloor.inBounds(x, wallY)
                        || targetFloor.tiles[x][wallY] != Floor.Tile.WALL
                        || decoKind[x][wallY] >= 0
                        || outDecalKind[x][wallY] >= 0
                        || LowerMallStyle.isShopFacadeWall(targetFloor, x, wallY)) {
                    continue;
                }
                Floor.Tile south = targetFloor.tiles[x][wallY + 1];
                if (south == Floor.Tile.WALL
                        || isTallWallFrontFurniture(south)
                        || targetFloor.isBlockedByObject(x, wallY + 1)
                        || targetFloor.isInBossRoom(x, wallY + 1)
                        || targetFloor.isInBossExitRoom(x, wallY + 1)) {
                    continue;
                }
                if ((x > 0 && outDecalKind[x - 1][wallY] >= 0)
                        || (x < targetFloor.w - 1 && outDecalKind[x + 1][wallY] >= 0)) {
                    continue;
                }
                outDecalKind[x][wallY] = DECAL_POSTER;
            }
        }
        List<int[]> candidates = new ArrayList<int[]>();
        for (int x = 0; x < targetFloor.w; x++) {
            for (int y = 0; y < targetFloor.h - 1; y++) {
                if (targetFloor.tiles[x][y] != Floor.Tile.WALL
                        || decoKind[x][y] >= 0
                        || outDecalKind[x][y] >= 0
                        || LowerMallStyle.isShopFacadeWall(targetFloor, x, y)) {
                    continue;
                }
                Floor.Tile south = targetFloor.tiles[x][y + 1];
                if (south == Floor.Tile.WALL
                        || isTallWallFrontFurniture(south)
                        || targetFloor.isBlockedByObject(x, y + 1)
                        || targetFloor.isInBossRoom(x, y + 1)
                        || targetFloor.isInBossExitRoom(x, y + 1)) {
                    continue;
                }
                candidates.add(new int[]{x, y});
            }
        }
        Random random = new Random(targetFloor.seed + 7);
        // 外周壁はモール外壁らしくポスター・案内表示のみ（Issue #258）。
        int[] outerWeighted = {DECAL_POSTER, DECAL_SIGN};
        // 通路側外壁はポスター・案内表示を厚めにしつつ、窓を少し混ぜる。
        // 実際の出入口（floor.doors）と無関係な扉・シャッターは貼らない（Issue #814）。
        int[] corridorWeighted = {DECAL_POSTER, DECAL_POSTER, DECAL_POSTER,
                DECAL_SIGN, DECAL_SIGN, DECAL_SIGN,
                DECAL_WINDOW};
        // 部屋内壁（手前家具などで商品棚が付かない箇所）も扉・シャッターを除外する（Issue #814）。
        int[] roomWeighted = {DECAL_POSTER, DECAL_POSTER, DECAL_SIGN, DECAL_SIGN,
                DECAL_WINDOW, DECAL_WINDOW};
        int target = 6 + random.nextInt(5);
        int placed = 0;
        while (placed < target && !candidates.isEmpty()) {
            int[] c = candidates.remove(random.nextInt(candidates.size()));
            int x = c[0];
            int y = c[1];
            if ((x > 0 && outDecalKind[x - 1][y] >= 0)
                    || (x < targetFloor.w - 1 && outDecalKind[x + 1][y] >= 0)) {
                continue;
            }
            int[] pool;
            if (isOuterPerimeterWall(targetFloor, x, y)) {
                pool = outerWeighted;
            } else if (targetFloor.roomId[x][y + 1] < 0) {
                pool = corridorWeighted;
            } else {
                pool = roomWeighted;
            }
            outDecalKind[x][y] = pool[random.nextInt(pool.length)];
            placed++;
        }
    }

    private static void decorateWall(Floor targetFloor, int[][] outKind, int[][] outSlice,
            int x, int y, int kind, int slice) {
        if (!targetFloor.inBounds(x, y) || targetFloor.tiles[x][y] != Floor.Tile.WALL) {
            return;
        }
        // 壁のすぐ南側（手前）に大型家具がある場合はデカールを重ねない（Issue #244）。
        if (y + 1 < targetFloor.h && isTallWallFrontFurniture(targetFloor.tiles[x][y + 1])) {
            return;
        }
        outKind[x][y] = kind;
        outSlice[x][y] = slice;
    }

    /** 装飾小物を描く。表示高さは物理スケール（主人公105px=200cm、
     * 1m=52.5px、TILE=102基準）で決める。シオリ新作小物（2026-12-13）は
     * 画像自体もこの高さで用意されている。 */
    private void drawProp(Prop prop, float px, float py) {
        float heightPx;
        switch (prop.kind) {
            case PLANT:
                heightPx = 63f; // 植木鉢 約120cm
                break;
            case SIGN:
                heightPx = 47f; // バリケード 約90cm
                break;
            case VENDING:
                heightPx = 96f; // 自販機 約183cm
                break;
            case TRASH:
                heightPx = 37f; // ゴミ箱 約70cm
                break;
            case CART:
                heightPx = 53f; // カート 約100cm
                break;
            case LANTERN:
                heightPx = 42f; // 提灯 約80cm
                break;
            case LAMP:
                heightPx = 120f; // ランプ 約229cm
                break;
            case COINS:
                heightPx = 24f; // コインの山 約46cm
                break;
            case BENCH:
            default:
                heightPx = 42f; // ベンチ背もたれ80cm
                break;
        }
        drawAnchored(sprites.propTexture(prop.kind), px, py,
                heightPx * TILE / 102f);
    }

    /** アイテムをタイル中心に描く。下端をタイル中心（主人公の足元）に
     * 合わせ、体の中心と重なって拾える位置に見せる（2026-12-14指摘：
     * 中心合わせだと半分が足元より下に出て、ぶつかって拾う感じがしない）。 */
    private void drawItem(Item it) {
        float px = tileX(it.x);
        float py = tileY(it.y);
        TextureRegion tex = sprites.itemTexture(it.kind);
        float h = 28 * TILE / 64f;
        float w = h * tex.getRegionWidth() / (float) tex.getRegionHeight();
        batch.draw(tex, px - w / 2f, py, w, h);
    }

    /** 敵を補間位置に描く（ボスは大きく表示する）。向きに合ったスプライトを使う。
     * 方向ごとの表示サイズを正規化し、足元に柔らかい影を描く。 */
    private void drawCharacter(Enemy e) {
        // 巨大ボス（2026-12-13決定）は2×2の中心に、既存スプライトを
        // 大きく表示する仮描画。足元は南側の行に合わせる。
        float px = tileX(e.rx + (e.tileWidth() - 1) / 2f);
        float py = tileY(e.ry + e.tileHeight() - 1);
        // 通常は1タイル分、ボスは1.4タイル分、巨大ボスは2.2タイル分。
        float height = e.isGiant() ? TILE * 2.2f
                : e.isBoss ? TILE * 1.4f : TILE;
        // 足元影は (a4) drawRenderableShadows() で一括描画済み（Issue #354）。
        // 攻撃時の突進：攻撃方向へ素早く出て戻る
        if (e.lungeTimer > 0) {
            float progress = 1f - e.lungeTimer / ATTACK_LUNGE_TIME;
            float mag = (float) Math.sin(progress * Math.PI) * 0.35f;
            int[] d = DIR_DXY[e.lungeDir];
            px += d[0] * mag * TILE;
            py += -d[1] * mag * TILE;
        }
        // ちび歩行の敵は主人公と同じ常時歩行サイクルでフレームを切り替える。
        // 個体ごとに位相をずらして全員が同期しないようにする。
        int frame = 0;
        if (sprites.enemyFrameCount(e.kind, e.isBoss) > 1) {
            int phase = System.identityHashCode(e) & 7;
            frame = ((int) (walkAnimTime / (WALK_CYCLE / 8f)) + phase) & 7;
        }
        sprites.drawEnemy(batch, e.kind, e.isBoss, e.facing, frame, px, py, height);
    }

    /** NPCをNPCスプライト（デフォルメ由来、正面のみ、歩行なし）で描画する。
     * 画像が読めない場合は従来の店員スプライト＋識別カラーへフォールバックする。 */
    private void drawNpc(DepositNpc.FloorNpc npc) {
        if (npc == null) {
            return;
        }
        float px = tileX(npc.x);
        float py = tileY(npc.y);
        // 足元影は (a4) drawRenderableShadows() で一括描画済み（Issue #354）。
        String spriteName = npc.kind == DepositNpc.NpcKind.BLACKSMITH
                ? "npc_custom_shop" : "npc_reseller";
        batch.setColor(1f, 1f, 1f, 1f);
        if (sprites.tryDrawCharacter(batch, spriteName, px, py, TILE)) {
            return;
        }
        Enemy.Kind spriteKind = npc.kind == DepositNpc.NpcKind.BLACKSMITH
                ? Enemy.Kind.CHARISMATIC_CLERK : Enemy.Kind.MEDDLESOME_CLERK;
        batch.setColor(npc.kind.r, npc.kind.g, npc.kind.b, 1f);
        sprites.drawCharacter(batch, sprites.enemySpriteName(spriteKind, 0, 0, false),
                px, py, TILE);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** 案内所の受付嬢NPCをカウンター位置に描画する（専用スプライト未配置時は店員スプライト＋制服系ティント、Issue #559）。 */
    private void drawReceptionist() {
        if (!infoDeskNpc.isPresent()) {
            return;
        }
        float px = tileX(infoDeskNpc.x());
        float py = tileY(infoDeskNpc.y());
        batch.setColor(1f, 1f, 1f, 1f);
        if (sprites.tryDrawCharacter(batch, "npc_receptionist", px, py, TILE)) {
            return;
        }
        batch.setColor(0.76f, 0.90f, 1.0f, 1f);
        sprites.drawCharacter(batch, sprites.enemySpriteName(Enemy.Kind.MEDDLESOME_CLERK, 0, 0, false),
                px, py, TILE);
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /**
     * ワールド座標系の後半オーバーレイ描画（霧テクスチャパーティクル → 敵の状態異常ラベル → NPCラベル）を
     * 単一の SpriteBatch.begin()/end() に統合し、描画対象が0件のフレームでは begin() 自体を省略する（Issue #216）。
     */
    /**
     * 停電フロア用の暗転マスクを描画する（Issue #266）。
     * 起動時に1回生成した円形グラデーションマスクと外縁1x1テクスチャを流用し、
     * 主人公中心 3x3 目安を明るく、外側を薄暗く覆う。HUD・ミニマップより手前（下層）で描画する。
     */
    private void drawBlackoutOverlay(float pcx, float pcy) {
        if (floor == null || floor.event != FloorEvent.BLACKOUT || sprites == null) {
            return;
        }
        float r = FloorEvent.BLACKOUT_GRADIENT_OUTER_TILES * TILE;
        float mx = pcx - r;
        float my = pcy - r;
        float size = r * 2f;
        float vx = camera.position.x - VIEW_W / 2f;
        float vy = camera.position.y - VIEW_H / 2f;
        float vx2 = vx + VIEW_W;
        float vy2 = vy + VIEW_H;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        batch.setColor(Color.WHITE);
        batch.draw(sprites.blackoutMask, mx, my, size, size);
        // マスク矩形の外側（画面四隅・上下左右の余白）を同色・同アルファで隙間なく覆う
        float topY = my + size;
        if (topY < vy2) {
            batch.draw(sprites.blackoutSolid, vx, topY, VIEW_W, vy2 - topY);
        }
        if (my > vy) {
            batch.draw(sprites.blackoutSolid, vx, vy, VIEW_W, my - vy);
        }
        float midBottom = Math.max(vy, my);
        float midTop = Math.min(vy2, topY);
        if (midTop > midBottom) {
            if (mx > vx) {
                batch.draw(sprites.blackoutSolid, vx, midBottom, mx - vx, midTop - midBottom);
            }
            float rightX = mx + size;
            if (rightX < vx2) {
                batch.draw(sprites.blackoutSolid, rightX, midBottom, vx2 - rightX, midTop - midBottom);
            }
        }
        batch.end();
    }

    private void drawWorldOverlaySpritesAndLabels() {
        boolean batchStarted = false;
        // 1. 霧のテクスチャパーティクル（オーバーレイの上に薄く漂わせる）
        boolean drewFog = false;
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            if (p.tex == null) {
                continue;
            }
            if (!batchStarted) {
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                batchStarted = true;
            }
            float alpha = Math.max(0f, p.life / p.maxLife) * p.alpha;
            float w = p.texW;
            float h = w * p.tex.getRegionHeight() / (float) p.tex.getRegionWidth();
            batch.setColor(1f, 1f, 1f, alpha);
            batch.draw(p.tex, tileX(p.x) - w / 2f, tileY(p.y) - h / 2f, w, h);
            drewFog = true;
        }
        if (drewFog) {
            batch.setColor(1f, 1f, 1f, 1f);
        }
        // 2. 敵の状態異常ラベル
        batchStarted = drawEnemyStatusLabels(batchStarted);
        // 3. 預かりNPCの頭上ラベル
        batchStarted = drawNpcLabels(batchStarted);
        if (batchStarted) {
            batch.end();
        }
    }

    private final WorldLabelRenderCache worldLabelCache = new WorldLabelRenderCache();
    private final MallOverlayRenderer.TextWidthMeasurer worldLabelMeasurer =
            new MallOverlayRenderer.TextWidthMeasurer() {
                @Override
                public float measure(String text) {
                    layout.setText(Fonts.hudSmallFont, text);
                    return layout.width;
                }
            };

    /**
     * ワールド頭上ラベル（預かりNPC・受付嬢・敵状態異常）の文言・描画幅キャッシュ（Issue #653）。
     * 言語と {@code Fonts.hudSmallFont} 参照が一致している間は再利用し、変更時に一括無効化する。
     * 敵状態異常ラベル幅マップは GWT 互換のため固定上限到達時に {@code clear()} する。
     */
    static final class WorldLabelRenderCache {
        static final int MAX_ENEMY_STATUS_WIDTH_ENTRIES = 128;

        private Localization.Language lang = null;
        private BitmapFont cachedFont = null;

        private final String[] npcTexts = new String[DepositNpc.NpcKind.values().length * 2];
        private final float[] npcWidths = new float[DepositNpc.NpcKind.values().length * 2];
        private final boolean[] npcCached = new boolean[DepositNpc.NpcKind.values().length * 2];

        private boolean receptionistCached = false;
        private String receptionistText = "";
        private float receptionistWidth = 0f;

        private final HashMap<String, Float> enemyStatusWidths = new HashMap<String, Float>();

        void updateContext(Localization.Language currentLang, BitmapFont font) {
            if (lang != currentLang || cachedFont != font) {
                lang = currentLang;
                cachedFont = font;
                for (int i = 0; i < npcCached.length; i++) {
                    npcCached[i] = false;
                    npcTexts[i] = null;
                    npcWidths[i] = 0f;
                }
                receptionistCached = false;
                receptionistText = "";
                receptionistWidth = 0f;
                enemyStatusWidths.clear();
            }
        }

        private static int npcIndex(DepositNpc.NpcKind kind, boolean returning) {
            return kind.ordinal() * 2 + (returning ? 1 : 0);
        }

        private int ensureNpcEntry(DepositNpc.NpcKind kind, boolean returning,
                                   MallOverlayRenderer.TextWidthMeasurer measurer) {
            int idx = npcIndex(kind, returning);
            if (!npcCached[idx]) {
                String text = returning
                        ? kind.label() + " " + Localization.t("npc.tag_ready")
                        : kind.label();
                npcTexts[idx] = text;
                npcWidths[idx] = measurer.measure(text);
                npcCached[idx] = true;
            }
            return idx;
        }

        String getNpcText(DepositNpc.NpcKind kind, boolean returning,
                          MallOverlayRenderer.TextWidthMeasurer measurer) {
            return npcTexts[ensureNpcEntry(kind, returning, measurer)];
        }

        float getNpcWidth(DepositNpc.NpcKind kind, boolean returning,
                          MallOverlayRenderer.TextWidthMeasurer measurer) {
            return npcWidths[ensureNpcEntry(kind, returning, measurer)];
        }

        private void ensureReceptionistEntry(MallOverlayRenderer.TextWidthMeasurer measurer) {
            if (!receptionistCached) {
                receptionistText = Localization.t("npc.receptionist_name");
                receptionistWidth = measurer.measure(receptionistText);
                receptionistCached = true;
            }
        }

        String getReceptionistText(MallOverlayRenderer.TextWidthMeasurer measurer) {
            ensureReceptionistEntry(measurer);
            return receptionistText;
        }

        float getReceptionistWidth(MallOverlayRenderer.TextWidthMeasurer measurer) {
            ensureReceptionistEntry(measurer);
            return receptionistWidth;
        }

        float getEnemyStatusWidth(String summary,
                                  MallOverlayRenderer.TextWidthMeasurer measurer) {
            if (summary == null || summary.isEmpty()) {
                return 0f;
            }
            Float cached = enemyStatusWidths.get(summary);
            if (cached != null) {
                return cached.floatValue();
            }
            float width = measurer.measure(summary);
            if (enemyStatusWidths.size() >= MAX_ENEMY_STATUS_WIDTH_ENTRIES) {
                enemyStatusWidths.clear();
            }
            enemyStatusWidths.put(summary, Float.valueOf(width));
            return width;
        }

        int enemyStatusCacheSize() {
            return enemyStatusWidths.size();
        }
    }

    /** 預かりNPCの頭上ラベルを描画する（返却待ちのときは受取マーク付き、Issue #151 / #216）。 */
    private boolean drawNpcLabels(boolean batchStarted) {
        List<DepositNpc.FloorNpc> npcs = depositNpcs.floorNpcs();
        if (npcs.isEmpty() && !infoDeskNpc.isPresent()) {
            return batchStarted;
        }
        BitmapFont labelFont = Fonts.hudSmallFont;
        worldLabelCache.updateContext(Localization.getLanguage(), labelFont);
        boolean drewAny = false;
        for (int i = 0; i < npcs.size(); i++) {
            DepositNpc.FloorNpc npc = npcs.get(i);
            if (!floor.inBounds(npc.x, npc.y) || !floor.visited[npc.x][npc.y]) {
                continue;
            }
            float px = tileX(npc.x);
            float py = tileY(npc.y);
            if (Math.abs(px - camera.position.x) > VIEW_W / 2f + 60
                    || Math.abs(py - camera.position.y) > VIEW_H / 2f + 100) {
                continue;
            }
            if (!batchStarted) {
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                batchStarted = true;
            }
            String text = worldLabelCache.getNpcText(npc.kind, npc.returning, worldLabelMeasurer);
            float width = worldLabelCache.getNpcWidth(npc.kind, npc.returning, worldLabelMeasurer);
            if (npc.returning) {
                labelFont.setColor(1f, 0.92f, 0.25f, 1f);
            } else {
                labelFont.setColor(npc.kind.r, npc.kind.g, npc.kind.b, 1f);
            }
            labelFont.draw(batch, text, px - width / 2f, py + TILE + 22f);
            drewAny = true;
        }
        if (infoDeskNpc.isPresent()) {
            int rcx = infoDeskNpc.x();
            int rcy = infoDeskNpc.y();
            if (floor.inBounds(rcx, rcy) && floor.visited[rcx][rcy]) {
                float px = tileX(rcx);
                float py = tileY(rcy);
                if (Math.abs(px - camera.position.x) <= VIEW_W / 2f + 60
                        && Math.abs(py - camera.position.y) <= VIEW_H / 2f + 100) {
                    if (!batchStarted) {
                        batch.setProjectionMatrix(camera.combined);
                        batch.begin();
                        batchStarted = true;
                    }
                    String text = worldLabelCache.getReceptionistText(worldLabelMeasurer);
                    float width = worldLabelCache.getReceptionistWidth(worldLabelMeasurer);
                    labelFont.setColor(0.55f, 0.92f, 1.0f, 1f);
                    labelFont.draw(batch, text, px - width / 2f, py + TILE + 26f);
                    drewAny = true;
                }
            }
        }
        if (drewAny) {
            labelFont.setColor(1f, 1f, 1f, 1f);
        }
        return batchStarted;
    }

    /** 敵の状態異常ラベル（2026-12-13決定）：スプライトの上に
     * 「睡眠3」等の残りターン付き表示を描く。未踏タイルの敵は描かない（Issue #216）。 */
    private boolean drawEnemyStatusLabels(boolean batchStarted) {
        BitmapFont hudFont = Fonts.hudSmallFont;
        worldLabelCache.updateContext(Localization.getLanguage(), hudFont);
        boolean drewAny = false;
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (!e.status.any() || !enemyVisible(e)) {
                continue;
            }
            float px = tileX(e.rx + (e.tileWidth() - 1) / 2f);
            float py = tileY(e.ry + e.tileHeight() - 1);
            if (Math.abs(px - camera.position.x) > VIEW_W / 2f + 40
                    || Math.abs(py - camera.position.y) > VIEW_H / 2f + 100) {
                continue;
            }
            if (!batchStarted) {
                batch.setProjectionMatrix(camera.combined);
                batch.begin();
                batchStarted = true;
            }
            float height = e.isGiant() ? TILE * 2.2f
                    : e.isBoss ? TILE * 1.4f : TILE;
            String text = e.status.summary();
            float width = worldLabelCache.getEnemyStatusWidth(text, worldLabelMeasurer);
            hudFont.setColor(1f, 0.85f, 0.4f, 1f);
            hudFont.draw(batch, text, px - width / 2f,
                    py + height + 22f);
            drewAny = true;
        }
        if (drewAny) {
            hudFont.setColor(1f, 1f, 1f, 1f);
        }
        return batchStarted;
    }

    /** 巨大ボスの部位マーカー（2026-12-13決定、仮描画）：足元の各マスを
     * 部位の色で薄く塗る。武器部位＝赤、弱点部位＝金、無敵部位＝青灰。
     * 向きが変わると色の配置も回転するので、背後取りの判断材料になる。
     * shapes.begin() の中で呼ぶこと。 */
    private void drawGiantPartMarkers() {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (!isGiantPartMarkerVisible(e)) {
                continue;
            }
            for (int dy = 0; dy < e.tileHeight(); dy++) {
                for (int dx = 0; dx < e.tileWidth(); dx++) {
                    int cx = e.x + dx;
                    int cy = e.y + dy;
                    Enemy.Part part = e.partAt(cx, cy);
                    if (part == Enemy.Part.WEAPON) {
                        shapes.setColor(1f, 0.25f, 0.2f, 0.35f);
                    } else if (part == Enemy.Part.WEAK) {
                        shapes.setColor(1f, 0.85f, 0.2f, 0.45f);
                    } else if (part == Enemy.Part.INVINCIBLE) {
                        shapes.setColor(0.45f, 0.55f, 0.75f, 0.45f);
                    } else {
                        continue;
                    }
                    float px = tileX(e.rx + dx);
                    float py = tileY(e.ry + dy);
                    shapes.rect(px - TILE / 2f + 3, py - TILE / 2f + 3,
                            TILE - 6, TILE - 6);
                }
            }
        }
    }

    /** プレイヤーを補間位置に描く（歩行時の上下動と歩行フレームつき）。
     * 止まっているときは静止フレーム、移動の補間中は歩行フレームを使う。
     * 方向ごとの表示サイズを正規化し、足元に柔らかい影を描く。 */
    private void drawPlayer(float bob) {
        float px = tileX(playerRx);
        float py = tileY(playerRy);
        // 足元影は (a4) drawRenderableShadows() で一括描画済み（Issue #354）。
        // 正面アクション再生中は歩行の上下動を止める（足が浮いて見えるため）。
        if (heroActionTimer <= 0) {
            py += bob;
        }
        // 攻撃時の突進：攻撃方向へ素早く出て戻る
        if (attackLungeTimer > 0) {
            float progress = 1f - attackLungeTimer / ATTACK_LUNGE_TIME;
            float mag = (float) Math.sin(progress * Math.PI) * 0.35f;
            int[] d = DIR_DXY[attackDir];
            px += d[0] * mag * TILE;
            py += -d[1] * mag * TILE;
        }
        // 待機時の小さな足踏みモーション（Issue #332）：その場で軽く弾んで戻る
        if (waitHopTimer > 0) {
            float progress = 1f - waitHopTimer / WAIT_HOP_TIME;
            py += (float) Math.sin(progress * Math.PI) * 0.12f * TILE;
        }
        if (heroAction != null && heroActionTimer > 0) {
            // 正面アクション（飲む／食べる／罠リアクション）：向きに
            // よらず正面スプライトを8フレーム再生する。
            // （Issue #593: アクション中は今回のキャッシュ化スコープ外）
            float elapsed = HERO_ACTION_TIME - heroActionTimer;
            int frame = Math.min(HERO_ACTION_FRAMES - 1,
                    (int) (elapsed / (HERO_ACTION_TIME / HERO_ACTION_FRAMES)));
            sprites.drawCharacter(batch, sprites.heroActionSpriteName(heroAction, frame), px, py, TILE);
        } else {
            sprites.drawHero(batch, playerFacing, walkFrame(), px, py, TILE);
        }
    }

    /** プレイヤーが移動の補間中かどうか（歩行フレームと静止の切り替え用）。 */
    private boolean playerMoving() {
        float dx = playerX - playerRx;
        float dy = playerY - playerRy;
        return Math.sqrt(dx * dx + dy * dy) > 0.01f && moveDist > 0f;
    }

    /** フロアタイプごとの床の色調（スプライトの色に掛ける）。 */
    private static final float[] FLOOR_TINT_SUPERMARKET = {0.9f, 1f, 0.9f};
    private static final float[] FLOOR_TINT_EVENT = {0.9f, 0.95f, 1f};
    private static final float[] FLOOR_TINT_DEFAULT = {1f, 1f, 1f};

    private static final float[] THEME_OVERLAY_LOWER = {1f, 0.96f, 0.85f, 0f};
    private static final float[] THEME_OVERLAY_MID = {0.85f, 0.88f, 1f, 0.08f};
    private static final float[] THEME_OVERLAY_UPPER = {0.10f, 0.14f, 0.28f, 0.20f};
    private static final float[] THEME_OVERLAY_TOP = {0.05f, 0.08f, 0.22f, 0.30f};

    private float[] floorTint() {
        switch (floor.type) {
            case SUPERMARKET:
                return FLOOR_TINT_SUPERMARKET;
            case EVENT:
                return FLOOR_TINT_EVENT;
            case TENANT:
            default:
                return FLOOR_TINT_DEFAULT;
        }
    }

    /** 階層別の雰囲気：上層ほど暗く神秘的にするオーバーレイの色と不透明度。 */
    private float[] themeOverlay() {
        if (floorNumber <= 50) {
            // 下層：明るい現代のモール（オーバーレイなし）
            return THEME_OVERLAY_LOWER;
        }
        if (floorNumber <= 80) {
            // 中層：やや落ち着いた光
            return THEME_OVERLAY_MID;
        }
        if (floorNumber <= 90) {
            // 上層：暗めで霧がかった感じ
            return THEME_OVERLAY_UPPER;
        }
        // 最上層：サンプルD「霧とランタンの神秘」
        return THEME_OVERLAY_TOP;
    }

    /** 移動アニメーション：描画位置を目標タイルへ滑らかに寄せる。
     * 歩行の位相（walkAnimTime）は静止中も常に進める（シレン式の常時歩行）。
     * WALK_CYCLEで折り返す。
     * 補間は速度プロファイル方式：速度を連続的に増減させるため、
     * 開始・停止・方向転換で速度が瞬時に切り替わらず、離散的な動きや
     * 進行方向から後退方向への揺り戻しに見えない（2026-12-13指摘）。
     * 押しっぱなしでは目標が先行して伸びるため、最高速度のまま
     * 止まらずに画面が流れ続ける。 */
    private void updateAnimation(float delta) {
        updateAnimation(delta, delta);
    }

    private void updateAnimation(float delta, float visualDelta) {
        // フレームの滞留で delta が跳ねても描画位置が跳ばないよう、
        // 補間に使う時間に上限を付ける（Issue #15。ターン制なので
        // ゲーム進行には影響しない）。
        delta = Math.min(delta, 0.05f);
        walkAnimTime += delta;
        if (walkAnimTime >= WALK_CYCLE) {
            walkAnimTime -= WALK_CYCLE;
        }
        updatePlayerRenderWaypoints();
        float targetX = playerX;
        float targetY = playerY;
        boolean brakeAtTarget = true;
        if (!playerRenderWaypoints.isEmpty()) {
            int[] wp = playerRenderWaypoints.get(0);
            targetX = wp[0];
            targetY = wp[1];
            // 後続の経由点がある間は中間点で制動せず、速度を保って通過する。
            brakeAtTarget = playerRenderWaypoints.size() <= 1;
        }
        smoothMove(playerRx, playerRy, playerVx, playerVy, targetX, targetY, delta,
                brakeAtTarget);
        playerRx = smoothOut[0];
        playerRy = smoothOut[1];
        playerVx = smoothOut[2];
        playerVy = smoothOut[3];
        if (!playerRenderWaypoints.isEmpty()
                && Math.abs(playerRx - targetX) < 0.001f
                && Math.abs(playerRy - targetY) < 0.001f) {
            playerRenderWaypoints.remove(0);
        }
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            updateEnemyRenderPosition(e, delta);
            if (e.lungeTimer > 0) {
                e.lungeTimer -= delta;
            }
        }
        if (attackLungeTimer > 0) {
            attackLungeTimer -= visualDelta;
        }
        if (waitHopTimer > 0) {
            waitHopTimer -= delta;
        }
        if (slashTimer > 0) {
            slashTimer -= visualDelta;
        }
        if (heroActionTimer > 0) {
            heroActionTimer -= delta;
            if (heroActionTimer <= 0) {
                heroAction = null;
            }
        }
    }

    /** 敵の描画補間位置を更新する。
     * 体当たりの押し下げ→戻り等で {@link Enemy#renderWaypoints} がある場合は
     * 経由点を順に高速補間し、空になったら通常補間へ戻る（Issue #719）。 */
    void updateEnemyRenderPosition(Enemy e, float delta) {
        if (!e.renderWaypoints.isEmpty()) {
            int[] wp = e.renderWaypoints.get(0);
            boolean brakeAtTarget = e.renderWaypoints.size() <= 1;
            float fastDelta = Math.min(0.05f, delta * 2.5f);
            smoothMove(e.rx, e.ry, e.vx, e.vy, wp[0], wp[1], fastDelta, brakeAtTarget);
            e.rx = smoothOut[0];
            e.ry = smoothOut[1];
            e.vx = smoothOut[2];
            e.vy = smoothOut[3];
            if (Math.abs(e.rx - wp[0]) < 0.02f && Math.abs(e.ry - wp[1]) < 0.02f) {
                e.rx = wp[0];
                e.ry = wp[1];
                e.renderWaypoints.remove(0);
                if (!e.renderWaypoints.isEmpty()) {
                    // 折り返し時に壁側へオーバーシュートしないよう速度をリセットする。
                    e.vx = 0f;
                    e.vy = 0f;
                }
            }
            return;
        }
        smoothMove(e.rx, e.ry, e.vx, e.vy, e.x, e.y, delta);
        e.rx = smoothOut[0];
        e.ry = smoothOut[1];
        e.vx = smoothOut[2];
        e.vy = smoothOut[3];
    }

    /** 残り移動ベクトル (dx, dy) に応じた最高移動速度（タイル/秒）を返す（Issue #252）。
     * 基本は 1/MOVE_TIME タイル/秒、斜めは軸成分が揃うよう最大 √2 倍（1マス同時間維持）、
     * 遅れが 1.3 マスを超えた分（ダッシュ・滑り等）は現行比率（最大 3 倍）で追いつく。 */
    static float computeMoveMaxSpeed(float dx, float dy) {
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float ratio = dist > 0.0001f
                ? dist / Math.max(Math.abs(dx), Math.abs(dy)) : 1f;
        float catchUp = 1f + Math.min(2f, Math.max(0f, dist - 1.3f) * 0.8f);
        return 1f / MOVE_TIME * Math.min(1.414f, ratio) * catchUp;
    }

    /** プレイヤーの描画位置・速度を論理位置へ即座に合わせ、古い移動経由点を破棄する（Issue #552）。 */
    void snapPlayerRenderPosition() {
        playerRx = playerX;
        playerRy = playerY;
        playerVx = 0f;
        playerVy = 0f;
        playerRenderWaypoints.clear();
        lastPlayerLogicalX = playerX;
        lastPlayerLogicalY = playerY;
    }

    /** 論理位置の変化を描画経由点として記録する。
     * ワープ等で描画位置が論理位置へスナップ済みの場合はキューを捨てる。 */
    void updatePlayerRenderWaypoints() {
        if (playerX == lastPlayerLogicalX && playerY == lastPlayerLogicalY) {
            return;
        }
        lastPlayerLogicalX = playerX;
        lastPlayerLogicalY = playerY;
        if (Math.abs(playerRx - playerX) < 0.001f
                && Math.abs(playerRy - playerY) < 0.001f) {
            playerRenderWaypoints.clear();
            return;
        }
        enqueueRenderWaypoint(playerRenderWaypoints, playerX, playerY);
    }

    /** 経由点を末尾へ追加する（直前と同一座標は重複させない）。 */
    static void enqueueRenderWaypoint(List<int[]> waypoints, int x, int y) {
        if (!waypoints.isEmpty()) {
            int[] last = waypoints.get(waypoints.size() - 1);
            if (last[0] == x && last[1] == y) {
                return;
            }
        }
        waypoints.add(new int[]{x, y});
    }

    /** 描画位置 (rx,ry) と速度 (vx,vy) を目標 (tx,ty) へ滑らかに進め、
     * 結果を smoothOut に入れる。最高速度は基本 1/MOVE_TIME マス/秒で、
     * 滑りなどで遅れが大きいときだけ追いつき速度にする。
     * 目標へ近づくほど許容速度を下げて（制動距離から逆算）、
     * 行き過ぎや揺り戻しなく止まる。加速度にも上限を付け、
     * 速度ベクトル自体が連続的に変化する。 */
    private void smoothMove(float rx, float ry, float vx, float vy,
            float tx, float ty, float delta) {
        smoothMove(rx, ry, vx, vy, tx, ty, delta, true);
    }

    private void smoothMove(float rx, float ry, float vx, float vy,
            float tx, float ty, float delta, boolean brakeAtTarget) {
        float dx = tx - rx;
        float dy = ty - ry;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        // 最高速度は基本 1/MOVE_TIME マス/秒（斜めは軸成分が揃うよう√2倍まで）。
        // 以前は遅れ/0.12 を下限なしで使っていたため、1マス移動でも
        // 初速が約8マス/秒から減衰する指数的な動きになり、1マスごとに
        // 速くなっては緩む離散感・揺り戻し感が出ていた。
        // 追いつき速度は遅れに応じて連続的に上げる（Issue #15）。
        // 以前は遅れ1.8マスを境に 2.5マス/秒 → 遅れ/0.12（上限16.7）へ
        // 跳ね上がり、連打で遅れが蓄積すると瞬間移動のように飛んで見えた。
        // 遅れ1.3マス（長押し先行発行の上限）までは基本速度のまま、
        // それを超えた分だけ最大3倍まで滑らかに速くする（滑る床などで
        // 遅れが大きい場合も、急に飛ばずに追いつく）。
        float maxSpeed = computeMoveMaxSpeed(dx, dy);
        // 最高速度まで約0.05秒で加速する加速度。制動も同じ加速度で計算する。
        float accel = maxSpeed / 0.05f;
        float desiredVx = 0f;
        float desiredVy = 0f;
        if (dist > 0.0001f) {
            // 制動距離 v^2/(2a) が残り距離に収まる速度まで落とす。
            float brakeSpeed = (float) Math.sqrt(2f * accel * dist);
            float speed = brakeAtTarget ? Math.min(maxSpeed, brakeSpeed) : maxSpeed;
            desiredVx = dx / dist * speed;
            desiredVy = dy / dist * speed;
        }
        // 速度を目標速度へ加速度上限の範囲で近づける。
        float dvx = desiredVx - vx;
        float dvy = desiredVy - vy;
        float dv = (float) Math.sqrt(dvx * dvx + dvy * dvy);
        float maxDv = accel * delta;
        if (dv > maxDv && dv > 0.0001f) {
            dvx = dvx / dv * maxDv;
            dvy = dvy / dv * maxDv;
        }
        vx += dvx;
        vy += dvy;
        float stepX = vx * delta;
        float stepY = vy * delta;
        float step = (float) Math.sqrt(stepX * stepX + stepY * stepY);
        if (step >= dist) {
            // 目標へ到達（行き過ぎ防止）。速度も止める。
            rx = tx;
            ry = ty;
            if (brakeAtTarget) {
                vx = 0f;
                vy = 0f;
            }
        } else {
            rx += stepX;
            ry += stepY;
        }
        smoothOut[0] = rx;
        smoothOut[1] = ry;
        smoothOut[2] = vx;
        smoothOut[3] = vy;
    }

    /** 歩行時の上下動：常時歩行に合わせて小さく跳ねる（1歩＝WALK_CYCLE/2ごとに
     * 1回上に跳ねる）。 */
    private float playerBob() {
        return (float) (Math.abs(Math.sin(walkAnimTime * Math.PI / (WALK_CYCLE / 2f)))
                * 3 * TILE / 64f);
    }

    /** 歩行フレーム：常時歩行のため静止中も時間で切り替える。
     * 歩行1サイクルはWALK_CYCLE秒（8フレームで1フレーム0.12秒）。 */
    private int walkFrame() {
        int frames = sprites.heroFrameCount(playerFacing);
        float frameTime = WALK_CYCLE / frames;
        return (int) (walkAnimTime / frameTime) % frames;
    }

    /** 上層の霧：フロア上に霧スプライトのパーティクルを漂わせる（中層51Fから）。 */
    private void updateFog(float delta) {
        if (floorNumber <= 50) {
            return;
        }
        float alpha = 0.08f + (floorNumber - 51) * 0.02f;
        if (alpha > 0.15f) {
            alpha = 0.15f;
        }
        fogTimer -= delta;
        if (fogTimer > 0) {
            return;
        }
        fogTimer = 0.2f;
        // 霧が残る量は薄く長持ちするパーティクルで調整する
        int count = 0;
        for (Particle p : particles) {
            if (p.tex != null) {
                count++;
            }
        }
        if (count < 8) {
            Particle p = new Particle();
            p.x = playerX + (float) (Math.random() * 24 - 12) + 0.5f;
            p.y = playerY + (float) (Math.random() * 24 - 12) + 0.5f;
            p.vx = (float) (Math.random() * 0.6 - 0.3);
            p.vy = (float) (Math.random() * 0.6 - 0.3);
            p.maxLife = p.life = 10f;
            p.size = 0f;
            p.r = 1f;
            p.g = 1f;
            p.b = 1f;
            p.alpha = alpha;
            p.tex = sprites.fog;
            p.texW = 240f;
            particles.add(p);
        }
    }

    /** 左右の闇のグラデーション：画面端側はほぼ不透明（alpha 0.92）。
     * 色はドーパミン低下時の赤みを入れるため drawHud で毎フレーム決める。 */
    /** 左右の闇のグラデーション：ダンジョン端側の色（透明）。 */
    private static final Color FLOOR_EDGE_DARK = new Color(0f, 0f, 0.02f, 0.9f);
    private static final Color FLOOR_EDGE_CLEAR = new Color(0f, 0f, 0.02f, 0f);
    private static final float[] DOOR_FLOOR_TINT = {1.0f, 0.78f, 0.35f};

    /** 右の闇に置くミニマップ（モード2）の1マスサイズ。 */
    private float minimapCell() {
        return MallHudRenderer.minimapCell(floor.w, floor.h);
    }

    /** 左右の闇（＋下部メッセージ統合暗転）とUIを描く（MallHudRenderer へ委譲）。 */
    private void drawHud(boolean showPlayOverlays) {
        MallHudRenderer.HudState s = hudState;
        s.floor = floor;
        s.floorNumber = floorNumber;
        s.bossFloor = isBossFloor;
        s.playerHp = playerHp;
        s.playerMaxHp = playerMaxHp();
        s.dopamine = dopamine;
        s.playerStatus = playerStatus;
        s.playerLevel = playerLevel;
        s.baseAttack = PLAYER_ATTACK;
        s.baseDefense = PLAYER_DEFENSE;
        s.debugAttackOverride = debugAttackOverride;
        s.debugDefenseOverride = debugDefenseOverride;
        s.playerAttack = playerAttack();
        s.playerAttackEffective = playerAttackEffective();
        s.playerDefense = playerDefense();
        s.equippedWeapon = equippedWeapon;
        s.equippedArmor = equippedArmor;
        s.turn = turn;
        s.playerGold = playerGold;
        s.minimapMode = minimapMode;
        s.inventorySize = inventory.size();
        s.recentActivityKinds = recentActivityKinds;
        s.recentActivityActions = recentActivityActions;
        if (showPlayOverlays && notificationBanner.isStatusActive()) {
            s.bottomMessageAlpha = notificationBanner.statusAlpha();
            s.bottomMessageGradLines = notificationBanner.gradientHeightLines();
        } else {
            s.bottomMessageAlpha = 0f;
            s.bottomMessageGradLines = 0f;
        }
        s.whitePixel = sprites.whitePixel;
        hudRenderer.drawHud(s);
    }

    private float[] titleMenuGeometry() {
        return overlayRenderer.titleMenuGeometry();
    }

    private float[] inventoryGeometry() {
        return overlayRenderer.inventoryGeometry(inventoryMenuItems().size());
    }

    private void drawInventory() {
        if (showInventoryStatus) {
            GameRules.StatusBreakdown bd = GameRules.computeStatusBreakdown(
                    PLAYER_ATTACK, PLAYER_DEFENSE, playerLevel,
                    equippedWeapon, equippedArmor, dopamine,
                    debugAttackOverride, debugDefenseOverride);
            overlayRenderer.drawInventoryStatusBreakdown(
                    bd, equippedWeapon, equippedArmor, playerHp, playerMaxHp(), dopamine);
            return;
        }
        overlayRenderer.drawInventory(inventoryMenuItems(), inventory.size(), selectedItem,
                equippedWeapon, equippedArmor, playerHp, playerMaxHp(), flashTimer > 0f);
    }

    private float[] stairsConfirmGeometry() {
        return overlayRenderer.stairsConfirmGeometry();
    }

    private void drawStairsConfirm() {
        overlayRenderer.drawStairsConfirm(stairsConfirmIndex);
    }

    private void drawGameOver() {
        overlayRenderer.drawGameOver(floorNumber, turn, runRecord.runDefeats(),
                playerGold, runRecord, gameOverOverlayElapsed,
                gameOverCause, gameOverSourceName, gameOverDamage);
    }

    private final MallOverlayRenderer.EnemyVisibility minimapEnemyVisibility =
            new MallOverlayRenderer.EnemyVisibility() {
                @Override
                public boolean isVisible(Enemy e) {
                    return enemyVisible(e);
                }
            };

    private void drawMinimap() {
        overlayRenderer.drawMinimap(floor, minimapMode, minimapCell(),
                playerX, playerY, enemies, minimapEnemyVisibility,
                depositNpcs.floorNpcs(), sprites.whitePixel);
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
    }

    /** ホールド移動の経過・方向・停止ロックをリセットする（Issue #351 / #560）。 */
    void resetHoldMove() {
        holdMoveTimer = 0f;
        holdMoveDx = 0;
        holdMoveDy = 0;
        holdMoveRepeating = false;
        holdMoveBlocked = false;
    }

    /**
     * pause() / hide() 共通の入力状態クリア（Issue #37 / #351）。
     * フォーカス喪失中に keyUp() を取りこぼしても、復帰後にクイックアクションUIが
     * 開きっぱなし／再入ロック残りのままになったり、ホールド・予約・ダッシュ状態から
     * 意図しない1歩や向き変更が発生したりしないようにする。
     */
    void clearInputStateOnPause() {
        heldKeys.clear();
        bufferedMoves.clear();
        lastDirectionKey = -1;
        quickActionSelector.reset();
        faceReserved = false;
        dashDoneDx = 0;
        dashDoneDy = 0;
        dashLastDx = 0;
        dashLastDy = 0;
        dashBumpShown = false;
        clearPendingCardinalMove();
        resetHoldMove();
        resetHoldWait();
        resetDebugMenuHold();
    }

    /** Issue #351 テスト用：pause() / hide() でクリアすべき入力状態が残っていないか確認する。 */
    boolean hasAnyPauseClearableInputState() {
        return !heldKeys.isEmpty()
                || !bufferedMoves.isEmpty()
                || lastDirectionKey != -1
                || quickActionSelector.isOpen()
                || quickActionSelector.isLockedUntilRelease()
                || faceReserved
                || dashDoneDx != 0
                || dashDoneDy != 0
                || dashLastDx != 0
                || dashLastDy != 0
                || dashBumpShown
                || holdMoveTimer != 0f
                || holdMoveDx != 0
                || holdMoveDy != 0
                || holdMoveRepeating
                || holdMoveBlocked
                || pendingCardinalActive
                || pendingCardinalTimer != 0f
                || pendingCardinalDx != 0
                || pendingCardinalDy != 0
                || holdWaitTimer != 0f
                || holdWaitRepeating
                || holdWaitBlocked
                || debugHoldDir != 0
                || debugHoldTimer != 0f
                || debugHoldRepeating;
    }

    /** Issue #351 テスト用：ホールド系入力の1フレーム更新を呼び出す。 */
    void tickHeldInputForTest(float delta) {
        updateHeldInput(delta);
    }

    /** Issue #351 テスト用：ホールド・ダッシュ系に非初期状態を一括設定する。 */
    void seedHoldAndDashInputStateForTest() {
        heldKeys.add(Integer.valueOf(Input.Keys.RIGHT));
        heldKeys.add(Integer.valueOf(Input.Keys.SHIFT_LEFT));
        bufferedMoves.add(new int[] { 1, 0 });
        lastDirectionKey = Input.Keys.RIGHT;
        faceReserved = true;
        dashDoneDx = 1;
        dashDoneDy = 0;
        dashLastDx = 1;
        dashLastDy = 0;
        dashBumpShown = true;
        holdMoveTimer = 0.25f;
        holdMoveDx = 1;
        holdMoveDy = 0;
        holdMoveRepeating = true;
        holdMoveBlocked = true;
        pendingCardinalActive = true;
        pendingCardinalDx = 1;
        pendingCardinalDy = 0;
        pendingCardinalTimer = 0.02f;
        holdWaitTimer = 0.5f;
        holdWaitRepeating = true;
        holdWaitBlocked = true;
    }

    @Override
    public void pause() {
        clearInputStateOnPause();
        encyclopedia.saveIfTitleStatsDirty();
    }

    @Override
    public void resume() {
    }

    @Override
    public void hide() {
        clearInputStateOnPause();
        encyclopedia.saveIfTitleStatsDirty();
    }

    @Override
    public void dispose() {
        music.dispose();
        sfx.dispose();
        if (sprites != null) {
            sprites.dispose();
        }
        if (overlayRenderer != null) {
            overlayRenderer.dispose();
        }
        shapes.dispose();
        batch.dispose();
        Fonts.dispose();
    }
}
