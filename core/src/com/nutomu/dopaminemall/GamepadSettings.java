package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/**
 * 設定画面で扱うゲームパッドのパッド種別（ボタンレイアウト）設定（Issue #240）。
 * <ul>
 *   <li>既定は {@link Layout#NINTENDO}（右=A決定/攻撃/話す、下=Bキャンセル/ダッシュ、上=Xメニュー、左=Y向き変更）。</li>
 *   <li>設定の意味は「使用しているパッド種別」であり、Web 版（{@code window.__gameState.gamepadLayout}
 *       経由の {@code html/webapp/index.html} 側ボタン位置マッピング切替）と、設定・ヘルプの
 *       ボタン位置表示に効く。</li>
 *   <li>Android は刻印基準でキーコードが届くため（Xbox の下=A も Nintendo の右=A も
 *       {@code BUTTON_A}）、Android 側でのボタン入れ替えは行わない。</li>
 *   <li>キーボード操作（M/N/J/H 等）や Fire TV リモコン（DPAD_CENTER 等）は設定の影響を受けない。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class GamepadSettings {

    /** 既存設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    /** ボタンレイアウト設定の保存キー（"nintendo" / "xbox"）。 */
    public static final String KEY_GAMEPAD_LAYOUT = "gamepad_layout";

    /** ゲームパッドのパッド種別（ボタンレイアウト）。 */
    public enum Layout {
        /** Nintendo 配置（既定）：右=決定/攻撃/話す(A)、下=キャンセル/ダッシュ(B)、上=メニュー(X)、左=向き変更(Y)。 */
        NINTENDO("nintendo"),
        /** Xbox 配置：下=決定/攻撃/話す(A)、右=キャンセル/ダッシュ(B)、左=メニュー(X)、上=向き変更(Y)。 */
        XBOX("xbox");

        private final String prefValue;

        Layout(String prefValue) {
            this.prefValue = prefValue;
        }

        /** Preferences 保存および Web 状態ブリッジ公開用の小文字識別子。 */
        public String prefValue() {
            return prefValue;
        }

        /** Nintendo と Xbox を切り替える。 */
        public Layout toggle() {
            return this == NINTENDO ? XBOX : NINTENDO;
        }

        /** 保存文字列からレイアウトを復元する。未設定・未知値は既定の {@link #NINTENDO}。 */
        public static Layout fromPrefValue(String raw) {
            if (raw != null && "xbox".equalsIgnoreCase(raw.trim())) {
                return XBOX;
            }
            return NINTENDO;
        }
    }

    private GamepadSettings() {
    }

    /**
     * Android ゲームパッド入力のキーコードをそのまま返す（仕様確定: パッド種別設定では入れ替えない）。
     * Android は刻印基準でキーコードが届くため、レイアウト種別・プラットフォームによらず
     * 入力キーコードを変更せず返す。
     */
    public static int remapAndroidGamepadKey(int keycode, Layout layout, boolean androidPlatform) {
        return keycode;
    }

    /** Preferences（"dopamine-mall"）からボタンレイアウトを読み込む。既定は {@link Layout#NINTENDO}。 */
    public static Layout loadLayout() {
        try {
            if (Gdx.app == null) {
                return Layout.NINTENDO;
            }
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            return Layout.fromPrefValue(prefs.getString(KEY_GAMEPAD_LAYOUT, Layout.NINTENDO.prefValue()));
        } catch (Exception ignored) {
            return Layout.NINTENDO;
        }
    }

    /** Preferences（"dopamine-mall"）へボタンレイアウトを保存する。 */
    public static void saveLayout(Layout layout) {
        try {
            if (Gdx.app == null) {
                return;
            }
            Layout safe = layout != null ? layout : Layout.NINTENDO;
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putString(KEY_GAMEPAD_LAYOUT, safe.prefValue());
            prefs.flush();
        } catch (Exception ignored) {
            // ストレージ制限のある環境でもゲーム進行を止めない。
        }
    }
}
