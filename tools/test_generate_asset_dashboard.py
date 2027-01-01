#!/usr/bin/env python3
"""Tests for tools/generate_asset_dashboard.py (run from the repo root)."""

import importlib.util
import sys
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "generate_asset_dashboard",
    Path(__file__).with_name("generate_asset_dashboard.py"))
dashboard = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = dashboard
SPEC.loader.exec_module(dashboard)


class AssetDashboardTest(unittest.TestCase):
    def test_enemy_master_and_lineup_gap(self):
        skills = dashboard.parse_skills()
        enemies = dashboard.parse_enemies(skills)
        self.assertGreaterEqual(len(enemies), 40)
        by_key = {e.key: e for e in enemies}
        self.assertEqual(by_key["EMPLOYEE"].name, "社員")
        self.assertEqual(by_key["EMPLOYEE"].min_floor, 21)
        self.assertEqual(by_key["EMPLOYEE"].max_floor, 60)
        self.assertEqual(by_key["ELITE_EMPLOYEE"].name, "エリート社員")
        self.assertEqual(by_key["ELITE_EMPLOYEE"].boss_floor, 30)
        self.assertEqual(by_key["MAD_ELITE_EMPLOYEE"].boss_floor, 70)
        _, lineup = dashboard.parse_ledger()
        missing = [n for n in lineup if n not in {e.name for e in enemies}]
        # 上層13種は Issue #387 で本実装済みのため、ラインアップ未実装ギャップは0件。
        self.assertEqual(missing, [])
        self.assertIn("KAPPA", by_key)
        self.assertIn("KIRIN", by_key)

    def test_audio_master(self):
        ses, bgms, unused = dashboard.parse_audio()
        self.assertEqual(len(ses), 19)
        self.assertEqual(len(bgms), 4)
        self.assertTrue(all(s["exists"] for s in ses + bgms))
        self.assertIn("title.ogg", unused)

    def test_assets_txt_resolves_hashed_served_names(self):
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            assets_txt = Path(tmp) / "assets.txt"
            assets_txt.write_text(
                "d:splash:splash:0:application/unknown:1\n"
                "i:splash/hero.png:splash/hero-abc123.png:10:image/png:1\n"
                "b:sounds/se.ogg:sounds/se-def456.ogg:10:audio/ogg:1\n",
                encoding="utf-8")
            mapping = dashboard.load_asset_url_map(assets_txt)
        self.assertEqual(mapping["splash/hero.png"], "splash/hero-abc123.png")
        dashboard.ASSET_URL_MAP.update(mapping)
        try:
            self.assertEqual(
                dashboard.asset_url("../assets/", "splash/hero.png"),
                "../assets/splash/hero-abc123.png")
            # 未登録パスはそのまま（ローカルプレビュー用）。
            self.assertEqual(
                dashboard.asset_url("../assets/", "splash/other.png"),
                "../assets/splash/other.png")
        finally:
            dashboard.ASSET_URL_MAP.clear()

    def test_sprite_and_page_reference_game_assets(self):
        hero = dashboard.sprite_html("hero_d0_idle", "../assets/")
        self.assertIn("../assets/sprites2d/characters_", hero)
        # アトラスのページ寸法が読めないと background-size が 0 になり
        # 歩行・アイテム画像が全て見えなくなる（2026-12-25）。
        self.assertNotIn("background-size:0px 0px", hero)
        region = dashboard.atlas_regions()["hero_d0_idle"]
        self.assertGreater(region.page_w, 0)
        self.assertGreater(region.page_h, 0)
        page, summary = dashboard.build_html("../assets/", "test", "test")
        self.assertIn('content="noindex, nofollow"', page)
        self.assertIn("../assets/sounds/", page)
        self.assertIn("../assets/music/", page)
        self.assertGreater(summary["enemies_in_code"], 0)


    def test_character_animations_cover_hero_dedicated_and_directional_only(self):
        skills = dashboard.parse_skills()
        enemies = dashboard.parse_enemies(skills)
        anim = dashboard.collect_character_animations(enemies, "../assets/")
        chars = anim["chars"]
        self.assertIn("hero", chars)
        hero = chars["hero"]
        self.assertTrue(hero["hasWalk"])
        self.assertTrue(hero["hasIdle"])
        self.assertEqual(len(hero["dirs"]), 8)
        self.assertTrue(all(len(v) == 8 for v in hero["dirs"].values()))
        # ゲーム内と同じ norm 補正用に実測値がフレームへ添えられている
        frame = hero["dirs"]["0"][0]
        self.assertEqual(len(frame), 11)
        self.assertIsNotNone(frame[10])
        self.assertEqual(len(frame[10]), 5)
        self.assertGreater(frame[10][4], 0)
        self.assertEqual([a["key"] for a in hero["actions"]], ["drink", "eat", "trap"])
        self.assertTrue(all(len(a["frames"]) == 8 for a in hero["actions"]))

        # 専用歩行の敵
        self.assertIn("DOPAKID_MALE", chars)
        self.assertTrue(chars["DOPAKID_MALE"]["hasWalk"])
        self.assertEqual(len(chars["DOPAKID_MALE"]["dirs"]), 8)
        self.assertEqual(chars["DOPAKID_MALE"]["actions"], [])

        # 専用歩行の動物敵
        self.assertIn("ESCAPED_DOG", chars)
        self.assertTrue(chars["ESCAPED_DOG"]["hasWalk"])
        self.assertEqual(len(chars["ESCAPED_DOG"]["dirs"]), 8)
        self.assertIn("ESCAPED_BIRD", chars)
        self.assertTrue(chars["ESCAPED_BIRD"]["hasWalk"])

        # WMWS歩行を組み込んだ敵
        self.assertIn("MAD_ELITE_EMPLOYEE", chars)
        self.assertTrue(chars["MAD_ELITE_EMPLOYEE"]["hasWalk"])
        self.assertEqual(len(chars["MAD_ELITE_EMPLOYEE"]["dirs"]), 8)
        self.assertIn("MOUSE_UMA", chars)
        self.assertTrue(chars["MOUSE_UMA"]["hasWalk"])
        self.assertEqual(len(chars["MOUSE_UMA"]["dirs"]), 8)

        # 正面のみの敵はダイアログ対象外
        self.assertNotIn("GIANT_MASCOT", chars)
        self.assertNotIn("LION_GOD", chars)

    def test_atlas_rotation_and_trim_detection(self):
        import tempfile
        # 現行キャラクターアトラスには回転・トリム差がないこと
        self.assertEqual(dashboard.find_character_atlas_anomalies(), [])

        # 回転・トリム差が混入した場合は検出できること
        sample_atlas = (
            "characters_0.png\n"
            "size: 512,512\n"
            "format: RGBA8888\n"
            "hero_d0_f0\n"
            "  rotate: true\n"
            "  xy: 10, 20\n"
            "  size: 64, 128\n"
            "  orig: 64, 128\n"
            "  offset: 0, 0\n"
            "hero_d0_f1\n"
            "  rotate: false\n"
            "  xy: 80, 20\n"
            "  size: 60, 120\n"
            "  orig: 64, 128\n"
            "  offset: 2, 4\n"
            "hero_d0_f2\n"
            "  rotate: false\n"
            "  xy: 150, 20\n"
            "  size: 64, 128\n"
            "  orig: 64, 128\n"
            "  offset: 0, 0\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            atlas_path = Path(tmp) / "characters.atlas"
            atlas_path.write_text(sample_atlas, encoding="utf-8")
            parsed = dashboard.parse_atlas_file(atlas_path)
            self.assertTrue(parsed["hero_d0_f0"].has_transform)
            self.assertEqual(parsed["hero_d0_f0"].rotate_deg, 90)
            self.assertTrue(parsed["hero_d0_f1"].has_transform)
            self.assertEqual((parsed["hero_d0_f1"].off_x, parsed["hero_d0_f1"].off_y), (2, 4))
            self.assertFalse(parsed["hero_d0_f2"].has_transform)
            anomalies = dashboard.find_character_atlas_anomalies(atlas_path)
            self.assertEqual(len(anomalies), 2)
            self.assertTrue(any("hero_d0_f0" in a and "rotate=90" in a for a in anomalies))
            self.assertTrue(any("hero_d0_f1" in a and "orig=64x128" in a for a in anomalies))

    def test_dialogs_dual_role_budget_bars_and_splash_zoom(self):
        page, _ = dashboard.build_html("../assets/", "test", "test")
        self.assertIn('<dialog id="anim-dialog"', page)
        self.assertIn('<dialog id="splash-dialog"', page)
        self.assertIn('<script id="anim-data" type="application/json">', page)
        self.assertIn('data-anim="hero"', page)
        self.assertIn('data-splash-src="../assets/splash/hero.png"', page)
        # モブ兼ボス（天使など）はモブ時配分・ボス時配分の2本バーと代表値注記を持つ
        self.assertIn("モブ時配分", page)
        self.assertIn("ボス時配分", page)
        self.assertIn("85F（ボス時配分）：HP", page)
        # 正面のみの敵はダイアログトリガーを持たず状態タグで判別できる
        self.assertIn("旧絵・正面のみ", page)
        self.assertNotIn('data-anim="GIANT_MASCOT"', page)
        self.assertNotIn('data-anim="LION_GOD"', page)

    def test_budget_bar_includes_skill_share_for_mobs_and_excludes_for_bosses(self):
        # 通常モブ（スキルあり）：HP/攻撃/防御を (1 - skillCost) で按分し4要素で100%
        hp_s, atk_s, def_s, sk_s = dashboard.budget_shares(0.42, 0.58, 0.0, 0.25)
        self.assertAlmostEqual(hp_s + atk_s + def_s + sk_s, 1.0)
        self.assertAlmostEqual(hp_s, 0.315)
        self.assertAlmostEqual(atk_s, 0.435)
        self.assertAlmostEqual(sk_s, 0.25)

        # 防御8%上限クランプ＋スキル先引きでも総計100%
        c_hp, c_atk, c_def, c_sk = dashboard.budget_shares(0.50, 0.30, 0.20, 0.10)
        self.assertAlmostEqual(c_hp + c_atk + c_def + c_sk, 1.0)
        self.assertAlmostEqual(c_def, 0.08 * 0.90)
        self.assertAlmostEqual(c_sk, 0.10)

        # 小数点端数のある配分も表示パーセント合計がちょうど100%
        pcts = dashboard._format_budget_percents([0.4165, 0.425, 0.0085, 0.15])
        self.assertEqual(pcts, ["41.7%", "42.5%", "0.8%", "15%"])
        self.assertAlmostEqual(sum(float(x.rstrip("%")) for x in pcts), 100.0)

        skills = dashboard.parse_skills()
        enemies = {e.key: e for e in dashboard.parse_enemies(skills)}

        # スキルありモブ（逃げ出した犬：倍速25%）は4要素バー
        dog_card = dashboard.enemy_card(enemies["ESCAPED_DOG"], skills, "../assets/", True)
        self.assertIn('<i class="skill" style="width:25.00%"></i>', dog_card)
        self.assertIn("HP31.5% / 攻撃43.5% / 防御0% / スキル25%", dog_card)

        # スキルコスト0%の敵（サボる店員）は従来どおり3要素バー
        slack_card = dashboard.enemy_card(enemies["SLACKING_CLERK"], skills, "../assets/", True)
        self.assertNotIn('<i class="skill"', slack_card)
        self.assertIn("HP52% / 攻撃48% / 防御0%", slack_card)

        # モブ兼ボスにスキルがある場合：モブ時配分は4要素100%、ボス時配分は先引きなし3要素100%
        dual = dashboard.Enemy(
            key="TEST_DUAL", name="テスト兼用", english="Test Dual",
            hp_ratio=0.50, atk_ratio=0.50, def_ratio=0.00,
            min_floor=1, max_floor=10, spawn_weight=5.0, weight_kg=60,
            skills=["DOUBLE_SPEED"], category="スタッフ系",
            boss_floor=9, boss_rank="中ボス", sprite_name="clerk",
        )
        dual_card = dashboard.enemy_card(dual, skills, "../assets/", True)
        self.assertIn("<strong>モブ時配分</strong> HP37.5% / 攻撃37.5% / 防御0% / スキル25%", dual_card)
        self.assertIn("<strong>ボス時配分</strong> HP63% / 攻撃35% / 防御2%", dual_card)
        self.assertEqual(dual_card.count('<i class="skill"'), 1)

        # ボス専用にスキルがある場合もボス配分は先引きなし3要素100%
        boss_only = dashboard.Enemy(
            key="TEST_BOSS", name="テストボス", english="Test Boss",
            hp_ratio=0.66, atk_ratio=0.32, def_ratio=0.02,
            min_floor=49, max_floor=49, spawn_weight=0.0, weight_kg=80,
            skills=["DOUBLE_SPEED"], category="スタッフ系",
            boss_floor=49, boss_rank="大ボス", sprite_name="clerk",
        )
        boss_card = dashboard.enemy_card(boss_only, skills, "../assets/", True)
        self.assertIn("<strong>ボス配分</strong> HP66% / 攻撃32% / 防御2%", boss_card)
        self.assertNotIn('<i class="skill"', boss_card)

    def test_skill_master_tab_and_bidirectional_links(self):
        skills = dashboard.parse_skills()
        self.assertEqual(len(skills), 20)
        self.assertEqual(skills["DOUBLE_SPEED"].english, "Double Speed")

        page, summary = dashboard.build_html("../assets/", "test", "test")
        self.assertEqual(summary["skills"], 20)
        # 台帳名は当面「アセット台帳」維持
        self.assertIn("<title>ドパミン・モール アセット台帳</title>", page)
        self.assertIn('<button data-tab="skills">スキル一覧</button>', page)
        self.assertIn('<section class="tab" id="skills">', page)
        # 全20スキルがスキル一覧タブに出力されている
        for key, sk in skills.items():
            self.assertIn(f'<tr id="skill-{key}">', page)
            self.assertIn(sk.name, page)
        # 敵カード→スキル一覧へのインライン表示＋アンカーリンク
        self.assertIn('id="char-ESCAPED_DOG"', page)
        self.assertIn('href="#skill-DOUBLE_SPEED" data-goto-tab="skills" data-goto-target="skill-DOUBLE_SPEED">倍速2歩</a>', page)
        self.assertIn("1ターンに2歩移動する（攻撃は1ターン1回）（コスト25%）", page)
        # スキル一覧→保持敵カードへの逆リンク
        self.assertIn('href="#char-ESCAPED_DOG" data-goto-tab="characters" data-goto-target="char-ESCAPED_DOG">逃げ出した犬</a>', page)

    def test_referenced_assets_not_excluded_by_gradle(self):
        import fnmatch
        import re

        gradle_path = dashboard.ROOT / "gradle" / "asset-excludes.gradle"
        text = gradle_path.read_text(encoding="utf-8")
        m = re.search(r"excludes\.addAll\(\[(.*?)\]\)", text, re.S)
        self.assertIsNotNone(m, "excludes.addAll([...]) block not found")
        patterns = re.findall(r"'([^']+)'", m.group(1))
        self.assertIn("sprites2d/wall.png", patterns)

        dashboard.REFERENCED_ASSETS.clear()
        dashboard.build_html("../assets/", "test", "test")
        self.assertGreater(len(dashboard.REFERENCED_ASSETS), 0)
        self.assertNotIn("sprites2d/wall.png", dashboard.REFERENCED_ASSETS)

        excluded_hits = sorted(
            asset for asset in dashboard.REFERENCED_ASSETS
            if any(fnmatch.fnmatch(asset, pat) for pat in patterns)
        )
        self.assertEqual(
            excluded_hits, [],
            f"Dashboard references assets excluded by gradle/asset-excludes.gradle: {excluded_hits}",
        )

    def test_item_categories_and_effects_are_complete(self):
        items = dashboard.parse_items()
        self.assertGreaterEqual(len(items), 38)
        by_key = {i.key: i for i in items}

        # 全アイテムが具体的な効果説明を持ち、「特殊効果」フォールバックに残らない
        for item in items:
            eff = dashboard.format_item_effect(item)
            self.assertTrue(eff, f"{item.key} has empty effect text")
            self.assertNotIn("特殊効果", eff, f"{item.key} fell back to generic text")
            self.assertIn(item.category, {"武器", "遠距離", "消耗品", "ガジェット", "防具"})

        # Item.Category への追従（ガジェットが「投擲」表記にならない）
        self.assertEqual(by_key["BUZZER"].category, "ガジェット")
        self.assertEqual(by_key["CAFFEINE"].category, "ガジェット")
        self.assertEqual(by_key["SPARKLER"].category, "ガジェット")
        self.assertEqual(by_key["CRACKER"].category, "ガジェット")
        self.assertEqual(by_key["DARTS"].category, "遠距離")
        self.assertEqual(by_key["BOWLING_BALL"].category, "遠距離")
        self.assertEqual(by_key["STUN_GUN"].category, "武器")
        self.assertEqual(by_key["APRON"].category, "防具")
        self.assertEqual(by_key["ENERGY_DRINK"].category, "消耗品")

        # 個別の重要効果表示チェック
        energy_eff = dashboard.format_item_effect(by_key["ENERGY_DRINK"])
        self.assertEqual(energy_eff, "DP+60")
        self.assertNotIn("HP+", energy_eff)

        stun_eff = dashboard.format_item_effect(by_key["STUN_GUN"])
        self.assertIn("攻撃+8", stun_eff)
        self.assertIn("追加固定17ダメ", stun_eff)

        polish_eff = dashboard.format_item_effect(by_key["POLISHING_AGENT"])
        self.assertIn("廃止", polish_eff)

        bowling_eff = dashboard.format_item_effect(by_key["BOWLING_BALL"])
        self.assertIn("貫通", bowling_eff)
        self.assertIn("転がり", bowling_eff)

        page, _ = dashboard.build_html("../assets/", "test", "test")
        self.assertIn("廃止・互換維持", page)
        self.assertNotIn("<dd>特殊効果</dd>", page)


if __name__ == "__main__":
    unittest.main()
