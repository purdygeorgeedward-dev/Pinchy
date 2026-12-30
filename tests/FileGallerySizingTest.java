import me.zhanghai.android.files.filelist.FileGallerySizing;

public class FileGallerySizingTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        for (int width = 160; width <= 1600; width++) {
            float min = FileGallerySizing.clampGridZoom(0, width);
            float max = FileGallerySizing.clampGridZoom(100, width);
            int dense = FileGallerySizing.columns(width, min);
            check(dense == width / 44, "dense endpoint width " + width);
            check(FileGallerySizing.columns(width, max) == 1, "full width " + width);
            int previousColumns = dense;
            for (int i = 0; i <= 100; i++) {
                float zoom = min + (max - min) * i / 100;
                int columns = FileGallerySizing.columns(width, zoom);
                float cell = (float) width / columns;
                float gutter = FileGallerySizing.gutterDp(cell);
                float overlay = 48 * FileGallerySizing.overlayScale(cell);
                check(columns <= previousColumns && columns >= 1, "monotonic columns");
                check(cell >= 44, "minimum cell");
                check(FileGallerySizing.textScale("100") == 1f,
                      "normal text stays normal at every view width and zoom");
                check(overlay <= cell - 2 * gutter, "overlay fits preview");
                check(FileGallerySizing.iconInsetDp(cell) * 2 < cell - 2 * gutter,
                      "fallback icon fits preview");
                previousColumns = columns;
            }
        }
        check(FileGallerySizing.columns(360, 0) == 8, "phone dense grid");
        check(FileGallerySizing.columns(360, 99) == 1, "phone full width");
        check(FileGallerySizing.captionLines(44) == 1, "dense single line");
        check(FileGallerySizing.captionLines(144) == 2, "normal two lines");
        check(FileGallerySizing.clampListZoom(100) == 2.5f, "list cap");
        check(FileGallerySizing.clampListZoom(0) == .65f, "list min");
        check(FileGallerySizing.clampListZoom(Float.NaN) == 1f, "corrupt preference fallback");
        check(FileGallerySizing.textScale("75") == .75f, "small text");
        check(FileGallerySizing.textScale("90") == .90f, "smaller text");
        check(FileGallerySizing.textScale("110") == 1.10f, "larger text");
        check(FileGallerySizing.textScale("125") == 1.25f, "largest text");
        for (int i = 75; i <= 125; i++) {
            check(FileGallerySizing.textScale(Integer.toString(i)) == i / 100f, "one-percent text steps");
        }
        check(FileGallerySizing.clampTextScale(10f) == 1.25f, "text pinch upper bound");
        check(FileGallerySizing.clampTextScale(0f) == .75f, "text pinch lower bound");
        check(FileGallerySizing.textScale(null) == 1f, "missing preference fallback");
        check(FileGallerySizing.textScale("999") == 1f, "unknown preference fallback");
        System.out.println(checks + " sizing assertions passed");
    }
}
