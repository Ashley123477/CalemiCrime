package com.tm.calemicrime.guide;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure geometry for the guide screen's fixed-size panel. */
public final class GuideBookLayout {

    // Panel size.
    public static final int SIZE_X = 340;
    public static final int SIZE_Y = 192;

    // Title bar.
    public static final int TITLE_BAR_HEIGHT = 20;

    // Fixed bottom control row
    public static final int BOTTOM_ROW_HEIGHT = 16;
    public static final int BOTTOM_ROW_TOP = SIZE_Y - 4 - BOTTOM_ROW_HEIGHT;
    public static final int BACK_BUTTON_WIDTH = 64;
    public static final int NAV_BUTTON_WIDTH = 24;
    public static final int NAV_BUTTON_GAP = 4;
    public static final int NAV_BUTTON_RIGHT_MARGIN = 4;
    public static final int PREV_BUTTON_X = SIZE_X - NAV_BUTTON_RIGHT_MARGIN
            - 2 * NAV_BUTTON_WIDTH - NAV_BUTTON_GAP;
    public static final int NEXT_BUTTON_X = SIZE_X - NAV_BUTTON_RIGHT_MARGIN - NAV_BUTTON_WIDTH;

    public static final int VIEWPORT_TOP = TITLE_BAR_HEIGHT + 4;
    public static final int VIEWPORT_BOTTOM = BOTTOM_ROW_TOP - 4;

    // Left navigation column: compact rows with a breathing gap between them.
    public static final int PANEL_WIDTH = 100;
    public static final int LIST_X = 5;
    public static final int LIST_WIDTH = PANEL_WIDTH - 10;
    public static final int LIST_ROW_HEIGHT = 13;
    public static final int LIST_ROW_GAP = 3;
    public static final int LIST_SLOT_HEIGHT = LIST_ROW_HEIGHT + LIST_ROW_GAP;

    // Thin scrollbars, kept clear of rows and text.
    public static final int SCROLLBAR_WIDTH = 3;
    public static final int LIST_SCROLLBAR_X = PANEL_WIDTH - SCROLLBAR_WIDTH - 1;
    public static final int CONTENT_SCROLLBAR_X = SIZE_X - SCROLLBAR_WIDTH - 3;

    // Right reading pane.
    public static final int MARGIN = 10;
    public static final int CONTENT_X = PANEL_WIDTH + MARGIN;
    public static final int CONTENT_WIDTH = SIZE_X - PANEL_WIDTH - 2 * MARGIN;
    public static final int LINE_HEIGHT = 12;
    public static final int ICON_RESERVE = 22;
    public static final int MIN_WRAP_WIDTH = 16;

    // Icon-sequence rows (process visuals: seed -> plant -> ... ).
    public static final int SEQ_SLOT_SIZE = 16;
    public static final int SEQ_SLOT_GAP = 12;

    // Scroll step sizes.
    public static final int LIST_WHEEL_STEP = 2 * LIST_SLOT_HEIGHT;
    public static final int CONTENT_WHEEL_STEP = 3 * LINE_HEIGHT;
    public static final int MIN_THUMB_HEIGHT = 10;

    private GuideBookLayout() {
    }

    /** Height of the shared scroll viewport, in pixels. */
    public static int viewportHeight() {
        return VIEWPORT_BOTTOM - VIEWPORT_TOP;
    }

    public static int contentRight() {
        return CONTENT_X + CONTENT_WIDTH;
    }


    public static int maxScroll(int contentHeight) {
        return Math.max(0, contentHeight - viewportHeight());
    }

    /** Clamps a scroll offset to {@code [0, maxScroll(contentHeight)]}. */
    public static int clampScroll(int scroll, int contentHeight) {
        return Math.min(Math.max(0, scroll), maxScroll(contentHeight));
    }


    /** Total pixel height of {@code rowCount} list rows. */
    public static int listHeight(int rowCount) {
        return Math.max(0, rowCount) * LIST_SLOT_HEIGHT;
    }

    public static int maxListScroll(int rowCount) {
        return maxScroll(listHeight(rowCount));
    }

    /** Clamps a list scroll offset to {@code [0, maxListScroll(rowCount)]}. */
    public static int clampListScroll(int scroll, int rowCount) {
        return clampScroll(scroll, listHeight(rowCount));
    }

    /** First row whose slot intersects the viewport at the given. */
    public static int listFirstVisible(int scroll, int rowCount) {
        if (rowCount <= 0) return -1;
        int s = clampListScroll(scroll, rowCount);
        int first = Math.floorDiv(s - LIST_SLOT_HEIGHT, LIST_SLOT_HEIGHT) + 1;
        return Math.min(Math.max(0, first), rowCount - 1);
    }

    /** Last row whose slot intersects the viewport at the given. */
    public static int listLastVisible(int scroll, int rowCount) {
        if (rowCount <= 0) return -1;
        int s = clampListScroll(scroll, rowCount);
        int last = (viewportHeight() + s - 1) / LIST_SLOT_HEIGHT;
        return Math.min(Math.max(0, last), rowCount - 1);
    }

    /** Every scroll offset the mouse wheel can reach. */
    public static List<Integer> listScrollPositions(int rowCount) {
        List<Integer> positions = new ArrayList<>();
        int max = maxListScroll(rowCount);
        for (int s = 0; s <= max; s += LIST_WHEEL_STEP) {
            positions.add(s);
        }
        if (max % LIST_WHEEL_STEP != 0) {
            positions.add(max);
        }
        return positions;
    }

    public static List<Integer> reachableListRows(int rowCount) {
        Set<Integer> reached = new LinkedHashSet<>();
        for (int scroll : listScrollPositions(rowCount)) {
            for (int row = listFirstVisible(scroll, rowCount); row <= listLastVisible(scroll, rowCount); row++) {
                reached.add(row);
            }
        }
        return List.copyOf(reached);
    }


    /** Maximum content scroll offset for a page of the given total pixel height. */
    public static int maxContentScroll(int totalHeight) {
        return maxScroll(totalHeight);
    }

    /** Clamps a content scroll offset to [0, maxContentScroll(totalHeight)]. */
    public static int clampContentScroll(int scroll, int totalHeight) {
        return clampScroll(scroll, totalHeight);
    }


    /** Thumb height for a scrollbar track. */
    public static int thumbHeight(int trackHeight, int contentHeight) {
        if (contentHeight <= trackHeight) return trackHeight;
        return Math.max(MIN_THUMB_HEIGHT, (trackHeight * trackHeight) / contentHeight);
    }

    /** Thumb top offset for the given scroll position. */
    public static int thumbY(int scroll, int maxScroll, int trackTop, int trackHeight, int thumbH) {
        if (maxScroll <= 0) return trackTop;
        return trackTop + ((trackHeight - thumbH) * scroll) / maxScroll;
    }

    public static int scrollAt(int desiredThumbTop, int maxScroll, int trackTop, int trackHeight, int thumbH) {
        if (maxScroll <= 0) return 0;
        int usable = trackHeight - thumbH;
        if (usable <= 0) return maxScroll;
        int offset = Math.max(0, Math.min(usable, desiredThumbTop - trackTop));
        return (offset * maxScroll) / usable;
    }


    /** Wrap width for a line whose text starts at panel-x offset textX. */
    public static int wrapWidth(int textX) {
        return Math.max(MIN_WRAP_WIDTH, CONTENT_WIDTH - textX);
    }

    /** Text x-offset for a content line. */
    public static int textX(int indent, boolean hasIcon, int markerWidth) {
        return indent + (hasIcon ? ICON_RESERVE : 0) + markerWidth;
    }
}
