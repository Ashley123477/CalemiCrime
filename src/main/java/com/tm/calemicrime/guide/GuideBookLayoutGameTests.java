package com.tm.calemicrime.guide;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Pure geometry tests for the guide screen's viewport, scrolling, and scrollbar calculations.
 * These run the exact math the client uses (scroll clamps, visible row ranges, reachability,
 * thumb placement, drag inversion, wrap widths, region disjointness) without rendering anything,
 * so layout regressions fail here instead of showing up as clipped or unreachable UI in game.
 */
@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GuideBookLayoutGameTests {

    private GuideBookLayoutGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void listScrollBoundsClampSafely(GameTestHelper helper) {
        helper.assertValueEqual(GuideBookLayout.maxListScroll(0), 0, "Empty list must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxListScroll(1), 0, "Single row must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxListScroll(7), 0,
                "Seven rows (112px) fit the 144px viewport and must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxListScroll(9), 0,
                "Nine rows (144px) exactly fill the viewport and must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxListScroll(10), 10 * GuideBookLayout.LIST_SLOT_HEIGHT
                - GuideBookLayout.viewportHeight(),
                "Ten rows must overflow by exactly rows*slot - viewport");
        helper.assertValueEqual(GuideBookLayout.maxListScroll(12), 12 * GuideBookLayout.LIST_SLOT_HEIGHT
                - GuideBookLayout.viewportHeight(),
                "Twelve rows must overflow by exactly rows*slot - viewport");

        helper.assertValueEqual(GuideBookLayout.clampListScroll(-50, 12), 0, "Negative scroll must clamp to zero");
        helper.assertValueEqual(GuideBookLayout.clampListScroll(9999, 12), GuideBookLayout.maxListScroll(12),
                "Oversized scroll must clamp to the maximum");
        helper.assertValueEqual(GuideBookLayout.clampListScroll(36, 12), 36, "Valid scroll must pass through");
        helper.assertValueEqual(GuideBookLayout.clampListScroll(500, 0), 0, "Empty list must clamp any scroll to zero");

        List<Integer> positions = GuideBookLayout.listScrollPositions(12);
        helper.assertValueEqual(positions.get(0), 0, "Scroll positions must start at the top");
        helper.assertValueEqual(positions.get(positions.size() - 1), GuideBookLayout.maxListScroll(12),
                "Scroll positions must end at the clamped maximum");
        for (int position : positions) {
            helper.assertTrue(position >= 0 && position <= GuideBookLayout.maxListScroll(12),
                    "Scroll position " + position + " escaped the bounds");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void allCannabisEntriesAreReachableByScrolling(GameTestHelper helper) {
        // The shipped cannabis category has exactly 12 entries; every one of them must be
        // visible for at least one reachable scroll offset.
        int entries = 12;
        List<Integer> reached = GuideBookLayout.reachableListRows(entries);
        helper.assertValueEqual(reached.size(), entries, "Not every list entry is reachable by scrolling");
        for (int index = 0; index < entries; index++) {
            helper.assertTrue(reached.contains(index), "Entry " + index + " is unreachable");
        }

        int maxVisible = 0;
        for (int scroll : GuideBookLayout.listScrollPositions(entries)) {
            int first = GuideBookLayout.listFirstVisible(scroll, entries);
            int last = GuideBookLayout.listLastVisible(scroll, entries);
            helper.assertTrue(first >= 0 && first < entries, "First visible row " + first + " out of bounds at scroll " + scroll);
            helper.assertTrue(last >= 0 && last < entries, "Last visible row " + last + " out of bounds at scroll " + scroll);
            helper.assertTrue(first <= last, "Visible range inverted at scroll " + scroll);
            helper.assertTrue(last - first + 1 <= GuideBookLayout.viewportHeight() / GuideBookLayout.LIST_SLOT_HEIGHT + 1,
                    "More rows visible than the viewport can hold at scroll " + scroll);
            maxVisible = Math.max(maxVisible, last - first + 1);
        }
        helper.assertTrue(maxVisible >= GuideBookLayout.viewportHeight() / GuideBookLayout.LIST_SLOT_HEIGHT,
                "The viewport shows fewer full rows than it should");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void contentScrollBoundsForVariableHeights(GameTestHelper helper) {
        // Content is laid out as variable-height blocks; the screen passes the total pixel
        // height, so the scroll math must be height-generic.
        int viewport = GuideBookLayout.viewportHeight();
        helper.assertValueEqual(GuideBookLayout.maxContentScroll(0), 0, "Empty page must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxContentScroll(viewport), 0, "Exact-fit page must not scroll");
        helper.assertValueEqual(GuideBookLayout.maxContentScroll(viewport + 1), 1, "One extra pixel must scroll by one pixel");
        helper.assertValueEqual(GuideBookLayout.maxContentScroll(viewport + 96), 96,
                "Max scroll must be total height minus viewport");

        int tall = viewport + 96;
        helper.assertValueEqual(GuideBookLayout.clampContentScroll(-99, tall), 0,
                "Negative content scroll must clamp to zero");
        helper.assertValueEqual(GuideBookLayout.clampContentScroll(9999, tall), 96,
                "Oversized content scroll must clamp to the maximum");
        helper.assertValueEqual(GuideBookLayout.clampContentScroll(40, tall), 40,
                "Valid content scroll must pass through");
        helper.assertValueEqual(GuideBookLayout.clampContentScroll(999, viewport), 0,
                "Fitting page must clamp any scroll to zero");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void scrollbarThumbMathAndDragRoundTrip(GameTestHelper helper) {
        int trackTop = GuideBookLayout.VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();

        // 12 list rows: 192px of content in a 144px track.
        int contentH = GuideBookLayout.listHeight(12);
        int maxScroll = GuideBookLayout.maxListScroll(12);
        int thumbH = GuideBookLayout.thumbHeight(trackH, contentH);
        helper.assertTrue(thumbH >= GuideBookLayout.MIN_THUMB_HEIGHT, "Thumb must stay grabbable");
        helper.assertTrue(thumbH < trackH, "Thumb must be shorter than the track when scrolling");
        // Thumb proportional to the visible share: 144/192 of the track.
        helper.assertValueEqual(thumbH, trackH * trackH / contentH, "Thumb height must scale with the visible share");

        // Thumb sits at the track ends for the scroll extremes.
        helper.assertValueEqual(GuideBookLayout.thumbY(0, maxScroll, trackTop, trackH, thumbH), trackTop,
                "Thumb must start at the track top");
        helper.assertValueEqual(GuideBookLayout.thumbY(maxScroll, maxScroll, trackTop, trackH, thumbH),
                trackTop + (trackH - thumbH), "Thumb must end at the track bottom");

        // Dragging the thumb back through the track must recover the scroll position
        // (integer math may lose a pixel, never more).
        for (int scroll = 0; scroll <= maxScroll; scroll += 4) {
            int thumbY = GuideBookLayout.thumbY(scroll, maxScroll, trackTop, trackH, thumbH);
            int recovered = GuideBookLayout.scrollAt(thumbY, maxScroll, trackTop, trackH, thumbH);
            helper.assertTrue(Math.abs(recovered - scroll) <= 1,
                    "Drag round trip drifted at scroll " + scroll + " -> " + recovered);
        }
        // Dragging outside the track clamps to the extremes.
        helper.assertValueEqual(GuideBookLayout.scrollAt(0, maxScroll, trackTop, trackH, thumbH), 0,
                "Dragging above the track must clamp to the top");
        helper.assertValueEqual(GuideBookLayout.scrollAt(trackTop + trackH + 50, maxScroll, trackTop, trackH, thumbH),
                maxScroll, "Dragging below the track must clamp to the bottom");
        helper.assertValueEqual(GuideBookLayout.scrollAt(9999, 0, trackTop, trackH, trackH), 0,
                "A non-scrolling track must never produce scroll");

        // A huge page keeps a minimum-size thumb that still covers the whole track.
        int tinyThumb = GuideBookLayout.thumbHeight(trackH, trackH * 50);
        helper.assertValueEqual(tinyThumb, GuideBookLayout.MIN_THUMB_HEIGHT, "Thumb must never shrink below the minimum");
        helper.assertValueEqual(GuideBookLayout.thumbY(1, 1, trackTop, trackH, trackH), trackTop,
                "A full-track thumb (content ~= viewport) must sit at the top");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void panelRegionsNeverOverlap(GameTestHelper helper) {
        // Vertical stack: title bar, shared viewport, fixed bottom row, panel edge.
        helper.assertTrue(GuideBookLayout.VIEWPORT_TOP > GuideBookLayout.TITLE_BAR_HEIGHT,
                "The viewport must start below the title bar");
        helper.assertTrue(GuideBookLayout.VIEWPORT_BOTTOM + 2 <= GuideBookLayout.BOTTOM_ROW_TOP,
                "The viewport must leave a gap above the fixed bottom controls");
        helper.assertTrue(GuideBookLayout.BOTTOM_ROW_TOP + GuideBookLayout.BOTTOM_ROW_HEIGHT + 2 <= GuideBookLayout.SIZE_Y,
                "The bottom control row must fit inside the panel");

        // Left navigation column and its scrollbar.
        helper.assertTrue(GuideBookLayout.LIST_X + GuideBookLayout.LIST_WIDTH < GuideBookLayout.PANEL_WIDTH,
                "The entry list must stay inside the navigation column");
        helper.assertTrue(GuideBookLayout.LIST_SCROLLBAR_X >= GuideBookLayout.LIST_X + GuideBookLayout.LIST_WIDTH,
                "The list scrollbar must not cover the entry rows");
        helper.assertTrue(GuideBookLayout.LIST_SCROLLBAR_X + GuideBookLayout.SCROLLBAR_WIDTH <= GuideBookLayout.PANEL_WIDTH,
                "The list scrollbar must stay inside the navigation column");

        // Right content pane and its scrollbar.
        helper.assertTrue(GuideBookLayout.CONTENT_X >= GuideBookLayout.PANEL_WIDTH,
                "The content pane must start at or after the navigation column");
        helper.assertTrue(GuideBookLayout.contentRight() + GuideBookLayout.MARGIN <= GuideBookLayout.SIZE_X,
                "Content text must end inside the panel with its right margin");
        helper.assertTrue(GuideBookLayout.CONTENT_SCROLLBAR_X >= GuideBookLayout.contentRight(),
                "The content scrollbar must not cover the text");
        helper.assertTrue(GuideBookLayout.CONTENT_SCROLLBAR_X + GuideBookLayout.SCROLLBAR_WIDTH <= GuideBookLayout.SIZE_X,
                "The content scrollbar must stay inside the panel");

        // Fixed bottom-row buttons: Back (left), prev/next (right), no overlaps.
        helper.assertTrue(GuideBookLayout.PREV_BUTTON_X >= GuideBookLayout.LIST_X + GuideBookLayout.BACK_BUTTON_WIDTH + 4,
                "The prev button must not overlap the Back button");
        helper.assertTrue(GuideBookLayout.NEXT_BUTTON_X >= GuideBookLayout.PREV_BUTTON_X + GuideBookLayout.NAV_BUTTON_WIDTH + 2,
                "The next button must not overlap the prev button");
        helper.assertTrue(GuideBookLayout.NEXT_BUTTON_X + GuideBookLayout.NAV_BUTTON_WIDTH <= GuideBookLayout.SIZE_X - 4,
                "The next button must stay inside the panel");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void wrapWidthMathStaysInsideTheContentPane(GameTestHelper helper) {
        helper.assertValueEqual(GuideBookLayout.wrapWidth(0), GuideBookLayout.CONTENT_WIDTH,
                "A line with no indent must use the full content width");
        helper.assertValueEqual(GuideBookLayout.wrapWidth(100), GuideBookLayout.CONTENT_WIDTH - 100,
                "Indented lines must lose exactly their text offset");
        helper.assertValueEqual(GuideBookLayout.wrapWidth(GuideBookLayout.CONTENT_WIDTH - 10), GuideBookLayout.MIN_WRAP_WIDTH,
                "Extreme indentation must fall back to the minimum wrap width");
        helper.assertValueEqual(GuideBookLayout.wrapWidth(10_000), GuideBookLayout.MIN_WRAP_WIDTH,
                "A hostile offset must not produce a negative wrap width");

        helper.assertValueEqual(GuideBookLayout.textX(0, false, 0), 0, "Plain text starts at the pane origin");
        helper.assertValueEqual(GuideBookLayout.textX(0, true, 0), GuideBookLayout.ICON_RESERVE,
                "Item lines must reserve the icon column");
        helper.assertValueEqual(GuideBookLayout.textX(4, true, 15), 4 + GuideBookLayout.ICON_RESERVE + 15,
                "Indent, icon reserve, and marker width must all accumulate");
        helper.assertTrue(GuideBookLayout.wrapWidth(GuideBookLayout.textX(4, true, 15)) >= GuideBookLayout.MIN_WRAP_WIDTH,
                "Even a fully indented, iconned line must keep a usable wrap width");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void smallListsFitWithoutScrolling(GameTestHelper helper) {
        int rows = 7;
        helper.assertValueEqual(GuideBookLayout.maxListScroll(rows), 0, "Seven rows fit and must not scroll");
        helper.assertValueEqual(GuideBookLayout.listFirstVisible(0, rows), 0, "First row must be visible at the top");
        helper.assertValueEqual(GuideBookLayout.listLastVisible(0, rows), rows - 1,
                "The last row of a fitting list must be visible at the top");
        helper.assertValueEqual(GuideBookLayout.reachableListRows(rows).size(), rows,
                "Every row of a fitting list must be reachable");

        helper.assertValueEqual(GuideBookLayout.listFirstVisible(0, 0), -1, "Empty list has no first row");
        helper.assertValueEqual(GuideBookLayout.listLastVisible(0, 0), -1, "Empty list has no last row");

        // Sequence rows must fit the content pane for the maximum item count.
        int maxItems = GuideBlock.MAX_SEQUENCE_ITEMS;
        int maxSequenceWidth = maxItems * GuideBookLayout.SEQ_SLOT_SIZE
                + (maxItems - 1) * GuideBookLayout.SEQ_SLOT_GAP;
        helper.assertTrue(maxSequenceWidth <= GuideBookLayout.CONTENT_WIDTH,
                "The widest allowed sequence row must fit the content pane");
        helper.succeed();
    }
}
