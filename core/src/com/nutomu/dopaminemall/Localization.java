package com.nutomu.dopaminemall;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 言語対応（英語・日本語）の翻訳テーブル。
 * ゲーム内のすべての表示文字列はこのクラスにまとめ、コード中に直書きしない。
 * - 対応言語は英語と日本語の2つ。
 * - 起動時は端末の言語設定（Locale）で自動判定する（日本語なら日本語、それ以外は英語）。
 *   ただし保存された言語設定がある場合はそちらを優先する。
 * - 言語はタイトル画面で Y キーで切り替えられ、Preferences に保存される。
 * - フォントが読めない環境では英語表示にフォールバックする（Fonts 側で切り替える）。
 */
public final class Localization {
    /** 対応言語。 */
    public enum Language {
        ENGLISH, JAPANESE
    }

    private static final String PREFS_NAME = "dopamine-mall";
    private static final String PREFS_KEY_LANGUAGE = "language";

    private static Language current = Language.ENGLISH;
    private static boolean initialized = false;

    /** 翻訳テーブル：キー → {英語, 日本語}。 */
    private static final Map<String, String[]> STRINGS = new HashMap<String, String[]>();

    static {
        put("title.subtitle",
                "An endless shopping mall dungeon roguelike",
                "永遠に登れるショッピングモールがダンジョンのローグライクRPG");
        put("title.menu_start",
                "START GAME",
                "ゲーム開始");
        put("title.menu_help",
                "HOW TO PLAY",
                "操作説明");
        put("title.menu_language",
                "LANGUAGE",
                "言語切り替え");
        put("title.menu_encyclopedia", "Records & Titles", "図鑑・称号");
        // 図鑑・称号画面（Issue #150）。
        put("enc.title", "RECORDS & TITLES", "図鑑・称号");
        put("enc.tab_records", "Records", "図鑑");
        put("enc.tab_titles", "Titles", "称号");
        put("enc.progress", "Seen %d%%  Defeated %d%%  Details %d%%",
                "目撃 %d%%  撃破 %d%%  詳細 %d%%");
        put("enc.hint", "Left/Right: Page  Up/Down: Select  [L1]/[R1]: Tabs  [A]: Equip  [B]/[X]: Close",
                "左右：ページ送り  上下：選択  [L1]/[R1]：タブ切替  [A]：決定  [B]/[X]：閉じる");
        // Startメニュー集約タブ・ログ履歴画面（Issue #177）
        put("menu.tab_items", "Items", "持ち物");
        put("menu.tab_skills", "Skills", "スキル");
        put("menu.tab_log", "Log", "ログ");
        put("menu.tab_encyclopedia", "Bestiary", "図鑑");
        put("menu.tab_titles", "Titles", "称号");
        put("menu.tab_help", "Help", "ヘルプ");
        put("menu.tab_settings", "Settings", "設定");
        // ポーズ専用画面（Startボタン、Issue #326）
        put("pause.title", "PAUSE", "ポーズ");
        put("pause.status_floor", "Floor %dF", "現在フロア %dF");
        put("pause.status_time", "Time %s", "プレイ時間 %s");
        put("pause.status_gold", "Gold %s", "所持金 %s");
        put("pause.resume", "Resume Game", "ゲームに戻る");
        put("pause.suspend_save", "Suspend Save (Coming Soon)", "中断セーブ（準備中）");
        put("pause.return_title", "Return to Title", "タイトルに戻る");
        put("pause.suspend_unavailable", "Suspend save is not available yet.", "中断セーブ機能は準備中です");
        put("pause.hint",
                "Up/Down: Select  [A]: Confirm  [B]/[START]: Resume",
                "上下：選択  [A]：決定  [B]/[START]：ゲームに戻る");
        put("pause.confirm_title", "Return to Title?", "タイトルに戻りますか？");
        put("pause.confirm_no_save_1", "Suspend Save: None", "中断セーブ：なし");
        put("pause.confirm_no_save_2",
                "Current run progress will be lost. Bestiary & titles are kept.",
                "現在の進行は失われます（図鑑・称号は保持されます）");
        put("pause.confirm_with_save_1", "Suspend Save: Saved", "中断セーブ：あり");
        put("pause.confirm_with_save_2",
                "You can resume this run from the title screen.",
                "次回タイトル画面から続きを再開できます");
        put("pause.confirm_yes", "Yes (Return to Title)", "はい（タイトルに戻る）");
        put("pause.confirm_no", "No (Back to Pause)", "いいえ（ポーズに戻る）");
        put("pause.confirm_hint",
                "Up/Down: Select  [A]: Confirm  [B]: Cancel",
                "上下：選択  [A]：決定  [B]：キャンセル");
        // 設定画面（Issue #240）
        put("settings.title", "SETTINGS", "設定");
        put("settings.gamepad_layout", "Button Layout", "ボタンレイアウト");
        put("settings.layout_nintendo", "Nintendo", "Nintendo");
        put("settings.layout_xbox", "Xbox", "Xbox");
        put("settings.layout_nintendo_desc",
                "Confirm/Attack: Right(A) / Cancel/Dash: Bottom(B) / Menu: Top(X) / Face: Left(Y)",
                "決定・攻撃: 右(A) / キャンセル: 下(B) / メニュー: 上(X) / 向き: 左(Y)");
        put("settings.layout_xbox_desc",
                "Confirm/Attack: Bottom(A) / Cancel/Dash: Right(B) / Menu: Left(X) / Face: Top(Y)",
                "決定・攻撃: 下(A) / キャンセル: 右(B) / メニュー: 左(X) / 向き: 上(Y)");
        put("settings.skip_read_story", "Skip Read Story", "既読ストーリーをスキップ");
        put("settings.sound", "Sound", "サウンド");
        put("settings.language", "Language", "言語");
        put("settings.reduced_effects", "Reduced Effects", "演出軽減");
        put("settings.reduced_effects_desc",
                "Softens screen shake & strong flashes (keeps hit cues)",
                "画面揺れ・強フラッシュを抑える（当たり演出は維持）");
        put("settings.on", "ON", "ON");
        put("settings.off", "OFF", "OFF");
        put("settings.lang_ja", "Japanese", "日本語");
        put("settings.lang_en", "English", "English");
        put("settings.hint",
                "Up/Down: Select  Left/Right: Toggle  [B]: Close",
                "上下：選択  左右：切替  [B]：閉じる");
        put("menu.tab_hint", "[L1]/[R1]: Tabs",
                "[L1]/[R1]：タブ切替");
        put("log.title", "MESSAGE LOG  (%d/%d)", "ログ履歴  （%d/%d）");
        put("log.hint", "Up/Down: Scroll  Left/Right: Page  [L1]/[R1]: Tabs  [B]: Close",
                "上下：スクロール  左右：ページ移動  [L1]/[R1]：タブ切替  [B]：閉じる");
        put("log.empty", "(no log entries yet)", "（まだログがありません）");
        put("enc.unseen", "Undiscovered", "未発見");
        put("enc.floor_range", "Floors: %dF-%dF", "出現: %dF〜%dF");
        put("enc.category", "Category: %s", "系統: %s");
        // 敵カテゴリ・武器の付与効果（Issue #199）。
        put("enemy.cat.customer", "Customer", "客系");
        put("enemy.cat.staff", "Staff", "スタッフ系");
        put("enemy.cat.animal_mascot", "Animal/Mascot", "動物・着ぐるみ系");
        put("enemy.cat.celestial", "Celestial", "天体・神話系");
        put("effect.crit", "Crit %d%%", "クリティカル%d%%");
        put("effect.slayer", "vs %s", "%s特効");
        put("effect.attack_up", "ATK +%d%%", "攻撃力+%d%%");
        put("effect.double_attack", "2x Attack (62.5%x2, 2 rolls)", "2回攻撃(1打62.5%×2・効果抽選2回)");
        put("effect.crit.desc", "%d%% chance for critical hit (2x damage)", "%d%%の確率で会心の一撃（ダメージ2倍）");
        put("effect.slayer.desc", "1.5x damage against %s enemies", "%s系の敵へのダメージ1.5倍");
        put("effect.attack_up.desc", "Permanently boosts Attack by +%d%%", "攻撃力を常に+%d%%上昇させる");
        put("effect.double_attack.desc", "Hits twice (62.5%% x2, 2 effect rolls)", "1打62.5%%×2（効果抽選2回）");
        put("msg.crit_tag", "CRIT! ", "クリティカル！");
        put("msg.slayer_tag", "EFFECTIVE! ", "特効！");
        put("msg.double_hit_tag", "2-HIT! ", "2回攻撃！");
        put("enc.seen_hint", "Defeat once to reveal stats.", "倒すとステータス目安が判明");
        put("enc.stats", "Defeats: %d  Base HP: %d  ATK: %d",
                "撃破数: %d  基準HP: %d  攻撃: %d");
        put("enc.defeats_line", "Defeats: %d", "討伐数: %d");
        put("enc.base_hp_line", "Base HP: %d", "基礎HP: %d");
        put("enc.base_atk_line", "Attack: %d", "攻撃力: %d");
        put("enc.drop_line", "Drop: %s", "ドロップ: %s");
        put("enc.defeat_hint", "Defeat more to unlock full details.", "さらに撃破すると詳細が判明");
        put("enc.mastered_detail", "Full details unlocked!", "詳細解明済み（全データ公開）");
        put("enc.detail_unlocked", "%s: full details unlocked!", "%sの図鑑の詳細が解明された！");
        put("enc.locked", "[LOCKED]", "［未解放］");
        put("enc.title_locked_msg", "Title is not unlocked yet.", "まだ解放されていない。");
        put("enc.title_unlocked_msg", "Unlocked title: %s!", "称号を解放した：%s！");
        put("enc.title_equipped_msg", "Equipped title: %s (takes effect next run)",
                "称号を変更した：%s（次回ランから反映）");
        put("enc.title_cleared_msg", "Cleared title (takes effect next run).",
                "称号を外した（次回ランから反映）。");
        put("enc.title_next_run_note", "Note: Changes in dungeon take effect next run.",
                "※ダンジョン内の変更は次回ランから反映");
        put("title.none", "No Title", "称号なし");
        put("title.none_cond", "Always available", "常時選択可");
        put("title.none_buff", "No buff", "バフなし");
        put("title.explorer", "Mall Explorer", "モール探索者");
        put("title.explorer_cond", "Seen 20%", "目撃率20%で解放");
        put("title.explorer_buff", "Start Gold +100 yen", "初期所持金+100円");
        put("title.guide", "Mall Guide", "モール案内人");
        put("title.guide_cond", "Seen 50%", "目撃率50%で解放");
        put("title.guide_buff", "Start Gold +200 yen", "初期所持金+200円");
        put("title.regular", "Mall Regular", "モール常連");
        put("title.regular_cond", "Defeated 20%", "撃破率20%で解放");
        put("title.regular_buff", "Max HP +2", "最大HP+2");
        put("title.fighter", "Mall Fighter", "モール強者");
        put("title.fighter_cond", "Defeated 50%", "撃破率50%で解放");
        put("title.fighter_buff", "Max HP +3", "最大HP+3");
        put("title.connoisseur", "Mall Analyst", "モール解明者");
        put("title.connoisseur_cond", "Details 15%", "詳細率15%で解放");
        put("title.connoisseur_buff", "Start DP +10%", "初期DP+10%");
        put("title.master", "Mall Master", "モール支配人");
        put("title.master_cond", "Details 50%", "詳細率50%で解放");
        put("title.master_buff", "Max HP +2 / Gold +150 yen", "最大HP+2・初期所持金+150円");
        put("enc.title_summary", "Unlocked %d / %d (Locked: %d)", "解放済み %d / %d（未解放 %d個）");
        // 称号一覧テーブル見出し・装備マーカー（Issue #446 / #711）。
        put("enc.title_col_equip", "E", "E");
        put("enc.title_col_name", "Title", "称号名");
        put("enc.title_col_effect", "Effect", "効果");
        put("enc.title_col_cond", "Condition", "解放条件");
        put("enc.title_badge_equipped", "[E]", "[E]");
        put("title.buff_hp1", "Max HP +1", "最大HP+1");
        put("title.buff_hp2", "Max HP +2", "最大HP+2");
        put("title.buff_hp3", "Max HP +3", "最大HP+3");
        put("title.buff_gold100", "Start Gold +100 yen", "初期所持金+100円");
        put("title.buff_gold150", "Start Gold +150 yen", "初期所持金+150円");
        put("title.buff_gold200", "Start Gold +200 yen", "初期所持金+200円");
        put("title.buff_dp5", "Start DP +5%", "初期DP+5%");
        put("title.buff_dp10", "Start DP +10%", "初期DP+10%");
        put("title.buff_hp1_gold100", "Max HP +1 / Gold +100 yen", "最大HP+1・初期所持金+100円");
        put("title.buff_hp2_gold150", "Max HP +2 / Gold +150 yen", "最大HP+2・初期所持金+150円");
        put("title.lower_boss_part_timer", "First Commotion", "初めての騒ぎ");
        put("title.lower_boss_part_timer_cond", "Defeat 10F Boss", "10Fボス撃破");
        put("title.lower_boss_shift_leader", "Leader's Subordinate", "リーダーの部下");
        put("title.lower_boss_shift_leader_cond", "Defeat 20F Boss", "20Fボス撃破");
        put("title.lower_boss_elite_employee", "Mid-Floor Regular", "中堅フロアの顔");
        put("title.lower_boss_elite_employee_cond", "Defeat 30F Boss", "30Fボス撃破");
        put("title.lower_boss_assistant_manager", "Sub-Manager's Bane", "副店長の天敵");
        put("title.lower_boss_assistant_manager_cond", "Defeat 40F Boss", "40Fボス撃破");
        put("title.lower_boss_manager", "Lower Mall Graduate", "下層卒業");
        put("title.lower_boss_manager_cond", "Defeat 50F Boss", "50Fボス撃破");
        put("title.lower_floor_10f", "Mall Stroller", "モール散歩客");
        put("title.lower_floor_10f_cond", "Reach 10F", "10F到達");
        put("title.lower_floor_20f", "Mall Frequent Visitor", "モール常連客");
        put("title.lower_floor_20f_cond", "Reach 20F", "20F到達");
        put("title.lower_floor_30f", "Mall Commuter", "モール通い客");
        put("title.lower_floor_30f_cond", "Reach 30F", "30F到達");
        put("title.lower_floor_40f", "Mall Resident", "モール住人");
        put("title.lower_floor_40f_cond", "Reach 40F", "40F到達");
        put("title.lower_floor_50f", "Lord of Lower Mall", "下層の主");
        put("title.lower_floor_50f_cond", "Reach 50F", "50F到達");
        put("title.lower_seen_10", "Familiar Faces", "顔見知り");
        put("title.lower_seen_10_cond", "See 10 Lower enemies", "下層の敵を10種目撃");
        put("title.lower_seen_20", "All-Floor Guide", "全フロア案内人");
        put("title.lower_seen_20_cond", "See 20 Lower enemies", "下層の敵を20種目撃");
        put("title.lower_seen_all", "Lower Witness", "下層目撃者");
        put("title.lower_seen_all_cond", "See all Lower enemies", "下層の敵を全種目撃");
        put("title.lower_defeated_10", "Rowdy Shopper", "暴れる客");
        put("title.lower_defeated_10_cond", "Defeat 10 Lower enemies", "下層の敵を10種撃破");
        put("title.lower_defeated_20", "Unstoppable Shopper", "止められない客");
        put("title.lower_defeated_20_cond", "Defeat 20 Lower enemies", "下層の敵を20種撃破");
        put("title.lower_defeated_all", "Lower Conqueror", "下層制覇者");
        put("title.lower_defeated_all_cond", "Defeat all Lower enemies", "下層の敵を全種撃破");
        put("title.lower_mastered_5", "Field Observer", "生態観察員");
        put("title.lower_mastered_5_cond", "Master 5 Lower enemies", "下層の敵の詳細を5種登録");
        put("title.lower_mastered_15", "Field Researcher", "生態調査員");
        put("title.lower_mastered_15_cond", "Master 15 Lower enemies", "下層の敵の詳細を15種登録");
        put("title.lower_mastered_all", "Lower Archivist", "下層図鑑編纂者");
        put("title.lower_mastered_all_cond", "Master all Lower enemies", "下層の敵の詳細を全種登録");
        put("title.lower_kills_100", "Eye of the Storm", "騒ぎの中心");
        put("title.lower_kills_100_cond", "Defeat 100 in Lower", "下層で累計撃破100体");
        put("title.lower_kills_300", "Closing-Time Ruler", "閉店時間の覇者");
        put("title.lower_kills_300_cond", "Defeat 300 in Lower", "下層で累計撃破300体");
        put("title.lower_gold_30k", "Binge Shopper", "爆買い客");
        put("title.lower_gold_30k_cond", "Earn 30,000 yen in Lower", "下層で累計獲得金30,000円");
        put("title.lower_gold_100k", "Big Spender", "太客");
        put("title.lower_gold_100k_cond", "Earn 100,000 yen in Lower", "下層で累計獲得金100,000円");
        put("title.lower_custom_5", "Custom Novice", "魔改造入門");
        put("title.lower_custom_5_cond", "Customize 5 times", "カスタム屋で魔改造5回");
        put("title.lower_reseller_5", "Resell Novice", "転売入門");
        put("title.lower_reseller_5_cond", "Use Reseller 5 times", "転売ヤー利用5回");
        put("title.lower_timesale_10", "Sale Hunter", "セールハンター");
        put("title.lower_timesale_10_cond", "Buy 10 in Time Sale", "タイムセール購入10回");
        put("title.lower_vending_30", "Vending Regular", "自販機の常連");
        put("title.lower_vending_30_cond", "Use Vending/Order 30 times", "自販機・食券機を累計30回利用");
        put("title.lower_dp200", "Max Hype", "ぶち上がり");
        put("title.lower_dp200_cond", "Reach 200% DP in Lower", "下層でDP200%到達");
        put("title.lower_dp0_recover", "Back from Burnout", "枯渇からの生還");
        put("title.lower_dp0_recover_cond", "Recover from 0% DP & clear", "下層でDP0%から回復してフロア突破");
        put("title.lower_no_damage", "Unscathed Shopper", "無傷の客");
        put("title.lower_no_damage_cond", "Clear a Lower floor hitless", "下層をノーダメージで1フロア突破");
        // 中層20称号（Issue #265 段階有効化）
        put("title.middle_boss_mad_part_timer", "First Frenzy", "狂乱の初戦");
        put("title.middle_boss_mad_part_timer_cond", "Defeat 60F Boss", "60Fボス撃破");
        put("title.middle_boss_mad_shift_leader", "Distorted Leader Bane", "歪みリーダー撃破");
        put("title.middle_boss_mad_shift_leader_cond", "Defeat 65F Boss", "65Fボス撃破");
        put("title.middle_boss_mad_elite_employee", "Rogue Elite Breaker", "暴走エリート撃破");
        put("title.middle_boss_mad_elite_employee_cond", "Defeat 70F Boss", "70Fボス撃破");
        put("title.middle_boss_mad_assistant_manager", "Mad Sub-Manager Bane", "狂副店長の天敵");
        put("title.middle_boss_mad_assistant_manager_cond", "Defeat 75F Boss", "75Fボス撃破");
        put("title.middle_boss_mad_manager", "Middle Mall Graduate", "中層卒業");
        put("title.middle_boss_mad_manager_cond", "Defeat 80F Boss", "80Fボス撃破");
        put("title.middle_floor_60f", "Middle Mall Stroller", "中層の散歩客");
        put("title.middle_floor_60f_cond", "Reach 60F", "60F到達");
        put("title.middle_floor_70f", "Middle Mall Regular", "中層の常連客");
        put("title.middle_floor_70f_cond", "Reach 70F", "70F到達");
        put("title.middle_floor_80f", "Lord of Middle Mall", "中層の主");
        put("title.middle_floor_80f_cond", "Reach 80F", "80F到達");
        put("title.middle_seen_5", "Middle Faces", "中層の顔見知り");
        put("title.middle_seen_5_cond", "See 5 Middle enemies", "中層の敵を5種目撃");
        put("title.middle_seen_all", "Middle Witness", "中層目撃者");
        put("title.middle_seen_all_cond", "See all Middle enemies", "中層の敵を全種目撃");
        put("title.middle_defeated_5", "Middle Brawler", "中層の暴れる客");
        put("title.middle_defeated_5_cond", "Defeat 5 Middle enemies", "中層の敵を5種撃破");
        put("title.middle_defeated_all", "Middle Conqueror", "中層制覇者");
        put("title.middle_defeated_all_cond", "Defeat all Middle enemies", "中層の敵を全種撃破");
        put("title.middle_mastered_5", "Middle Observer", "中層観察員");
        put("title.middle_mastered_5_cond", "Master 5 Middle enemies", "中層の敵の詳細を5種登録");
        put("title.middle_mastered_all", "Middle Archivist", "中層図鑑編纂者");
        put("title.middle_mastered_all_cond", "Master all Middle enemies", "中層の敵の詳細を全種登録");
        put("title.middle_kills_100", "Middle Sweeper", "中層の掃討者");
        put("title.middle_kills_100_cond", "Defeat 100 in Middle", "中層で累計撃破100体");
        put("title.middle_kills_300", "Middle Ruler", "中層の覇者");
        put("title.middle_kills_300_cond", "Defeat 300 in Middle", "中層で累計撃破300体");
        put("title.middle_gold_100k", "Middle Big Spender", "中層の太客");
        put("title.middle_gold_100k_cond", "Earn 100,000 yen in Middle", "中層で累計獲得金100,000円");
        put("title.middle_dp200", "Middle Max Hype", "中層ぶち上がり");
        put("title.middle_dp200_cond", "Reach 200% DP in Middle", "中層でDP200%到達");
        put("title.middle_dp150_boss", "Hyped Middle Boss Slayer", "興奮のボス討伐");
        put("title.middle_dp150_boss_cond", "Defeat Middle Boss at 150%+ DP", "中層でDP150%以上でボス撃破");
        put("title.middle_no_damage", "Unscathed in Middle", "中層の無傷突破");
        put("title.middle_no_damage_cond", "Clear a Middle floor hitless", "中層をノーダメージで1フロア突破");
        // 上層10称号（Issue #265 段階有効化）
        put("title.upper_boss_angel", "Upper Gatekeeper Bane", "上層門番突破");
        put("title.upper_boss_angel_cond", "Defeat 85F Boss", "85Fボス撃破");
        put("title.upper_boss_archangel", "Upper Mall Graduate", "上層卒業");
        put("title.upper_boss_archangel_cond", "Defeat 90F Boss", "90Fボス撃破");
        put("title.upper_floor_85f", "Upper Mall Reacher", "上層の到達者");
        put("title.upper_floor_85f_cond", "Reach 85F", "85F到達");
        put("title.upper_seen_5", "Upper Faces", "上層の顔見知り");
        put("title.upper_seen_5_cond", "See 5 Upper enemies", "上層の敵を5種目撃");
        put("title.upper_seen_all", "Upper Witness", "上層目撃者");
        put("title.upper_seen_all_cond", "See all Upper enemies", "上層の敵を全種目撃");
        put("title.upper_defeated_5", "Upper Challenger", "上層の挑戦者");
        put("title.upper_defeated_5_cond", "Defeat 5 Upper enemies", "上層の敵を5種撃破");
        put("title.upper_defeated_all", "Upper Conqueror", "上層制覇者");
        put("title.upper_defeated_all_cond", "Defeat all Upper enemies", "上層の敵を全種撃破");
        put("title.upper_mastered_5", "Upper Observer", "上層観察員");
        put("title.upper_mastered_5_cond", "Master 5 Upper enemies", "上層の敵の詳細を5種登録");
        put("title.upper_mastered_all", "Upper Archivist", "上層図鑑編纂者");
        put("title.upper_mastered_all_cond", "Master all Upper enemies", "上層の敵の詳細を全種登録");
        put("title.upper_kills_100", "Upper Ruler", "上層の覇者");
        put("title.upper_kills_100_cond", "Defeat 100 in Upper", "上層で累計撃破100体");
        // 階層無関係40称号（Issue #265 段階有効化）
        put("title.gen_runs_1", "First Visit", "初回来店");
        put("title.gen_runs_1_cond", "Play 1 run", "累計プレイ1回");
        put("title.gen_runs_5", "Repeat Visitor", "通い始め");
        put("title.gen_runs_5_cond", "Play 5 runs", "累計プレイ5回");
        put("title.gen_runs_10", "Mall Regular", "モールの常連");
        put("title.gen_runs_10_cond", "Play 10 runs", "累計プレイ10回");
        put("title.gen_runs_30", "Mall Resident", "モールの住人");
        put("title.gen_runs_30_cond", "Play 30 runs", "累計プレイ30回");
        put("title.gen_runs_50", "Mall Veteran", "モールのベテラン");
        put("title.gen_runs_50_cond", "Play 50 runs", "累計プレイ50回");
        put("title.gen_runs_100", "Mall Champion", "モールの王者");
        put("title.gen_runs_100_cond", "Play 100 runs", "累計プレイ100回");
        put("title.gen_kills_100", "100 Defeats", "撃破100体");
        put("title.gen_kills_100_cond", "Defeat 100 enemies total", "累計撃破100体");
        put("title.gen_kills_500", "500 Defeats", "撃破500体");
        put("title.gen_kills_500_cond", "Defeat 500 enemies total", "累計撃破500体");
        put("title.gen_kills_1000", "1,000 Defeats", "撃破1,000体");
        put("title.gen_kills_1000_cond", "Defeat 1,000 enemies total", "累計撃破1,000体");
        put("title.gen_kills_3000", "3,000 Defeats", "撃破3,000体");
        put("title.gen_kills_3000_cond", "Defeat 3,000 enemies total", "累計撃破3,000体");
        put("title.gen_kills_10000", "10,000 Defeats", "撃破10,000体");
        put("title.gen_kills_10000_cond", "Defeat 10,000 enemies total", "累計撃破10,000体");
        put("title.gen_gold_50000", "Shopping Novice", "お買い物入門");
        put("title.gen_gold_50000_cond", "Earn 50,000 yen total", "累計獲得金5万円");
        put("title.gen_gold_200000", "Savvy Shopper", "お買い物上手");
        put("title.gen_gold_200000_cond", "Earn 200,000 yen total", "累計獲得金20万円");
        put("title.gen_gold_1000000", "High Roller", "お買い物上級");
        put("title.gen_gold_1000000_cond", "Earn 1,000,000 yen total", "累計獲得金100万円");
        put("title.gen_gold_5000000", "Big Tycoon", "大金持ち");
        put("title.gen_gold_5000000_cond", "Earn 5,000,000 yen total", "累計獲得金500万円");
        put("title.gen_gold_20000000", "Mall Tycoon", "モールの大金持ち");
        put("title.gen_gold_20000000_cond", "Earn 20,000,000 yen total", "累計獲得金2,000万円");
        put("title.gen_custom_10", "Custom Adept", "魔改造中級");
        put("title.gen_custom_10_cond", "Customize 10 times", "カスタム屋で魔改造10回");
        put("title.gen_custom_30", "Custom Expert", "魔改造上級");
        put("title.gen_custom_30_cond", "Customize 30 times", "カスタム屋で魔改造30回");
        put("title.gen_custom_100", "Custom Master", "魔改造の達人");
        put("title.gen_custom_100_cond", "Customize 100 times", "カスタム屋で魔改造100回");
        put("title.gen_reseller_10", "Resell Adept", "転売中級");
        put("title.gen_reseller_10_cond", "Use Reseller 10 times", "転売ヤー利用10回");
        put("title.gen_reseller_30", "Resell Expert", "転売上級");
        put("title.gen_reseller_30_cond", "Use Reseller 30 times", "転売ヤー利用30回");
        put("title.gen_reseller_100", "Resell Master", "転売の達人");
        put("title.gen_reseller_100_cond", "Use Reseller 100 times", "転売ヤー利用100回");
        put("title.gen_timesale_20", "Sale Regular", "セール常連");
        put("title.gen_timesale_20_cond", "Buy 20 in Time Sale", "タイムセール購入20回");
        put("title.gen_timesale_50", "Sale Expert", "セール上級");
        put("title.gen_timesale_50_cond", "Buy 50 in Time Sale", "タイムセール購入50回");
        put("title.gen_timesale_100", "Sale Master", "セールの達人");
        put("title.gen_timesale_100_cond", "Buy 100 in Time Sale", "タイムセール購入100回");
        put("title.gen_gadget_50", "Gadget Novice", "ガジェット入門");
        put("title.gen_gadget_50_cond", "Use Gadgets 50 times", "ガジェット使用50回");
        put("title.gen_gadget_150", "Gadget Expert", "ガジェット上級");
        put("title.gen_gadget_150_cond", "Use Gadgets 150 times", "ガジェット使用150回");
        put("title.gen_gadget_300", "Gadget Master", "ガジェットの達人");
        put("title.gen_gadget_300_cond", "Use Gadgets 300 times", "ガジェット使用300回");
        put("title.gen_throw_30", "Throw Novice", "投擲入門");
        put("title.gen_throw_30_cond", "Defeat 30 by throwing", "投げ物で撃破30体");
        put("title.gen_throw_100", "Throw Expert", "投擲上級");
        put("title.gen_throw_100_cond", "Defeat 100 by throwing", "投げ物で撃破100体");
        put("title.gen_throw_300", "Throw Master", "投擲の達人");
        put("title.gen_throw_300_cond", "Defeat 300 by throwing", "投げ物で撃破300体");
        put("title.gen_dp200_1", "First Max Hype", "初ぶち上がり");
        put("title.gen_dp200_1_cond", "Reach 200% DP 1 time", "DP200%到達1回");
        put("title.gen_dp200_10", "Hype Regular", "ぶち上がり常連");
        put("title.gen_dp200_10_cond", "Reach 200% DP 10 times", "DP200%到達10回");
        put("title.gen_dp200_50", "King of Hype", "ぶち上がり王");
        put("title.gen_dp200_50_cond", "Reach 200% DP 50 times", "DP200%到達50回");
        put("title.gen_dp150_boss_1", "First Hyped Victory", "興奮の初勝利");
        put("title.gen_dp150_boss_1_cond", "Defeat 1 Boss at 150%+ DP", "DP150%以上でボス撃破1回");
        put("title.gen_dp150_boss_5", "Hyped Victor", "興奮の常勝者");
        put("title.gen_dp150_boss_5_cond", "Defeat 5 Bosses at 150%+ DP", "DP150%以上でボス撃破5回");
        put("title.gen_dp150_boss_20", "Hyped Overlord", "興奮の覇王");
        put("title.gen_dp150_boss_20_cond", "Defeat 20 Bosses at 150%+ DP", "DP150%以上でボス撃破20回");
        put("title.gen_dp100_streak_10", "10-Floor Hype Streak", "高揚の10連突破");
        put("title.gen_dp100_streak_10_cond", "Clear 10 floors in a row at 100%+ DP", "DP100%以上を維持して連続10フロア突破");
        put("title.gen_dp100_streak_20", "20-Floor Hype Streak", "高揚の20連突破");
        put("title.gen_dp100_streak_20_cond", "Clear 20 floors in a row at 100%+ DP", "DP100%以上を維持して連続20フロア突破");
        put("title.gen_dp100_streak_30", "30-Floor Hype Streak", "高揚の30連突破");
        put("title.gen_dp100_streak_30_cond", "Clear 30 floors in a row at 100%+ DP", "DP100%以上を維持して連続30フロア突破");
        put("title.inf_dist_90", "Infinite Dist 90", "90Fの先距離90");
        put("title.inf_dist_90_cond", "Reach 90 distance in Beyond 90F", "90Fの先で到達距離90達成");
        put("title.inf_dist_95", "Infinite Dist 95", "90Fの先距離95");
        put("title.inf_dist_95_cond", "Reach 95 distance in Beyond 90F", "90Fの先で到達距離95達成");
        put("title.inf_dist_100", "Infinite Dist 100", "90Fの先距離100");
        put("title.inf_dist_100_cond", "Reach 100 distance in Beyond 90F", "90Fの先で到達距離100達成");
        put("title.inf_dist_110", "Infinite Dist 110", "90Fの先距離110");
        put("title.inf_dist_110_cond", "Reach 110 distance in Beyond 90F", "90Fの先で到達距離110達成");
        put("title.inf_dist_120", "Infinite Dist 120", "90Fの先距離120");
        put("title.inf_dist_120_cond", "Reach 120 distance in Beyond 90F", "90Fの先で到達距離120達成");
        put("title.inf_dist_150", "Infinite Dist 150", "90Fの先距離150");
        put("title.inf_dist_150_cond", "Reach 150 distance in Beyond 90F", "90Fの先で到達距離150達成");
        put("title.inf_dist_200", "Infinite Dist 200", "90Fの先距離200");
        put("title.inf_dist_200_cond", "Reach 200 distance in Beyond 90F", "90Fの先で到達距離200達成");
        put("title.inf_dist_300", "Infinite Dist 300", "90Fの先距離300");
        put("title.inf_dist_300_cond", "Reach 300 distance in Beyond 90F", "90Fの先で到達距離300達成");
        put("title.inf_dist_500", "Infinite Dist 500", "90Fの先距離500");
        put("title.inf_dist_500_cond", "Reach 500 distance in Beyond 90F", "90Fの先で到達距離500達成");
        put("title.inf_dist_1000", "Infinite Dist 1000", "90Fの先距離1000");
        put("title.inf_dist_1000_cond", "Reach 1000 distance in Beyond 90F", "90Fの先で到達距離1000達成");
        put("title.inf_seen_1", "Infinite Seen 1", "90Fの先目撃1種");
        put("title.inf_seen_1_cond", "See 1 Beyond 90F enemies", "90Fの先の敵を1種目撃");
        put("title.inf_seen_3", "Infinite Seen 3", "90Fの先目撃3種");
        put("title.inf_seen_3_cond", "See 3 Beyond 90F enemies", "90Fの先の敵を3種目撃");
        put("title.inf_seen_5", "Infinite Seen 5", "90Fの先目撃5種");
        put("title.inf_seen_5_cond", "See 5 Beyond 90F enemies", "90Fの先の敵を5種目撃");
        put("title.inf_seen_10", "Infinite Seen 10", "90Fの先目撃10種");
        put("title.inf_seen_10_cond", "See 10 Beyond 90F enemies", "90Fの先の敵を10種目撃");
        put("title.inf_seen_15", "Infinite Seen 15", "90Fの先目撃15種");
        put("title.inf_seen_15_cond", "See 15 Beyond 90F enemies", "90Fの先の敵を15種目撃");
        put("title.inf_seen_20", "Infinite Seen 20", "90Fの先目撃20種");
        put("title.inf_seen_20_cond", "See 20 Beyond 90F enemies", "90Fの先の敵を20種目撃");
        put("title.inf_seen_30", "Infinite Seen 30", "90Fの先目撃30種");
        put("title.inf_seen_30_cond", "See 30 Beyond 90F enemies", "90Fの先の敵を30種目撃");
        put("title.inf_seen_40", "Infinite Seen 40", "90Fの先目撃40種");
        put("title.inf_seen_40_cond", "See 40 Beyond 90F enemies", "90Fの先の敵を40種目撃");
        put("title.inf_seen_50", "Infinite Seen 50", "90Fの先目撃50種");
        put("title.inf_seen_50_cond", "See 50 Beyond 90F enemies", "90Fの先の敵を50種目撃");
        put("title.inf_seen_all", "Infinite Witness", "90Fの先目撃者");
        put("title.inf_seen_all_cond", "See all Beyond 90F enemies", "90Fの先の敵を全種目撃");
        put("title.inf_defeated_1", "Infinite Slay 1", "90Fの先撃破1種");
        put("title.inf_defeated_1_cond", "Defeat 1 Beyond 90F enemies", "90Fの先の敵を1種撃破");
        put("title.inf_defeated_3", "Infinite Slay 3", "90Fの先撃破3種");
        put("title.inf_defeated_3_cond", "Defeat 3 Beyond 90F enemies", "90Fの先の敵を3種撃破");
        put("title.inf_defeated_5", "Infinite Slay 5", "90Fの先撃破5種");
        put("title.inf_defeated_5_cond", "Defeat 5 Beyond 90F enemies", "90Fの先の敵を5種撃破");
        put("title.inf_defeated_10", "Infinite Slay 10", "90Fの先撃破10種");
        put("title.inf_defeated_10_cond", "Defeat 10 Beyond 90F enemies", "90Fの先の敵を10種撃破");
        put("title.inf_defeated_15", "Infinite Slay 15", "90Fの先撃破15種");
        put("title.inf_defeated_15_cond", "Defeat 15 Beyond 90F enemies", "90Fの先の敵を15種撃破");
        put("title.inf_defeated_20", "Infinite Slay 20", "90Fの先撃破20種");
        put("title.inf_defeated_20_cond", "Defeat 20 Beyond 90F enemies", "90Fの先の敵を20種撃破");
        put("title.inf_defeated_30", "Infinite Slay 30", "90Fの先撃破30種");
        put("title.inf_defeated_30_cond", "Defeat 30 Beyond 90F enemies", "90Fの先の敵を30種撃破");
        put("title.inf_defeated_40", "Infinite Slay 40", "90Fの先撃破40種");
        put("title.inf_defeated_40_cond", "Defeat 40 Beyond 90F enemies", "90Fの先の敵を40種撃破");
        put("title.inf_defeated_50", "Infinite Slay 50", "90Fの先撃破50種");
        put("title.inf_defeated_50_cond", "Defeat 50 Beyond 90F enemies", "90Fの先の敵を50種撃破");
        put("title.inf_defeated_all", "Infinite Conqueror", "90Fの先制覇者");
        put("title.inf_defeated_all_cond", "Defeat all Beyond 90F enemies", "90Fの先の敵を全種撃破");
        put("title.inf_mastered_1", "Infinite Study 1", "90Fの先図鑑1種");
        put("title.inf_mastered_1_cond", "Master 1 Beyond 90F enemies", "90Fの先の敵の詳細を1種登録");
        put("title.inf_mastered_3", "Infinite Study 3", "90Fの先図鑑3種");
        put("title.inf_mastered_3_cond", "Master 3 Beyond 90F enemies", "90Fの先の敵の詳細を3種登録");
        put("title.inf_mastered_5", "Infinite Study 5", "90Fの先図鑑5種");
        put("title.inf_mastered_5_cond", "Master 5 Beyond 90F enemies", "90Fの先の敵の詳細を5種登録");
        put("title.inf_mastered_10", "Infinite Study 10", "90Fの先図鑑10種");
        put("title.inf_mastered_10_cond", "Master 10 Beyond 90F enemies", "90Fの先の敵の詳細を10種登録");
        put("title.inf_mastered_15", "Infinite Study 15", "90Fの先図鑑15種");
        put("title.inf_mastered_15_cond", "Master 15 Beyond 90F enemies", "90Fの先の敵の詳細を15種登録");
        put("title.inf_mastered_20", "Infinite Study 20", "90Fの先図鑑20種");
        put("title.inf_mastered_20_cond", "Master 20 Beyond 90F enemies", "90Fの先の敵の詳細を20種登録");
        put("title.inf_mastered_30", "Infinite Study 30", "90Fの先図鑑30種");
        put("title.inf_mastered_30_cond", "Master 30 Beyond 90F enemies", "90Fの先の敵の詳細を30種登録");
        put("title.inf_mastered_40", "Infinite Study 40", "90Fの先図鑑40種");
        put("title.inf_mastered_40_cond", "Master 40 Beyond 90F enemies", "90Fの先の敵の詳細を40種登録");
        put("title.inf_mastered_50", "Infinite Study 50", "90Fの先図鑑50種");
        put("title.inf_mastered_50_cond", "Master 50 Beyond 90F enemies", "90Fの先の敵の詳細を50種登録");
        put("title.inf_mastered_all", "Infinite Archivist", "90Fの先図鑑編纂者");
        put("title.inf_mastered_all_cond", "Master all Beyond 90F enemies", "90Fの先の敵の詳細を全種登録");
        put("title.inf_kills_10", "Beyond 90F 10 Defeats", "90Fの先撃破10体");
        put("title.inf_kills_10_cond", "Defeat 10 enemies in Beyond 90F", "90Fの先で累計撃破10体");
        put("title.inf_kills_50", "Beyond 90F 50 Defeats", "90Fの先撃破50体");
        put("title.inf_kills_50_cond", "Defeat 50 enemies in Beyond 90F", "90Fの先で累計撃破50体");
        put("title.inf_kills_100", "Beyond 90F 100 Defeats", "90Fの先撃破100体");
        put("title.inf_kills_100_cond", "Defeat 100 enemies in Beyond 90F", "90Fの先で累計撃破100体");
        put("title.inf_kills_300", "Beyond 90F 300 Defeats", "90Fの先撃破300体");
        put("title.inf_kills_300_cond", "Defeat 300 enemies in Beyond 90F", "90Fの先で累計撃破300体");
        put("title.inf_kills_500", "Beyond 90F 500 Defeats", "90Fの先撃破500体");
        put("title.inf_kills_500_cond", "Defeat 500 enemies in Beyond 90F", "90Fの先で累計撃破500体");
        put("title.inf_kills_1000", "Beyond 90F 1,000 Defeats", "90Fの先撃破1,000体");
        put("title.inf_kills_1000_cond", "Defeat 1,000 enemies in Beyond 90F", "90Fの先で累計撃破1,000体");
        put("title.inf_kills_3000", "Beyond 90F 3,000 Defeats", "90Fの先撃破3,000体");
        put("title.inf_kills_3000_cond", "Defeat 3,000 enemies in Beyond 90F", "90Fの先で累計撃破3,000体");
        put("title.inf_kills_5000", "Beyond 90F 5,000 Defeats", "90Fの先撃破5,000体");
        put("title.inf_kills_5000_cond", "Defeat 5,000 enemies in Beyond 90F", "90Fの先で累計撃破5,000体");
        put("title.inf_kills_10000", "Beyond 90F 10,000 Defeats", "90Fの先撃破10,000体");
        put("title.inf_kills_10000_cond", "Defeat 10,000 enemies in Beyond 90F", "90Fの先で累計撃破10,000体");
        put("title.inf_kills_30000", "Beyond 90F 30,000 Defeats", "90Fの先撃破30,000体");
        put("title.inf_kills_30000_cond", "Defeat 30,000 enemies in Beyond 90F", "90Fの先で累計撃破30,000体");
        put("title.inf_same1_10", "Single Kind 10", "同一種撃破10体");
        put("title.inf_same1_10_cond", "Defeat 10 of 1 enemy kind", "同じ敵を1種10体撃破");
        put("title.inf_same1_30", "Single Kind 30", "同一種撃破30体");
        put("title.inf_same1_30_cond", "Defeat 30 of 1 enemy kind", "同じ敵を1種30体撃破");
        put("title.inf_same1_100", "Single Kind 100", "同一種撃破100体");
        put("title.inf_same1_100_cond", "Defeat 100 of 1 enemy kind", "同じ敵を1種100体撃破");
        put("title.inf_same1_300", "Single Kind 300", "同一種撃破300体");
        put("title.inf_same1_300_cond", "Defeat 300 of 1 enemy kind", "同じ敵を1種300体撃破");
        put("title.inf_same1_1000", "Single Kind 1,000", "同一種撃破1,000体");
        put("title.inf_same1_1000_cond", "Defeat 1,000 of 1 enemy kind", "同じ敵を1種1,000体撃破");
        put("title.inf_same5_10", "Five Kinds 10", "5種同一撃破10体");
        put("title.inf_same5_10_cond", "Defeat 10 of 5 enemy kinds", "同じ敵を5種各10体撃破");
        put("title.inf_same5_30", "Five Kinds 30", "5種同一撃破30体");
        put("title.inf_same5_30_cond", "Defeat 30 of 5 enemy kinds", "同じ敵を5種各30体撃破");
        put("title.inf_same5_100", "Five Kinds 100", "5種同一撃破100体");
        put("title.inf_same5_100_cond", "Defeat 100 of 5 enemy kinds", "同じ敵を5種各100体撃破");
        put("title.inf_same5_300", "Five Kinds 300", "5種同一撃破300体");
        put("title.inf_same5_300_cond", "Defeat 300 of 5 enemy kinds", "同じ敵を5種各300体撃破");
        put("title.inf_same5_1000", "Five Kinds 1,000", "5種同一撃破1,000体");
        put("title.inf_same5_1000_cond", "Defeat 1,000 of 5 enemy kinds", "同じ敵を5種各1,000体撃破");
        put("title.inf_gold_100000", "Beyond 90F 100K Yen", "90Fの先獲得10万円");
        put("title.inf_gold_100000_cond", "Earn 100,000 yen in Beyond 90F", "90Fの先で累計獲得金10万円");
        put("title.inf_gold_300000", "Beyond 90F 300K Yen", "90Fの先獲得30万円");
        put("title.inf_gold_300000_cond", "Earn 300,000 yen in Beyond 90F", "90Fの先で累計獲得金30万円");
        put("title.inf_gold_1000000", "Beyond 90F 1M Yen", "90Fの先獲得100万円");
        put("title.inf_gold_1000000_cond", "Earn 1,000,000 yen in Beyond 90F", "90Fの先で累計獲得金100万円");
        put("title.inf_gold_3000000", "Beyond 90F 3M Yen", "90Fの先獲得300万円");
        put("title.inf_gold_3000000_cond", "Earn 3,000,000 yen in Beyond 90F", "90Fの先で累計獲得金300万円");
        put("title.inf_gold_10000000", "Beyond 90F 10M Yen", "90Fの先獲得1,000万円");
        put("title.inf_gold_10000000_cond", "Earn 10,000,000 yen in Beyond 90F", "90Fの先で累計獲得金1,000万円");
        put("title.inf_gold_30000000", "Beyond 90F 30M Yen", "90Fの先獲得3,000万円");
        put("title.inf_gold_30000000_cond", "Earn 30,000,000 yen in Beyond 90F", "90Fの先で累計獲得金3,000万円");
        put("title.inf_gold_100000000", "Beyond 90F 100M Yen", "90Fの先獲得10,000万円");
        put("title.inf_gold_100000000_cond", "Earn 100,000,000 yen in Beyond 90F", "90Fの先で累計獲得金10,000万円");
        put("title.inf_gold_300000000", "Beyond 90F 300M Yen", "90Fの先獲得30,000万円");
        put("title.inf_gold_300000000_cond", "Earn 300,000,000 yen in Beyond 90F", "90Fの先で累計獲得金30,000万円");
        put("title.inf_gold_1000000000", "Beyond 90F 1B Yen", "90Fの先獲得100,000万円");
        put("title.inf_gold_1000000000_cond", "Earn 1,000,000,000 yen in Beyond 90F", "90Fの先で累計獲得金100,000万円");
        put("title.inf_gold_3000000000", "Beyond 90F 3B Yen", "90Fの先獲得300,000万円");
        put("title.inf_gold_3000000000_cond", "Earn 3,000,000,000 yen in Beyond 90F", "90Fの先で累計獲得金300,000万円");
        put("title.inf_dp200_1", "Beyond 90F Max Hype 1", "90Fの先DP200 1回");
        put("title.inf_dp200_1_cond", "Reach 200% DP 1 times in Beyond 90F", "90Fの先でDP200%到達1回");
        put("title.inf_dp200_5", "Beyond 90F Max Hype 5", "90Fの先DP200 5回");
        put("title.inf_dp200_5_cond", "Reach 200% DP 5 times in Beyond 90F", "90Fの先でDP200%到達5回");
        put("title.inf_dp200_10", "Beyond 90F Max Hype 10", "90Fの先DP200 10回");
        put("title.inf_dp200_10_cond", "Reach 200% DP 10 times in Beyond 90F", "90Fの先でDP200%到達10回");
        put("title.inf_dp200_30", "Beyond 90F Max Hype 30", "90Fの先DP200 30回");
        put("title.inf_dp200_30_cond", "Reach 200% DP 30 times in Beyond 90F", "90Fの先でDP200%到達30回");
        put("title.inf_dp200_50", "Beyond 90F Max Hype 50", "90Fの先DP200 50回");
        put("title.inf_dp200_50_cond", "Reach 200% DP 50 times in Beyond 90F", "90Fの先でDP200%到達50回");
        put("title.inf_dp200_100", "Beyond 90F Max Hype 100", "90Fの先DP200 100回");
        put("title.inf_dp200_100_cond", "Reach 200% DP 100 times in Beyond 90F", "90Fの先でDP200%到達100回");
        put("title.inf_dp200_300", "Beyond 90F Max Hype 300", "90Fの先DP200 300回");
        put("title.inf_dp200_300_cond", "Reach 200% DP 300 times in Beyond 90F", "90Fの先でDP200%到達300回");
        put("title.inf_dp200_500", "Beyond 90F Max Hype 500", "90Fの先DP200 500回");
        put("title.inf_dp200_500_cond", "Reach 200% DP 500 times in Beyond 90F", "90Fの先でDP200%到達500回");
        put("title.inf_dp200_1000", "Beyond 90F Max Hype 1,000", "90Fの先DP200 1,000回");
        put("title.inf_dp200_1000_cond", "Reach 200% DP 1,000 times in Beyond 90F", "90Fの先でDP200%到達1,000回");
        put("title.inf_dp200_3000", "Beyond 90F Max Hype 3,000", "90Fの先DP200 3,000回");
        put("title.inf_dp200_3000_cond", "Reach 200% DP 3,000 times in Beyond 90F", "90Fの先でDP200%到達3,000回");
        put("title.inf_nodmg_1", "Beyond 90F Unscathed 1", "90Fの先無傷1回");
        put("title.inf_nodmg_1_cond", "Clear 1 Beyond 90F floors unscathed", "90Fの先を無傷で1フロア突破");
        put("title.inf_nodmg_3", "Beyond 90F Unscathed 3", "90Fの先無傷3回");
        put("title.inf_nodmg_3_cond", "Clear 3 Beyond 90F floors unscathed", "90Fの先を無傷で3フロア突破");
        put("title.inf_nodmg_5", "Beyond 90F Unscathed 5", "90Fの先無傷5回");
        put("title.inf_nodmg_5_cond", "Clear 5 Beyond 90F floors unscathed", "90Fの先を無傷で5フロア突破");
        put("title.inf_nodmg_10", "Beyond 90F Unscathed 10", "90Fの先無傷10回");
        put("title.inf_nodmg_10_cond", "Clear 10 Beyond 90F floors unscathed", "90Fの先を無傷で10フロア突破");
        put("title.inf_nodmg_20", "Beyond 90F Unscathed 20", "90Fの先無傷20回");
        put("title.inf_nodmg_20_cond", "Clear 20 Beyond 90F floors unscathed", "90Fの先を無傷で20フロア突破");
        put("title.inf_nodmg_30", "Beyond 90F Unscathed 30", "90Fの先無傷30回");
        put("title.inf_nodmg_30_cond", "Clear 30 Beyond 90F floors unscathed", "90Fの先を無傷で30フロア突破");
        put("title.inf_nodmg_50", "Beyond 90F Unscathed 50", "90Fの先無傷50回");
        put("title.inf_nodmg_50_cond", "Clear 50 Beyond 90F floors unscathed", "90Fの先を無傷で50フロア突破");
        put("title.inf_nodmg_100", "Beyond 90F Unscathed 100", "90Fの先無傷100回");
        put("title.inf_nodmg_100_cond", "Clear 100 Beyond 90F floors unscathed", "90Fの先を無傷で100フロア突破");
        put("title.inf_nodmg_200", "Beyond 90F Unscathed 200", "90Fの先無傷200回");
        put("title.inf_nodmg_200_cond", "Clear 200 Beyond 90F floors unscathed", "90Fの先を無傷で200フロア突破");
        put("title.inf_nodmg_500", "Beyond 90F Unscathed 500", "90Fの先無傷500回");
        put("title.inf_nodmg_500_cond", "Clear 500 Beyond 90F floors unscathed", "90Fの先を無傷で500フロア突破");
        put("title.inf_entries_1", "Beyond 90F Visits 1", "90Fの先到達1回");
        put("title.inf_entries_1_cond", "Enter Beyond 90F 1 times", "90Fの先へ累計1回到達");
        put("title.inf_entries_3", "Beyond 90F Visits 3", "90Fの先到達3回");
        put("title.inf_entries_3_cond", "Enter Beyond 90F 3 times", "90Fの先へ累計3回到達");
        put("title.inf_entries_5", "Beyond 90F Visits 5", "90Fの先到達5回");
        put("title.inf_entries_5_cond", "Enter Beyond 90F 5 times", "90Fの先へ累計5回到達");
        put("title.inf_entries_10", "Beyond 90F Visits 10", "90Fの先到達10回");
        put("title.inf_entries_10_cond", "Enter Beyond 90F 10 times", "90Fの先へ累計10回到達");
        put("title.inf_entries_20", "Beyond 90F Visits 20", "90Fの先到達20回");
        put("title.inf_entries_20_cond", "Enter Beyond 90F 20 times", "90Fの先へ累計20回到達");
        put("title.inf_entries_30", "Beyond 90F Visits 30", "90Fの先到達30回");
        put("title.inf_entries_30_cond", "Enter Beyond 90F 30 times", "90Fの先へ累計30回到達");
        put("title.inf_entries_50", "Beyond 90F Visits 50", "90Fの先到達50回");
        put("title.inf_entries_50_cond", "Enter Beyond 90F 50 times", "90Fの先へ累計50回到達");
        put("title.inf_entries_100", "Beyond 90F Visits 100", "90Fの先到達100回");
        put("title.inf_entries_100_cond", "Enter Beyond 90F 100 times", "90Fの先へ累計100回到達");
        put("title.inf_entries_200", "Beyond 90F Visits 200", "90Fの先到達200回");
        put("title.inf_entries_200_cond", "Enter Beyond 90F 200 times", "90Fの先へ累計200回到達");
        put("title.inf_entries_500", "Beyond 90F Visits 500", "90Fの先到達500回");
        put("title.inf_entries_500_cond", "Enter Beyond 90F 500 times", "90Fの先へ累計500回到達");
        put("title.menu_hint",
                "[A]: Confirm  [B]: Cancel",
                "[A]：決定  [B]：キャンセル");
        put("title.keys1",
                "Move: Arrow keys / QWE / ASD / ZXC",
                "移動：矢印キー／QWE・ASD・ZXC");
        put("title.language",
                "Language: English  (Y: switch to Japanese)",
                "言語：日本語  （Yキー：英語に切り替え）");
        // タスク51：タイトル画面のビルド表示のラベル。英語モードのフォントには
        // 日本語字形がないため、「ビルド 」をそのまま描くと豆腐になる。
        put("title.build",
                "Build ",
                "ビルド ");

        // 操作説明のヘルプオーバーレイ（Tab キー。タスク45）。
        // セクション分けヘルプ画面（Issue #241：デバイス別操作説明＋システム＋フロア・ギミック）
        put("help.title",
                "HELP",
                "ヘルプ");
        put("help.hint",
                "Left/Right: Section  [B]: Close",
                "左右：セクション切替  [B]：閉じる");
        put("help.hint_tabs",
                "Left/Right: Section  [L1]/[R1]: Tabs  [B]/[X]: Close",
                "左右：セクション切替  [L1]/[R1]：タブ切替  [B]/[X]：閉じる");

        // セクションタブ見出し（5セクション）
        put("help.sec.gamepad.tab",
                "Gamepad",
                "ゲームパッド");
        put("help.sec.firetv.tab",
                "Fire TV",
                "Fire TV");
        put("help.sec.keyboard.tab",
                "Keyboard",
                "キーボード");
        put("help.sec.system.tab",
                "Systems",
                "システム");
        put("help.sec.floor.tab",
                "Floor",
                "フロア");

        // セクション本文見出し
        put("help.sec.gamepad.head_nintendo",
                "Controls: Gamepad (Nintendo Layout)",
                "操作：ゲームパッド（Nintendo配置）");
        put("help.sec.gamepad.head_xbox",
                "Controls: Gamepad (Xbox Layout)",
                "操作：ゲームパッド（Xbox配置）");
        put("help.sec.firetv.head",
                "Controls: Fire TV Remote",
                "操作：Fire TVリモコン");
        put("help.sec.keyboard.head",
                "Controls: Keyboard & Mouse",
                "操作：キーボード＋マウス");
        put("help.sec.system.head",
                "Game Systems",
                "システム");
        put("help.sec.floor.head",
                "Floor & Gimmicks",
                "フロア・ギミック");

        // ボタン位置ラベル（#240 パッド配置設定に連動）
        put("help.pad.nintendo.a", "A(Right)", "A(右)");
        put("help.pad.nintendo.b", "B(Down)", "B(下)");
        put("help.pad.nintendo.x", "X(Up)", "X(上)");
        put("help.pad.nintendo.y", "Y(Left)", "Y(左)");
        put("help.pad.xbox.a", "A(Down)", "A(下)");
        put("help.pad.xbox.b", "B(Right)", "B(右)");
        put("help.pad.xbox.x", "X(Left)", "X(左)");
        put("help.pad.xbox.y", "Y(Up)", "Y(上)");

        // 1. 操作：ゲームパッド
        put("help.gp.move",
                "Move: D-pad  [Hold R1: Diagonals only]  (Web: Left Stick)",
                "移動：十字キー  [R1長押し：ななめ移動のみ]（Web版は左スティックも可）");
        put("help.gp.confirm",
                "Confirm / Attack / Talk: %s  (Wait 1 turn when no enemy; moving into an enemy attacks)",
                "決定・攻撃・話す：%s（敵がいないときに1ターン待機／敵のいるマスへ移動でも攻撃）");
        put("help.gp.dash",
                "Cancel / Dash: %s  (Hold %s + direction to dash)",
                "キャンセル／ダッシュ：%s（%s＋方向でダッシュ）");
        put("help.gp.face",
                "Face Only: %s + direction  (Turn without moving)",
                "向きだけ変更：%s＋方向（移動せずに向きを変える）");
        put("help.gp.wait",
                "Wait: %s + %s together (Hold to keep waiting) / Press A when no enemy for 1 turn",
                "待機：%s＋%s同時押し（連続待機・足踏み）／ 敵がいないときにAで1ターン待機");
        put("help.gp.switch1",
                "Quick Action (Item): Hold L1 + D-pad (Up:Weapon/Right:Ranged/Down:Consumable/Left:Gadget) -> %s",
                "クイックアクション（アイテム）：L1長押し＋十字（上:武器 右:遠距離 下:消耗品 左:ガジェット）→%s発動");
        put("help.gp.switch2",
                "  Same dir: Cycle  /  Release L1: Cancel",
                "　同方向で切替 ／ L1を離すとキャンセル");
        put("help.gp.dp",
                "Quick Action (Skill): Hold L1 + %s/%s -> %s  (Also in %s Menu -> Skills)",
                "クイックアクション（スキル）：L1長押し＋%s／%sでスキル選択→%s発動（%sメニューのスキルタブでも可）");
        put("help.gp.menu",
                "Menu: %s (L1/R1 tabs)  /  Pause: START  /  Minimap: SELECT",
                "メニュー：%s（L1／R1でタブ切替）／ ポーズ：START ／ ミニマップ：SELECT");

        // 2. 操作：Fire TV リモコン
        put("help.tv.move",
                "Move: D-pad (4 directions). Moving into an enemy attacks.",
                "移動：十字キー（4方向）。敵のいるマスへ移動で攻撃");
        put("help.tv.confirm",
                "Confirm / Attack / Talk / Escalator: Center button (Wait 1 turn when no enemy)",
                "決定・攻撃・話す・エスカレーター：中央ボタン（敵がいないときに1ターン待機）");
        put("help.tv.back",
                "Back / Close: Back button",
                "戻る／閉じる：Back");
        put("help.tv.menu",
                "Menu: Menu button  (Rewind / Fast-Forward to switch tabs)",
                "メニュー：メニューボタン（早戻し／早送りでタブ切替）");
        put("help.tv.section",
                "Switch Help Section: Left / Right",
                "ヘルプのセクション切替：左右キー");
        put("help.tv.note",
                "Note: Diagonals, dash, wait, and DP actions require a gamepad or keyboard.",
                "※ ななめ移動・ダッシュ・待機・DPアクション等はゲームパッド／キーボード対応");

        // 3. 操作：キーボード＋マウス
        put("help.kb.move",
                "Move: Arrows / W,A,X,D  |  Hold U: Diagonal assist  |  Q / E / Z / C: Diagonal",
                "移動：矢印／W・A・X・D、U長押し：ななめ移動アシスト、Q／E／Z／C：1キーななめ");
        put("help.kb.attack",
                "Confirm / Attack / Talk / Escalator: M / Enter (Wait 1 turn when no enemy)",
                "決定・攻撃・話す・エスカレーター：M／Enter（敵がいないときに1ターン待機）");
        put("help.kb.dash",
                "Dash: N + direction  (V to dash forward)",
                "ダッシュ：N＋方向（Vで向いている方向へ）");
        put("help.kb.face",
                "Face Only: H + direction  (or press F then direction)",
                "向きだけ変更：H＋方向（Fで予約してから方向キー）");
        put("help.kb.diagwait",
                "Wait: S / . (Hold to wait continuously) / M or Enter when no enemy for 1 turn",
                "待機：S／.（押しっぱなしで連続待機）／ 敵がいないときにM・Enterで1ターン待機");
        put("help.kb.switch",
                "Quick Action (Item): Hold Y + Arrows (Up:Weapon/Right:Ranged/Down:Consumable/Left:Gadget) -> M",
                "クイックアクション（アイテム）：Y長押し＋方向（上:武器 右:遠距離 下:消耗品 左:ガジェット）→M発動");
        put("help.kb.num",
                "Number Keys: 1-4 Quick Item  /  6-7 Skills",
                "数字キー：1〜4でアイテム ／ 6・7でスキル");
        put("help.kb.dp",
                "Quick Action (Skill): Hold Y + J/H to cycle skills -> M  (Release Y: Cancel)",
                "クイックアクション（スキル）：Y長押し＋J／Hでスキル選択→M発動（Yを離すとキャンセル）");
        put("help.kb.menu",
                "Menu: J / I (Y/U tabs) / Log: L / Bestiary: K / Pause: Tab",
                "メニュー：J／I（Y／Uでタブ切替）／ ログ L ／ 図鑑 K ／ ポーズ Tab");
        put("help.kb.minimap",
                "Minimap: Space (Full / Corner / Off)",
                "ミニマップ：Space（全体図／角／OFF）");
        put("help.kb.mouse",
                "Mouse: Click menus & items, scroll wheel to browse lists",
                "マウス：メニュー・持ち物のクリック選択、スクロール");

        // 4. システム
        put("help.sys.dp1",
                "DP (Dopamine) drains over time. Refill via defeats, escalators, drinks, or sweets.",
                "DP（ドーパミン）は時間で減る。敵撃破・エスカレーター上昇・ドリンクやスイーツで回復");
        put("help.sys.dp2",
                "Over 100% DP: ATK up, DEF down. At 0%: no HP regen and walking hurts.",
                "DP100%超えで攻撃上昇・防御低下。0%では自然回復が止まり歩行でHPが減る");
        put("help.sys.hp",
                "HP recovers gradually as you walk or wait.",
                "HPは歩行・待機で少しずつ回復する");
        put("help.sys.status1",
                "Status Effects: Sleep, Paralysis, Confusion, Poison, Haste, Slow (via items).",
                "状態異常：睡眠・麻痺・混乱・毒・倍速・鈍足（投げて当てるアイテムで付与）");
        put("help.sys.status2",
                "Bosses halve status duration. Only DP changes ATK and DEF.",
                "ボスには状態異常の持続が半分。攻撃・防御の変化はDPのみ");
        put("help.sys.fast",
                "Fast enemies move 2 tiles/turn with low DEF. They attack only if adjacent at turn start.",
                "速い敵は1ターンに2歩動くが紙装甲。ターン開始時に隣接していたときだけ攻撃");
        put("help.sys.giant1",
                "Giant Bosses (2x2): Weapon, Weak Point, and Invincible parts rotate with facing.",
                "巨大ボスは2×2マス：武器・弱点・無敵の部位があり、向きに合わせて回転する");
        put("help.sys.giant2",
                "They attack only from weapon tiles. Circle behind them and watch hit messages!",
                "武器部位が隣接したときだけ攻撃。背後に回り込み、攻撃メッセージで部位を見極めよう");
        put("help.sys.settings",
                "Settings tab lets you change gamepad layout, story skip, sound, and language.",
                "設定タブでパッド配置・既読ストーリースキップ・音・言語を変更できる");

        // 5. フロア・ギミック
        put("help.flr.gimmick1",
                "Floor Gimmicks: Slippery, Adhesive, Mine, Spin, Heal, and DP floors.",
                "床ギミック：滑る床・吸着床・地雷・回転床・回復床・DP床");
        put("help.flr.gimmick2",
                "From 51F: Pitfalls, Launch Pads, and Warp floors (paired / one-way / random).",
                "51階から追加：落とし穴・跳ね上げ床・ワープ床（2点／一方通行／ランダム）");
        put("help.flr.switch1",
                "Switch Floors: Stepping on one triggers a surprise effect (once per switch).",
                "スイッチ床：踏むまで何が起きるか分からない（1回だけ発動）");
        put("help.flr.switch2",
                "Switch Color: Blue favors good outcomes; Red favors bad outcomes.",
                "スイッチ床の色：青は当たり多め、赤は外れ多め");
        put("help.flr.ranged1",
                "Thrown Items: Darts, Marble, Battery, Golf Ball.",
                "投擲：ダーツ・ビー玉・乾電池・ゴルフボール");
        put("help.flr.ranged2",
                "Bowling Ball pierces through enemies (max 2 carried).",
                "ボーリング玉は敵を通り抜けて当たる（最大2個まで）");
        put("help.flr.cart",
                "Attack a shopping cart to push it into enemies. Spin floors bend dashes and carts.",
                "ショッピングカートは攻撃で押すと転がって敵に当たる。回転床はダッシュと転がる物の向きを曲げる");
        put("help.flr.blackout",
                "Blackout Floor: Bright around you, very dark outside (minimap shows nearby only; enemies stay normal).",
                "停電フロア：主人公の周囲だけ明るく、外側はほぼ真っ暗になる（ミニマップも周囲のみ表示。敵の動きは通常どおり）");

        put("debug.title",
                "SPRITE VIEWER",
                "スプライト確認");
        put("debug.hero",
                "Nami Kido",
                "城戸 波深");
        put("debug.walk",
                "WALK",
                "歩行");
        put("debug.action.drink",
                "DRINK",
                "飲む");
        put("debug.action.eat",
                "EAT",
                "食べる");
        put("debug.action.trap",
                "TRAP",
                "罠");
        put("debug.hint",
                "Left/Right: Character  [B]: Title",
                "左右：キャラ切替  [B]：タイトルへ");
        put("debug.hint_actions",
                "Left/Right: Character  Up/Down: Action  [B]: Title",
                "左右：キャラ切替  上下：アクション切替  [B]：タイトルへ");

        put("hud.game_name", "DOPAMINE MALL", "ドパミン・モール");
        put("hud.floor", "%dF", "%d階");
        put("hud.level", "Lv %d", "Lv %d");
        put("hud.atk", "ATK", "攻撃");
        put("hud.def", "DEF", "防御");
        put("hud.atk_total", "ATK", "攻撃力");
        put("hud.def_total", "DEF", "防御力");
        put("hud.bd_body", "Body", "身体能力");
        put("hud.bd_weapon", "Weapon", "武器");
        put("hud.bd_armor", "Armor", "防具");
        put("hud.bd_atk_up", "ATK Up", "攻撃力強化");
        put("hud.bd_dp", "DP Effect", "DP効果");
        put("hud.bd_buff", "Buff", "バフ");
        put("hud.bd_debuff", "Debuff", "デバフ");
        put("hud.bd_more", "+%d more", "他%d件");
        put("hud.wpn", "WPN", "武器");
        put("hud.arm", "ARM", "防具");
        put("hud.turn", "TURN %d", "ターン %d");
        put("hud.gold", "GOLD %s", "所持金 %s");
        put("hud.dopamine", "DP %d%%", "DP %d%%");
        put("hud.minimap", "MINIMAP", "ミニマップ");
        put("hud.recent", "Recent:", "最近：");
        put("hud.recent_picked", "%s (picked up)", "%s（拾った）");
        put("hud.recent_used", "%s (used)", "%s（使用）");
        put("hud.recent_equipped", "%s (equipped)", "%s（装備）");
        put("hud.start_menu", "X: Menu", "X: メニュー");
        put("hud.keys",
                "[SPACE] MAP   [I]/[START] ITEMS   [S] WAIT   [QWE/ASD/ZXC] MOVE",
                "[SPACE]マップ   [I]/[START]持ち物   [S]待機   [QWE/ASD/ZXC]移動");
        put("hud.boss_floor", "!! BOSS FLOOR !!", "！！ボスフロア！！");
        put("hud.music_on", "Music: ON", "音楽：オン");
        put("hud.music_off", "Music: OFF", "音楽：オフ");

        put("msg.attacked", "Attacked %s for %d dmg!", "%sに %d ダメージ！");
        put("msg.defeated", "Defeated %s!", "%sを倒した！");
        put("msg.gold_gained", "Got %s!", "%sを手に入れた！");
        // Q28(a)：倒したときもダメージが分かるよう、倒しきれなかったときの
        // msg.attacked と同じダメージ表示を入れたもの。倒したときはこちらを使う。
        put("msg.defeated_with_damage", "Hit %s for %d dmg! Defeated %s!",
                "%sに %d ダメージ！%sを倒した！");
        put("msg.defeated_boss", "Defeated BOSS %s! It dropped %s!",
                "ボス %sを倒した！%sを落とした！");
        // 敵のドロップ（2026-12-07決定）：通常モブは低確率で消耗品を落とす。
        // 盗む敵を倒すと盗まれたアイテムを必ず返す。
        put("msg.drop", "%s dropped %s!",
                "%sが%sを落とした！");
        put("msg.stolen_returned", "Recovered stolen %s!",
                "盗まれた%sを取り戻した！");
        // 盗む敵（万引き犯・スリ）が主人公のアイテムを盗んだとき。
        put("msg.stolen", "%s stole your %s!",
                "%sに%sを盗まれた！");
        put("msg.thief_warped", "%s vanished somewhere with the stolen item!",
                "%sは盗んだアイテムを持ってどこかへ逃げた！");
        // モブ4体の特殊な動き（2026-12-08実装。仮の値でゆるめに実装）。
        // サボる店員：高確率でターンをスキップする。
        put("msg.slacking_skip", "%s is slacking off.",
                "%sはサボっている。");
        // おせっかい店員：通常より遠くから主人公を追ってくる。
        put("msg.meddlesome_chase", "%s is coming after you!",
                "%sが近づいてくる！");
        // ゲームセンター店員：射線が通ればメダルを投げて遠距離攻撃する。
        put("msg.arcade_throw", "%s threw a medal! %d dmg!",
                "%sがメダルを投げた！%d ダメージ！");
        put("msg.arcade_throw_miss", "%s threw a medal, but it missed!",
                "%sがメダルを投げたが外れた！");
        // 割引シールを貼る店員：隣接時、攻撃の代わりに持ち物へシールを貼る。
        put("msg.discount_sticker", "A discount sticker hit %s! (Enhance %s -> %s)",
                "%sに割引シールを貼られた！（強化値 %s → %s）");
        // 滑る床（2026-12-08実装）：滑る床に乗ると入力した方向に滑り続ける。
        put("msg.slippery", "The floor is slippery! You slide!",
                "床が滑る！滑ってしまった！");
        // 下層動物・中層UMA／歪み人間の特殊行動（Issue #243）。
        put("msg.enemy_status_inflict", "%s inflicted %s!",
                "%sの攻撃で%sになった！");
        put("msg.complainer_shout", "%s shouted! Dopamine -%d",
                "%sが叫んだ！ ドーパミン-%d");
        put("msg.complainer_shout_confuse", "%s's shout confused you! Dopamine -%d",
                "%sの叫び声で混乱した！ ドーパミン-%d");
        put("msg.bird_retreat", "%s fluttered away!",
                "%sは距離を取った！");
        // 上層（81–90F）敵の固有スキル（Issue #387）。
        put("msg.petrify_gaze", "%s's petrifying gaze paralyzed you!",
                "%sの石化視線で麻痺した！");
        put("msg.enemy_life_drain", "%s drained %d HP!",
                "%sは吸血してHPを%d回復した！");
        put("msg.vampire_charm", "%s charmed you into confusion!",
                "%sに魅了されて混乱した！");
        put("msg.vampire_bat_shift", "%s shifted into a bat and retreated!",
                "%sは蝙蝠になって距離を取った！");
        put("msg.lightning_bolt", "%s struck you with lightning for %d dmg!",
                "%sの雷撃を受けた！（%dダメージ）");
        put("msg.lightning_bolt_paralyze", "%s's lightning paralyzed you!",
                "%sの雷撃で体が麻痺した！");
        put("msg.distorted_hero_judge", "%s judged %s as evil and struck for %d dmg!",
                "%sは%sを「悪」と断じて攻撃した！（%dダメージ）");
        put("msg.distorted_hero_judge_defeat",
                "%s judged %s as evil for %d dmg and defeated %s!",
                "%sは%sを「悪」と断じて攻撃！（%dダメージ）%sを倒した！");
        put("msg.distorted_guard_chase", "%s's eyes locked onto you!",
                "%sの無数の目がこちらを捉えた！");
        put("msg.monster_house", "Monster house! Enemies everywhere!",
                "モンスターハウスだ！敵だらけだ！");
        put("msg.inv_full_pickup", "Inventory is full! Cannot pick up %s.",
                "持ち物がいっぱい！%sは拾えない。");
        put("msg.picked_up", "Picked up %s!", "%sを拾った！");
        put("msg.used", "Used %s! Recovered %d HP!", "%sを使った！HPが %d 回復した！");
        put("msg.used_dopamine", "Used %s! Recovered %d HP and %d%% dopamine!",
                "%sを使った！HPが %d、ドーパミンが %d%% 回復した！");
        put("msg.used_dopamine_only", "Used %s! Recovered %d%% dopamine!",
                "%sを使った！ドーパミンが %d%% 回復した！");
        put("msg.dopamine_low", "Dopamine is running low... You need stimulation!",
                "ドーパミンが少なくなってきた…刺激がほしい！");
        put("msg.dopamine_low10", "Dopamine is very low...!",
                "ドーパミンがかなり少ない…！");
        put("msg.dopamine_low5", "Dopamine is about to run out...!",
                "ドーパミンがもうすぐ切れる…！");
        put("msg.dopamine_zero", "No dopamine left! Walking hurts and HP won't recover!",
                "ドーパミンが切れた！歩くとHPが減り、自然回復もしない！");
        put("msg.equipped", "Equipped %s!", "%sを装備した！");
        put("msg.unequipped", "Unequipped %s.", "%sを外した！");
        put("msg.inv_full_unequip", "Inventory is full! Cannot unequip.",
                "持ち物がいっぱいで装備を外せない！");
        // レベルアップ（手順4：2026-12-09決定の組み合わせ案）。
        // シレン・トルネコ式：最大HPの上昇分だけ回復（全回復はしない）。
        // ジングル（SE0701）を鳴らす。既に満タンの場合は回復なしの文言。
        put("msg.level_up", "Level up! Lv %d! Recovered %d HP!",
                "レベルアップ！Lv %d！HPが %d 回復した！");
        put("msg.level_up_full", "Level up! Lv %d!",
                "レベルアップ！Lv %d！");
        // 研磨剤：装備中の武器を+1強化する（1つの武器につき最大+3）。
        put("msg.polished", "Enhanced %s! Now +%d!",
                "%sを強化した！＋%dになった！");
        put("msg.no_weapon_polish", "No weapon equipped to enhance.",
                "装備中の武器がないよ。");
        put("msg.weapon_max_enhance", "%s is already fully enhanced.",
                "%sはもう最大まで強化してあるよ。");
        put("msg.inv_full_swap", "Inventory is full! Cannot swap equipment.",
                "持ち物がいっぱい！装備を交換できない。");
        put("msg.hit_by", "%s hit you for %d dmg!", "%sの攻撃！%d ダメージ！");
        put("msg.game_over", "GAME OVER...", "ゲームオーバー…");
        put("over.cause.someone", "An enemy", "敵");
        put("over.cause.enemy_attack", "Defeated by %s (%d dmg)", "%sの攻撃で倒れた（%dダメージ）");
        put("over.cause.confused_enemy_attack", "Defeated by confused %s (%d dmg)", "混乱した%sの攻撃で倒れた（%dダメージ）");
        put("over.cause.medal_throw", "Defeated by %s's medal throw (%d dmg)", "%sのメダル投げで倒れた（%dダメージ）");
        put("over.cause.lightning", "Defeated by %s's lightning (%d dmg)", "%sの雷撃で倒れた（%dダメージ）");
        put("over.cause.landmine", "Defeated by a landmine blast (%d dmg)", "地雷の爆発で倒れた（%dダメージ）");
        put("over.cause.poison", "Succumbed to poison (%d dmg)", "毒で倒れた（%dダメージ）");
        put("over.cause.dopamine_depleted", "Collapsed from 0%% dopamine (%d dmg)", "ドーパミン切れで倒れた（%dダメージ）");
        put("over.cause.unknown", "Defeated", "力尽きた");
        put("msg.dp_not_enough", "Not enough dopamine!", "ドーパミンが足りない！");
        put("msg.knocked_back", "%s was knocked back %d tiles!", "%sは %d マス飛んだ！");
        put("msg.no_enemy_ahead", "No enemy ahead!", "目の前に敵はいない。");
        put("msg.waited", "Waited.", "待機した");
        // 巨大ボスの部位（2026-12-13決定）：弱点部位はダメージ倍率、
        // 無敵部位はダメージ0。
        put("msg.part_weak", "Weak point! %s took %d dmg!",
                "弱点部位！%sに %d ダメージ！");
        put("msg.part_invincible", "It hit %s's invincible part. No damage!",
                "%sの無敵部位に当たった。ダメージなし！");
        put("msg.face_reserve",
                "Press a direction to change facing.",
                "向きを変更する方向を押してね");
        put("msg.wall_bump", "It's a wall.", "壁だ。");
        put("msg.bump_shelf", "A display shelf blocks the way.", "商品棚があって通れない。");
        put("msg.bump_machine", "An arcade machine blocks the way.", "ゲーム機があって通れない。");
        put("msg.bump_table", "A table blocks the way.", "テーブルがあって通れない。");
        put("msg.bump_counter", "A counter blocks the way.", "カウンターがあって通れない。");
        put("msg.bump_stage", "A stage blocks the way.", "ステージがあって通れない。");
        put("msg.bump_seat", "Seats block the way.", "座席があって通れない。");
        put("msg.bump_object", "Something blocks the way.", "物があって通れない。");
        put("msg.bump_cart", "A shopping cart is in the way. Attack to push it.", "ショッピングカートが止まっている。攻撃で押せる。");
        // 階段確認（2026-12-14決定、シレン方式）：乗っただけでは移動せず、
        // Aボタンで確認ダイアログを出す。全角？はフォント未収録のため半角。
        put("msg.stairs_hint",
                "An escalator. Press A to go to the next floor.",
                "エスカレーターだ。Aボタンで次の階へ進める。");
        put("msg.stairs_boss_locked",
                "The escalator is stopped! Defeat the boss first.",
                "エスカレーターは止まっている！ ボスを倒さないと進めない！");
        put("msg.boss_defeated_exit_unlocked",
                "The escalator started moving!",
                "エスカレーターが動き出した！");
        // ボス部屋の奥の扉と入口封鎖（Issue #800 / #801）。
        put("msg.boss_defeated_doors_open",
                "The entrance and the far door opened! The escalator started moving!",
                "入口と奥の扉が開いた！エスカレーターが動き出した！");
        put("msg.boss_room_door_warning",
                "The boss room is ahead. Once you enter, you can't leave until it's settled!",
                "この先はボス部屋だ。入ると決着がつくまで出られない！");
        put("msg.boss_entrance_sealed_now",
                "The entrance has been sealed! You can't leave until it's settled!",
                "入口が閉ざされた！決着がつくまで出られない！");
        put("msg.boss_entrance_sealed",
                "The entrance is sealed!",
                "入口は閉ざされている！");
        put("msg.boss_exit_door_locked",
                "The far door is shut. Defeating the boss should open it.",
                "奥の扉は閉ざされている。ボスを倒せば開くはずだ。");
        put("stairs.confirm",
                "Go to the next floor?",
                "次の階へ進みますか?");
        put("stairs.yes", "Yes", "はい");
        put("stairs.no", "No", "いいえ");
        // ショップPhase1（自販機・食券機、Issue #149）。
        put("shop.vending_title", "VENDING MACHINE", "自動販売機");
        put("shop.food_court_title", "TICKET MACHINE", "食券機");
        put("shop.sale_tag", " [SALE 20% OFF]", " ［タイムセール20%OFF］");
        put("shop.header", "Gold: %s    Bag: %d/%d", "所持金: %s    持ち物: %d/%d");
        put("shop.hint", "Up/Down: Select  [A]: Buy  [B]: Close",
                "上下：選択  [A]：買う  [B]：閉じる");
        put("shop.meal_full", "Set Meal", "定食");
        put("shop.meal_full_desc", "Full HP + DP+40", "その場で食事（HP全回復・DP+40）");
        put("shop.meal_light", "Light Snack", "軽食");
        put("shop.meal_light_desc", "HP+30 + DP+25", "その場で軽食（HP+30・DP+25）");
        put("shop.bought", "Bought %s! (-%s)", "%sを買った！（-%s）");
        put("shop.ate_full", "Ate a set meal and recovered! (-%s)", "定食を食べて回復した！（-%s）");
        put("shop.ate_light", "Ate a light snack and recovered! (-%s)", "軽食を食べて回復した！（-%s）");
        put("shop.no_gold", "Not enough gold!", "お金が足りない！");
        put("shop.inv_full", "Bag is full!", "持ち物がいっぱいで買えない！");
        put("shop.max_carry", "Cannot carry any more!", "これ以上持てない！");
        put("shop.already_full", "HP and DP are already full.", "HPもDPも満タンだ。");
        put("shop.vending_hint", "A vending machine ([A] to buy).", "自販機がある（[A]で買える）");
        put("shop.food_court_hint", "Ticket machine ([A] to buy).", "食券機がある（[A]で買える）");
        // NPC（カスタム屋・転売ヤー、Issue #151 / #198 / #200）。
        put("npc.blacksmith_name", "CUSTOM SHOP", "カスタム屋");
        put("npc.trader_name", "RESELLER", "転売ヤー");
        put("npc.blacksmith_desc", "Customize weapon/armor on the spot by attaching an item.", "武器・防具にアイテムをくっつけてその場で魔改造");
        put("npc.trader_desc", "Leave 1 item for a 3-step warashibe trade (returns in 3-5F).", "アイテムを1つあずけてわらしべ交換（3〜5階後）");
        put("npc.header", "Gold: %s    Fee: %s    Bag: %d/%d", "所持金: %s    費用: %s    持ち物: %d/%d");
        put("npc.deposit_hint", "Up/Down: Select  [A]: Leave  [B]: Close", "上下：選択  [A]：あずける  [B]：閉じる");
        put("npc.claim_title", "%s  Receive", "%s　受取");
        put("npc.claim_hint", "[A]: Receive item  [B]: Close", "[A]：受け取る  [B]：閉じる");
        put("npc.claim_deposited", "Left on %dF: %s", "%dFであずけた品：%s");
        put("npc.claim_result", "Ready to receive: %s", "受取アイテム：%s");
        put("npc.claim_history_label", "Trade history", "わらしべ交換履歴");
        put("npc.claim_action", "Receive %s", "%sを受け取る");
        put("npc.footer_deposit", "Deposit  [A]: Leave  [B]/[Select]: Close", "あずける  [A]：あずける  [B]/[Select]：閉じる");
        put("npc.footer_claim", "Receive  [A]: Receive  [B]/[Select]: Close", "受取  [A]：受け取る  [B]/[Select]：閉じる");
        put("npc.claim_inv_full_hold", "Bag is full - item is held until you make room.", "持ち物がいっぱいのため受け取れません（保持されます）");
        put("npc.claim_max_carry_hold", "Carry limit reached - item is held until you make room.", "所持上限のため受け取れません（保持されます）");
        put("npc.claim_make_room_hint", "Make space in your bag and talk again.", "持ち物を整理してから、また話しかけてください");
        put("npc.tag_ready", "READY!", "受取!");
        put("npc.tag_equipped", "[E]", "[E]");
        put("npc.tag_max", " [MAX]", " ［最大］");
        put("npc.tag_invalid", " [N/A]", " ［対象外］");
        put("npc.empty_bag", "You have no items to leave.", "あずけられる持ち物がない。");
        put("npc.no_gold", "Not enough gold for the fee!", "費用のお金が足りない！");
        put("npc.not_enhanceable", "Custom Shop only customizes weapons and armor.", "カスタム屋は武器と防具だけカスタムできる。");
        put("npc.max_enhanced", "That equipment is already at max enhancement (+5).", "その装備はもう最大強化（+5）だ。");
        put("npc.already_deposited", "Already holding an item for you.", "すでにあずけ中だ。");
        put("npc.deposited_blacksmith", "Customized %s at Custom Shop (-%s).", "カスタム屋で%sをカスタムした（-%s）。");
        put("npc.deposited_trader", "Left %s with Reseller (-%s).", "転売ヤーに%sをあずけた（-%s）。");
        put("npc.claimed_blacksmith", "Received customized %s from Custom Shop!", "カスタム屋から%sを受け取った！");
        // カスタム屋即時カスタム・効果転移（Issue #200）。
        put("custom.step_base", "Step 1/3: Pick base weapon or armor", "1/3: ベースにする武器・防具を選択");
        put("custom.step_material", "Step 2/3: Pick item to attach (consumed) for %s", "2/3: くっつけるアイテムを選択（消費）  ベース: %s");
        put("custom.step_preview", "Step 3/3: Confirm granted effects (%s + %s)", "3/3: 付与効果を選んで確定（%s + %s）");
        put("custom.tag_base", " (base)", "（ベース）");
        put("custom.tag_customized", " [Mod]", " [魔改造済]");
        put("custom.no_effects", "No effects", "効果なし");
        put("custom.preview_enhance", "Enhance: %s -> %s  Fee: %s", "強化値: %s → %s  費用: %s");
        put("custom.preview_overflow", " (overflow -> +5%/pt bonus, max +15%)", "（上限超過は+5%/点ボーナス変換）");
        put("custom.choice_hint", "Pick granted effects (max 2)  [A]: Confirm  [B]: Back", "付与効果を選択（上限2）  [A]：確定  [B]：戻る");
        put("custom.choice_single", "Confirm customization: %s", "確定: %s");
        put("custom.need_two_items", "Need a base weapon/armor and an item to attach.", "ベース装備とくっつけるアイテムの2つ以上が必要。");
        put("custom.same_item", "Cannot attach the base item to itself.", "ベース自身はくっつけるアイテムにできない。");
        put("custom.done", "Customized %s using %s (-%s): %s (%s)", "%sを%sでカスタムした（-%s）！ 強化値%s（%s）");
        put("custom.done_overflow", "Customized %s using %s (-%s): %s, combo bonus +%d%% (%s)", "%sを%sでカスタムした（-%s）！ 強化値%s・超過ボーナス+%d%%（%s）");
        put("custom.repair_hint", "  [X]: Repair to 0 (%s)", "  [X]：修理して0へ戻す（%s）");
        put("custom.repair_button", "[X] Repair (%s)", "[X] 修理（%s）");
        put("custom.repair_done", "Repaired %s (%s -> 0, -%s)!", "%sを修理した（強化値 %s → 0、-%s）！");
        put("custom.repair_not_needed", "Only degraded equipment (< 0) can be repaired.", "マイナス強化値の装備だけ修理できる。");
        put("custom.preview_combo", "Synth Effect: %s (%d%% proc)", "合成効果: %s（発動率%d%%）");
        put("custom.preview_combo_replace", "Synth [Replace] %s (%d%%)  <- %s (%d%%)  [Left/Right]", "合成効果 [置換] %s(%d%%) ← %s(%d%%) [左右切替]");
        put("custom.preview_combo_keep", "Synth [Keep] %s (%d%%)  (New: %s %d%%)  [Left/Right]", "合成効果 [維持] %s(%d%%)（新: %s %d%%）[左右切替]");
        put("custom.title_customize", "Customize", "魔改造");
        put("custom.title_repair", "Repair", "修理");
        put("custom.entry_prompt", "What would you like to do?", "どうしますか？");
        put("custom.entry_customize", "Customize", "魔改造する");
        put("custom.entry_repair", "Repair", "修理する");
        put("custom.entry_leave", "Leave", "やめる");
        put("custom.btn_decide", "Confirm", "決定");
        put("custom.btn_do_customize", "Customize", "魔改造する");
        put("custom.btn_do_repair", "Repair", "修理する");
        put("custom.repair_prompt", "Select degraded equipment to repair", "修理する装備を選んでください");
        put("custom.repair_empty", "No equipment needs repair.", "修理が必要な装備はありません");
        put("custom.repair_cost_label", "Repair Fee", "修理費用");
        put("custom.repair_restore_note", "Enhance %s -> 0", "強化値 %s → 0 に戻ります");
        put("custom.flow_1", "Base", "ベースを選択");
        put("custom.flow_2", "Attach", "くっつけるアイテムを選択");
        put("custom.flow_3", "Synth", "合成効果を選択");
        put("custom.flow_4", "Effects", "付与効果を選択");
        put("custom.step1_prompt", "Select base equipment", "ベースにする装備を選んでください");
        put("custom.step2_prompt", "Select item to attach", "くっつけるアイテムを選んでください");
        put("custom.step3_prompt", "Select a synth effect", "合成効果を選んでください");
        put("custom.step4_prompt", "Select granted effects (max 2)", "付与効果を選んでください（上限2）");
        put("custom.combo_keep_radio", "Keep current synth effect", "今の合成効果を維持");
        put("custom.combo_replace_radio", "Replace with new synth effect", "新しい合成効果に置き換える");
        put("custom.combo_new_radio", "New synth effect", "新しい合成効果");
        put("custom.combo_none_radio", "No synth effect", "合成効果なし");
        put("custom.combo_high_r_hint", "Requires R75+ material", "R75以上の素材で解放");
        put("custom.combo_rate", "Proc %d%%", "発動率 %d%%");
        put("custom.combo_keep_tag", "%s (Keep)", "%s（維持）");
        put("custom.combo_replace_tag", "%s (New)", "%s（置換）");
        put("custom.combo_new_tag", "%s", "%s");
        put("custom.effects_empty", "No granted effect candidates.", "付与効果の候補がありません");
        put("custom.effects_selected_count", "Selected %d / %d", "選択中 %d / %d");
        put("custom.effects_flow_count", "%d selected", "%dつ選択中");
        put("custom.detail_header", "Details", "詳細");
        put("custom.detail_enhance", "Enhance %s", "強化値 %s");
        put("custom.detail_effects", "Granted: %s", "付与効果: %s");
        put("custom.detail_combo", "Synth: %s", "合成効果: %s");
        put("custom.detail_none", "None", "なし");
        put("custom.badge_customized", "Mod", "魔改造済");
        put("custom.confirm_base", "Base", "ベース");
        put("custom.confirm_material", "Attach", "くっつける");
        put("custom.confirm_consumed", "%s (Consumed)", "%s（消費）");
        put("custom.confirm_enhance", "Enhance", "強化値");
        put("custom.confirm_enhance_keep", "%s (Unchanged)", "%s（維持）");
        put("custom.confirm_combo", "Synth", "合成効果");
        put("custom.confirm_effect1", "Effect 1", "付与効果1");
        put("custom.confirm_effect2", "Effect 2", "付与効果2");
        put("custom.confirm_fee", "Fee", "費用");
        put("custom.confirm_gold", "Gold: %s", "所持金: %s");
        put("custom.sale_inline", "Time Sale -20%%", "タイムセール -20%%");
        put("custom.regular_price_label", "List", "定価");
        put("custom.footer_entry", "Entry  [A]: Select  [B]/[Select]: Close", "入口  [A]：決定  [B]/[Select]：閉じる");
        put("custom.footer_repair", "Repair  [A]: Repair  [B]: Back  [Select]: Exit", "修理  [A]：修理  [B]：戻る  [Select]：終了");
        put("custom.footer_step1", "Customize 1/4  [A]: Select  [B]: Back  [Select]: Exit", "魔改造 1/4  [A]：決定  [B]：戻る  [Select]：終了");
        put("custom.footer_step2", "Customize 2/4  [A]: Select  [B]: Back  [Select]: Exit", "魔改造 2/4  [A]：決定  [B]：戻る  [Select]：終了");
        put("custom.footer_step3", "Customize 3/4  [A]: Confirm  [B]: Back  [Select]: Exit", "魔改造 3/4  [A]：決定  [B]：戻る  [Select]：終了");
        put("custom.footer_step4", "Customize 4/4  [A]: Check/Confirm  [B]: Back  [Select]: Exit", "魔改造 4/4  [A]：チェック/決定  [B]：戻る  [Select]：終了");
        put("custom.footer_confirm", "Confirm  [A]: Confirm  [B]: Back  [Select]: Exit", "確認  [A]：確定  [B]：戻る  [Select]：終了");
        // 効果段階（松竹梅＋連続攻撃用 特上・運・乱、Issue #521 / #522）
        put("effect.tier.ume", "Ume", "梅");
        put("effect.tier.take", "Take", "竹");
        put("effect.tier.matsu", "Matsu", "松");
        put("effect.tier.tokujou", "Supreme", "特上");
        put("effect.tier.un", "Luck", "運");
        put("effect.tier.ran", "Chaos", "乱");
        put("effect.with_tier", "%s (%s)", "%s（%s）");
        // 魔改造の組み合わせ効果 14セル（Issue #201 / #521 武器効果名称整理）
        put("combo.weapon_follow_up", "Multi-Strike", "連続攻撃");
        put("combo.weapon_guard_break", "Guard Break", "ガードブレイク");
        put("combo.weapon_vampirism", "HP Drain", "HP吸収");
        put("combo.weapon_elation", "DP Recovery", "DP回復");
        put("combo.weapon_shockwave", "Fixed Damage", "固定ダメージ");
        put("combo.weapon_paralyze", "Paralyze", "麻痺");
        put("combo.weapon_gold_drop", "Steal", "スリ");
        put("combo.armor_counter", "Counter", "カウンター");
        put("combo.armor_iron_wall", "Iron Wall", "鉄壁");
        put("combo.armor_auto_regen", "Auto Regen", "自動再生");
        put("combo.armor_adrenaline", "Adrenaline", "興奮防御");
        put("combo.armor_thorns", "Thorns", "トゲ反射");
        put("combo.armor_emergency_dodge", "Emergency Dodge", "緊急回避");
        put("combo.armor_anti_theft", "Anti-Theft", "盗難防止");
        put("combo.weapon_follow_up.desc", "Chance to strike multiple times", "確率で攻撃回数が増える");
        put("combo.weapon_follow_up.desc_fmt", "Multi-strike odds: %s", "確率で攻撃回数が増える（%s）");
        put("combo.weapon_follow_up.odds_ume", "2x 10%", "2回10%");
        put("combo.weapon_follow_up.odds_take", "2x 20%", "2回20%");
        put("combo.weapon_follow_up.odds_matsu", "2x 10%, 3x 10%", "2回10%・3回10%");
        put("combo.weapon_follow_up.odds_tokujou", "2x 20%, 3x 10%", "2回20%・3回10%");
        put("combo.weapon_follow_up.odds_un", "4x 4%, 5x 1%", "4回4%・5回1%");
        put("combo.weapon_follow_up.odds_ran", "2x 4%, 3x 3%, 4x 2%, 5x 1%", "2回4%・3回3%・4回2%・5回1%");
        put("combo.weapon_guard_break.desc", "Deals bonus armor-piercing damage on hit", "命中時に敵の防御を貫通する追加ダメージ");
        put("combo.weapon_vampirism.desc", "Heals 20%% of damage dealt (max 5 HP)", "与ダメージの20%%（最大5）HP回復");
        put("combo.weapon_elation.desc", "Restores +8 Dopamine on hit", "命中時にドーパミン+8回復");
        put("combo.weapon_shockwave.desc", "Deals 3-5 bonus fixed damage on hit", "命中時に固定3〜5の追加ダメージ");
        put("combo.weapon_paralyze.desc", "Paralyzes enemy for 1 turn on hit", "命中時に敵を1ターン行動不能にする");
        put("combo.weapon_gold_drop.desc", "Steals 10-30 gold on hit (max 2/enemy)", "命中時に10〜30円を盗む（1体2回まで）");
        put("combo.armor_counter.desc", "Counters for 125%% damage when hit", "被弾時に125%%威力で反撃する");
        put("combo.armor_iron_wall.desc", "Reduces incoming damage by 30%%", "被弾時のダメージを30%%軽減する");
        put("combo.armor_auto_regen.desc", "Restores 3 HP when hit", "被弾時にHPを3回復する");
        put("combo.armor_adrenaline.desc", "Restores +6 Dopamine when hit", "被弾時にドーパミン+6回復");
        put("combo.armor_thorns.desc", "Reflects 25%% of incoming damage", "被弾ダメージの25%%を反射する");
        put("combo.armor_emergency_dodge.desc", "Evades or halves incoming damage", "被弾ダメージを回避・半減する");
        put("combo.armor_anti_theft.desc", "Prevents item theft by thieves", "スリ・万引きの盗みを防ぐ");
        put("combo.armor_counter.desc_fmt", "Counters for %d%% damage when hit", "被弾時に%d%%威力で反撃する");
        put("combo.armor_iron_wall.desc_fmt", "Reduces incoming damage by %d%%", "被弾時のダメージを%d%%軽減する");
        put("combo.armor_auto_regen.desc_fmt", "Restores %d HP when hit", "被弾時にHPを%d回復する");
        put("combo.armor_adrenaline.desc_fmt", "Restores +%d Dopamine when hit", "被弾時にドーパミン+%d回復");
        put("combo.armor_thorns.desc_fmt", "Reflects %d%% of incoming damage", "被弾ダメージの%d%%を反射する");
        // 組み合わせ効果の発動メッセージ（Issue #201 / #521）
        put("msg.combo_follow_up", "Multi-Strike! %s took +%d extra damage!", "連続攻撃！ %sに+%dの追撃ダメージ！");
        put("msg.combo_guard_break", "Guard Break! +%d armor-piercing damage!", "ガードブレイク！ 防御を貫いて+%dダメージ！");
        put("msg.combo_vampirism", "HP Drain! Restored %d HP!", "HP吸収！ HPが%d回復した！");
        put("msg.combo_elation", "DP Recovery! Restored %d DP!", "DP回復！ ドーパミンが%d回復した！");
        put("msg.combo_shockwave", "Fixed Damage! %s took +%d damage!", "固定ダメージ！ %sに+%dの追加ダメージ！");
        put("msg.combo_paralyze", "Paralyze! %s is stunned!", "麻痺！ %sはしびれて動けない！");
        put("msg.combo_gold_drop", "Steal! Took %s!", "スリ！ %sを抜き取った！");
        put("msg.combo_counter", "Counter! %s took %d damage!", "カウンター！ %sに%dの反撃ダメージ！");
        put("msg.combo_iron_wall", "Iron Wall reduced the damage!", "鉄壁がダメージを軽減した！");
        put("msg.combo_auto_regen", "Auto Regen! Restored %d HP!", "自動再生！ HPが%d回復した！");
        put("msg.combo_adrenaline", "Adrenaline! Restored %d DP!", "興奮防御！ ドーパミンが%d回復した！");
        put("msg.combo_thorns", "Thorns! %s took %d reflected damage!", "トゲ反射！ %sに%dダメージを跳ね返した！");
        put("msg.combo_emergency_dodge", "Emergency Dodge halved the damage!", "緊急回避でダメージを半減した！");
        put("msg.combo_anti_theft", "Anti-Theft blocked %s!", "盗難防止が%sの妨害を防いだ！");
        put("npc.claimed_trader", "Received %s from Reseller! (%s)", "転売ヤーから%sを受け取った！（%s）");
        put("npc.claim_inv_full", "Bag is full! Make room and talk again.", "持ち物がいっぱい！整理してまた話しかけて。");
        put("npc.claim_max_carry", "Carry limit reached! Make room and talk again.", "所持上限だ！整理してまた話しかけて。");
        put("npc.dialog.custom_entry", "What can I do for you?", "何か用かい？");
        put("npc.dialog.custom_repair", "Which gear needs fixing?", "どれを修理する？");
        put("npc.dialog.custom_base", "Which gear to customize?", "どれをカスタムする？");
        put("npc.dialog.custom_material", "Which item will you attach?", "くっつけるアイテムはどれにする？");
        put("npc.dialog.custom_combo", "Pick a synth effect.", "合成効果を選んでくれ");
        put("npc.dialog.custom_effects", "Pick granted effects.", "付与効果を選んでくれ");
        put("npc.dialog.custom_preview", "Looks good?", "これでいい？");
        put("npc.dialog.custom_done", "Nice finish.", "いい仕上がりだ");
        put("npc.dialog.custom_done_good", "Turned out great this time!", "今回は上出来だ");
        put("npc.dialog.custom_done_great", "A masterwork finish!", "とびきりの出来だ！");
        put("npc.dialog.custom_done_miracle", "A legendary finish!!", "神業の逸品だ！！");
        put("npc.dialog.custom_repair_done", "Good as new.", "これで元通りだ");
        put("npc.dialog.trader_deposit", "What are you leaving?", "どれをあずける？");
        put("npc.dialog.trader_deposit_done", "Catch you later.", "また後で会おうぜ");
        put("npc.dialog.trader_claim", "Got your trade. Take it.", "交換してきた。受け取ってくれ");
        put("npc.dialog.trader_claim_done", "Thanks for the trade.", "まいどあり");
        put("npc.dialog.reception_entry", "Welcome. How can I help you?", "いらっしゃいませ。ご用件をどうぞ");
        put("npc.dialog.reception_info", "Here is the latest floor info.", "フロアのご案内をどうぞ");
        put("npc.dialog.reception_broadcast_done", "I've sent out the PA broadcast.", "館内放送を流しました");
        put("npc.dialog.reception_close", "Feel free to ask anytime.", "またお気軽にお声がけください");
        put("npc.receptionist_name", "RECEPTIONIST", "受付嬢");
        put("msg.info_desk", "Receptionist: An escalator is %s, about %d tiles away.",
                "受付嬢：エスカレーターは%sの方、約%dマス先にあります。");
        put("msg.info_desk_boss_exit_door",
                "Receptionist: The escalator is beyond the far door of the boss room, %s, about %d tiles away.",
                "受付嬢：エスカレーターはボス部屋の奥の扉の先、%sの方、約%dマス先にあります。");
        put("msg.info_desk_items", "Receptionist: There are %d items left on this floor.",
                "受付嬢：このフロアにはアイテムが残り%d個あります。");
        put("msg.info_desk_items_none", "Receptionist: Looks like you've picked up all items on this floor.",
                "受付嬢：このフロアのアイテムはすべて拾われたようです。");
        put("msg.info_desk_enemies", "Receptionist: There are %d enemies left on this floor.",
                "受付嬢：このフロアには敵が残り%d体います。");
        put("msg.info_desk_enemies_none", "Receptionist: Looks like there are no enemies left on this floor.",
                "受付嬢：このフロアに敵はもういないようです。");
        put("msg.info_desk_npcs_both", "Receptionist: Both the Reseller and Custom Shop are on this floor.",
                "受付嬢：このフロアには転売ヤーもカスタム屋も来ています。");
        put("msg.info_desk_npcs_trader", "Receptionist: The Reseller is on this floor.",
                "受付嬢：このフロアには転売ヤーが来ています。");
        put("msg.info_desk_npcs_custom", "Receptionist: The Custom Shop is on this floor.",
                "受付嬢：このフロアにはカスタム屋が来ています。");
        put("msg.info_desk_npcs_none", "Receptionist: Neither the Reseller nor Custom Shop is on this floor.",
                "受付嬢：このフロアに転売ヤーもカスタム屋もいないようです。");
        put("info_desk.menu_title", "INFO DESK", "案内所");
        put("info_desk.menu_info", "Ask floor info", "フロアの様子を聞く");
        put("info_desk.menu_broadcast", "PA broadcast", "館内放送を流す");
        put("info_desk.menu_broadcast_used", "PA broadcast (done)", "館内放送（済）");
        put("info_desk.menu_cancel", "Close", "やめる");
        put("msg.info_desk_broadcast", "Receptionist: PA broadcast sent! %d enemies are heading this way!",
                "受付嬢：館内放送を流しました！%d体の敵が案内所へ向かってきます！");
        put("msg.info_desk_broadcast_none", "Receptionist: PA broadcast sent, but no enemies responded nearby.",
                "受付嬢：館内放送を流しましたが、近くに反応する敵はいないようです。");
        put("msg.info_desk_broadcast_used", "Receptionist: The PA broadcast on this floor has already been used.",
                "受付嬢：このフロアの館内放送はすでに終了しています。");
        put("msg.toilet", "A toilet. Nothing special happens here.",
                "トイレだ。特に何も起きない。");
        put("dir.n", "north", "北");
        put("dir.ne", "northeast", "北東");
        put("dir.e", "east", "東");
        put("dir.se", "southeast", "南東");
        put("dir.s", "south", "南");
        put("dir.sw", "southwest", "南西");
        put("dir.w", "west", "西");
        put("dir.nw", "northwest", "北西");
        put("msg.no_weapon", "No weapon to switch to.", "切り替える武器がない。");
        put("msg.no_staff", "No staff yet.", "杖はまだない。");
        put("msg.no_arrow", "No darts.", "ダーツがない。");
        // ダーツ（2026-12-09実装）：壁に当たったとき・何にも当たらず飛んでいったとき。
        put("msg.dart_wall", "The dart hit the wall.", "ダーツは壁に当たった。");
        put("msg.dart_miss", "The dart flew off.", "ダーツは届かなかった。");
        // 投擲系・転がる系とショッピングカート（2026-12-15決定）。
        put("msg.roll_spin", "The %s spun off in another direction!",
                "%sは回転床で曲がってしまった！");
        put("msg.cart_push", "You pushed the shopping cart!",
                "ショッピングカートを押した！");
        put("msg.cart_blocked",
                "The shopping cart will not budge. Push again or attack to smash it.",
                "ショッピングカートは動かない。もう一度押すか攻撃でこわせる。");
        put("msg.cart_destroy", "You smashed the shopping cart!",
                "ショッピングカートをぶちこわした！");
        put("msg.inv_max_carry", "You cannot carry more %s.",
                "%sはこれ以上持てない。");
        put("msg.no_consumable", "No consumable item.", "使うアイテムがない。");
        // クイックアクションUI（L1集約：十字=アイテム、X/Y=DPスキル。Issue #261 / #314 / #330）
        put("quick.title", "L1 QUICK ACTION", "L1 クイックアクション");
        put("quick.mode.unselected", "STANDBY", "未選択");
        put("quick.mode.item", "ITEM", "アイテム");
        put("quick.mode.dp", "SKILL", "スキル");
        put("quick.dp.section", "SKILL", "スキル");
        put("quick.area.item", "ITEM", "アイテム");
        put("quick.area.skill", "SKILL", "スキル");
        put("quick.slot.ranged", "Throw", "投擲");
        put("quick.unselected.title", "D-pad / X・Y to select", "方向キー / X・Y で選択");
        put("quick.unselected.desc", "D-pad for items, X・Y for skills.", "方向キーでアイテム、X・Yでスキルを選ぶ。");
        put("quick.unselected.cancel", "Release L1 to cancel", "L1を離すとキャンセル");
        put("quick.confirm", "OK", "決定");
        put("quick.qty", "Owned x%d", "所持 ×%d");
        put("quick.unselected.meta", "D-pad: Item  /  X, Y: Skill", "十字キー：アイテム ／ X・Y：スキル");
        put("quick.unselected.action", "[A] Select first to activate", "[A] 選択してから発動");
        put("quick.action.weapon", "[A] Attack once without equipping", "[A] 装備せずその場で1回攻撃");
        put("quick.action.ranged", "[A] Fire ahead", "[A] 向いている方向へ撃つ");
        put("quick.action.consumable", "[A] Use now", "[A] その場で使用する");
        put("quick.action.dp", "[A] Activate skill", "[A] スキルを発動する");
        put("quick.action.disabled", "[A] Cannot use right now", "[A] 現在は使用不可");
        put("quick.cat.weapon", "Weapon", "武器");
        put("quick.cat.ranged", "Ranged", "遠距離");
        put("quick.cat.consumable", "Consumable", "消耗品");
        put("quick.cat.gadget", "Gadget", "ガジェット");
        put("quick.cat.armor", "Armor", "防具");
        put("quick.cat.other", "Other", "その他");
        // Xメニュー「スキル」タブ（Issue #330）
        put("skills.title", "SKILLS", "スキル");
        put("skills.current_dp", "Current DP: %d%%", "現在DP：%d%%");
        put("skills.hint", "Up/Down: Select  [A]: Use  [L1]/[R1]: Tabs  [B]/[X]: Close",
                "上下：選択  [A]：発動  [L1]/[R1]：タブ切替  [B]/[X]：閉じる");
        put("skills.need_dp", "Not enough DP", "DP不足");
        put("skills.no_target", "No target in range", "対象なし");
        put("quick.dp.hit_and_away", "Hit-and-Away", "ヒットアンドアウェイ");
        put("quick.dp.tackle", "Tackle", "体当たり");
        put("quick.dp.empty", "---", "---");
        put("quick.empty", "No item", "対象なし");
        put("quick.usable", "Ready", "使用可");
        put("quick.disabled", "Unavailable", "使用不可");
        put("quick.dp.cost", "DP %d%%", "消費 DP %d%%");
        put("quick.dp.hit_and_away_desc", "Attack enemy 2 tiles ahead (no move)", "2マス先の敵を攻撃（移動なし）");
        put("quick.dp.tackle_desc", "Attack + knock enemy back 2 tiles", "隣接の敵を攻撃して吹き飛ばす");
        put("quick.dp.empty_desc", "Future DP action slot", "将来の拡張スロット");
        put("quick.item.weapon_meta", "ATK +%d / Range 1 (1-shot, keep equip)", "攻撃+%d ／ 射程1（装備せず1回攻撃）");
        put("quick.item.weapon_range_note", "Range 1 (1-shot, keep equip)", "射程1（装備せず1回攻撃）");
        put("quick.item.ranged_meta", "Qty %d / Range %d", "残数 %d ／ 射程 %dマス");
        put("quick.item.ranged_qty", "Qty %d", "残数 %d");
        put("quick.item.other_meta", "Qty %d / Self", "残数 %d ／ 自分に使用");
        put("quick.hint", "D-pad Item ・ X/Y Skill ・ A Use ・ Release Cancel",
                "十字 アイテム ・ X/Y スキル ・ A 使う ・ L1離す キャンセル");
        put("msg.no_recent", "No recently used items.", "最近使ったアイテムがない。");
        put("msg.no_recent_item", "That item is no longer carried.",
                "そのアイテムはもう持っていない。");

        put("inv.title", "ITEMS  (%d/%d)", "持ち物  （%d/%d）");
        put("inv.hint1", "D-pad: Select  [A]: Use  [B]: Close",
                "十字キー：選択  [A]：使う  [B]：閉じる");
        put("inv.hint2", "", "");
        put("inv.empty", "(empty)", "（からっぽ）");
        put("inv.sort_hint",
                "[A]: Use  [B]/[X]: Close",
                "[A]：使う  [B]/[X]：閉じる");
        // 強さの内訳サブ枠（Issue #511 / #519）
        put("inv.status_badge", "[R1] Stats", "[R1] 強さ内訳");
        put("status.title", "STATS BREAKDOWN", "強さの内訳");
        put("status.atk_header", "ATK: %s", "攻撃: %s");
        put("status.def_header", "DEF: %s", "防御: %s");
        put("status.atk_base_line",
                "Base %d / Lv +%d / Wpn +%d%s",
                "基礎 %d ／ Lv +%d ／ 武器 +%d%s");
        put("status.def_base_line",
                "Base %d / Lv +%d / Arm +%d%s",
                "基礎 %d ／ Lv +%d ／ 防具 +%d%s");
        put("status.subtotal_dp_atk",
                "Subtotal %s -> DP +%d%% = %s",
                "小計 %s → DP +%d%% = %s");
        put("status.subtotal_dp_def",
                "Subtotal %d -> DP -%d%% = %s",
                "小計 %d → DP -%d%% = %s");
        put("status.subtotal_only",
                "Subtotal %s -> %s (DP 0%%)",
                "小計 %s → %s（DP補正 0%%）");
        put("status.attack_up_line",
                "Attack Up +%d%% -> %s",
                "攻撃力アップ +%d%% → %s");
        put("status.double_attack",
                "Double Attack (62.5%x2, 2 rolls) = %s / hit",
                "2回攻撃（1打62.5%×2・効果抽選2回） = %s / 打");
        put("status.debug_override",
                "(Debug override active)",
                "（デバッグ上書き中）");
        put("status.conditional_title",
                "Conditional Effects (separate)",
                "条件付き効果（計算外）");
        put("status.conditional_none", "None", "なし");
        put("status.conditional_hint",
                "Triggered per hit or action, not in base value.",
                "命中時・行動時に発動（常時値には含まれません）");
        put("status.close_hint",
                "[A]/[B]/[R1]/[R2]: Back to Items",
                "[A]/[B]/[R1]/[R2]：持ち物に戻る");
        put("inv.heal", "Heal +%d", "回復 +%d");
        put("inv.dopamine", " Dopamine +%d%%", " ドーパミン +%d%%");
        put("inv.dopamine_only", "Dopamine +%d%%", "ドーパミン +%d%%");
        put("inv.atk", "ATK +%d", "攻撃 +%d");
        put("inv.def", "DEF +%d", "防御 +%d");
        // ダーツ：投げると向いている方向へ直線に10マス飛ぶ（2026-12-09実装）。
        put("inv.arrow", "Throw, range %d", "投げる（射程%dマス）");
        // 研磨剤：装備中の武器を+1強化する。
        put("inv.polish", "Enhance weapon +1", "武器を強化 +1");
        // 割引シール付きの目印（持ち物画面の項目行・装備行に付ける）。
        put("inv.sticker", " [SALE]", "（割引）");
        // 状態異常アイテム（2026-12-13決定）の持ち物説明。
        put("inv.status_throw", "Throw: %s %d turns", "投げる：%s %dターン");
        put("inv.status_self", "Use: %s %d turns", "使う：%s %dターン");
        // 持ち物詳細のカテゴリ表示（Issue #333：レアリティ名・R数値のプレイヤー表示を廃止し、クイックアクションと分類を統一）。
        put("inv.category", "[%s]", "［%s］");
        put("inv.effects_header", "Effects", "効果");
        put("inv.effects_none", "None", "なし");
        put("inv.effect_slayer_detail", "Slayer: 1.5x vs %s", "敵種特効：%sに1.5倍");
        put("inv.effect_detail_pair", "%s: %s", "%s：%s");
        put("inv.percent", "Throw: %d%% of max HP", "投げる：最大HPの%d%%ダメージ");
        put("inv.fixed", "Throw: fixed %d dmg", "投げる：固定%dダメージ");
        put("inv.special", " +%d%% proc +%d", " 発動%d%% 追加固定%d");
        put("msg.special_proc", "Extra %d dmg!", "追加で %d ダメージ！");
        // 状態異常（2026-12-13決定）のメッセージ。
        put("msg.status_applied", "%s is now %s!", "%sは%sになった！");
        put("msg.status_applied_player", "You are now %s!", "%sになった！");
        put("msg.status_expired", "%s wore off.", "%sが切れた。");
        put("msg.status_expired_enemy", "%s is no longer %s.", "%sの%sが切れた。");
        put("msg.status_woke", "%s woke up!", "%sは目を覚ました！");
        put("msg.status_woke_player", "You woke up!", "目を覚ました！");
        put("msg.status_poison", "%s takes %d poison dmg!", "%sは毒で %d ダメージ！");
        put("msg.status_poison_player", "Poison! %d dmg!", "毒で %d ダメージ！");
        put("msg.status_cannot_act", "You can't move!", "動けない！");
        put("msg.status_confused", "You're confused!", "混乱している！");
        put("msg.throw_miss", "The %s flew off.", "%sは届かなかった。");
        put("msg.throw_wall", "The %s hit the wall.", "%sは壁に当たった。");
        put("msg.throw_cart", "The %s hit the shopping cart.", "%sはショッピングカートに当たった。");
        put("msg.throw_boss_room_boundary", "The %s stopped at the boss room entrance.",
                "%sはボス部屋の入口で止まった。");
        put("msg.hit_and_away_boss_room_boundary", "Can't reach inside the boss room from outside.",
                "ボス部屋の外からは届かない。");
        // 床ギミックとボス部屋（2026-12-13決定）のメッセージ。
        put("msg.boss_room_enter", "The boss room! %s is waiting inside!",
                "ボス部屋だ！%sが待ち構えている！");
        put("msg.gimmick_adhesive", "An adhesive floor! You're stuck!",
                "吸着床だ！ハマってしまった！");
        put("msg.gimmick_adhesive_enemy", "%s got stuck on the adhesive floor!",
                "%sは吸着床にハマった！");
        put("msg.gimmick_stuck", "You can't break free!",
                "抜けられない！");
        put("msg.gimmick_stuck_enemy", "%s can't break free!",
                "%sは抜けられない！");
        put("msg.gimmick_escaped", "You broke free!",
                "抜け出した！");
        put("msg.gimmick_escaped_enemy", "%s broke free!",
                "%sは抜け出した！");
        put("msg.gimmick_mine", "A mine exploded! %d dmg!",
                "地雷が爆発した！%d ダメージ！");
        put("msg.gimmick_mine_enemy", "A mine exploded! %s took %d dmg!",
                "地雷が爆発した！%sに %d ダメージ！");
        put("msg.gimmick_spin", "A spin floor! Your facing spun around!",
                "回転床だ！向きが回ってしまった！");
        put("msg.gimmick_heal", "A healing floor. HP recovers while you stand here.",
                "回復床だ。乗っている間HPが回復する。");
        put("msg.gimmick_dp", "A DP floor. Dopamine recovers while you stand here.",
                "DP床だ。乗っている間ドーパミンが回復する。");
        put("msg.gimmick_pitfall", "A pitfall! You fell to %dF!",
                "落とし穴だ！%d階に落ちてしまった！");
        put("msg.gimmick_pitfall_enemy", "%s fell into a pitfall!",
                "%sは落とし穴に落ちた！");
        put("msg.gimmick_launch", "A launch pad! You were launched to %dF!",
                "跳ね上げ床だ！%d階に跳ね上げられた！");
        put("msg.gimmick_launch_boss_locked",
                "The launch pad won't activate while the boss is still alive!",
                "ボスを倒すまで跳ね上げ床は作動しない！");
        put("msg.gimmick_launch_enemy", "%s was launched away!",
                "%sは跳ね上げられて消えた！");
        put("msg.gimmick_warp", "A warp floor! You warped!",
                "ワープ床だ！ワープした！");
        put("msg.gimmick_warp_enemy", "%s warped!",
                "%sはワープした！");
        put("msg.gimmick_warp_blocked", "The warp destination is blocked!",
                "ワープ先がふさがっている！");
        // スイッチ床（2026-12-14決定）のメッセージ。
        put("msg.gimmick_switch", "You stepped on a switch floor!",
                "スイッチ床を踏んだ！");
        put("msg.gimmick_switch_item", "An item appeared!",
                "アイテムが現れた！");
        put("msg.gimmick_switch_monster_house",
                "This room became a monster house!",
                "この部屋がモンスターハウスになった！");
        put("msg.gimmick_switch_heal", "HP recovered!",
                "HPが回復した！");
        put("msg.gimmick_switch_dp", "Dopamine recovered!",
                "ドーパミンが回復した！");

        put("over.title", "GAME OVER", "ゲームオーバー");
        put("over.reached", "You reached %dF  /  TURN %d", "%d階まで到達  /  ターン %d");
        put("over.retry", "PRESS ENTER TO RETRY", "エンターキーでもう一度");
        put("over.stat_floor", "FLOOR", "到達フロア");
        put("over.stat_turn", "TURNS", "ターン");
        put("over.stat_defeats", "DEFEATED", "討伐数");
        put("over.stat_gold", "MONEY", "所持金");
        put("over.gained_header", "GAINED THIS CHALLENGE", "今回の挑戦で得たもの");
        put("over.gained_titles", "New Titles", "新たに得た称号");
        put("over.gained_items", "First-Time Items", "初めて入手した装備・アイテム");
        put("over.gained_bosses", "First Boss Defeats", "初めて討伐したボス");
        put("over.gained_more", "+%d more", "ほか%d件");
        put("over.to_title", "Press any button to return to Title", "ボタンでタイトルへ");

        put("announce.event_sale",
                "Time Sale on %dF! Extra items and excited crowds!",
                "ピンポンパンポーン！%d階タイムセール中！商品も客も増量！");
        put("announce.event_blackout",
                "Blackout on %dF! Use your phone light to find your way!",
                "停電発生！%d階が真っ暗だ！ライトの明かりを頼りに進もう！");

        // ストーリー表示（Issue #238：確定稿＋戦闘前掛け合い＋撃破後）
        // 送り表示は文字ヒントではなく右下の「▼」三角（形状描画）のためヒント文字列は持たない

        // 話者名
        put("story.speaker.hero", "Nami Kido", "城戸 波深");
        put("story.speaker.part_timer", "Part-Timer Tanaka", "バイト田中");
        put("story.speaker.shift_leader", "Shift Leader", "バイトリーダー");
        put("story.speaker.employee", "Elite Employee", "エリート社員");
        put("story.speaker.assistant_manager", "Assistant Manager", "副店長");
        put("story.speaker.manager", "Manager", "店長");
        put("story.speaker.mad_part_timer", "Mad Part-Timer Tanaka", "狂ったバイト田中");
        put("story.speaker.mad_shift_leader", "Mad Shift Leader", "狂ったバイトリーダー");
        put("story.speaker.mad_employee", "Mad Elite Employee", "狂ったエリート社員");
        put("story.speaker.mad_assistant_manager", "Mad Assistant Manager", "狂った副店長");
        put("story.speaker.mad_manager", "Mad Manager", "狂った店長");
        put("story.speaker.angel", "Angel", "天使");
        put("story.speaker.archangel", "Archangel", "大天使");

        // 導入
        put("story.intro.title", "INTO THE DOPAMINE MALL",
                "ドーパミン・モールへ");
        put("story.intro.line1",
                "Bored... Oh, a huge mall. Might as well look around.",
                "暇だ。。。でかいモールがあったな。適当に回ってみよう");

        // 10F バイト田中
        put("story.pre_boss_part_timer.title", "10F BOSS: PART-TIMER TANAKA",
                "10F ボス：バイト田中");
        put("story.pre_boss_part_timer.line1",
                "Hey, quit rampaging!",
                "おい、お前たち暴れるな！");
        put("story.pre_boss_part_timer.line2",
                "Huh? I'm not rampaging.",
                "は？別に暴れてないし");
        put("story.boss_part_timer.title", "PART-TIMER TANAKA DEFEATED",
                "バイト田中 撃破");
        put("story.boss_part_timer.line1",
                "Beating him up was kind of fun.",
                "ぶちのめしたら、ちょっと楽しくなってきた");

        // 20F バイトリーダー
        put("story.pre_boss_shift_leader.title", "20F BOSS: SHIFT LEADER",
                "20F ボス：バイトリーダー");
        put("story.pre_boss_shift_leader.line1",
                "You're the rampaging customer?",
                "お前か、暴れてる客ってのは？");
        put("story.pre_boss_shift_leader.line2",
                "I'm not rampaging. That guy came at me on his own.",
                "暴れてないって。あいつが勝手に止めに来ただけ");
        put("story.boss_shift_leader.title", "SHIFT LEADER DEFEATED",
                "バイトリーダー 撃破");
        put("story.boss_shift_leader.line1",
                "I told you, I'm not rampaging... Ahh, this is fun.",
                "だから、暴れてないって。。。あぁ、楽しい");

        // 30F エリート社員
        put("story.pre_boss_employee.title", "30F BOSS: ELITE EMPLOYEE",
                "30F ボス：エリート社員");
        put("story.pre_boss_employee.line1",
                "Are you the one inciting this commotion? Cease this foolishness at once.",
                "君がこの騒ぎを扇動しているのか？直ちに馬鹿げたことをやめたまえ");
        put("story.pre_boss_employee.line2",
                "(These people have it completely wrong...)",
                "（こいつら、完全に勘違いしている。。。）");
        put("story.boss_employee.title", "ELITE EMPLOYEE DEFEATED",
                "エリート社員 撃破");
        put("story.boss_employee.line1",
                "Yeehawww, that felt good.",
                "ひゃっはーーー、気持ちいい");

        // 40F 副店長
        put("story.pre_boss_assistant_manager.title", "40F BOSS: ASSISTANT MANAGER",
                "40F ボス：副店長");
        put("story.pre_boss_assistant_manager.line1",
                "The safe is open. A man is stuffing money into a bag.",
                "金庫が開いている。男が金をバッグに詰めている。");
        put("story.pre_boss_assistant_manager.line2",
                "A thief?",
                "泥棒か？");
        put("story.pre_boss_assistant_manager.line3",
                "Damn it, who are you?",
                "くそっ、なんだお前は？");
        put("story.boss_assistant_manager.title", "ASSISTANT MANAGER DEFEATED",
                "副店長 撃破");
        put("story.boss_assistant_manager.line1",
                "Some assistant manager...",
                "副店長のくせに。。。");

        // 50F 店長
        put("story.pre_boss_manager.title", "50F BOSS: MANAGER",
                "50F ボス：店長");
        put("story.pre_boss_manager.line1",
                "No one goes past here. Go home.",
                "ここから先は通せない。帰ってくれ");
        put("story.pre_boss_manager.line2",
                "Why? What's back there? Hey, tell me.",
                "なんで？奥に、なにがあるの？ねぇ？");
        put("story.boss_manager.title", "MANAGER DEFEATED",
                "店長 撃破");
        put("story.boss_manager.line1",
                "Turn back. You might still be able to escape...",
                "引き返してくれ、まだ逃げられるかもしれない。。。");
        put("story.boss_manager.line2",
                "Huh? What's that mean? Whatever, let's go.",
                "は？どういう意味？まぁ、いいや、レッツゴー");

        // 60F 狂ったバイト田中
        put("story.pre_boss_mad_part_timer.title", "60F BOSS: MAD PART-TIMER TANAKA",
                "60F ボス：狂ったバイト田中");
        put("story.pre_boss_mad_part_timer.line1",
                "Welcome. Welcome. ...Customers who rampage in the store will be asked to leave.",
                "いらっしゃいませ。いらっしゃいませ。……店内で暴れるお客様は、退店していただきます");
        put("story.pre_boss_mad_part_timer.line2",
                "Scary? His eyes aren't smiling.",
                "こわ？目が笑ってないじゃん");
        put("story.boss_mad_part_timer.title", "MAD PART-TIMER TANAKA DEFEATED",
                "狂ったバイト田中 撃破");
        put("story.boss_mad_part_timer.line1",
                "That part-timer I beat up before? He's politer than last time, but something's off.",
                "前にぶちのめしたバイトか？この前より丁寧だけど、なんだか様子がおかしいな");

        // 65F 狂ったバイトリーダー
        put("story.pre_boss_mad_shift_leader.title", "65F BOSS: MAD SHIFT LEADER",
                "65F ボス：狂ったバイトリーダー");
        put("story.pre_boss_mad_shift_leader.line1",
                "You're the one who got Tanaka. ...A leader avenges his own.",
                "田中をやったのはお前か。……部下の仇は、リーダーが取る");
        put("story.pre_boss_mad_shift_leader.line2",
                "Tanaka? Who?",
                "田中？誰？");
        put("story.boss_mad_shift_leader.title", "MAD SHIFT LEADER DEFEATED",
                "狂ったバイトリーダー 撃破");
        put("story.boss_mad_shift_leader.line1",
                "Something's definitely wrong here. It's like another world. Now we're getting somewhere!",
                "やっぱりおかしい。異世界みたいじゃん。盛り上がってきたね！");

        // 70F 狂ったエリート社員
        put("story.pre_boss_mad_employee.title", "70F BOSS: MAD ELITE EMPLOYEE",
                "70F ボス：狂ったエリート社員");
        put("story.pre_boss_mad_employee.line1",
                "Don't look down on me, commoner. ...I'll have to teach you your place.",
                "私を見下すな、凡人。……わからせてやらないといけないな");
        put("story.pre_boss_mad_employee.line2",
                "Ooh, nice. Let's go.",
                "おぉ、いいね。やろうぜ");
        put("story.boss_mad_employee.title", "MAD ELITE EMPLOYEE DEFEATED",
                "狂ったエリート社員 撃破");
        put("story.boss_mad_employee.line1",
                "Things are getting pretty inhuman around here. Can't wait to see what's next.",
                "だいぶん人間離れしてきたな。この先が楽しみだ");

        // 75F 狂った副店長
        put("story.pre_boss_mad_assistant_manager.title", "75F BOSS: MAD ASSISTANT MANAGER",
                "75F ボス：狂った副店長");
        put("story.pre_boss_mad_assistant_manager.line1",
                "The safe is open. Money is scattered everywhere.",
                "金庫が開いている。金が散らばっている。");
        put("story.pre_boss_mad_assistant_manager.line2",
                "Don't touch my money! ...You're after the safe too, aren't you?",
                "私の金に触るな！……君も、金庫を狙いに来たんだろう");
        put("story.pre_boss_mad_assistant_manager.line3",
                "Not really. Well, taking it from a monster is fair game.",
                "狙ってないけど。まぁ化け物から奪うなら問題ないか");
        put("story.boss_mad_assistant_manager.title", "MAD ASSISTANT MANAGER DEFEATED",
                "狂った副店長 撃破");
        put("story.boss_mad_assistant_manager.line1",
                "That's a lot. What should I buy...",
                "結構あるね。何買おうかな。。。");

        // 80F 狂った店長
        put("story.pre_boss_mad_manager.title", "80F BOSS: MAD MANAGER",
                "80F ボス：狂った店長");
        put("story.pre_boss_mad_manager.line1",
                "NO ONE... SHALL... PASS...",
                "ナンピトモ、ココヲ、トオシテハ、ナラン");
        put("story.pre_boss_mad_manager.line2",
                "Manager...? The one who told me to run?",
                "店長……？あの時、逃げろって言ってた人？");
        put("story.boss_mad_manager.title", "MAD MANAGER DEFEATED",
                "狂った店長 撃破");
        put("story.boss_mad_manager.line1",
                "The manager was trying to keep me away from all this madness. Well, I'm going anyway.",
                "店長は、この狂った状況から遠ざけようとしてくれたんだね。まぁ、言われても行くけど");

        // 85F 天使
        put("story.pre_boss_angel.title", "85F BOSS: ANGEL",
                "85F ボス：天使");
        put("story.pre_boss_angel.line1",
                "You are the child from below? Ohh, how ugly... (Shall I hit it? Carve it up?)",
                "おまえが、下界の子か？おぉ、醜い。。。（叩いてみようか？刻んでみようか？）");
        put("story.pre_boss_angel.line2",
                "(Wow, so beautiful.)",
                "（わぁ、綺麗な人）");
        put("story.boss_angel.title", "ANGEL DEFEATED",
                "天使 撃破");
        put("story.boss_angel.line1",
                "Whoa, that thing was out for blood. Too bad for it.",
                "あぶねぇ、殺る気満々じゃん。返り討ちだよ、馬鹿が");

        // 90F 大天使
        put("story.pre_boss_archangel.title", "90F BOSS: ARCHANGEL",
                "90F ボス：大天使");
        put("story.pre_boss_archangel.line1",
                "Welcome, child from below. ...One day, you will be one of us.",
                "よく来た、下界の子。……おまえは、いずれ我々の仲間になるだろう");
        put("story.pre_boss_archangel.line2",
                "One of you? Gross. (Probably dangerous, like that last angel.)",
                "仲間？きもっ（どうせさっきの天使と一緒で危ない奴だろうよ）");
        put("story.boss_archangel.title", "ARCHANGEL DEFEATED",
                "大天使 撃破");
        put("story.boss_archangel.line1",
                "Whoa, it's huge. What's here? What happens here? I'm so hyped.",
                "やっば、超広いじゃん。ここには何がいるの？何が起こるの？上がる⤴");

        // デバッグ用ストーリー一気通貫閲覧の操作ガイド（Issue #323）
        put("story.browse.hint",
                "[A]: Next  Left/Right: Jump Scene  [B]: Back",
                "[A]：次へ  左右：場面移動  [B]：戻る");
    }

    private Localization() {
    }

    private static void put(String key, String english, String japanese) {
        STRINGS.put(key, new String[]{english, japanese});
    }

    /**
     * 言語設定を読み込む。保存された設定があればそれを使い、なければ端末の
     * 言語設定（Locale）で自動判定する。MallScreen.show() の最初に呼ぶこと。
     */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            String saved = prefs.getString(PREFS_KEY_LANGUAGE, null);
            if ("ja".equals(saved)) {
                current = Language.JAPANESE;
                return;
            }
            if ("en".equals(saved)) {
                current = Language.ENGLISH;
                return;
            }
        } catch (Exception e) {
            Gdx.app.log("Localization", "Could not load language preference: " + e.getMessage());
        }
        // 保存された設定がない場合は端末の言語で自動判定する。
        try {
            String lang = Locale.getDefault().getLanguage();
            current = "ja".equals(lang) ? Language.JAPANESE : Language.ENGLISH;
        } catch (Exception e) {
            current = Language.ENGLISH;
        }
    }

    public static Language getLanguage() {
        return current;
    }

    public static boolean isJapanese() {
        return current == Language.JAPANESE;
    }

    /** 言語を設定し、Preferences に保存する。 */
    public static void setLanguage(Language language) {
        current = language;
        if (Gdx.app == null) {
            return;
        }
        try {
            Preferences prefs = Gdx.app.getPreferences(PREFS_NAME);
            prefs.putString(PREFS_KEY_LANGUAGE,
                    language == Language.JAPANESE ? "ja" : "en");
            prefs.flush();
        } catch (Exception e) {
            Gdx.app.log("Localization", "Could not save language preference: " + e.getMessage());
        }
    }

    /** 言語を英語と日本語で切り替える（タイトル画面の L キー用）。 */
    public static void toggleLanguage() {
        setLanguage(current == Language.JAPANESE ? Language.ENGLISH : Language.JAPANESE);
    }

    /**
     * フォントが読めない場合のフォールバック用：保存された設定を変えずに
     * メモリ上の言語だけを英語にする。
     */
    public static void forceEnglishInMemory() {
        current = Language.ENGLISH;
    }

    /** キーが登録されていれば現在の言語の文字列を返し、未登録・空文字なら null を返す（Issue #286）。 */
    public static String tOrNull(String key) {
        if (key == null) {
            return null;
        }
        String[] pair = STRINGS.get(key);
        if (pair == null) {
            return null;
        }
        String text = isJapanese() ? pair[1] : pair[0];
        return (text == null || text.isEmpty()) ? null : unescapePercent(text);
    }

    /** 現在の言語の文字列を返す（%s・%d などの書式指定子付き）。 */
    public static String t(String key, Object... args) {
        String[] pair = STRINGS.get(key);
        String pattern;
        if (pair == null) {
            pattern = key;
        } else {
            pattern = isJapanese() ? pair[1] : pair[0];
        }
        if (args == null || args.length == 0) {
            return unescapePercent(pattern);
        }
        return format(pattern, args);
    }

    /**
     * 引数なし呼び出し時に %% を % へエスケープ解除する（Issue #527）。
     * %% を含まない通常キーは文字列をそのまま返し、余分なアロケーションを避ける。
     */
    private static String unescapePercent(String text) {
        return text.indexOf("%%") >= 0 ? text.replace("%%", "%") : text;
    }

    /**
     * GWT 互換の簡易フォーマッタ：%s・%d を順に置換する。
     * String.format は GWT（HTML5）で使えないため、自前で置換する。
     * ゲーム内の書式指定子は %s と %d だけ。%% は % になる。
     * 引数が足りない指定子はそのまま残す（例外を投げない）。
     */
    private static String format(String pattern, Object... args) {
        StringBuilder sb = new StringBuilder(pattern.length() + 16);
        int arg = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '%' && i + 1 < pattern.length()) {
                char next = pattern.charAt(i + 1);
                if (next == '%') {
                    sb.append('%');
                    i++;
                    continue;
                }
                if ((next == 's' || next == 'd') && arg < args.length) {
                    Object a = args[arg++];
                    sb.append(a == null ? "null" : a.toString());
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * GWT 互換・ロケール非依存の3桁カンマ区切り整数フォーマッタ（Issue #196）。
     * 例: 0 -> "0", 1230 -> "1,230", -1230 -> "-1,230"
     */
    public static String formatNumber(int value) {
        long n = value;
        boolean negative = n < 0;
        if (negative) {
            n = -n;
        }
        String digits = Long.toString(n);
        int len = digits.length();
        if (len <= 3) {
            return negative ? "-" + digits : digits;
        }
        StringBuilder sb = new StringBuilder(len + (len - 1) / 3 + (negative ? 1 : 0));
        if (negative) {
            sb.append('-');
        }
        int firstGroup = len % 3;
        if (firstGroup == 0) {
            firstGroup = 3;
        }
        sb.append(digits, 0, firstGroup);
        for (int i = firstGroup; i < len; i += 3) {
            sb.append(',');
            sb.append(digits, i, i + 3);
        }
        return sb.toString();
    }

    /**
     * 現在の言語に合わせた通貨表記を返す（Issue #196）。
     * 日本語: "1,230円" / 英語: "1,230 yen"
     */
    public static String formatCurrency(int amount) {
        String formatted = formatNumber(amount);
        return isJapanese() ? formatted + "円" : formatted + " yen";
    }

    /** 翻訳テーブル内のすべての日本語文字列を返す（フォントの文字収集用）。 */
    public static List<String> allJapaneseStrings() {
        List<String> result = new ArrayList<String>();
        for (String[] pair : STRINGS.values()) {
            result.add(pair[1]);
        }
        return result;
    }

    /** 翻訳テーブルに登録された全キーを返す（テスト検証用）。 */
    static List<String> allKeys() {
        return new ArrayList<String>(STRINGS.keySet());
    }

    /** 翻訳テーブルの生パターンを返す（テスト検証用）。 */
    static String rawPattern(String key, Language lang) {
        String[] pair = STRINGS.get(key);
        if (pair == null) {
            return null;
        }
        return lang == Language.JAPANESE ? pair[1] : pair[0];
    }
}
