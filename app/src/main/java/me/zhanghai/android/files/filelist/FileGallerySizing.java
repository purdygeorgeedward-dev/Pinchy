/* Pinchy gallery sizing; GPL-3.0, same as the application. */
package me.zhanghai.android.files.filelist;

/** Pure layout policy shared by the gesture, grid manager and item binders. */
public final class FileGallerySizing {
    private static final float NORMAL_CELL_DP = 144f;
    private static final float MIN_CELL_DP = 44f;

    private FileGallerySizing() {}

    public static float clampListZoom(float zoom) {
        return clamp(zoom, 0.65f, 2.5f);
    }

    public static float clampGridZoom(float zoom, float widthDp) {
        // Endpoints are based on the actual available pane width, not the device size.
        return clamp(zoom, MIN_CELL_DP / NORMAL_CELL_DP,
                Math.max(1f, widthDp / NORMAL_CELL_DP));
    }

    public static int columns(float widthDp, float zoom) {
        float width = Math.max(1f, widthDp);
        int max = Math.max(1, (int) (width / MIN_CELL_DP));
        int target = Math.round(width / (NORMAL_CELL_DP * clampGridZoom(zoom, width)));
        return Math.max(1, Math.min(max, target));
    }

    public static final int MIN_TEXT_PERCENT = 75;
    public static final int MAX_TEXT_PERCENT = 125;

    /** File text is chosen independently; neither tile width nor pinch zoom is an input. */
    public static float textScale(String preference) {
        if (preference == null) return 1f;
        try {
            int percent = Integer.parseInt(preference);
            return percent >= MIN_TEXT_PERCENT && percent <= MAX_TEXT_PERCENT ? percent / 100f : 1f;
        } catch (NumberFormatException e) {
            return 1f;
        }
    }

    public static float clampTextScale(float scale) {
        return clamp(scale, MIN_TEXT_PERCENT / 100f, MAX_TEXT_PERCENT / 100f);
    }

    public static int captionLines(float cellDp) {
        return cellDp < 80f ? 1 : 2;
    }

    public static float gutterDp(float cellDp) {
        return clamp(cellDp / 24f, 2f, 6f);
    }

    public static float iconInsetDp(float cellDp) {
        return clamp(cellDp / 9f, 4f, 16f);
    }

    public static float overlayScale(float cellDp) {
        // Preserve the normal touch controls at ordinary sizes; shrink both opposite-corner
        // controls as a pair in dense mode so they fit inside even the smallest preview.
        return clamp(cellDp / 96f, 0.46f, 1f);
    }

    private static float clamp(float value, float min, float max) {
        return !Float.isNaN(value) && !Float.isInfinite(value) ? Math.max(min, Math.min(max, value)) : 1f;
    }
}
