package com.nutomu.dopaminemall.gwt;

import com.badlogic.gdx.backends.gwt.preloader.AssetDownloader;
import com.badlogic.gdx.backends.gwt.preloader.AssetDownloader.AssetLoaderListener;
import com.badlogic.gdx.backends.gwt.preloader.AssetFilter.AssetType;
import com.badlogic.gdx.backends.gwt.preloader.Preloader;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.google.gwt.user.client.Timer;

/**
 * 同時ダウンロード数制限・自動リトライ・失敗時の起動抑止を備えた GWT Preloader（Issue #106）。
 *
 * 標準の {@link Preloader} は assets.txt の全ファイル（約 1,400 件超）を
 * for ループで同時実行数制限なしに一斉 XHR 発行するため、キャッシュなしの初回アクセス時に
 * ブラウザのリソース上限（ERR_INSUFFICIENT_RESOURCES）や CDN レート制限（HTTP 429）で
 * 大量に失敗する。さらに標準の {@link PreloaderState#hasEnded()} は失敗アセットも完了扱いと
 * みなすため、エラー表示ごとローディング画面を消去して欠損状態のままゲームを起動し暗転する。
 *
 * 本クラスでは以下を行う:
 * 1. 同時ダウンロード数を {@link #MAX_CONCURRENT_REQUESTS} 本に制限するキュー制御
 * 2. 通信失敗時にバックオフ付きで最大 {@link #MAX_RETRIES} 回自動リトライ
 * 3. リトライ後も 1 件でも失敗が残った場合は {@link PreloaderState#hasEnded()} を false のまま
 *    維持し、暗転起動を防いでエラー表示と再読み込みボタンを画面に残す
 */
public class ThrottledPreloader extends Preloader {
    /** 同時発行する HTTP リクエストの上限。HTTP/2 多重化とブラウザ上限のバランスを取る。 */
    private static final int MAX_CONCURRENT_REQUESTS = 12;
    /** 1 ファイルあたりの最大リトライ回数（初回を含め最大 4 回試行）。 */
    private static final int MAX_RETRIES = 3;
    /** リトライ待機時間の基準（ミリ秒）。attempt * RETRY_BASE_DELAY_MS で段階的に延ばす。 */
    private static final int RETRY_BASE_DELAY_MS = 300;

    private final AssetDownloader throttledLoader = new AssetDownloader();

    public ThrottledPreloader(String newBaseURL) {
        super(newBaseURL);
    }

    @Override
    public void preload(final String assetFileUrl, final PreloaderCallback callback) {
        loadAssetList(assetFileUrl, callback, 0);
    }

    private void loadAssetList(final String assetFileUrl, final PreloaderCallback callback,
            final int attempt) {
        throttledLoader.loadText(baseUrl + assetFileUrl + "?etag=" + System.currentTimeMillis(),
                new AssetLoaderListener<String>() {
                    @Override
                    public void onProgress(double amount) {
                    }

                    @Override
                    public void onFailure() {
                        if (attempt < MAX_RETRIES) {
                            final int nextAttempt = attempt + 1;
                            new Timer() {
                                @Override
                                public void run() {
                                    loadAssetList(assetFileUrl, callback, nextAttempt);
                                }
                            }.schedule(RETRY_BASE_DELAY_MS * nextAttempt);
                        } else {
                            callback.error(assetFileUrl);
                        }
                    }

                    @Override
                    public void onSuccess(String result) {
                        startThrottledPreload(result, callback);
                    }
                });
    }

    private void startThrottledPreload(String result, final PreloaderCallback callback) {
        String[] lines = result.split("\n");
        Array<Asset> assets = new Array<Asset>(lines.length);
        Array<Asset> pending = new Array<Asset>(lines.length);

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] tokens = line.split(":");
            if (tokens.length != 6) {
                throw new GdxRuntimeException("Invalid assets description file.");
            }

            String assetTypeCode = tokens[0];
            String assetPathOrig = tokens[1].trim();
            String assetPathMd5 = tokens[2].trim();
            long size = Long.parseLong(tokens[3]);
            String assetMimeType = tokens[4];
            boolean assetPreload = tokens[5].equals("1");

            AssetType type = AssetType.Text;
            if (assetTypeCode.equals("i")) {
                type = AssetType.Image;
            } else if (assetTypeCode.equals("b")) {
                type = AssetType.Binary;
            } else if (assetTypeCode.equals("a")) {
                type = AssetType.Audio;
            } else if (assetTypeCode.equals("d")) {
                type = AssetType.Directory;
            }
            if (type == AssetType.Audio && !throttledLoader.isUseBrowserCache()) {
                size = 0;
            }

            Asset asset = new Asset(assetPathOrig, assetPathMd5, type, size, assetMimeType);
            assetNames.put(asset.file, asset.url);

            if (assetPreload || asset.file.startsWith("com/badlogic/")) {
                assets.add(asset);
                if (type == AssetType.Directory) {
                    putAssetInMap(null, asset);
                    asset.loaded = asset.size;
                    asset.succeed = true;
                } else if (contains(asset.file)) {
                    asset.loaded = asset.size;
                    asset.succeed = true;
                } else {
                    pending.add(asset);
                }
            }
        }

        final StrictPreloaderState state = new StrictPreloaderState(assets);
        if (pending.size == 0) {
            callback.update(state);
            return;
        }

        callback.update(state);
        new QueueRunner(pending, state, callback).pump();
    }

    /**
     * 全アセットが成功（{@code succeed == true}）したときだけ {@link #hasEnded()} を true にする
     * {@link PreloaderState}。失敗が残っている場合はゲーム本体を起動させない。
     */
    private static final class StrictPreloaderState extends PreloaderState {
        StrictPreloaderState(Array<Asset> assets) {
            super(assets);
        }

        @Override
        public boolean hasEnded() {
            for (int i = 0; i < assets.size; i++) {
                if (!assets.get(i).succeed) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class RetryEntry {
        final Asset asset;
        final int attempt;

        RetryEntry(Asset asset, int attempt) {
            this.asset = asset;
            this.attempt = attempt;
        }
    }

    private final class QueueRunner {
        private final Array<Asset> pending;
        private final Array<RetryEntry> retryQueue = new Array<RetryEntry>();
        private final StrictPreloaderState state;
        private final PreloaderCallback callback;
        private int nextIndex = 0;
        private int inFlight = 0;
        private boolean endedNotified = false;

        QueueRunner(Array<Asset> pending, StrictPreloaderState state, PreloaderCallback callback) {
            this.pending = pending;
            this.state = state;
            this.callback = callback;
        }

        void pump() {
            while (inFlight < MAX_CONCURRENT_REQUESTS) {
                if (retryQueue.size > 0) {
                    RetryEntry entry = retryQueue.removeIndex(0);
                    startAsset(entry.asset, entry.attempt);
                } else if (nextIndex < pending.size) {
                    Asset asset = pending.get(nextIndex++);
                    startAsset(asset, 0);
                } else {
                    break;
                }
            }
        }

        private void notifyUpdate() {
            if (endedNotified) {
                return;
            }
            if (state.hasEnded()) {
                endedNotified = true;
            }
            callback.update(state);
        }

        private void startAsset(final Asset asset, final int attempt) {
            inFlight++;
            asset.downloadStarted = true;
            asset.loaded = 0;
            throttledLoader.load(baseUrl + asset.url, asset.type, asset.mimeType,
                    new AssetLoaderListener<Object>() {
                        private boolean settled = false;

                        @Override
                        public void onProgress(double amount) {
                            if (settled) {
                                return;
                            }
                            asset.loaded = (long) amount;
                            notifyUpdate();
                        }

                        @Override
                        public void onFailure() {
                            if (settled) {
                                return;
                            }
                            settled = true;
                            inFlight--;
                            if (attempt < MAX_RETRIES) {
                                asset.loaded = 0;
                                final int nextAttempt = attempt + 1;
                                new Timer() {
                                    @Override
                                    public void run() {
                                        retryQueue.add(new RetryEntry(asset, nextAttempt));
                                        pump();
                                    }
                                }.schedule(RETRY_BASE_DELAY_MS * nextAttempt);
                            } else {
                                asset.failed = true;
                                callback.error(asset.file);
                                notifyUpdate();
                            }
                            pump();
                        }

                        @Override
                        public void onSuccess(Object result) {
                            if (settled) {
                                return;
                            }
                            settled = true;
                            inFlight--;
                            putAssetInMap(result, asset);
                            asset.loaded = asset.size;
                            asset.succeed = true;
                            notifyUpdate();
                            pump();
                        }
                    });
        }
    }
}
