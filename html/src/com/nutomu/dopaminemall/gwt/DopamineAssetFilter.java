package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.backends.gwt.preloader.DefaultAssetFilter;

/**
 * Web（HTML5 / GWT）版向けの配信アセットフィルタ（Issue #106）。
 * GWT の Preloader は assets.txt に含まれる全ファイルを起動前に HTTP 取得するため、
 * 実行時に使用しない素材やアトラス統合済みの元 PNG を除外して通信回数と容量を削減する。
 */
public class DopamineAssetFilter extends DefaultAssetFilter {
    /** sprites2d/tiles.atlas に統合済みの個別タイル PNG（Sprites.java はアトラス経由でのみ参照）。 */
    private static final String[] PACKED_TILE_PNGS = {
        "sprites2d/floor_mall_a.png",
        "sprites2d/floor_mall_b.png",
        "sprites2d/floor_wood_a.png",
        "sprites2d/floor_wood_b.png",
        "sprites2d/floor_carpet_a.png",
        "sprites2d/floor_carpet_b.png",
        "sprites2d/gimmick_slippery.png",
        "sprites2d/gimmick_adhesive.png",
        "sprites2d/gimmick_mine.png",
        "sprites2d/gimmick_spin.png",
        "sprites2d/gimmick_heal.png",
        "sprites2d/gimmick_dp.png",
        "sprites2d/gimmick_pitfall.png",
        "sprites2d/gimmick_launch.png",
        "sprites2d/gimmick_warp.png",
    };

    /** sprites2d/tiles.atlas に全ファイルが統合済みのサブディレクトリ。 */
    private static final String[] PACKED_TILE_DIRS = {
        "sprites2d/wall_auto",
        "sprites2d/wall_deco",
        "sprites2d/wall_decal",
    };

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

        // sprites2d/tiles.atlas へ統合済みの個別床・ギミック PNG を除外
        for (String packed : PACKED_TILE_PNGS) {
            if (norm.equals(packed) || norm.endsWith("/" + packed)) {
                return false;
            }
        }

        // フォント生成元の TTF・ライセンス文書・未使用の 20px ビットマップフォントは実行時に不要
        if (norm.endsWith(".ttf") || norm.endsWith("/OFL.txt") || norm.equals("fonts/OFL.txt")) {
            return false;
        }
        if (norm.endsWith("/fonts/font20.fnt") || norm.endsWith("/fonts/font20.png")
                || norm.equals("fonts/font20.fnt") || norm.equals("fonts/font20.png")) {
            return false;
        }
        // Sprites.java が読み込む _idle 画像は主人公（hero_d*_idle.png）のみ。
        // 敵の *_idle.png（152 ファイル・約 3.7 MB）は実行時に参照されないため除外する。
        if (norm.endsWith("_idle.png")) {
            int slash = norm.lastIndexOf('/');
            String baseName = slash >= 0 ? norm.substring(slash + 1) : norm;
            if (!baseName.startsWith("hero_")) {
                return false;
            }
        }
        return true;
    }
}
