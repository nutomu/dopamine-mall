package com.nutomu.dopaminemall;

/**
 * メッセージ履歴のリングバッファ（Issue #177）。
 * <ul>
 *   <li>標準保持件数は 50 件（最大 100 件）で、超過時は最古のログから押し出す。</li>
 *   <li>順序は時系列（インデックス 0 が最古、{@code size() - 1} が最新）とし、
 *       ログ履歴画面を開いた瞬間に最下端へ自動スクロールして最新行を見せる。</li>
 *   <li>フロア番号（例 {@code [3F]}）と種別カラー（RGB）を保持する。</li>
 * </ul>
 * GWT 互換の純粋 Java クラス。
 */
public final class MessageLog {

    /** 標準の保持件数（50件）。 */
    public static final int DEFAULT_CAPACITY = 50;
    /** 上限の保持件数（100件）。 */
    public static final int MAX_CAPACITY = 100;

    /** 履歴1件分のデータ（不変）。 */
    public static final class Entry {
        public final int floorNumber;
        public final String text;
        public final float r;
        public final float g;
        public final float b;

        Entry(int floorNumber, String text, float r, float g, float b) {
            this.floorNumber = floorNumber;
            this.text = text;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private final Entry[] buffer;
    private int head = 0;
    private int count = 0;

    public MessageLog() {
        this(DEFAULT_CAPACITY);
    }

    public MessageLog(int capacity) {
        int clamped = Math.max(1, Math.min(capacity, MAX_CAPACITY));
        this.buffer = new Entry[clamped];
    }

    /** 保持上限件数を返す。 */
    public int capacity() {
        return buffer.length;
    }

    /** 現在の保持件数を返す。 */
    public int size() {
        return count;
    }

    /** 履歴が空なら true。 */
    public boolean isEmpty() {
        return count == 0;
    }

    /**
     * 新しいメッセージを末尾（最新）に追加する。空文字列や null は無視する。
     * 上限に達している場合は最古の1件を上書きする。
     */
    public void add(int floorNumber, String text, float r, float g, float b) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Entry entry = new Entry(Math.max(1, floorNumber), text, r, g, b);
        if (count < buffer.length) {
            int writeIndex = (head + count) % buffer.length;
            buffer[writeIndex] = entry;
            count++;
        } else {
            buffer[head] = entry;
            head = (head + 1) % buffer.length;
        }
    }

    /**
     * 時系列インデックス（0 = 最古、{@code size() - 1} = 最新）で履歴を取得する。
     */
    public Entry get(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + count);
        }
        return buffer[(head + index) % buffer.length];
    }

    /** 履歴をすべて消去する（新規ラン開始・リスタート時）。 */
    public void clear() {
        for (int i = 0; i < buffer.length; i++) {
            buffer[i] = null;
        }
        head = 0;
        count = 0;
    }

    /**
     * 最下端（最新メッセージが見える位置）の先頭表示インデックスを返す。
     */
    public static int bottomScrollTop(int totalEntries, int visibleRows) {
        if (totalEntries <= 0 || visibleRows <= 0) {
            return 0;
        }
        return Math.max(0, totalEntries - visibleRows);
    }

    /**
     * スクロール位置（先頭表示インデックス）を有効範囲 {@code [0, maxTop]} に収める。
     */
    public static int clampScrollTop(int scrollTop, int totalEntries, int visibleRows) {
        int maxTop = bottomScrollTop(totalEntries, visibleRows);
        if (scrollTop < 0) {
            return 0;
        }
        return Math.min(scrollTop, maxTop);
    }
}
