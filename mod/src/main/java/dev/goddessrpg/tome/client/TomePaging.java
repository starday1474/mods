package dev.goddessrpg.tome.client;

/** Pure page arithmetic for the goddess tome (no Minecraft classes, so it is unit-testable). */
public final class TomePaging {
    private TomePaging() {}

    /** {@code count}: pages in the book; each page is one open spread (two sides). */
    public static int clamp(int page, int count) {
        return Math.max(0, Math.min(count - 1, page));
    }

    public static int prev(int page, int count) {
        return clamp(page - 1, count);
    }

    public static int next(int page, int count) {
        return clamp(page + 1, count);
    }

    /** Mouse wheel: scrolling down (negative delta) turns forward, up turns back. */
    public static int scroll(int page, double delta, int count) {
        if (delta < 0) {
            return next(page, count);
        }
        if (delta > 0) {
            return prev(page, count);
        }
        return page;
    }

    /** First visible line of a list of {@code total} lines shown {@code visible} at a time. */
    public static int clampScroll(int offset, int total, int visible) {
        return Math.max(0, Math.min(offset, Math.max(0, total - visible)));
    }
}
