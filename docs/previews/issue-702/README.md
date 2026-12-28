# Issue #702: PNG8 (256 colors + tRNS) 比較サンプル

main@65664ed の代表アセット 6 枚を対象に、RGBA 原本と Pillow FASTOCTREE（256色・optimize=True, compress_level=9）の比較シート・定量計測をまとめた調査ブランチです（ゲームアセット本体は無変更）。

> **環境注記**: 現環境に pngquant / libimagequant が未導入のため、今回は Pillow FASTOCTREE のみ比較しています。

- 比較シート: [issue702_png8_overview_sheet.png](./issue702_png8_overview_sheet.png)
- 定量データ: [metrics.json](./metrics.json)

## 計測サマリ

| ファイル | 現行 RGBA | PNG8 (FASTOCTREE) | 削減率 | PSNR (vis RGB) | PSNR (RGBA) | MAE Alpha | 半透明率 (>0 中) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| sprites2d/characters_0.png | 5.10 MB | 1.06 MB | -79.2% | 31.42 dB | 35.13 dB | 1.294 | 21.6% |
| sprites2d/characters_10.png | 4.72 MB | 917.3 KB | -81.0% | 27.07 dB | 25.29 dB | 1.488 | 24.9% |
| sprites2d/world_0.png | 2.53 MB | 396.3 KB | -84.7% | 25.10 dB | 30.84 dB | 0.849 | 12.4% |
| sprites2d/tiles.png | 1.55 MB | 276.5 KB | -82.6% | 32.50 dB | 33.39 dB | 0.504 | 2.7% |
| splash/enemy_mouse_uma.png | 629.8 KB | 129.8 KB | -79.4% | 33.83 dB | 37.25 dB | 0.723 | 6.9% |
| splash/title_logo.png | 638.0 KB | 104.9 KB | -83.6% | 33.93 dB | 30.43 dB | 3.703 | 87.7% |

— null8
