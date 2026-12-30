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
            float previousCaption = 0;
            for (int i = 0; i <= 100; i++) {
                float zoom = min + (max - min) * i / 100;
                int columns = FileGallerySizing.columns(width, zoom);
                float cell = (float) width / columns;
                float caption = FileGallerySizing.captionScale(cell);
                float gutter = FileGallerySizing.gutterDp(cell);
                float overlay = 48 * FileGallerySizing.overlayScale(cell);
                check(columns <= previousColumns && columns >= 1, "monotonic columns");
                check(cell >= 44, "minimum cell");
                check(caption >= .75f && caption <= 1.25f && caption >= previousCaption,
                      "caption follows cell with readability bounds");
                check(overlay <= cell - 2 * gutter, "overlay fits preview");
                check(FileGallerySizing.iconInsetDp(cell) * 2 < cell - 2 * gutter,
                      "fallback icon fits preview");
                previousColumns = columns;
                previousCaption = caption;
            }
        }
        check(FileGallerySizing.columns(360, 0) == 8, "phone dense grid");
        check(FileGallerySizing.columns(360, 99) == 1, "phone full width");
        check(FileGallerySizing.captionLines(44) == 1, "dense single line");
        check(FileGallerySizing.captionLines(144) == 2, "normal two lines");
        check(FileGallerySizing.clampListZoom(100) == 2.5f, "list cap");
        check(FileGallerySizing.clampListZoom(0) == .65f, "list min");
        check(FileGallerySizing.clampListZoom(Float.NaN) == 1f, "corrupt preference fallback");
        System.out.println(checks + " sizing assertions passed");
    }
}
