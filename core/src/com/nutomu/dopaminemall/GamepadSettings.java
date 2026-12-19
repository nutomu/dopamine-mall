package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Preferences;

/**
 * 設定画面で扱うゲームパッドのボタンレイアウト設定と入力リマップ（Issue #240）。
 * <ul>
 *   <li>既定は {@link Layout#NINTENDO}（右=A決定、下=Bキャンセル、上=X攻撃、左=Y向き変更）。</li>
 *   <li>{@link Layout#XBOX} 選択時、Android プラットフォームの {@code keyDown/keyUp} 入口で
 *       {@code BUTTON_A <-> BUTTON_B}・{@code BUTTON_X <-> BUTTON_Y} を入れ替える。</li>
 *   <li>キーボード操作（M/N/J/H 等）や Fire TV リモコン（DPAD_CENTER 等）は設定の影響を受けない。</li>
 *   <li>Web 版は {@code window.__gameState.gamepadLayout} を経由して {@code html/webapp/index.html}
 *       側の物理配置マッピングを切り替える。</li>
 * </ul>
 * OpenGL 非依存・GWT 互換で単体テスト可能。
 */
public final class GamepadSettings {

    /** 既存設定と共通の Preferences 名。 */
    public static final String PREFS_NAME = "dopamine-mall";
    /** ボタンレイアウト設定の保存キー（"nintendo" / "xbox"）。 */
    public static final String KEY_GAMEPAD_LAYOUT = "gamepad_layout";

    /** ゲームパッドのボタンレイアウト種別。 */
    public enum Layout {
        /** Nintendo 配置（既定）：右=決定(A)、下=キャンセル(B)、上=攻撃(X)、左=向き変更(Y)。 */
        NINTENDO("nintendo"),
        /** Xbox 配置：下=決定(A)、右=キャンセル(B)、左=攻撃(X)、上=向き変更(Y)。 */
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
     * Android ゲームパッド入力のキーコードをレイアウト設定に応じて入れ替える。
     * <ul>
     *   <li>{@code androidPlatform == true} かつ {@link Layout#XBOX} の場合のみ、
     *       {@code BUTTON_A <-> BUTTON_B}・{@code BUTTON_X <-> BUTTON_Y} を交換する。</li>
     *   <li>{@link Layout#NINTENDO} や非 Android（Web/Desktop）、キーボード（M/N/J/H 等）、
     *       Fire TV リモコン（DPAD_CENTER/BACK/MENU 等）はそのまま返す。</li>
     * </ul>
     */
    public static int remapAndroidGamepadKey(int keycode, Layout layout, boolean androidPlatform) {
        if (!androidPlatform || layout != Layout.XBOX) {
            return keycode;
        }
        switch (keycode) {
            case Input.Keys.BUTTON_A:
                return Input.Keys.BUTTON_B;
            case Input.Keys.BUTTON_B:
                return Input.Keys.BUTTON_A;
            case Input.Keys.BUTTON_X:
                return Input.Keys.BUTTON_Y;
            case Input.Keys.BUTTON_Y:
                return Input.Keys.BUTTON_X;
            default:
                return keycode;
        }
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
