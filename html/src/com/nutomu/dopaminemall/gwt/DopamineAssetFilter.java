package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.backends.gwt.preloader.DefaultAssetFilter;

/**
 * Web（HTML5 / GWT）版向けの配信アセットフィルタ（Issue #106）。
 * GWT の Preloader は assets.txt に含まれる全ファイルを起動前に HTTP 取得するため、
 * 実行時に使用しない素材やビルド時専用ファイルを除外して通信回数と容量を削減する。
 *
 * 今後 TextureAtlas（tiles.atlas や敵・アイテムアトラス）が main へ統合された際は、
 * アトラス統合済みの個別 PNG もここで除外することでリクエスト数をさらに大幅に減らせる。
 */
public class DopamineAssetFilter extends DefaultAssetFilter {
    @Override
    public boolean accept(String file, boolean isDirectory) {
        if (!super.accept(file, isDirectory)) {
            return false;
        }
        if (isDirectory) {
            return true;
        }
        String norm = file.replace('\\', '/');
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
