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
        page, summary = dashboard.build_html("../assets/", "test", "test")
        self.assertIn('content="noindex, nofollow"', page)
        self.assertIn("../assets/sounds/", page)
        self.assertIn("../assets/music/", page)
        self.assertGreater(summary["enemies_in_code"], 0)


if __name__ == "__main__":
    unittest.main()
