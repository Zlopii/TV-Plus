// TV-Plus · Built by Zlopii
package androidx.leanback;

/** The grid of the leanback library looks its settings up here. None of them is set from a layout, so all stay at their defaults. */
public final class R {
    private R() { }
    public static final class styleable {
        private styleable() { }
        private static final int GRAVITY = android.R.attr.gravity, ACROSS = android.R.attr.horizontalSpacing, DOWN = android.R.attr.verticalSpacing;
        public static int[] lbBaseGridView = {0, 0, 0, 0, 0, 0, GRAVITY, ACROSS, DOWN};
        public static int lbBaseGridView_focusOutFront = 0, lbBaseGridView_focusOutEnd = 1, lbBaseGridView_focusOutSideStart = 2, lbBaseGridView_focusOutSideEnd = 3,
                lbBaseGridView_horizontalMargin = 4, lbBaseGridView_verticalMargin = 5, lbBaseGridView_android_gravity = 6, lbBaseGridView_android_horizontalSpacing = 7, lbBaseGridView_android_verticalSpacing = 8;
        public static int[] lbHorizontalGridView = {0, 0}, lbVerticalGridView = {0, 0};
        public static int lbHorizontalGridView_rowHeight = 0, lbHorizontalGridView_numberOfRows = 1, lbVerticalGridView_columnWidth = 0, lbVerticalGridView_numberOfColumns = 1;
    }
}
