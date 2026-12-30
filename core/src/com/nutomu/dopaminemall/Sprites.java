package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.FileTextureData;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * シレン風見下ろし用のスプライト集。画像生成モデルで作ったシートを
 * tools/slice_sheets.py で切り出した PNG を android/assets/sprites2d/ から読む。
 * 壁は1マス＝1チップだが、タイルより背の高い壁チップ（幅64×高さ128相当）
 * を使い、下端をタイルの下端に合わせて上に伸ばして描く。
 * Linear フィルタでなめらかに表示する（描画時に縮小するため）。
 * 敵・アイテム・小物は種類ごとのキャッシュで読み込む。
 * キャラクターの表示サイズ正規化：tools/make_norm.py で測った
 * android/assets/sprites2d/norm.json（内容の bounding box・不透明
 * ピクセル数・方向ごとの倍率）を読み、向きによる見た目の大きさの
 * ばらつきを抑えて描く。足元には柔らかい影を描くためのテクスチャも
 * ここで作る（Pixmap で楕円のグラデーションを生成）。
 */
public class Sprites {
    private final List<Texture> all = new ArrayList<Texture>();
    /** 個別 PNG フォールバック用テクスチャのキャッシュ（アトラス未収録時の安全弁）。 */
    private final Map<String, Texture> cache = new HashMap<String, Texture>();
    /** キャラクター・アイテム・小物用リージョンのキャッシュ（アトラス検索を毎フレーム行わないため）。 */
    private final Map<String, TextureRegion> regionCache = new HashMap<String, TextureRegion>();
    /** 未配置スプライトの負キャッシュ（毎フレームのアトラス全走査・ファイル探索・例外送出を防ぐ）。 */
    private final Set<String> missingRegions = new HashSet<String>();
    /** スプラッシュ画像の LRU キャッシュ上限（512×1024 RGBA+ミップマップ 約2.67MB/枚 × 8枚 ≒ 約21.3MB）。 */
    static final int OPTIONAL_SPLASH_CACHE_MAX = 8;

    /**
     * 固定上限の配列ベース LRU キャッシュ（GWT 互換・MRU ヒット時は無アロケーション）。
     * {@code keys[0]} が最新（MRU）、{@code keys[count - 1]} が最古（LRU）。
     */
    static final class SplashLruCache<T> {
        interface Disposer<T> {
            void dispose(T value);
        }

        private final int maxSize;
        private final String[] keys;
        private final Object[] values;
        private int count;

        SplashLruCache(int maxSize) {
            if (maxSize <= 0) {
                throw new IllegalArgumentException("maxSize must be positive: " + maxSize);
            }
            this.maxSize = maxSize;
            this.keys = new String[maxSize];
            this.values = new Object[maxSize];
        }

        int size() {
            return count;
        }

        @SuppressWarnings("unchecked")
        T get(String key) {
            if (key == null || count == 0) {
                return null;
            }
            if (keys[0].equals(key)) {
                return (T) values[0];
            }
            for (int i = 1; i < count; i++) {
                if (keys[i].equals(key)) {
                    String hitKey = keys[i];
                    Object hitVal = values[i];
                    for (int j = i; j > 0; j--) {
                        keys[j] = keys[j - 1];
                        values[j] = values[j - 1];
                    }
                    keys[0] = hitKey;
                    values[0] = hitVal;
                    return (T) hitVal;
                }
            }
            return null;
        }

        @SuppressWarnings("unchecked")
        void put(String key, T value, Disposer<T> disposer) {
            if (key == null || value == null) {
                return;
            }
            for (int i = 0; i < count; i++) {
                if (keys[i].equals(key)) {
                    T previous = (T) values[i];
                    for (int j = i; j > 0; j--) {
                        keys[j] = keys[j - 1];
                        values[j] = values[j - 1];
                    }
                    keys[0] = key;
                    values[0] = value;
                    if (previous != null && previous != value && disposer != null) {
                        disposer.dispose(previous);
                    }
                    return;
                }
            }
            T evicted = null;
            if (count == maxSize) {
                evicted = (T) values[maxSize - 1];
                for (int j = maxSize - 1; j > 0; j--) {
                    keys[j] = keys[j - 1];
                    values[j] = values[j - 1];
                }
            } else {
                for (int j = count; j > 0; j--) {
                    keys[j] = keys[j - 1];
                    values[j] = values[j - 1];
                }
                count++;
            }
            keys[0] = key;
            values[0] = value;
            if (evicted != null && disposer != null) {
                disposer.dispose(evicted);
            }
        }

        @SuppressWarnings("unchecked")
        void clear(Disposer<T> disposer) {
            int n = count;
            if (n == 0) {
                return;
            }
            Object[] toDispose = new Object[n];
            for (int i = 0; i < n; i++) {
                toDispose[i] = values[i];
                keys[i] = null;
                values[i] = null;
            }
            count = 0;
            if (disposer != null) {
                for (int i = 0; i < n; i++) {
                    if (toDispose[i] != null) {
                        disposer.dispose((T) toDispose[i]);
                    }
                }
            }
        }
    }

    private static final SplashLruCache.Disposer<Texture> TEXTURE_DISPOSER =
            new SplashLruCache.Disposer<Texture>() {
                @Override
                public void dispose(Texture value) {
                    if (value != null) {
                        value.dispose();
                    }
                }
            };

    /** スプラッシュ画像の LRU キャッシュ（all とは所有権を分離し、追い出し・dispose 時に解放）。 */
    private final SplashLruCache<Texture> optionalSplashCache =
            new SplashLruCache<Texture>(OPTIONAL_SPLASH_CACHE_MAX);
    /** 未配置・非透過・読込失敗スプラッシュの負キャッシュ（LRU 上限から分離）。 */
    private final Set<String> missingOptionalSplashes = new HashSet<String>();

    private static final int CHAR_DIR_COUNT = 8;
    private static final int CHAR_FRAME_COUNT = 8;
    private static final int ENEMY_KIND_COUNT = Enemy.Kind.values().length;
    private static final byte ENEMY_MODE_SINGLE = 1;
    private static final byte ENEMY_MODE_DIR8 = 2;
    private static final byte ENEMY_MODE_CHIBI = 3;

    /** 主人公・敵スプライト名の静的遅延キャッシュ（Issue #593: 毎フレームの文字列生成を排除）。 */
    private static final String[][] HERO_SPRITE_NAMES = new String[CHAR_DIR_COUNT][CHAR_FRAME_COUNT];
    private static final String[][][][] ENEMY_SPRITE_NAMES = new String[ENEMY_KIND_COUNT][2][CHAR_DIR_COUNT][CHAR_FRAME_COUNT];
    private static final byte[][] ENEMY_SPRITE_MODE = new byte[ENEMY_KIND_COUNT][2];

    /** 描画ホットパス用の TextureRegion + Norm 正規化値キャッシュエントリ（Issue #593 案B）。 */
    static final class CharacterDrawEntry {
        final String name;
        final TextureRegion region;
        final float scale;
        final float bottomPad;
        final float centerOff;

        CharacterDrawEntry(String name, TextureRegion region, Norm n) {
            this.name = name;
            this.region = region;
            int rw = region.getRegionWidth();
            int rh = region.getRegionHeight();
            this.scale = n != null ? n.scale : 1f;
            if (n != null && n.h > 0) {
                this.bottomPad = rh - (n.y + n.h);
                this.centerOff = n.x + n.w / 2f - rw / 2f;
            } else {
                this.bottomPad = 0f;
                this.centerOff = 0f;
            }
        }
    }

    private final CharacterDrawEntry[][] heroDrawCache = new CharacterDrawEntry[CHAR_DIR_COUNT][CHAR_FRAME_COUNT];
    private final CharacterDrawEntry[][][][] enemyDrawCache = new CharacterDrawEntry[ENEMY_KIND_COUNT][2][CHAR_DIR_COUNT][CHAR_FRAME_COUNT];

    /** norm.json の1スプライト分の実測値。 */
    public static class Norm {
        /** 内容の bounding box（x, y は左上起点、ピクセル単位）。 */
        public int x, y, w, h;
        /** 不透明ピクセルの数。 */
        public int area;
        /** 方向ごとの表示サイズ正規化の倍率（1.0 が等倍）。 */
        public float scale = 1f;
    }
    /** スプライト名 → 実測値（norm.json が読めない場合は空）。 */
    private final Map<String, Norm> norm = new HashMap<String, Norm>();

    /** 床・壁オートタイル・壁装飾・壁デカール・床ギミックをまとめたアトラス
     * （2048x1024、全41スプライト。tools/build_tiles_atlas.py で生成）。
     * 同一テクスチャにまとめることで描画時のテクスチャ切替（SpriteBatch のフラッシュ）
     * を大幅に削減する。 */
    public final TextureAtlas tilesAtlas;
    /** 主人公・全敵キャラクターをまとめたマルチページアトラス
     * （tools/build_sprites_atlas.py で生成。Web 版の初回リクエスト数を大幅削減する）。 */
    public final TextureAtlas charactersAtlas;
    /** 家具・施設・小物・アイテム・エフェクトをまとめたアトラス
     * （tools/build_sprites_atlas.py で生成）。 */
    public final TextureAtlas worldAtlas;
    /** 床タイル（コード生成 v2。素材ごとに a/b の2バリアント。
     * 階シード＋座標のハッシュで選び、同じ階ではセルごとに安定する）。 */
    public final TextureRegion floorMallA;
    public final TextureRegion floorMallB;
    public final TextureRegion floorWoodA;
    public final TextureRegion floorWoodB;
    public final TextureRegion floorCarpetA;
    public final TextureRegion floorCarpetB;
    public final TextureRegion floorFunctionalA;
    public final TextureRegion floorFunctionalB;
    public final TextureRegion floorSupermarketA;
    public final TextureRegion floorSupermarketB;
    /** 壁のオートタイル（上面の露出辺を暗くした8バリアント）。
     * ビット：0=北が露出、1=東が露出、2=西が露出。南は上面と前面の
     * 色の境目で既に分かるため使わない。 */
    public final TextureRegion[] wallAuto = new TextureRegion[8];
    /** 壁オートタイルの上面リージョン（マスク0〜7、Issue #705: 上面と前面の2層描画用）。 */
    public final TextureRegion[] wallAutoTop = new TextureRegion[8];
    /** 壁オートタイルの前面リージョン（マスク0〜7、Issue #705: 上面と前面の2層描画用）。 */
    public final TextureRegion[] wallAutoFront = new TextureRegion[8];
    /** 壁装飾タイル（シオリ本番、2026-12-12）。[種類][スライス0〜3]。
     * 種類0=スーパー、1=ゲームセンター。セット絵（横4タイル）を
     * 壁帯76px（前面48＋上面約28）にスライスしたもの。 */
    public final TextureRegion[][] wallDeco = new TextureRegion[2][4];
    /** 壁デカール（シオリ、2026-12-14）。[0=現代版（下層）/1=旧版（中層以上）]
     * [種類0=ポスター、1=ドア、2=シャッター、3=看板、4=窓]。
     * 壁帯102x76px（前面48＋上面28）に位置込みで配置した204x152画像。 */
    public final TextureRegion[][] wallDecal = new TextureRegion[2][5];
    /** 店種別デカール（ハナ）。添字は MallScreen.DECAL_* の5〜15に対応。 */
    public final TextureRegion[] shopDecal = new TextureRegion[11];
    /** 床ギミックのタイル画像（tilesAtlas から取得）。 */
    private final TextureRegion gimmickSlippery;
    private final TextureRegion gimmickAdhesive;
    private final TextureRegion gimmickMine;
    private final TextureRegion gimmickSpin;
    private final TextureRegion gimmickHeal;
    private final TextureRegion gimmickDp;
    private final TextureRegion gimmickPitfall;
    private final TextureRegion gimmickLaunch;
    private final TextureRegion gimmickWarp;
    public final TextureRegion bookshelf;
    public final TextureRegion shelf;
    public final TextureRegion counter;
    public final TextureRegion table;
    public final TextureRegion arcade;
    public final TextureRegion escalator;
    public final TextureRegion stairs;
    public final TextureRegion stage;
    public final TextureRegion bench;
    public final TextureRegion fog;
    /** 斬撃エフェクト（白い弧）。 */
    public final TextureRegion slash;
    /** ヒット時の星エフェクト。 */
    public final TextureRegion hitstar;
    /** キャラクターの足元の柔らかい影（Pixmap で生成した楕円グラデーション）。 */
    public final Texture shadow;
    /** 停電フロア用の円形グラデーション暗転マスク（起動時1回のみ生成・流用。Issue #266）。 */
    public final Texture blackoutMask;
    /** 停電フロア用のマスク外縁塗りつぶし1x1テクスチャ（Issue #266）。 */
    public final Texture blackoutSolid;
    /** 視覚ガイド等の単色矩形描画を SpriteBatch へ統合するための 1x1 白テクスチャ（Issue #312）。 */
    public final Texture whitePixel;
    /** 床のオートタイル：壁際の影（Pixmap で生成したグラデーション）。
     * 壁に面する辺から内側へ薄くなる。4方向分を1枚のアトラス
     * （256x64、左から0=北、1=東、2=南、3=西）にまとめ、描画時の
     * テクスチャ切替（バッチのフラッシュ）をなくす。1枚にまとめないと
     * 床タイルごとにテクスチャが切り替わり、描画が極端に重くなる
     * （2026-11-30、にゅーいちの指摘：表示改善後にカクカクになった）。 */
    public final Texture floorShadowAtlas;
    public final TextureRegion[] floorShadow = new TextureRegion[4];
    /** 4店種の店内床・内壁プロシージャルアトラス（起動時1回のみ生成・キャッシュ、Issue #454 第2段階）。 */
    public final Texture shopInteriorFloorAtlas;
    public final TextureRegion[][] shopInteriorFloors = new TextureRegion[TenantShopType.values().length][2];
    public final Texture shopInteriorWallAtlas;
    public final TextureRegion[] shopInteriorWalls = new TextureRegion[TenantShopType.values().length];
    /** タイトル画面背景（ルナ採用、2026-12-13）。1280x720。 */
    public final Texture titleBackground;
    /** タイトルロゴ（ルナ、ネオン横1行・透過、2026-12-13採用）。光の広がり込みで切り取り済み。 */
    public final Texture titleLogo;

    /** 装飾用の小物の種類。 */
    public enum Prop {
        LANTERN, PLANT, VENDING, TRASH, CART, SIGN, BENCH, LAMP, COINS
    }

    public Sprites() {
        loadNorm();
        tilesAtlas = new TextureAtlas(Gdx.files.internal("sprites2d/tiles.atlas"));
        charactersAtlas = new TextureAtlas(Gdx.files.internal("sprites2d/characters.atlas"));
        worldAtlas = new TextureAtlas(Gdx.files.internal("sprites2d/world.atlas"));
        floorMallA = atlasRegion("floor_mall_a");
        floorMallB = atlasRegion("floor_mall_b");
        floorWoodA = atlasRegion("floor_wood_a");
        floorWoodB = atlasRegion("floor_wood_b");
        floorCarpetA = atlasRegion("floor_carpet_a");
        floorCarpetB = atlasRegion("floor_carpet_b");
        floorFunctionalA = atlasRegion("floor_functional_a");
        floorFunctionalB = atlasRegion("floor_functional_b");
        floorSupermarketA = atlasRegion("floor_supermarket_a");
        floorSupermarketB = atlasRegion("floor_supermarket_b");
        for (int i = 0; i < wallAuto.length; i++) {
            wallAuto[i] = atlasRegion("wall_auto/wall_" + i);
            int topH = Math.round(wallAuto[i].getRegionHeight()
                    * LowerMallStyle.SHOP_WALL_TOP_PX / (float) LowerMallStyle.SHOP_WALL_TEX_H);
            int frontH = wallAuto[i].getRegionHeight() - topH;
            wallAutoTop[i] = new TextureRegion(wallAuto[i], 0, 0, wallAuto[i].getRegionWidth(), topH);
            wallAutoFront[i] = new TextureRegion(wallAuto[i], 0, topH, wallAuto[i].getRegionWidth(), frontH);
        }
        for (int i = 0; i < 4; i++) {
            wallDeco[0][i] = atlasRegion("wall_deco/supermarket_" + i);
            wallDeco[1][i] = atlasRegion("wall_deco/gamecenter_" + i);
        }
        String[] decalKinds = {"poster", "door", "shutter", "sign", "window"};
        for (int i = 0; i < decalKinds.length; i++) {
            wallDecal[0][i] = atlasRegion("wall_decal/" + decalKinds[i] + "_modern");
            wallDecal[1][i] = atlasRegion("wall_decal/" + decalKinds[i] + "_old");
        }
        String[] shopDecalKinds = {"window_boutique", "window_cafe", "window_bookstore",
                "sign_boutique", "sign_general", "sign_cafe", "sign_bookstore",
                "poster_boutique", "poster_general", "poster_cafe", "poster_bookstore"};
        for (int i = 0; i < shopDecalKinds.length; i++) {
            shopDecal[i] = atlasRegion("wall_decal/" + shopDecalKinds[i] + "_modern");
        }
        gimmickSlippery = atlasRegion("gimmick_slippery");
        gimmickAdhesive = atlasRegion("gimmick_adhesive");
        gimmickMine = atlasRegion("gimmick_mine");
        gimmickSpin = atlasRegion("gimmick_spin");
        gimmickHeal = atlasRegion("gimmick_heal");
        gimmickDp = atlasRegion("gimmick_dp");
        gimmickPitfall = atlasRegion("gimmick_pitfall");
        gimmickLaunch = atlasRegion("gimmick_launch");
        gimmickWarp = atlasRegion("gimmick_warp");
        bookshelf = worldRegion("bookshelf");
        shelf = worldRegion("shelf");
        counter = worldRegion("counter");
        table = worldRegion("table");
        arcade = worldRegion("arcade");
        escalator = worldRegion("escalator");
        stairs = worldRegion("stairs");
        stage = worldRegion("stage");
        bench = worldRegion("bench");
        fog = worldRegion("fog");
        slash = worldRegion("slash");
        hitstar = worldRegion("hitstar");
        shadow = makeShadowTexture();
        blackoutMask = makeBlackoutMaskTexture();
        blackoutSolid = makeBlackoutSolidTexture();
        whitePixel = makeWhitePixelTexture();
        floorShadowAtlas = makeFloorShadowAtlas();
        for (int i = 0; i < floorShadow.length; i++) {
            floorShadow[i] = new TextureRegion(floorShadowAtlas, i * 64, 0, 64, 64);
        }
        shopInteriorFloorAtlas = makeShopInteriorFloorAtlas();
        shopInteriorWallAtlas = makeShopInteriorWallAtlas();
        int sSize = LowerMallStyle.SHOP_FLOOR_TEX_SIZE;
        int wTex = LowerMallStyle.SHOP_WALL_TEX_W;
        int hFront = LowerMallStyle.SHOP_WALL_FRONT_H;
        LowerMallStyle.ShopInteriorStyle[] shopStyles = LowerMallStyle.allShopInteriorStyles();
        for (int i = 0; i < shopStyles.length; i++) {
            int ord = shopStyles[i].shopType.ordinal();
            shopInteriorFloors[ord][0] = new TextureRegion(shopInteriorFloorAtlas, i * sSize, 0, sSize, sSize);
            shopInteriorFloors[ord][1] = new TextureRegion(shopInteriorFloorAtlas, i * sSize, sSize, sSize, sSize);
            shopInteriorWalls[ord] = new TextureRegion(shopInteriorWallAtlas, i * wTex, 0, wTex, hFront);
        }
        titleBackground = loadPath("splash/title.jpg");
        titleLogo = loadPath("splash/title_logo.png");
    }

    /** norm.json（キャラクタースプライトの実測値）を読み込む。
     * 読めない場合は倍率 1.0（正規化なし）で描く。 */
    private void loadNorm() {
        try {
            JsonValue root = new JsonReader().parse(
                    Gdx.files.internal("sprites2d/norm.json"));
            for (JsonValue child = root.child; child != null; child = child.next) {
                Norm n = new Norm();
                n.x = child.getInt("x", 0);
                n.y = child.getInt("y", 0);
                n.w = child.getInt("w", 0);
                n.h = child.getInt("h", 0);
                n.area = child.getInt("area", 0);
                n.scale = child.getFloat("scale", 1f);
                norm.put(child.name, n);
            }
        } catch (Exception e) {
            Gdx.app.log("Sprites", "norm.json could not be loaded: " + e.getMessage());
        }
    }

    /** スプライト名に対応する実測値を返す。なければ null（等倍で描く）。 */
    public Norm normOf(String name) {
        return norm.get(name);
    }

    /** プロシージャル生成テクスチャ用の Pixmap ファクトリ（GWT 互換・Issue #357）。 */
    interface PixmapSupplier {
        Pixmap create();
    }

    /**
     * プロシージャル生成テクスチャを LibGDX の managed テクスチャとして扱うための {@link TextureData}（Issue #357）。
     * {@link #prepare()} ごとに新しい {@link Pixmap} を生成し、アップロード後に {@link #disposePixmap()} で
     * 即座に解放することで追加 RAM 常駐をゼロに保ちつつ、Android の GL コンテキスト復帰時に自動再生成・再転送される。
     */
    static final class ManagedProceduralTextureData implements TextureData {
        private final int width;
        private final int height;
        private final Pixmap.Format format;
        private final PixmapSupplier supplier;
        private Pixmap pixmap;
        private boolean prepared;

        ManagedProceduralTextureData(int width, int height, Pixmap.Format format, PixmapSupplier supplier) {
            this.width = width;
            this.height = height;
            this.format = format;
            this.supplier = supplier;
        }

        @Override
        public TextureDataType getType() {
            return TextureDataType.Pixmap;
        }

        @Override
        public boolean isPrepared() {
            return prepared;
        }

        @Override
        public void prepare() {
            if (prepared) {
                throw new GdxRuntimeException("Already prepared");
            }
            pixmap = supplier.create();
            prepared = true;
        }

        @Override
        public Pixmap consumePixmap() {
            if (!prepared) {
                throw new GdxRuntimeException("Call prepare() before calling consumePixmap()");
            }
            prepared = false;
            Pixmap result = pixmap;
            pixmap = null;
            return result;
        }

        @Override
        public boolean disposePixmap() {
            return true;
        }

        @Override
        public void consumeCustomData(int target) {
            throw new GdxRuntimeException("This TextureData implementation does not upload data itself");
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public Pixmap.Format getFormat() {
            return format;
        }

        @Override
        public boolean useMipMaps() {
            return false;
        }

        @Override
        public boolean isManaged() {
            return true;
        }
    }

    /** 停電フロア用の円形グラデーション暗転マスクの managed TextureData を生成する（Issue #266 / #357）。 */
    static TextureData createBlackoutMaskTextureData() {
        final int size = 128;
        return new ManagedProceduralTextureData(size, size, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                float half = (size - 1) / 2f;
                float outer = FloorEvent.BLACKOUT_GRADIENT_OUTER_TILES;
                float inner = FloorEvent.BLACKOUT_BRIGHT_RADIUS_TILES;
                float maxDark = FloorEvent.BLACKOUT_MAX_DARKNESS;
                Pixmap pm = new Pixmap(size, size, Pixmap.Format.RGBA8888);
                pm.setBlending(Pixmap.Blending.None);
                for (int py = 0; py < size; py++) {
                    float dy = (py - half) / half;
                    for (int px = 0; px < size; px++) {
                        float dx = (px - half) / half;
                        float distTiles = (float) Math.sqrt(dx * dx + dy * dy) * outer;
                        float a = FloorEvent.computeBlackoutAlpha(distTiles, inner, outer, maxDark);
                        pm.drawPixel(px, py, com.badlogic.gdx.graphics.Color.rgba8888(0f, 0f, 0f, a));
                    }
                }
                return pm;
            }
        });
    }

    /** 停電フロア用の円形グラデーション暗転マスクを1回だけ生成する（Issue #266 / #357）。 */
    private Texture makeBlackoutMaskTexture() {
        Texture t = new Texture(createBlackoutMaskTextureData());
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    /** 停電フロア用のマスク外縁（画面四隅）1x1 暗転の managed TextureData を生成する（Issue #266 / #357）。 */
    static TextureData createBlackoutSolidTextureData() {
        return new ManagedProceduralTextureData(1, 1, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
                pm.setBlending(Pixmap.Blending.None);
                pm.drawPixel(0, 0, com.badlogic.gdx.graphics.Color.rgba8888(
                        0f, 0f, 0f, FloorEvent.BLACKOUT_MAX_DARKNESS));
                return pm;
            }
        });
    }

    /** 停電フロア用のマスク外縁（画面四隅）を埋める 1x1 暗転テクスチャを生成する（Issue #266 / #357）。 */
    private Texture makeBlackoutSolidTexture() {
        Texture t = new Texture(createBlackoutSolidTextureData());
        all.add(t);
        return t;
    }

    /** 視覚ガイド等の単色矩形描画用 1x1 白の managed TextureData を生成する（Issue #312 / #357）。 */
    static TextureData createWhitePixelTextureData() {
        return new ManagedProceduralTextureData(1, 1, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
                pm.setBlending(Pixmap.Blending.None);
                pm.drawPixel(0, 0, com.badlogic.gdx.graphics.Color.rgba8888(1f, 1f, 1f, 1f));
                return pm;
            }
        });
    }

    /** 視覚ガイド等の単色矩形描画を SpriteBatch へ統合するための 1x1 白テクスチャを生成する（Issue #312 / #357）。 */
    private Texture makeWhitePixelTexture() {
        Texture t = new Texture(createWhitePixelTextureData());
        all.add(t);
        return t;
    }

    /** 足元の影テクスチャの managed TextureData を生成する（Issue #357）。 */
    static TextureData createShadowTextureData() {
        final int w = 64;
        final int h = 32;
        return new ManagedProceduralTextureData(w, h, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                for (int py = 0; py < h; py++) {
                    for (int px = 0; px < w; px++) {
                        float nx = (px - w / 2f) / (w / 2f);
                        float ny = (py - h / 2f) / (h / 2f);
                        float d = nx * nx + ny * ny;
                        float a = 0f;
                        if (d < 1f) {
                            float fall = 1f - d;
                            a = fall * fall * 0.4f;
                        }
                        pm.drawPixel(px, py, com.badlogic.gdx.graphics.Color.rgba8888(0f, 0f, 0f, a));
                    }
                }
                return pm;
            }
        });
    }

    /** 足元の影テクスチャを作る（黒い楕円が中心から外へ薄くなる。Issue #357 で managed 化）。 */
    private Texture makeShadowTexture() {
        Texture t = new Texture(createShadowTextureData());
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    /** 壁際の床の影アトラス（256x64）の managed TextureData を生成する（Issue #357）。 */
    static TextureData createFloorShadowAtlasTextureData() {
        final int w = 256;
        final int h = 64;
        final int grad = 24;
        final float maxA = 0.35f;
        return new ManagedProceduralTextureData(w, h, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                for (int py = 0; py < h; py++) {
                    for (int px = 0; px < w; px++) {
                        int dir = px / 64;
                        int lx = px % 64;
                        float d;
                        if (dir == 0) {
                            d = 1f - py / (float) grad;
                        } else if (dir == 1) {
                            d = 1f - (64 - 1 - lx) / (float) grad;
                        } else if (dir == 2) {
                            d = 1f - (64 - 1 - py) / (float) grad;
                        } else {
                            d = 1f - lx / (float) grad;
                        }
                        float a = 0f;
                        if (d > 0f) {
                            a = d * maxA;
                        }
                        pm.drawPixel(px, py, com.badlogic.gdx.graphics.Color.rgba8888(0f, 0f, 0f, a));
                    }
                }
                return pm;
            }
        });
    }

    /** 壁際の床の影アトラスを作る（256x64。左から0=北、1=東、2=南、3=西の
     * 64x64グラデーション。壁に面する辺が最も濃く、内側へ向かって薄くなる）。
     * 4方向を1枚にまとめることで、影の描画でテクスチャが切り替わらず、
     * バッチが1回で済む（2026-11-30、第2段階：床のオートタイル＋高速化。Issue #357 で managed 化）。 */
    private Texture makeFloorShadowAtlas() {
        Texture t = new Texture(createFloorShadowAtlasTextureData());
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    /** 4店種の店内床アトラス（256x128）の managed TextureData を生成する（Issue #454 第2段階）。 */
    static TextureData createShopInteriorFloorAtlasTextureData() {
        final LowerMallStyle.ShopInteriorStyle[] styles = LowerMallStyle.allShopInteriorStyles();
        final int cell = LowerMallStyle.SHOP_FLOOR_TEX_SIZE;
        final int w = cell * styles.length;
        final int h = cell * 2;
        return new ManagedProceduralTextureData(w, h, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
                pm.setBlending(Pixmap.Blending.None);
                float[] rgb = new float[3];
                for (int i = 0; i < styles.length; i++) {
                    LowerMallStyle.ShopInteriorStyle st = styles[i];
                    int ox = i * cell;
                    for (int variant = 0; variant < 2; variant++) {
                        int oy = variant * cell;
                        for (int py = 0; py < cell; py++) {
                            for (int px = 0; px < cell; px++) {
                                LowerMallStyle.computeShopFloorPixelRgb(st, px, py, variant, rgb);
                                pm.drawPixel(ox + px, oy + py,
                                        com.badlogic.gdx.graphics.Color.rgba8888(rgb[0], rgb[1], rgb[2], 1f));
                            }
                        }
                    }
                }
                return pm;
            }
        });
    }

    private Texture makeShopInteriorFloorAtlas() {
        Texture t = new Texture(createShopInteriorFloorAtlasTextureData());
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    /** 4店種の店内内壁前面アトラス（256x48）の managed TextureData を生成する（Issue #454 第2段階 / #705）。 */
    static TextureData createShopInteriorWallAtlasTextureData() {
        final LowerMallStyle.ShopInteriorStyle[] styles = LowerMallStyle.allShopInteriorStyles();
        final int cw = LowerMallStyle.SHOP_WALL_TEX_W;
        final int ch = LowerMallStyle.SHOP_WALL_FRONT_H;
        final int w = cw * styles.length;
        return new ManagedProceduralTextureData(w, ch, Pixmap.Format.RGBA8888, new PixmapSupplier() {
            @Override
            public Pixmap create() {
                Pixmap pm = new Pixmap(w, ch, Pixmap.Format.RGBA8888);
                pm.setBlending(Pixmap.Blending.None);
                float[] rgb = new float[3];
                for (int i = 0; i < styles.length; i++) {
                    LowerMallStyle.ShopInteriorStyle st = styles[i];
                    int ox = i * cw;
                    for (int fy = 0; fy < ch; fy++) {
                        for (int px = 0; px < cw; px++) {
                            LowerMallStyle.computeShopWallFrontPixelRgb(st, px, fy, rgb);
                            pm.drawPixel(ox + px, fy,
                                    com.badlogic.gdx.graphics.Color.rgba8888(rgb[0], rgb[1], rgb[2], 1f));
                        }
                    }
                }
                return pm;
            }
        });
    }

    private Texture makeShopInteriorWallAtlas() {
        Texture t = new Texture(createShopInteriorWallAtlasTextureData());
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    /** 4店種の店内床タイルを返す（Issue #454 第2段階）。 */
    public TextureRegion shopInteriorFloorTexture(TenantShopType shopType, int variant) {
        if (shopType == null) {
            return floorMallA;
        }
        TextureRegion r = shopInteriorFloors[shopType.ordinal()][variant & 1];
        return r != null ? r : floorMallA;
    }

    /** 4店種の店内内壁前面タイルを返す（Issue #454 第2段階 / #705）。 */
    public TextureRegion shopInteriorWallTexture(TenantShopType shopType) {
        if (shopType == null) {
            return wallAutoFront[0];
        }
        TextureRegion r = shopInteriorWalls[shopType.ordinal()];
        return r != null ? r : wallAutoFront[0];
    }

    /** 壁際の床の影（dir は 0=北、1=東、2=南、3=西）。アトラス内の領域。 */
    public TextureRegion floorShadowRegion(int dir) {
        return floorShadow[dir & 3];
    }

    /** 足元の柔らかい影を描く（batch.begin() の中で呼ぶこと）。 */
    public void drawShadow(SpriteBatch batch, float cx, float baseY, float width) {
        float h = width * 0.32f;
        batch.draw(shadow, cx - width / 2f, baseY - h / 2f + 2, width, h);
    }

    /** キャラクタースプライトを正規化して描く（batch.begin() の中で呼ぶこと）。
     * norm.json の方向ごとの倍率を掛け、内容の下端（足元）が baseY に、
     * 内容の横方向の中心が cx に来るように描く。 */
    public void drawCharacter(SpriteBatch batch, String name, float cx, float baseY,
                              float baseHeight) {
        drawCharacterRegion(batch, name, cachedRegion(name), cx, baseY, baseHeight);
    }

    /** 主人公の通常歩行スプライトを配列キャッシュ経由 O(1) で描く（Issue #593 案B）。
     * アクション再生中は対象外（従来の drawCharacter(batch, heroActionSpriteName(...), ...) を使用）。 */
    public void drawHero(SpriteBatch batch, int dir, int frame, float cx, float baseY,
                         float baseHeight) {
        drawCharacterEntry(batch, heroDrawEntry(dir, frame), cx, baseY, baseHeight);
    }

    /** 敵スプライトを配列キャッシュ経由 O(1) で描く（Issue #593 案B）。 */
    public void drawEnemy(SpriteBatch batch, Enemy.Kind kind, boolean isBoss, int dir, int frame,
                          float cx, float baseY, float baseHeight) {
        drawCharacterEntry(batch, enemyDrawEntry(kind, isBoss, dir, frame), cx, baseY, baseHeight);
    }

    CharacterDrawEntry heroDrawEntry(int dir, int frame) {
        int d = dir & 7;
        int f = frame & 7;
        CharacterDrawEntry entry = heroDrawCache[d][f];
        if (entry == null) {
            String name = heroSpriteNameStatic(d, f);
            entry = new CharacterDrawEntry(name, cachedRegion(name), norm.get(name));
            heroDrawCache[d][f] = entry;
        }
        return entry;
    }

    CharacterDrawEntry enemyDrawEntry(Enemy.Kind kind, boolean isBoss, int dir, int frame) {
        int k = kind.ordinal();
        int b = isBoss ? 1 : 0;
        byte mode = enemySpriteMode(kind, isBoss);
        int d = mode == ENEMY_MODE_SINGLE ? 0 : (dir & 7);
        int f = mode == ENEMY_MODE_CHIBI ? (frame & 7) : 0;
        CharacterDrawEntry entry = enemyDrawCache[k][b][d][f];
        if (entry == null) {
            String name = enemySpriteNameStatic(kind, d, f, isBoss);
            entry = new CharacterDrawEntry(name, cachedRegion(name), norm.get(name));
            enemyDrawCache[k][b][d][f] = entry;
        }
        return entry;
    }

    private void drawCharacterEntry(SpriteBatch batch, CharacterDrawEntry entry,
                                    float cx, float baseY, float baseHeight) {
        TextureRegion reg = entry.region;
        int rw = reg.getRegionWidth();
        int rh = reg.getRegionHeight();
        float drawH = baseHeight * entry.scale;
        float drawW = drawH * rw / (float) rh;
        float sx = drawW / rw;
        float sy = drawH / rh;
        batch.draw(reg, cx - drawW / 2f - entry.centerOff * sx,
                baseY - entry.bottomPad * sy, drawW, drawH);
    }

    private void clearCharacterDrawCaches() {
        for (int d = 0; d < CHAR_DIR_COUNT; d++) {
            for (int f = 0; f < CHAR_FRAME_COUNT; f++) {
                heroDrawCache[d][f] = null;
            }
        }
        for (int k = 0; k < ENEMY_KIND_COUNT; k++) {
            for (int b = 0; b < 2; b++) {
                for (int d = 0; d < CHAR_DIR_COUNT; d++) {
                    for (int f = 0; f < CHAR_FRAME_COUNT; f++) {
                        enemyDrawCache[k][b][d][f] = null;
                    }
                }
            }
        }
    }

    /** 任意キャラクタースプライトを描画する（未配置時は例外を投げず負キャッシュに記録して false を返す、Issue #577）。 */
    public boolean tryDrawCharacter(SpriteBatch batch, String name, float cx, float baseY,
                                    float baseHeight) {
        TextureRegion reg = findOptionalRegion(name);
        if (reg == null) {
            return false;
        }
        drawCharacterRegion(batch, name, reg, cx, baseY, baseHeight);
        return true;
    }

    private void drawCharacterRegion(SpriteBatch batch, String name, TextureRegion reg,
                                     float cx, float baseY, float baseHeight) {
        int rw = reg.getRegionWidth();
        int rh = reg.getRegionHeight();
        Norm n = norm.get(name);
        float scale = n != null ? n.scale : 1f;
        float drawH = baseHeight * scale;
        float drawW = drawH * rw / (float) rh;
        // 内容の下端・横中心のずれをテクスチャ座標から求めて補正する。
        float bottomPad = 0f;
        float centerOff = 0f;
        if (n != null && n.h > 0) {
            bottomPad = rh - (n.y + n.h);
            centerOff = n.x + n.w / 2f - rw / 2f;
        }
        float sx = drawW / rw;
        float sy = drawH / rh;
        batch.draw(reg, cx - drawW / 2f - centerOff * sx,
                baseY - bottomPad * sy, drawW, drawH);
    }

    private Texture load(String name) {
        return loadPath("sprites2d/" + name + ".png");
    }

    private Texture loadPath(String path) {
        Texture t = new Texture(Gdx.files.internal(path));
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        all.add(t);
        return t;
    }

    private TextureRegion atlasRegion(String name) {
        TextureRegion r = tilesAtlas.findRegion(name);
        if (r != null) {
            return r;
        }
        return new TextureRegion(load(name));
    }

    private TextureRegion worldRegion(String name) {
        TextureRegion r = worldAtlas.findRegion(name);
        if (r != null) {
            return r;
        }
        return new TextureRegion(load(name));
    }

    /** 壁のオートタイル用リージョン（マスク0〜7）。 */
    public TextureRegion wallAutoTexture(int mask) {
        return wallAuto[mask & 7];
    }

    /** 壁のオートタイル上面リージョン（マスク0〜7、Issue #705）。 */
    public TextureRegion wallAutoTopTexture(int mask) {
        return wallAutoTop[mask & 7];
    }

    /** 壁のオートタイル前面リージョン（マスク0〜7、Issue #705）。 */
    public TextureRegion wallAutoFrontTexture(int mask) {
        return wallAutoFront[mask & 7];
    }

    /** 壁装飾タイル（種類0=スーパー、1=ゲームセンター、スライス0〜3）。 */
    public TextureRegion wallDecoTexture(int kind, int slice) {
        return wallDeco[kind][slice & 3];
    }

    /** 壁デカール（modern=下層の現代版、kind 0=ポスター、1=ドア、
     * 2=シャッター、3=看板、4=窓）。 */
    public TextureRegion wallDecalTexture(boolean modern, int kind) {
        if (kind >= 5) {
            return shopDecal[kind - 5];
        }
        return wallDecal[modern ? 0 : 1][kind];
    }

    /** フロアタイプとバリアント（0/1）ごとの床タイル。 */
    public TextureRegion floorTexture(FloorType type, int variant) {
        boolean b = (variant & 1) == 1;
        switch (type) {
            case SUPERMARKET:
                return b ? floorWoodB : floorWoodA;
            case EVENT:
                return b ? floorCarpetB : floorCarpetA;
            case TENANT:
            default:
                return b ? floorMallB : floorMallA;
        }
    }

    /** 場所カテゴリ別の床テクスチャ種別とバリアント（0/1）から床タイルを返す（Issue #454）。 */
    public TextureRegion floorTexture(LowerMallStyle.FloorTextureKind kind, int variant) {
        boolean b = (variant & 1) == 1;
        switch (kind) {
            case WOOD:
                return b ? floorWoodB : floorWoodA;
            case CARPET:
                return b ? floorCarpetB : floorCarpetA;
            case FUNCTIONAL:
                return b ? floorFunctionalB : floorFunctionalA;
            case SUPERMARKET:
                return b ? floorSupermarketB : floorSupermarketA;
            case MALL:
            default:
                return b ? floorMallB : floorMallA;
        }
    }

    /** 地形タイルに対応するスプライト（床は floorTexture を使うこと）。 */
    public TextureRegion terrainTexture(Floor.Tile t) {
        switch (t) {
            case WALL:
                return wallAuto[0];
            case SHELF:
                return shelf;
            case MACHINE:
                return arcade;
            case TABLE:
                return table;
            case COUNTER:
                return counter;
            case STAGE:
                return stage;
            case SEAT:
                return bench;
            case ESCALATOR:
            case STAIRS:
                // Issue #455: 旧 STAIRS タイルもエスカレーターへ見た目統一（stairs アセットは将来の背景装飾候補として保持）
                return escalator;
            case FLOOR:
            default:
                return floorMallA;
        }
    }

    private Texture cached(String name) {
        Texture t = cache.get(name);
        if (t == null) {
            t = load(name);
            cache.put(name, t);
        }
        return t;
    }

    /** アトラス（characters / world / tiles）からリージョンを取得してキャッシュする。
     * アトラス未収録のスプライトは従来の個別 PNG 読み込みへフォールバックする。 */
    private TextureRegion cachedRegion(String name) {
        TextureRegion r = regionCache.get(name);
        if (r != null) {
            return r;
        }
        r = lookupAtlasRegion(name);
        if (r == null) {
            r = new TextureRegion(cached(name));
        }
        regionCache.put(name, r);
        return r;
    }

    /** アトラスおよび個別 PNG から任意リージョンを取得する（未配置時は負キャッシュして null を返す、Issue #577）。 */
    public TextureRegion findOptionalRegion(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        TextureRegion r = regionCache.get(name);
        if (r != null) {
            return r;
        }
        if (missingRegions.contains(name)) {
            return null;
        }
        r = lookupAtlasRegion(name);
        if (r == null && Gdx.files != null
                && Gdx.files.internal("sprites2d/" + name + ".png").exists()) {
            r = new TextureRegion(cached(name));
        }
        if (r != null) {
            regionCache.put(name, r);
            return r;
        }
        missingRegions.add(name);
        return null;
    }

    private TextureRegion lookupAtlasRegion(String name) {
        TextureRegion r = charactersAtlas != null ? charactersAtlas.findRegion(name) : null;
        if (r == null && worldAtlas != null) {
            r = worldAtlas.findRegion(name);
        }
        if (r == null && tilesAtlas != null) {
            r = tilesAtlas.findRegion(name);
        }
        return r;
    }

    /** 主人公の向きと歩行フレームに対応するスプライト。
     * dir は 0=南〜7=南東、frame は方向ごとのフレーム数未満
     * （全方向8。heroFrameCount(dir) 参照）。 */
    public TextureRegion heroTexture(int dir, int frame) {
        return cachedRegion("hero_d" + dir + "_f" + frame);
    }

    /** 主人公の向きに対応する静止スプライト（止まっているときに使う）。
     * Spritefy方式の主人公v2はマスター参照から作った静止フレームを持つ。 */
    public TextureRegion heroIdleTexture(int dir) {
        return cachedRegion("hero_d" + dir + "_idle");
    }

    /** 主人公の向きと歩行フレームに対応するスプライト名（デバッグ表示用）。 */
    public String heroSpriteName(int dir, int frame) {
        return heroSpriteNameStatic(dir, frame);
    }

    static String heroSpriteNameStatic(int dir, int frame) {
        if (dir >= 0 && dir < CHAR_DIR_COUNT && frame >= 0 && frame < CHAR_FRAME_COUNT) {
            String cached = HERO_SPRITE_NAMES[dir][frame];
            if (cached == null) {
                cached = "hero_d" + dir + "_f" + frame;
                HERO_SPRITE_NAMES[dir][frame] = cached;
            }
            return cached;
        }
        return "hero_d" + dir + "_f" + frame;
    }

    /** 主人公の向きに対応する静止スプライト名（デバッグ表示用）。 */
    public String heroIdleSpriteName(int dir) {
        return "hero_d" + dir + "_idle";
    }

    /** 主人公の正面アクションスプライト名（2026-12-13承認）。
     * action は "drink"（飲む）／"eat"（食べる）／"trap"（罠リアクション）、
     * frame は 0〜7。正面のみ作るアクションに限定する方針のため、
     * 向きによらずこの正面スプライトを表示する。 */
    public String heroActionSpriteName(String action, int frame) {
        return "hero_action_" + action + "_f" + frame;
    }

    /** 主人公の歩行フレーム数（方向ごと）。全方向ちび動画歩行法の
     * 8フレーム版。 */
    public int heroFrameCount(int dir) {
        return 8;
    }

    /** 主人公の歩行フレーム数の最大値（デバッグ表示の歩行サイクル用）。
     * 方向ごとの剰余は呼び出し側で heroFrameCount(dir) を使うこと。 */
    public int heroFrameCount() {
        return 8;
    }

    /** 敵の種類と向きに対応するスプライト名（デバッグ表示用）。 */
    public String enemySpriteName(Enemy.Kind kind, int dir) {
        return enemySpriteNameDirStatic(kind, dir);
    }

    private static String enemySpriteNameDirStatic(Enemy.Kind kind, int dir) {
        switch (kind) {
            case DOPAKID_MALE:
            case DOPAKID_FEMALE:
            case VOYEUR:
            case GROPER:
            case PICKPOCKET:
            case COMPLAINER:
            case NUISANCE_STREAMER:
            case SHOPLIFTER:
            case DISTORTED_CUSTOMER:
            case DISTORTED_SHOPLIFTER:
            case DISTORTED_COMPLAINER:
            case DISTORTED_DOPAKID_RED:
            case DISTORTED_DOPAKID_BLACK:
                return "customer_" + dir;
            case PART_TIME_WORKER:
            case PART_TIMER:
            case SHIFT_LEADER:
            case EMPLOYEE:
            case ELITE_EMPLOYEE:
            case CHARISMATIC_CLERK:
            case DISCOUNT_CLERK:
            case ARCADE_CLERK:
            case SLACKING_CLERK:
            case MEDDLESOME_CLERK:
            case CLEANER:
            case DISTORTED_CLEANER:
            case MAD_PART_TIMER:
            case MAD_ELITE_EMPLOYEE:
                return "clerk_" + dir;
            case GUARD_YOUNG:
            case GUARD_OLD:
            case SENTAI_HERO:
            case DISTORTED_HERO:
            case DISTORTED_GUARD:
                return "guard_" + dir;
            case BEAR_MASCOT:
            case SENTAI_VILLAIN:
                return "bear_" + dir;
            case ESCAPED_DOG:
            case MOUSE_UMA:
                return "dog_" + dir;
            case ANGEL:
                return "angel_" + dir;
            default:
                return enemySpriteNameStatic(kind);
        }
    }

    /** 敵の種類に対応するスプライト名（デバッグ表示用）。 */
    public String enemySpriteName(Enemy.Kind kind) {
        return enemySpriteNameStatic(kind);
    }

    private static String enemySpriteNameStatic(Enemy.Kind kind) {
        switch (kind) {
            case DOPAKID_MALE:
            case DOPAKID_FEMALE:
            case VOYEUR:
            case GROPER:
            case PICKPOCKET:
            case COMPLAINER:
            case NUISANCE_STREAMER:
            case SHOPLIFTER:
            case DISTORTED_CUSTOMER:
            case DISTORTED_SHOPLIFTER:
            case DISTORTED_COMPLAINER:
            case DISTORTED_DOPAKID_RED:
            case DISTORTED_DOPAKID_BLACK:
                return "customer";
            case PART_TIME_WORKER:
            case PART_TIMER:
            case SHIFT_LEADER:
            case EMPLOYEE:
            case ELITE_EMPLOYEE:
            case CHARISMATIC_CLERK:
            case DISCOUNT_CLERK:
            case ARCADE_CLERK:
            case SLACKING_CLERK:
            case MEDDLESOME_CLERK:
            case CLEANER:
            case DISTORTED_CLEANER:
            case MAD_PART_TIMER:
            case MAD_ELITE_EMPLOYEE:
                return "clerk";
            case GUARD_YOUNG:
            case GUARD_OLD:
            case SENTAI_HERO:
            case DISTORTED_HERO:
            case DISTORTED_GUARD:
                return "guard";
            case BEAR_MASCOT:
            case SENTAI_VILLAIN:
                return "bear";
            case RABBIT_MASCOT:
            case MOUSE_MASCOT:
            case ESCAPED_BIRD:
                return "rabbit";
            case ESCAPED_DOG:
            case MOUSE_UMA:
            case CHUPACABRA:
            case CERBERUS:
                return "dog";
            case ESCAPED_SNAKE:
            case KAPPA:
            case BASILISK:
                return "dog";
            case REAL_VILLAIN:
            case BIGFOOT:
                return "bear";
            case MOTHMAN:
            case COCKATRICE:
            case TENGU:
                return "rabbit";
            case JIANGSHI:
            case ZOMBIE:
            case VAMPIRE:
                return "guard";
            case LESSER_ANGEL:
            case ANGEL:
                return "angel";
            case KIRIN:
            case LION_GOD:
                return "lion";
            case MANAGER:
                return "manager";
            case GIANT_MASCOT:
                return "giant_bear";
            case ARCHANGEL:
                return "archangel";
            case ASSISTANT_MANAGER:
            case MAD_SHIFT_LEADER:
            case MAD_ASSISTANT_MANAGER:
                return "guard";
            case MAD_MANAGER:
                return "manager";
            default:
                return "customer";
        }
    }

    /** 敵の種類に8方向スプライトがあるかどうか。 */
    public boolean hasDirectionSprites(Enemy.Kind kind) {
        return hasDirectionSpritesStatic(kind);
    }

    private static boolean hasDirectionSpritesStatic(Enemy.Kind kind) {
        switch (kind) {
            case DOPAKID_MALE:
            case DOPAKID_FEMALE:
            case VOYEUR:
            case GROPER:
            case PICKPOCKET:
            case COMPLAINER:
            case NUISANCE_STREAMER:
            case SHOPLIFTER:
            case DISTORTED_CUSTOMER:
            case DISTORTED_SHOPLIFTER:
            case DISTORTED_COMPLAINER:
            case DISTORTED_DOPAKID_RED:
            case DISTORTED_DOPAKID_BLACK:
            case PART_TIME_WORKER:
            case PART_TIMER:
            case SHIFT_LEADER:
            case EMPLOYEE:
            case ELITE_EMPLOYEE:
            case CHARISMATIC_CLERK:
            case DISCOUNT_CLERK:
            case ARCADE_CLERK:
            case SLACKING_CLERK:
            case MEDDLESOME_CLERK:
            case CLEANER:
            case DISTORTED_CLEANER:
            case MAD_PART_TIMER:
            case MAD_ELITE_EMPLOYEE:
            case GUARD_YOUNG:
            case GUARD_OLD:
            case SENTAI_HERO:
            case DISTORTED_HERO:
            case DISTORTED_GUARD:
            case BEAR_MASCOT:
            case SENTAI_VILLAIN:
            case ESCAPED_DOG:
            case MOUSE_UMA:
            case ANGEL:
                return true;
            default:
                return false;
        }
    }

    /** ちび動画歩行法の8フレーム歩行を持つ敵のスプライトキー。
     * 該当しない種類は null（従来の8方向1フレーム／1枚絵を使う）。
     * アルバイトは通常モブ専用（PART_TIME_WORKER）、田中はボス専用（PART_TIMER）で分離済み。
     * バイトリーダー・副店長・店長はボス専用絵を持つ。社員／エリート社員はそれぞれ専用絵を持つ。
     * 歪みドパガキ赤／黒は専用ちび歩行アセットを割り当てる。 */
    public String enemyChibiKey(Enemy.Kind kind, boolean isBoss) {
        return enemyChibiKeyStatic(kind, isBoss);
    }

    static String enemyChibiKeyStatic(Enemy.Kind kind, boolean isBoss) {
        switch (kind) {
            case DOPAKID_MALE:
                return "dopakid_male";
            case DOPAKID_FEMALE:
                return "dopakid_female";
            case PART_TIME_WORKER:
                return "part_timer";
            case PART_TIMER:
                return "part_timer_tanaka";
            case GUARD_YOUNG:
                return "guard_young";
            case GUARD_OLD:
                return "guard_old";
            case VOYEUR:
                return "voyeur";
            case GROPER:
                return "groper";
            case PICKPOCKET:
                return "pickpocket";
            case COMPLAINER:
                return "complainer";
            case SHOPLIFTER:
                return "shoplifter";
            case CHARISMATIC_CLERK:
                return "charismatic_clerk";
            case DISCOUNT_CLERK:
                return "discount_clerk";
            case SLACKING_CLERK:
                return "slacking_clerk";
            case MEDDLESOME_CLERK:
                return "meddlesome_clerk";
            case CLEANER:
                return "cleaner";
            case NUISANCE_STREAMER:
                return "nuisance_streamer";
            case ARCADE_CLERK:
                return "arcade_clerk";
            case EMPLOYEE:
                return "employee";
            case ELITE_EMPLOYEE:
                return "elite_employee";
            case SHIFT_LEADER:
                return "shift_leader";
            case ASSISTANT_MANAGER:
                return "assistant_manager";
            case MANAGER:
                return "manager";
            case SENTAI_HERO:
                return "sentai_hero";
            case DISTORTED_DOPAKID_RED:
                return "distorted_dopakid_red";
            case DISTORTED_DOPAKID_BLACK:
                return "distorted_dopakid_black";
            case SENTAI_VILLAIN:
                return "sentai_villain";
            case BEAR_MASCOT:
                return "bear_mascot";
            case RABBIT_MASCOT:
                return "rabbit_mascot";
            case ESCAPED_DOG:
                return "escaped_dog";
            case ESCAPED_BIRD:
                return "escaped_bird";
            case KAPPA:
                return "kappa";
            case MOTHMAN:
                return "mothman";
            case ZOMBIE:
                return "zombie";
            case TENGU:
                return "tengu";
            case BIGFOOT:
                return "bigfoot";
            case CHUPACABRA:
                return "chupacabra";
            case ANGEL:
                return "angel";
            case VAMPIRE:
                return "vampire";
            case LESSER_ANGEL:
                return "lesser_angel";
            case ARCHANGEL:
                return "archangel";
            case MOUSE_MASCOT:
                return "mouse_mascot";
            case ESCAPED_SNAKE:
                return "escaped_snake";
            case DISTORTED_GUARD:
                return "distorted_guard";
            case MAD_ASSISTANT_MANAGER:
                return "mad_assistant_manager";
            case DISTORTED_COMPLAINER:
                return "distorted_complainer";
            case DISTORTED_CUSTOMER:
                return "distorted_customer";
            case REAL_VILLAIN:
                return "real_villain";
            case DISTORTED_HERO:
                return "distorted_hero";
            case MOUSE_UMA:
                return "mouse_uma";
            case DISTORTED_SHOPLIFTER:
                return "distorted_shoplifter";
            case DISTORTED_CLEANER:
                return "distorted_cleaner";
            case MAD_PART_TIMER:
                return "mad_part_timer";
            case MAD_SHIFT_LEADER:
                return "mad_shift_leader";
            case MAD_MANAGER:
                return "mad_manager";
            case JIANGSHI:
                return "jiangshi";
            case BASILISK:
                return "basilisk";
            case COCKATRICE:
                return "cockatrice";
            case CERBERUS:
                return "cerberus";
            case KIRIN:
                return "kirin";
            case MAD_ELITE_EMPLOYEE:
                return "mad_elite_employee";
            default:
                return null;
        }
    }

    static byte enemySpriteMode(Enemy.Kind kind, boolean isBoss) {
        int k = kind.ordinal();
        int b = isBoss ? 1 : 0;
        byte mode = ENEMY_SPRITE_MODE[k][b];
        if (mode == 0) {
            if (enemyChibiKeyStatic(kind, isBoss) != null) {
                mode = ENEMY_MODE_CHIBI;
            } else if (hasDirectionSpritesStatic(kind)) {
                mode = ENEMY_MODE_DIR8;
            } else {
                mode = ENEMY_MODE_SINGLE;
            }
            ENEMY_SPRITE_MODE[k][b] = mode;
        }
        return mode;
    }

    /** 敵の種類の歩行フレーム数。ちび歩行の敵は8、それ以外は1。 */
    public int enemyFrameCount(Enemy.Kind kind, boolean isBoss) {
        return enemySpriteMode(kind, isBoss) == ENEMY_MODE_CHIBI ? 8 : 1;
    }

    /** 敵の種類・向き・歩行フレームに対応するスプライト名。
     * ちび歩行の敵はフレームで切り替わり、それ以外は向きのみ。 */
    public String enemySpriteName(Enemy.Kind kind, int dir, int frame, boolean isBoss) {
        return enemySpriteNameStatic(kind, dir, frame, isBoss);
    }

    static String enemySpriteNameStatic(Enemy.Kind kind, int dir, int frame, boolean isBoss) {
        byte mode = enemySpriteMode(kind, isBoss);
        int k = kind.ordinal();
        int b = isBoss ? 1 : 0;
        if (mode == ENEMY_MODE_CHIBI) {
            if (dir >= 0 && dir < CHAR_DIR_COUNT && frame >= 0) {
                int f = frame & 7;
                String cached = ENEMY_SPRITE_NAMES[k][b][dir][f];
                if (cached == null) {
                    cached = enemyChibiKeyStatic(kind, isBoss) + "_d" + dir + "_f" + f;
                    ENEMY_SPRITE_NAMES[k][b][dir][f] = cached;
                }
                return cached;
            }
            return enemyChibiKeyStatic(kind, isBoss) + "_d" + dir + "_f" + (frame % 8);
        }
        if (mode == ENEMY_MODE_DIR8) {
            if (dir >= 0 && dir < CHAR_DIR_COUNT) {
                String cached = ENEMY_SPRITE_NAMES[k][b][dir][0];
                if (cached == null) {
                    cached = enemySpriteNameDirStatic(kind, dir);
                    ENEMY_SPRITE_NAMES[k][b][dir][0] = cached;
                }
                return cached;
            }
            return enemySpriteNameDirStatic(kind, dir);
        }
        String cached = ENEMY_SPRITE_NAMES[k][b][0][0];
        if (cached == null) {
            cached = enemySpriteNameStatic(kind);
            ENEMY_SPRITE_NAMES[k][b][0][0] = cached;
        }
        return cached;
    }

    /** 敵の種類と向きに対応するスプライト。8方向シートがない種類は
     * 従来の1枚絵をそのまま使う（向きは変わらない）。 */
    public TextureRegion enemyTexture(Enemy.Kind kind, int dir) {
        switch (kind) {
            case DOPAKID_MALE:
            case DOPAKID_FEMALE:
            case VOYEUR:
            case GROPER:
            case PICKPOCKET:
            case COMPLAINER:
            case NUISANCE_STREAMER:
            case SHOPLIFTER:
            case DISTORTED_CUSTOMER:
            case DISTORTED_SHOPLIFTER:
            case DISTORTED_COMPLAINER:
            case DISTORTED_DOPAKID_RED:
            case DISTORTED_DOPAKID_BLACK:
                return cachedRegion("customer_" + dir);
            case PART_TIME_WORKER:
            case PART_TIMER:
            case SHIFT_LEADER:
            case EMPLOYEE:
            case ELITE_EMPLOYEE:
            case CHARISMATIC_CLERK:
            case DISCOUNT_CLERK:
            case ARCADE_CLERK:
            case SLACKING_CLERK:
            case MEDDLESOME_CLERK:
            case CLEANER:
            case DISTORTED_CLEANER:
            case MAD_PART_TIMER:
            case MAD_ELITE_EMPLOYEE:
                return cachedRegion("clerk_" + dir);
            case GUARD_YOUNG:
            case GUARD_OLD:
            case SENTAI_HERO:
            case DISTORTED_HERO:
            case DISTORTED_GUARD:
                return cachedRegion("guard_" + dir);
            case BEAR_MASCOT:
            case SENTAI_VILLAIN:
                return cachedRegion("bear_" + dir);
            case ESCAPED_DOG:
            case MOUSE_UMA:
                return cachedRegion("dog_" + dir);
            case ANGEL:
                return cachedRegion("angel_" + dir);
            default:
                return enemyTexture(kind);
        }
    }

    /** 敵の種類に対応するスプライト。 */
    public TextureRegion enemyTexture(Enemy.Kind kind) {
        switch (kind) {
            case DOPAKID_MALE:
            case DOPAKID_FEMALE:
            case VOYEUR:
            case GROPER:
            case PICKPOCKET:
            case COMPLAINER:
            case NUISANCE_STREAMER:
            case SHOPLIFTER:
            case DISTORTED_CUSTOMER:
            case DISTORTED_SHOPLIFTER:
            case DISTORTED_COMPLAINER:
            case DISTORTED_DOPAKID_RED:
            case DISTORTED_DOPAKID_BLACK:
                return cachedRegion("customer");
            case PART_TIME_WORKER:
            case PART_TIMER:
            case SHIFT_LEADER:
            case EMPLOYEE:
            case ELITE_EMPLOYEE:
            case CHARISMATIC_CLERK:
            case DISCOUNT_CLERK:
            case ARCADE_CLERK:
            case SLACKING_CLERK:
            case MEDDLESOME_CLERK:
            case CLEANER:
            case DISTORTED_CLEANER:
            case MAD_PART_TIMER:
            case MAD_ELITE_EMPLOYEE:
                return cachedRegion("clerk");
            case GUARD_YOUNG:
            case GUARD_OLD:
            case SENTAI_HERO:
            case DISTORTED_HERO:
            case DISTORTED_GUARD:
                return cachedRegion("guard");
            case BEAR_MASCOT:
            case SENTAI_VILLAIN:
                return cachedRegion("bear");
            case RABBIT_MASCOT:
            case MOUSE_MASCOT:
            case ESCAPED_BIRD:
                return cachedRegion("rabbit");
            case ESCAPED_DOG:
            case MOUSE_UMA:
            case CHUPACABRA:
            case CERBERUS:
                return cachedRegion("dog");
            case ESCAPED_SNAKE:
            case KAPPA:
            case BASILISK:
                return cachedRegion("dog");
            case REAL_VILLAIN:
            case BIGFOOT:
                return cachedRegion("bear");
            case MOTHMAN:
            case COCKATRICE:
            case TENGU:
                return cachedRegion("rabbit");
            case JIANGSHI:
            case ZOMBIE:
            case VAMPIRE:
                return cachedRegion("guard");
            case LESSER_ANGEL:
            case ANGEL:
                return cachedRegion("angel");
            case KIRIN:
            case LION_GOD:
                return cachedRegion("lion");
            case MANAGER:
                return cachedRegion("manager");
            case GIANT_MASCOT:
                return cachedRegion("giant_bear");
            case ARCHANGEL:
                return cachedRegion("archangel");
            case ASSISTANT_MANAGER:
            case MAD_SHIFT_LEADER:
            case MAD_ASSISTANT_MANAGER:
                return cachedRegion("guard");
            case MAD_MANAGER:
                return cachedRegion("manager");
            default:
                return cachedRegion("customer");
        }
    }

    /** アイテムの種類に対応するスプライト。
     * 状態異常・割合／固定ダメージ・特殊武器の13種はシオリ生成の
     * アイコン（2026-12-14差し替え）。それ以外は従来画像、
     * 未配置の種類（HAMBURGER 等）はドリンク絵にフォールバックする。 */
    public TextureRegion itemTexture(Item.Kind kind) {
        switch (kind) {
            case DRINK:
                return cachedRegion("drink");
            case ONIGIRI:
                return cachedRegion("onigiri");
            case HAMBURGER:
                return cachedRegion("hamburger");
            case SWEETS:
                return cachedRegion("cake");
            case UMBRELLA:
                return cachedRegion("umbrella");
            case FRYING_PAN:
                return cachedRegion("pan");
            case APRON:
                return cachedRegion("apron");
            case JACKET:
                return cachedRegion("jacket");
            case BUZZER:
                return cachedRegion("buzzer");
            case TEAR_SPRAY:
                return cachedRegion("tear_spray");
            case BEAR_SPRAY:
                return cachedRegion("bear_spray");
            case AROMA:
                return cachedRegion("aroma");
            case TAPE:
                return cachedRegion("tape");
            case CAFFEINE:
                return cachedRegion("caffeine");
            case SPARKLER:
                return cachedRegion("sparkler");
            case FIREWORK:
                return cachedRegion("firework");
            case BIG_FIREWORK:
                return cachedRegion("big_firework");
            case CRACKER:
                return cachedRegion("cracker");
            case FIRECRACKER:
                return cachedRegion("firecracker");
            case FIRECRACKER_BUNDLE:
                return cachedRegion("firecracker_bundle");
            case STUN_GUN:
                return cachedRegion("stun_gun");
            // 投擲系・転がる系（2026-12-15決定。アイコンは仮描画）。
            // メダルは専用アイコン未配置のため既存の coins リージョンを流用（Issue #284）。
            case MEDAL:
                return cachedRegion("coins");
            case MARBLE:
                return cachedRegion("marble");
            case BATTERY:
                return cachedRegion("battery");
            case GOLF_BALL:
                return cachedRegion("golf_ball");
            case BOWLING_BALL:
                return cachedRegion("bowling_ball");
            default:
                return cachedRegion("drink");
        }
    }

    /** 床ギミックのタイル画像（シオリ生成、2026-12-14差し替え）。
     * ワープ3種は同じ画像を使い、描画側の色で区別する。
     * スイッチ床は仮描画（色付き床＋「？」）のため画像なし。 */
    public TextureRegion gimmickTexture(Floor.GimmickKind kind) {
        switch (kind) {
            case SLIPPERY:
                return gimmickSlippery;
            case ADHESIVE:
                return gimmickAdhesive;
            case MINE:
                return gimmickMine;
            case SPIN:
                return gimmickSpin;
            case HEAL:
                return gimmickHeal;
            case DP:
                return gimmickDp;
            case PITFALL:
                return gimmickPitfall;
            case LAUNCH:
                return gimmickLaunch;
            case WARP:
            case WARP_ONEWAY:
            case WARP_RANDOM:
            default:
                return gimmickWarp;
        }
    }

    /** 装飾用の小物のスプライト。 */
    public TextureRegion propTexture(Prop kind) {
        switch (kind) {
            case LANTERN:
                return cachedRegion("lantern");
            case PLANT:
                return cachedRegion("plant");
            case VENDING:
                return cachedRegion("vending");
            case TRASH:
                return cachedRegion("trash");
            case CART:
                return cartTexture();
            case SIGN:
                return cachedRegion("sign");
            case BENCH:
                return cachedRegion("bench");
            case LAMP:
                return cachedRegion("lamp");
            case COINS:
                return cachedRegion("coins");
            default:
                return cachedRegion("plant");
        }
    }

    /** 横向きショッピングカートのスプライト（右向き基準、左押し時は描画側で左右反転。Issue #249）。 */
    public TextureRegion cartTexture() {
        return cachedRegion("cart_side");
    }

    /** 複数マス画像のスプライトリージョンをキー名から解決する（未登録時は負キャッシュして null、Issue #534 / #626）。 */
    public TextureRegion spanningSpriteTexture(String spriteKey) {
        if (spriteKey == null || spriteKey.isEmpty()) {
            return null;
        }
        TextureRegion r = regionCache.get(spriteKey);
        if (r != null) {
            return r;
        }
        if (missingRegions.contains(spriteKey)) {
            return null;
        }
        // 既存のアトラス探索順（world -> tiles -> characters）を維持しつつ null ガードする。
        r = worldAtlas != null ? worldAtlas.findRegion(spriteKey) : null;
        if (r == null && tilesAtlas != null) {
            r = tilesAtlas.findRegion(spriteKey);
        }
        if (r == null && charactersAtlas != null) {
            r = charactersAtlas.findRegion(spriteKey);
        }
        if (r == null && Gdx.files != null
                && Gdx.files.internal("sprites2d/" + spriteKey + ".png").exists()) {
            r = new TextureRegion(cached(spriteKey));
        }
        if (r != null) {
            regionCache.put(spriteKey, r);
            return r;
        }
        missingRegions.add(spriteKey);
        return null;
    }

    /** 指定した敵種別の全方向・全歩行フレームを事前にキャッシュへ読み込む（Issue #87）。 */
    public void preloadEnemy(Enemy.Kind kind, boolean isBoss) {
        int frames = Math.max(1, enemyFrameCount(kind, isBoss));
        for (int dir = 0; dir < 8; dir++) {
            for (int f = 0; f < frames; f++) {
                String name = enemySpriteName(kind, dir, f, isBoss);
                if (name != null && !regionCache.containsKey(name)) {
                    cachedRegion(name);
                }
            }
        }
    }

    /** スプラッシュとして使えるアルファ付きフォーマットか（Issue #280）。 */
    static boolean hasAlphaFormat(Pixmap.Format format) {
        return format == Pixmap.Format.RGBA8888
                || format == Pixmap.Format.RGBA4444
                || format == Pixmap.Format.LuminanceAlpha;
    }

    /** ミップマップ生成が安全な2の冪サイズか（WebGL1 の NPOT 制約回避。Issue #280）。 */
    static boolean isPowerOfTwo(int value) {
        return value > 0 && (value & (value - 1)) == 0;
    }

    /**
     * ストーリー表示用のスプラッシュ画像を遅延読み込みする（Issue #169 / #280）。
     * - 未配置、またはアルファなし（背景矩形が出る）画像は null をキャッシュして返し、
     *   描画側の既存フォールバックに任せる。透過版を配置すれば自動で使われる。
     * - 縮小時のジャギー対策にミップマップを生成し MipMapLinearLinear を使う
     *   （2の冪サイズのみ。ドット絵スプライト側のフィルタは変更しない）。
     */
    public Texture loadOptionalSplash(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        Texture cached = optionalSplashCache.get(path);
        if (cached != null) {
            return cached;
        }
        if (missingOptionalSplashes.contains(path)) {
            return null;
        }
        Texture loaded = null;
        Pixmap pixmap = null;
        boolean pixmapOwnedByTexture = false;
        try {
            if (Gdx.files != null) {
                FileHandle fh = Gdx.files.internal(path);
                if (fh.exists()) {
                    // 検証済みの Pixmap を FileTextureData へ引き渡し、初回2重デコードを回避しつつ
                    // GL コンテキスト復帰耐性（isManaged() == true）を維持する（Issue #700）。
                    pixmap = new Pixmap(fh);
                    boolean usable = hasAlphaFormat(pixmap.getFormat());
                    boolean mipMaps = isPowerOfTwo(pixmap.getWidth())
                            && isPowerOfTwo(pixmap.getHeight());
                    if (usable) {
                        FileTextureData data = new FileTextureData(fh, pixmap, null, mipMaps);
                        // FileTextureData 側へ所有権を移して二重 dispose を防ぐ。
                        pixmapOwnedByTexture = true;
                        loaded = new Texture(data);
                        loaded.setFilter(mipMaps
                                        ? Texture.TextureFilter.MipMapLinearLinear
                                        : Texture.TextureFilter.Linear,
                                Texture.TextureFilter.Linear);
                    }
                }
            }
        } catch (Exception ignored) {
            if (loaded != null) {
                loaded.dispose();
                loaded = null;
            }
        } finally {
            if (pixmap != null && !pixmapOwnedByTexture) {
                pixmap.dispose();
            }
        }
        if (loaded != null) {
            optionalSplashCache.put(path, loaded, TEXTURE_DISPOSER);
        } else {
            missingOptionalSplashes.add(path);
        }
        return loaded;
    }

    /**
     * 図鑑・演出用の敵スプラッシュ画像を遅延読み込みする（Issue #286）。
     * 未配置、またはアルファなし画像は null を返し、呼び出し側で正面スプライトへフォールバックする。
     */
    public Texture loadEnemySplash(Enemy.Kind kind) {
        if (kind == null) {
            return null;
        }
        String[] paths = Encyclopedia.splashPathCandidatesFor(kind);
        for (int i = 0; i < paths.length; i++) {
            Texture loaded = loadOptionalSplash(paths[i]);
            if (loaded != null) {
                return loaded;
            }
        }
        return null;
    }

    /** ストーリー表示フォールバック用の正面敵スプライトを返す（未存在時は null）。 */
    public TextureRegion enemyPortrait(Enemy.Kind kind, boolean isBoss) {
        if (kind == null) {
            return null;
        }
        try {
            String name = enemySpriteName(kind, 0, 0, isBoss);
            return name != null ? cachedRegion(name) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** NPC会話バーのフォールバック用スプライトを返す（スプラッシュ未配置・アルファなし時、Issue #291）。 */
    public TextureRegion npcPortrait(DepositNpc.NpcKind kind) {
        if (kind == null) {
            return null;
        }
        String spriteName = kind == DepositNpc.NpcKind.BLACKSMITH
                ? "npc_custom_shop" : "npc_reseller";
        try {
            TextureRegion region = cachedRegion(spriteName);
            if (region != null) {
                return region;
            }
        } catch (Exception ignored) {
            // 専用NPCスプライト未存在時は店員スプライトへフォールバック
        }
        Enemy.Kind fallbackKind = kind == DepositNpc.NpcKind.BLACKSMITH
                ? Enemy.Kind.CHARISMATIC_CLERK : Enemy.Kind.MEDDLESOME_CLERK;
        return enemyPortrait(fallbackKind, false);
    }

    /** 案内所受付嬢の会話バー用フォールバックスプライトを返す（Issue #717）。 */
    public TextureRegion receptionistPortrait() {
        try {
            return cachedRegion("npc_receptionist");
        } catch (Exception ignored) {
            return null;
        }
    }

    public void dispose() {
        tilesAtlas.dispose();
        charactersAtlas.dispose();
        worldAtlas.dispose();
        for (Texture t : all) {
            t.dispose();
        }
        all.clear();
        cache.clear();
        regionCache.clear();
        missingRegions.clear();
        optionalSplashCache.clear(TEXTURE_DISPOSER);
        missingOptionalSplashes.clear();
        clearCharacterDrawCaches();
    }
}
