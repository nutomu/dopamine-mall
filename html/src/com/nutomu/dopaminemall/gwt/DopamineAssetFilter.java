package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.backends.gwt.preloader.DefaultAssetFilter;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Web（HTML5 / GWT）版向けの配信アセットフィルタ（Issue #106）。
 * GWT の Preloader は assets.txt に含まれる全ファイルを起動前に HTTP 取得するため、
 * 実行時に使用しない素材やアトラス統合済みの元 PNG を除外して通信回数と容量を削減する。
 * Android APK・Desktop JAR でも同一基準を gradle/asset-excludes.gradle で適用しているため、
 * 除外対象を変更する際はあわせて同期すること（Issue #144）。
 */
public class DopamineAssetFilter extends DefaultAssetFilter {
    /** sprites2d/tiles.atlas に全ファイルが統合済みのサブディレクトリ。 */
    private static final String[] PACKED_TILE_DIRS = {
        "sprites2d/wall_auto",
        "sprites2d/wall_deco",
        "sprites2d/wall_decal",
    };

    /** sprites2d/characters.atlas に全方向・全歩行フレームが統合済みのちび歩行キャラキー。 */
    private static final String[] PACKED_CHIBI_PREFIXES = {
        "hero_",
        "dopakid_male_",
        "dopakid_female_",
        "part_timer_",
        "part_timer_tanaka_",
        "guard_young_",
        "guard_old_",
        "voyeur_",
        "groper_",
        "pickpocket_",
        "complainer_",
        "shoplifter_",
        "charismatic_clerk_",
        "discount_clerk_",
        "slacking_clerk_",
        "meddlesome_clerk_",
        "cleaner_",
        "nuisance_streamer_",
        "arcade_clerk_",
        "employee_",
        "shift_leader_",
        "assistant_manager_",
        "manager_",
        "bear_mascot_",
        "rabbit_mascot_",
        "sentai_hero_",
        "sentai_villain_",
        "escaped_dog_",
        "escaped_bird_",
        "distorted_dopakid_red_",
        "distorted_dopakid_black_",
        "kappa_",
        "mothman_",
        "zombie_",
        "tengu_",
        "bigfoot_",
        "chupacabra_",
        "angel_d",
        "vampire_",
        "lesser_angel_",
        "archangel_",
        "mouse_mascot_",
        "escaped_snake_",
        "distorted_guard_",
        "mad_assistant_manager_",
        "distorted_complainer_",
        "distorted_customer_",
        "real_villain_",
        "distorted_hero_",
        "mouse_uma_",
        "distorted_shoplifter_",
        "distorted_cleaner_",
        "mad_part_timer_",
        "mad_shift_leader_",
        "mad_manager_",
        "jiangshi_",
        "basilisk_",
        "cockatrice_",
        "cerberus_",
        "kirin_",
        "elite_employee_",
        "mad_elite_employee_",
    };

    /** sprites2d/characters.atlas に 8 方向＋基本絵が統合済みの従来敵キー。 */
    private static final String[] PACKED_LEGACY_DIR_ENEMIES = {
        "customer",
        "clerk",
        "guard",
        "bear",
        "dog",
        "angel",
    };

    /**
     * sprites2d/ 直下でアトラス（tiles / characters / world）に統合済みの個別 PNG 名（拡張子除く）。
     * 未パックの新規 PNG が将来追加された場合は誤って除外せずフォールバック配信する。
     */
    private static final Set<String> PACKED_SINGLE_SPRITES = new HashSet<String>(Arrays.asList(
        // tiles.atlas: 床・ギミック（15）
        "floor_mall_a",
        "floor_mall_b",
        "floor_wood_a",
        "floor_wood_b",
        "floor_carpet_a",
        "floor_carpet_b",
        "floor_functional_a",
        "floor_functional_b",
        "floor_supermarket_a",
        "floor_supermarket_b",
        "gimmick_slippery",
        "gimmick_adhesive",
        "gimmick_mine",
        "gimmick_spin",
        "gimmick_heal",
        "gimmick_dp",
        "gimmick_pitfall",
        "gimmick_launch",
        "gimmick_warp",
        // characters.atlas: 従来 1 枚絵敵（5）
        "rabbit",
        "monkey",
        "manager",
        "giant_bear",
        "archangel",
        "npc_custom_shop",
        "npc_reseller",
        "npc_receptionist",
        // world.atlas: 家具・施設（9）
        "bookshelf",
        "shelf",
        "counter",
        "table",
        "arcade",
        "escalator",
        "stairs",
        "stage",
        "bench",
        "boutique_mannequin",
        "boutique_rack",
        "boutique_curtain",
        "boutique_shoe_shelf",
        "boutique_bag_shelf",
        "general_shelf",
        "general_stationery",
        "general_plush",
        "cafe_table",
        "cafe_cake_case",
        "cafe_counter",
        "bookstore_shelf",
        "bookstore_table",
        "bookstore_magazine",
        "supermarket_endcap",
        "supermarket_shelf_vertical",
        "supermarket_shelf",
        "supermarket_fridge",
        "supermarket_produce",
        "toilet_bowl",
        "toilet_sink",
        "gamecenter_crane",
        "gamecenter_medal",
        "gamecenter_purikura",
        // world.atlas: エフェクト（3）
        "fog",
        "slash",
        "hitstar",
        // world.atlas: 小物（8）
        "lantern",
        "plant",
        "vending",
        "trash",
        "cart_side",
        "sign",
        "lamp",
        "coins",
        // world.atlas: アイテム（37）
        "drink",
        "onigiri",
        "cake",
        "umbrella",
        "pan",
        "apron",
        "jacket",
        "buzzer",
        "tear_spray",
        "bear_spray",
        "aroma",
        "tape",
        "caffeine",
        "sparkler",
        "firework",
        "big_firework",
        "cracker",
        "firecracker",
        "firecracker_bundle",
        "stun_gun",
        "marble",
        "battery",
        "golf_ball",
        "bowling_ball",
        "hamburger",
        "energy_drink",
        "polish",
        "bat",
        "knife",
        "golf_club",
        "dumbbell",
        "coat",
        "down_jacket",
        "riders_jacket",
        "leather_coat",
        "protector",
        "darts",
        "medal"
    ));

    @Override
    public boolean accept(String file, boolean isDirectory) {
        if (!super.accept(file, isDirectory)) {
            return false;
        }
        String norm = file.replace('\\', '/');
        while (norm.endsWith("/") && norm.length() > 1) {
            norm = norm.substring(0, norm.length() - 1);
        }

        // sprites2d/tiles.atlas へ統合済みのサブディレクトリ（wall_auto / wall_deco / wall_decal）を除外
        for (String dir : PACKED_TILE_DIRS) {
            if (norm.equals(dir) || norm.endsWith("/" + dir)
                    || norm.startsWith(dir + "/") || norm.contains("/" + dir + "/")) {
                return false;
            }
        }
        if (isDirectory) {
            return true;
        }

        // フォント生成元の TTF・ライセンス文書・未使用の 20px ビットマップフォントは実行時に不要
        if (norm.endsWith(".ttf") || norm.endsWith("/OFL.txt") || norm.equals("fonts/OFL.txt")) {
            return false;
        }
        if (norm.endsWith("/fonts/font20.fnt") || norm.endsWith("/fonts/font20.png")
                || norm.equals("fonts/font20.fnt") || norm.equals("fonts/font20.png")) {
            return false;
        }
        // 旧タイトルBGM（タイトル画面は無音に決定、実行時は参照されない）
        if (norm.equals("music/title.ogg") || norm.endsWith("/music/title.ogg")) {
            return false;
        }
        // スプライト生成ツール用メタデータ（実行時は参照されない）
        if (norm.equals("sprites2d/manifest.json") || norm.endsWith("/sprites2d/manifest.json")) {
            return false;
        }
        // 未使用の元壁画像・旧正面カート画像（ファイルはツール/参照用に保持し配信・ロードから除外。Issue #698）
        if (norm.equals("sprites2d/wall.png") || norm.endsWith("/sprites2d/wall.png")
                || norm.equals("sprites2d/cart.png") || norm.endsWith("/sprites2d/cart.png")) {
            return false;
        }

        // sprites2d/ 直下の PNG について、アトラス統合済み・未使用の元 PNG を除外
        String baseName = sprites2dDirectPngStem(norm);
        if (baseName != null) {
            if (isPackedSprite(baseName)) {
                return false;
            }
            // 敵の *_idle.png は実行時に参照されないため除外（hero_* は上の isPackedSprite で除外済み）
            if (baseName.endsWith("_idle")) {
                return false;
            }
        }

        return true;
    }

    /** norm が sprites2d/ 直下の .png であれば拡張子を除いたファイル名を返す。該当しなければ null。 */
    private static String sprites2dDirectPngStem(String norm) {
        if (!norm.endsWith(".png")) {
            return null;
        }
        String marker = "sprites2d/";
        int idx = norm.lastIndexOf(marker);
        if (idx < 0) {
            return null;
        }
        if (idx > 0 && norm.charAt(idx - 1) != '/') {
            return null;
        }
        String rel = norm.substring(idx + marker.length());
        if (rel.indexOf('/') >= 0) {
            return null;
        }
        return rel.substring(0, rel.length() - 4);
    }

    private static boolean isPackedSprite(String stem) {
        if (PACKED_SINGLE_SPRITES.contains(stem)) {
            return true;
        }
        for (String legacy : PACKED_LEGACY_DIR_ENEMIES) {
            if (stem.equals(legacy)) {
                return true;
            }
            if (stem.length() == legacy.length() + 2
                    && stem.startsWith(legacy)
                    && stem.charAt(legacy.length()) == '_') {
                char dirChar = stem.charAt(legacy.length() + 1);
                if (dirChar >= '0' && dirChar <= '7') {
                    return true;
                }
            }
        }
        for (String prefix : PACKED_CHIBI_PREFIXES) {
            if (stem.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
