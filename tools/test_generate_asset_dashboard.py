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
        self.assertEqual(by_key["EMPLOYEE"].name, "エリート社員")
        self.assertEqual(by_key["EMPLOYEE"].boss_floor, 29)
        _, lineup = dashboard.parse_ledger()
        missing = [n for n in lineup if n not in {e.name for e in enemies}]
        # 上層13種はラインアップ確定済みだが Enemy.java へ未実装。
        self.assertIn("河童", missing)
        self.assertIn("麒麟", missing)

    def test_audio_master(self):
        ses, bgms, unused = dashboard.parse_audio()
        self.assertEqual(len(ses), 19)
        self.assertEqual(len(bgms), 3)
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

        # 旧絵・仮絵の8方向敵（歩行なし・方向切替のみ）
        self.assertIn("ESCAPED_DOG", chars)
        self.assertFalse(chars["ESCAPED_DOG"]["hasWalk"])
        self.assertEqual(len(chars["ESCAPED_DOG"]["dirs"]), 8)

        # 正面のみの敵はダイアログ対象外
        self.assertNotIn("TSUCHINOKO", chars)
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
        # モブ兼ボス（アルバイト 田中など）はモブ時配分・ボス時配分の2本バーと代表値注記を持つ
        self.assertIn("モブ時配分", page)
        self.assertIn("ボス時配分", page)
        self.assertIn("9F（ボス時配分）：HP", page)
        # 正面のみの敵はダイアログトリガーを持たず状態タグで判別できる
        self.assertIn("旧絵・正面のみ", page)
        self.assertNotIn('data-anim="TSUCHINOKO"', page)

if __name__ == "__main__":
    unittest.main()
