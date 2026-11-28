package com.tm.calemicrime.client.screen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tm.calemicrime.api.screen.ScreenBase;
import com.tm.calemicrime.api.screen.widget.FlatButton;
import com.tm.calemicrime.api.screen.widget.GuideListRowButton;
import com.tm.calemicrime.guide.GuideBook;
import com.tm.calemicrime.guide.GuideBookData;
import com.tm.calemicrime.guide.GuideBlock;
import com.tm.calemicrime.guide.GuideBookLayout;
import com.tm.calemicrime.guide.GuideCategory;
import com.tm.calemicrime.guide.GuideEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.tm.calemicrime.guide.GuideBookLayout.BOTTOM_ROW_HEIGHT;
import static com.tm.calemicrime.guide.GuideBookLayout.BOTTOM_ROW_TOP;
import static com.tm.calemicrime.guide.GuideBookLayout.CONTENT_SCROLLBAR_X;
import static com.tm.calemicrime.guide.GuideBookLayout.CONTENT_WHEEL_STEP;
import static com.tm.calemicrime.guide.GuideBookLayout.CONTENT_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.CONTENT_X;
import static com.tm.calemicrime.guide.GuideBookLayout.LIST_SCROLLBAR_X;
import static com.tm.calemicrime.guide.GuideBookLayout.LIST_SLOT_HEIGHT;
import static com.tm.calemicrime.guide.GuideBookLayout.LIST_WHEEL_STEP;
import static com.tm.calemicrime.guide.GuideBookLayout.LIST_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.LIST_X;
import static com.tm.calemicrime.guide.GuideBookLayout.LINE_HEIGHT;
import static com.tm.calemicrime.guide.GuideBookLayout.PANEL_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.PREV_BUTTON_X;
import static com.tm.calemicrime.guide.GuideBookLayout.SCROLLBAR_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.SEQ_SLOT_GAP;
import static com.tm.calemicrime.guide.GuideBookLayout.SEQ_SLOT_SIZE;
import static com.tm.calemicrime.guide.GuideBookLayout.SIZE_X;
import static com.tm.calemicrime.guide.GuideBookLayout.SIZE_Y;
import static com.tm.calemicrime.guide.GuideBookLayout.TITLE_BAR_HEIGHT;
import static com.tm.calemicrime.guide.GuideBookLayout.VIEWPORT_BOTTOM;
import static com.tm.calemicrime.guide.GuideBookLayout.VIEWPORT_TOP;
import static com.tm.calemicrime.guide.GuideBookLayout.BACK_BUTTON_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.NAV_BUTTON_WIDTH;
import static com.tm.calemicrime.guide.GuideBookLayout.NEXT_BUTTON_X;

import org.lwjgl.glfw.GLFW;

/**
 * The reader UI for the data-driven guide book. Text-first and generic: it renders whatever
 * categories the loaded book defines, with no knowledge of any particular content area.
 *
 * <p>All geometry comes from {@link GuideBookLayout}: the left table of contents is a scrollable
 * viewport of compact custom rows (clipped to the viewport, with a clear active state), and the
 * right reading pane lays out variable-height blocks (headings, paragraphs, bullets, callouts,
 * item blocks, icon sequences) with per-block backgrounds, wrapping, and its own clipped
 * scrolling viewport. Both panes have working scrollbars (click to page, drag the thumb) and
 * mouse-wheel scrolling for the region under the cursor; Up/Down and PageUp/PageDown scroll the
 * active region.
 *
 * <p>Wrapped lines are kept as {@link FormattedCharSequence}s and drawn through
 * {@code GuiGraphics.drawString(Font, FormattedCharSequence, ...)} so formatting and
 * localization survive the wrap. As an in-world manual it renders no vanilla screen background:
 * the world stays visible (unblurred) behind the panel.
 */
public class GuideBookScreen extends ScreenBase {

    // Palette: dark manual panel with a warm accent; content styles are clearly distinct.
    private static final int PANEL_COLOR = 0xEA1C1C24;
    private static final int BORDER_COLOR = 0xFF4A4A58;
    private static final int DIVIDER_COLOR = 0xFF33333F;
    private static final int TITLE_BAR_FROM = 0xFF262630;
    private static final int TITLE_BAR_TO = 0xFF1E1E26;
    private static final int TITLE_COLOR = 0xFFF0E8D8;
    private static final int COLOR_HEADING = 0xFFF0E0B8;
    private static final int COLOR_HEADING_RULE = 0xFF4A4A58;
    private static final int COLOR_TEXT = 0xFFC9C9D2;
    private static final int COLOR_DIM = 0xFF8A8A98;
    private static final int COLOR_TIP_BG = 0xFF1E2A1A;
    private static final int COLOR_TIP_BAR = 0xFF66CC66;
    private static final int COLOR_TIP_TEXT = 0xFFCCE8C0;
    private static final int COLOR_WARNING_BG = 0xFF2A1E1E;
    private static final int COLOR_WARNING_BAR = 0xFFCC6666;
    private static final int COLOR_WARNING_TEXT = 0xFFE8C0C0;
    private static final int COLOR_SLOT_BG = 0xFF12121A;
    private static final int COLOR_SLOT_BORDER = 0xFF3A3A48;
    private static final int COLOR_TRACK = 0xFF2E2E3A;
    private static final int COLOR_THUMB = 0xFF9A9AA8;

    private static final int STYLE_PLAIN = 0;
    private static final int STYLE_TIP = 1;
    private static final int STYLE_WARNING = 2;

    private enum View { HOME, CATEGORY, ENTRY }

    private enum DragTarget { NONE, LIST, CONTENT }

    private View view = View.HOME;
    private String categoryId = "";
    private String entryId = "";
    private int pageIndex;
    private int listScroll;
    private int contentScroll;
    private double scrollAccumulator;
    private double lastMouseX;
    private double lastMouseY;
    private DragTarget dragTarget = DragTarget.NONE;
    private int dragGrabOffset;

    private List<GuideSegment> segments = List.of();
    private int layoutHeight;
    private String layoutKey = "";
    private GuideBook displayedBook;

    public GuideBookScreen(Player player, InteractionHand hand) {
        super(player, hand);
    }

    @Override
    protected int getGuiSizeX() {
        return SIZE_X;
    }

    @Override
    protected int getGuiSizeY() {
        return SIZE_Y;
    }

    @Override
    protected boolean canCloseWithInvKey() {
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        GuideBook received = GuideBookData.clientBook();
        if (received == displayedBook) return;
        displayedBook = received;
        layoutKey = "";
        if (view != View.HOME && currentCategory() == null) {
            goHome();
        } else if (view == View.ENTRY && currentEntry().isEmpty()) {
            backToCategory();
        } else {
            pageIndex = currentEntry().map(entry -> Math.min(pageIndex, entry.pages().size() - 1)).orElse(0);
            refresh();
        }
    }

    /**
     * The guide is an in-world manual: the world behind it stays fully visible. The vanilla
     * {@code Screen.renderBackground} call (blur + darkening) is deliberately skipped here only.
     */
    @Override
    protected void renderScreenBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Intentionally empty: no blurred/darkened world behind the guide panel.
    }

    @Override
    protected void init() {
        super.init();
        displayedBook = GuideBookData.clientBook();
        int x = getScreenX();
        int y = getScreenY();
        // Keyboard scrolling targets the region the cursor is in; default to the reading pane.
        lastMouseX = x + CONTENT_X;
        lastMouseY = y + (VIEWPORT_TOP + VIEWPORT_BOTTOM) / 2;

        int viewportTop = y + VIEWPORT_TOP;
        int viewportBottom = y + VIEWPORT_BOTTOM;
        int bottomY = y + BOTTOM_ROW_TOP;

        if (view == View.ENTRY) {
            ensureLayout();
        }
        listScroll = GuideBookLayout.clampListScroll(listScroll, currentRows());

        // Table of contents (all views; the active entry is highlighted in the entry view).
        for (int index = 0; index < currentRows(); index++) {
            final int rowIndex = index;
            int slotY = viewportTop + index * LIST_SLOT_HEIGHT - listScroll;
            if (slotY + GuideBookLayout.LIST_ROW_HEIGHT <= viewportTop || slotY >= viewportBottom) {
                continue;
            }
            addRenderableWidget(rowButton(x + LIST_X, slotY, rowIndex, this::onRowClicked,
                    viewportTop, viewportBottom));
        }

        if (view == View.CATEGORY) {
            addRenderableWidget(new FlatButton(x + LIST_X, bottomY, LIST_WIDTH, BOTTOM_ROW_HEIGHT,
                    Component.translatable("gui.calemicrime.guide.home"), (btn) -> goHome()));
        } else if (view == View.ENTRY) {
            addRenderableWidget(new FlatButton(x + LIST_X, bottomY, BACK_BUTTON_WIDTH, BOTTOM_ROW_HEIGHT,
                    Component.translatable("gui.calemicrime.guide.back"), (btn) -> backToCategory()));
            int pageCount = currentEntry().map(entry -> entry.pages().size()).orElse(1);
            if (pageIndex > 0) {
                addRenderableWidget(new FlatButton(x + PREV_BUTTON_X, bottomY, NAV_BUTTON_WIDTH, BOTTOM_ROW_HEIGHT,
                        Component.translatable("gui.calemicrime.guide.previous"), (btn) -> previousPage()));
            }
            if (pageIndex + 1 < pageCount) {
                addRenderableWidget(new FlatButton(x + NEXT_BUTTON_X, bottomY, NAV_BUTTON_WIDTH, BOTTOM_ROW_HEIGHT,
                        Component.translatable("gui.calemicrime.guide.next"), (btn) -> nextPage()));
            }
        }
    }

    /** Builds a TOC row: compact custom row with truncation + full-title tooltip for long names. */
    private GuideListRowButton rowButton(int x, int y, int index, OnRowPress onPress,
                                         int clipMinY, int clipMaxY) {
        Component full = rowTitle(index);
        boolean selected = view == View.ENTRY && isCurrentRow(index);
        int maxTextWidth = LIST_WIDTH - 12;
        String plain = full.getString(); // resolves the translation: measure what is actually shown
        if (font.width(plain) <= maxTextWidth) {
            return new GuideListRowButton(x, y, LIST_WIDTH, full, null, selected,
                    (btn) -> onPress.onPress(index), x, clipMinY, x + PANEL_WIDTH, clipMaxY);
        }
        String truncated = font.plainSubstrByWidth(plain, Math.max(0, maxTextWidth - font.width("…"))) + "…";
        return new GuideListRowButton(x, y, LIST_WIDTH, Component.literal(truncated), Tooltip.create(full),
                selected, (btn) -> onPress.onPress(index), x, clipMinY, x + PANEL_WIDTH, clipMaxY);
    }

    @FunctionalInterface
    private interface OnRowPress {
        void onPress(int index);
    }

    // ------------------------------------------------------------------
    // Navigation (home -> category -> entry), unchanged flow
    // ------------------------------------------------------------------

    private void onRowClicked(int index) {
        GuideBook book = GuideBookData.clientBook();
        if (view == View.HOME) {
            List<GuideCategory> categories = book.categories();
            if (index < categories.size()) {
                openCategory(categories.get(index).id());
            }
            return;
        }
        GuideCategory category = currentCategory();
        if (category != null && index < category.entries().size()) {
            openEntry(category.entries().get(index).id());
        }
    }

    private void backToCategory() {
        entryId = "";
        view = View.CATEGORY;
        pageIndex = 0;
        contentScroll = 0;
        layoutKey = "";
        refresh();
    }

    private void openCategory(String id) {
        categoryId = id;
        entryId = "";
        view = View.CATEGORY;
        listScroll = 0;
        contentScroll = 0;
        pageIndex = 0;
        layoutKey = "";
        refresh();
    }

    private void openEntry(String id) {
        entryId = id;
        pageIndex = 0;
        contentScroll = 0;
        layoutKey = "";
        view = View.ENTRY;
        refresh();
    }

    private void goHome() {
        view = View.HOME;
        categoryId = "";
        entryId = "";
        pageIndex = 0;
        contentScroll = 0;
        listScroll = 0;
        layoutKey = "";
        refresh();
    }

    private void nextPage() {
        currentEntry().ifPresent(entry -> {
            if (pageIndex + 1 < entry.pages().size()) {
                pageIndex++;
                contentScroll = 0;
                layoutKey = "";
                refresh();
            }
        });
    }

    private void previousPage() {
        if (pageIndex > 0) {
            pageIndex--;
            contentScroll = 0;
            layoutKey = "";
            refresh();
        }
    }

    private void refresh() {
        scrollAccumulator = 0;
        Minecraft.getInstance().setScreen(this);
    }

    // ------------------------------------------------------------------
    // Current view state
    // ------------------------------------------------------------------

    @Nullable
    private GuideCategory currentCategory() {
        if (categoryId.isEmpty()) return null;
        return GuideBookData.clientBook().category(categoryId).orElse(null);
    }

    private Optional<GuideEntry> currentEntry() {
        if (categoryId.isEmpty() || entryId.isEmpty()) return Optional.empty();
        return GuideBookData.clientBook().entry(categoryId, entryId);
    }

    private int currentRows() {
        GuideBook book = GuideBookData.clientBook();
        if (view == View.HOME) return book.categories().size();
        GuideCategory category = currentCategory();
        return category == null ? 0 : category.entries().size();
    }

    private boolean isCurrentRow(int index) {
        if (view != View.ENTRY) return false;
        GuideCategory category = currentCategory();
        return category != null && index < category.entries().size()
                && category.entries().get(index).id().equals(entryId);
    }

    private Component rowTitle(int index) {
        return Component.translatable(rowTitleKey(index));
    }

    private String rowTitleKey(int index) {
        if (view == View.HOME) {
            List<GuideCategory> categories = GuideBookData.clientBook().categories();
            return index < categories.size() ? categories.get(index).titleKey() : "";
        }
        GuideCategory category = currentCategory();
        if (category == null || index >= category.entries().size()) return "";
        return category.entries().get(index).titleKey();
    }

    // ------------------------------------------------------------------
    // Mouse: region-aware wheel, draggable scrollbars
    // ------------------------------------------------------------------

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double amount) {
        int x = getScreenX();
        int y = getScreenY();
        if (mouseX < x || mouseX >= x + SIZE_X || mouseY < y || mouseY >= y + SIZE_Y) {
            return false;
        }
        // Accumulate fractional wheel deltas so small increments (0.25/0.5 notches) still scroll.
        scrollAccumulator += Mth.clamp(amount, -3.0, 3.0);
        // Casting toward zero gives the whole-notch count; the remainder carries over.
        int steps = (int) Mth.clamp(scrollAccumulator, -3.0, 3.0);
        if (steps == 0) return true;
        scrollAccumulator -= steps;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        scrollRegion(view == View.ENTRY && mouseX >= x + PANEL_WIDTH ? DragTarget.CONTENT : DragTarget.LIST, steps);
        return true;
    }

    /** Scrolls the given region by {@code steps} wheel steps, clamped to the content bounds. */
    private void scrollRegion(DragTarget region, int steps) {
        switch (region) {
            case CONTENT -> contentScroll = GuideBookLayout.clampContentScroll(
                    contentScroll - steps * CONTENT_WHEEL_STEP, layoutHeight);
            case LIST -> listScroll = GuideBookLayout.clampListScroll(
                    listScroll - steps * LIST_WHEEL_STEP, currentRows());
            case NONE -> {
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // The TOC scrollbar exists in every view; the content scrollbar only in the entry view.
            if (tryListScrollbarClick(mouseX, mouseY)) return true;
            if (view == View.ENTRY && tryContentScrollbarClick(mouseX, mouseY)) return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double changeX, double changeY) {
        if (button == 0 && dragTarget != DragTarget.NONE) {
            updateDrag(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, changeX, changeY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragTarget != DragTarget.NONE) {
            dragTarget = DragTarget.NONE;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /**
     * Hit-tests the left scrollbar: exactly the drawn track, and the thumb hitbox is exactly the
     * drawn thumb. Clicking the thumb starts a drag; clicking the track pages the list.
     */
    private boolean tryListScrollbarClick(double mouseX, double mouseY) {
        int x = getScreenX();
        int y = getScreenY();
        if (!inside(mouseX, mouseY, x + LIST_SCROLLBAR_X, y + VIEWPORT_TOP,
                x + LIST_SCROLLBAR_X + SCROLLBAR_WIDTH, y + VIEWPORT_BOTTOM)) {
            return false;
        }
        int rows = currentRows();
        int maxScroll = GuideBookLayout.maxListScroll(rows);
        if (maxScroll <= 0) return false;
        int trackTop = y + VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();
        int thumbH = GuideBookLayout.thumbHeight(trackH, GuideBookLayout.listHeight(rows));
        int thumbY = GuideBookLayout.thumbY(listScroll, maxScroll, trackTop, trackH, thumbH);
        if (inside(mouseX, mouseY, x + LIST_SCROLLBAR_X, thumbY, x + LIST_SCROLLBAR_X + SCROLLBAR_WIDTH, thumbY + thumbH)) {
            dragTarget = DragTarget.LIST;
            dragGrabOffset = (int) mouseY - thumbY;
        } else {
            int page = (int) GuideBookLayout.viewportHeight();
            listScroll = GuideBookLayout.clampListScroll(
                    listScroll + (mouseY < thumbY ? -page : page), rows);
        }
        return true;
    }

    private boolean tryContentScrollbarClick(double mouseX, double mouseY) {
        int x = getScreenX();
        int y = getScreenY();
        if (!inside(mouseX, mouseY, x + CONTENT_SCROLLBAR_X, y + VIEWPORT_TOP,
                x + CONTENT_SCROLLBAR_X + SCROLLBAR_WIDTH, y + VIEWPORT_BOTTOM)) {
            return false;
        }
        int maxScroll = GuideBookLayout.maxContentScroll(layoutHeight);
        if (maxScroll <= 0) return false;
        int trackTop = y + VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();
        int thumbH = GuideBookLayout.thumbHeight(trackH, layoutHeight);
        int thumbY = GuideBookLayout.thumbY(contentScroll, maxScroll, trackTop, trackH, thumbH);
        if (inside(mouseX, mouseY, x + CONTENT_SCROLLBAR_X, thumbY, x + CONTENT_SCROLLBAR_X + SCROLLBAR_WIDTH, thumbY + thumbH)) {
            dragTarget = DragTarget.CONTENT;
            dragGrabOffset = (int) mouseY - thumbY;
        } else {
            int page = (int) GuideBookLayout.viewportHeight();
            contentScroll = GuideBookLayout.clampContentScroll(
                    contentScroll + (mouseY < thumbY ? -page : page), layoutHeight);
        }
        return true;
    }

    private void updateDrag(double mouseY) {
        int x = getScreenX();
        int y = getScreenY();
        int trackTop = y + VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();
        if (dragTarget == DragTarget.LIST) {
            int rows = currentRows();
            int maxScroll = GuideBookLayout.maxListScroll(rows);
            int thumbH = GuideBookLayout.thumbHeight(trackH, GuideBookLayout.listHeight(rows));
            listScroll = GuideBookLayout.scrollAt((int) mouseY - dragGrabOffset, maxScroll, trackTop, trackH, thumbH);
        } else if (dragTarget == DragTarget.CONTENT) {
            int maxScroll = GuideBookLayout.maxContentScroll(layoutHeight);
            int thumbH = GuideBookLayout.thumbHeight(trackH, layoutHeight);
            contentScroll = GuideBookLayout.scrollAt((int) mouseY - dragGrabOffset, maxScroll, trackTop, trackH, thumbH);
        }
    }

    private static boolean inside(double px, double py, int minX, int minY, int maxX, int maxY) {
        return px >= minX && py >= minY && px < maxX && py < maxY;
    }

    // ------------------------------------------------------------------
    // Keyboard: Up/Down and PageUp/PageDown scroll the active region
    // ------------------------------------------------------------------

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) return true;
        return handleScrollKey(keyCode);
    }

    private boolean handleScrollKey(int keyCode) {
        boolean up = keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_PAGE_UP;
        boolean down = keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_PAGE_DOWN;
        if (!up && !down) return false;
        boolean page = keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN;
        // The "active" region is the one under the cursor (defaulting to the reading pane).
        boolean overContent = view == View.ENTRY && lastMouseX >= getScreenX() + PANEL_WIDTH;
        DragTarget region = overContent ? DragTarget.CONTENT : DragTarget.LIST;
        int step = page ? GuideBookLayout.viewportHeight()
                : (region == DragTarget.CONTENT ? LINE_HEIGHT : LIST_SLOT_HEIGHT);
        int delta = up ? -step : step;
        if (region == DragTarget.CONTENT) {
            contentScroll = GuideBookLayout.clampContentScroll(contentScroll + delta, layoutHeight);
        } else {
            listScroll = GuideBookLayout.clampListScroll(listScroll + delta, currentRows());
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Background + foreground rendering
    // ------------------------------------------------------------------

    @Override
    protected void drawGuiBackground(PoseStack poseStack, int mouseX, int mouseY) {
        GuiGraphics graphics = getGraphics();
        int x = getScreenX();
        int y = getScreenY();

        // Dark, slightly translucent panel: text stays readable while the world stays visible
        // outside it (and unblurred — see renderScreenBackground).
        graphics.fill(x, y, x + SIZE_X, y + SIZE_Y, PANEL_COLOR);
        graphics.fill(x, y, x + 1, y + SIZE_Y, BORDER_COLOR);
        graphics.fill(x + SIZE_X - 1, y, x + SIZE_X, y + SIZE_Y, BORDER_COLOR);
        graphics.fill(x, y + SIZE_Y - 1, x + SIZE_X, y + SIZE_Y, BORDER_COLOR);
        // Title bar: subtle vertical gradient with a bottom rule.
        graphics.fillGradient(x + 1, y + 1, x + SIZE_X - 1, y + TITLE_BAR_HEIGHT, TITLE_BAR_FROM, TITLE_BAR_TO);
        graphics.fill(x + 1, y + TITLE_BAR_HEIGHT, x + SIZE_X - 1, y + TITLE_BAR_HEIGHT + 1, BORDER_COLOR);
        // Column divider.
        graphics.fill(x + PANEL_WIDTH, y + TITLE_BAR_HEIGHT + 1,
                x + PANEL_WIDTH + 1, y + SIZE_Y - 1, DIVIDER_COLOR);
    }

    @Override
    protected void drawGuiForeground(PoseStack poseStack, int mouseX, int mouseY) {
        GuiGraphics graphics = getGraphics();
        int x = getScreenX();
        int y = getScreenY();

        graphics.drawCenteredString(font, Component.translatable("gui.calemicrime.guide.title"),
                x + SIZE_X / 2, y + 6, TITLE_COLOR);

        GuideBook book = GuideBookData.clientBook();
        if (book.categories().isEmpty()) {
            graphics.drawCenteredString(font, Component.literal("The guide is empty."),
                    x + SIZE_X / 2, y + SIZE_Y / 2, COLOR_DIM);
            return;
        }

        if (view == View.ENTRY) {
            if (currentEntry().isEmpty()) {
                goHome();
                return;
            }
            drawContentViewport(graphics, x, y);
            drawPageIndicator(graphics, x, y);
        }
        drawListScrollbar(graphics, x, y);
        if (view == View.ENTRY) {
            drawContentScrollbar(graphics, x, y);
        }
    }

    /** The reading pane: scissored to the viewport, blocks drawn with their own styling. */
    private void drawContentViewport(GuiGraphics graphics, int x, int y) {
        ensureLayout();
        int top = y + VIEWPORT_TOP;
        int bottom = y + VIEWPORT_BOTTOM;
        int cx = x + CONTENT_X;

        graphics.enableScissor(x + PANEL_WIDTH + 2, top, x + SIZE_X - 2, bottom);
        try {
            for (GuideSegment seg : segments) {
                int segY = top + seg.y() - contentScroll;
                if (segY + seg.height() <= top || segY >= bottom) continue;

                switch (seg.style()) {
                    case STYLE_TIP -> graphics.fill(cx, segY, cx + CONTENT_WIDTH, segY + seg.height(), COLOR_TIP_BG);
                    case STYLE_WARNING -> graphics.fill(cx, segY, cx + CONTENT_WIDTH, segY + seg.height(), COLOR_WARNING_BG);
                    default -> {
                    }
                }
                if (seg.style() != STYLE_PLAIN) {
                    int barColor = seg.style() == STYLE_TIP ? COLOR_TIP_BAR : COLOR_WARNING_BAR;
                    graphics.fill(cx, segY, cx + 3, segY + seg.height(), barColor);
                }

                if (seg.sequence()) {
                    drawSequence(graphics, cx, segY, seg);
                    continue;
                }

                for (int i = 0; i < seg.lines().size(); i++) {
                    GuideLine line = seg.lines().get(i);
                    int lineY = segY + seg.linePad() + i * LINE_HEIGHT;
                    if (lineY + LINE_HEIGHT <= top || lineY >= bottom) continue;

                    if (line.slotIcon() && line.icon() != null) {
                        drawItemSlot(graphics, cx + line.iconX(), lineY);
                        graphics.renderItem(line.icon(), cx + line.iconX(), lineY);
                    }
                    if (line.marker() != null) {
                        int markerColor = seg.style() == STYLE_TIP ? COLOR_TIP_BAR
                                : seg.style() == STYLE_WARNING ? COLOR_WARNING_BAR : line.color();
                        graphics.drawString(font, line.marker(), cx + line.markerX(), lineY + 1, markerColor);
                    }
                    if (line.text() != null) {
                        // Draw the wrapped FormattedCharSequence directly: formatting and
                        // localization survive; never toString() a formatted sequence.
                        graphics.drawString(font, line.text(), cx + line.textX(), lineY + 1, line.color());
                    }
                    if (seg.heading() && i == 0 && line.text() != null) {
                        // Faux-bold: a second pass one pixel right without the drop shadow.
                        graphics.drawString(font, line.text(), cx + line.textX() + 1, lineY + 1, line.color(), false);
                        int ruleY = lineY + LINE_HEIGHT + 2;
                        graphics.fill(cx, ruleY, cx + CONTENT_WIDTH, ruleY + 1, COLOR_HEADING_RULE);
                    }
                }
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void drawSequence(GuiGraphics graphics, int cx, int segY, GuideSegment seg) {
        int slotY = segY + 4;
        int count = seg.slots().size();
        for (int i = 0; i < count; i++) {
            int sx = cx + seg.slotXs().get(i);
            drawItemSlot(graphics, sx, slotY);
            ItemStack stack = seg.slots().get(i);
            if (!stack.isEmpty()) {
                graphics.renderItem(stack, sx, slotY);
            }
            if (i < count - 1) {
                graphics.drawString(font, ">", sx + SEQ_SLOT_SIZE + 4, slotY + 3, COLOR_DIM);
            }
            if (!seg.slotLabels().isEmpty() && i < seg.slotLabels().size()) {
                String label = seg.slotLabels().get(i);
                if (!label.isEmpty()) {
                    int maxLabelWidth = SEQ_SLOT_SIZE + SEQ_SLOT_GAP - 2;
                    if (font.width(label) > maxLabelWidth) {
                        label = font.plainSubstrByWidth(label, Math.max(0, maxLabelWidth));
                    }
                    graphics.drawString(font, label,
                            sx + SEQ_SLOT_SIZE / 2 - font.width(label) / 2, slotY + SEQ_SLOT_SIZE + 3, COLOR_DIM);
                }
            }
        }
    }

    /** A 16x16 inventory-style slot box behind an item icon. */
    private void drawItemSlot(GuiGraphics graphics, int sx, int sy) {
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, COLOR_SLOT_BG);
        graphics.fill(sx - 1, sy - 1, sx + 17, sy, COLOR_SLOT_BORDER);
        graphics.fill(sx - 1, sy + 16, sx + 17, sy + 17, COLOR_SLOT_BORDER);
        graphics.fill(sx - 1, sy - 1, sx, sy + 17, COLOR_SLOT_BORDER);
        graphics.fill(sx + 16, sy - 1, sx + 17, sy + 17, COLOR_SLOT_BORDER);
    }

    private void drawListScrollbar(GuiGraphics graphics, int x, int y) {
        int rows = currentRows();
        int maxScroll = GuideBookLayout.maxListScroll(rows);
        if (maxScroll <= 0) return;
        int trackTop = y + VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();
        int thumbH = GuideBookLayout.thumbHeight(trackH, GuideBookLayout.listHeight(rows));
        int thumbY = GuideBookLayout.thumbY(listScroll, maxScroll, trackTop, trackH, thumbH);
        int sx = x + LIST_SCROLLBAR_X;
        graphics.fill(sx, trackTop, sx + SCROLLBAR_WIDTH, trackTop + trackH, COLOR_TRACK);
        graphics.fill(sx, thumbY, sx + SCROLLBAR_WIDTH, thumbY + thumbH, COLOR_THUMB);
    }

    private void drawContentScrollbar(GuiGraphics graphics, int x, int y) {
        int maxScroll = GuideBookLayout.maxContentScroll(layoutHeight);
        if (maxScroll <= 0) return;
        int trackTop = y + VIEWPORT_TOP;
        int trackH = GuideBookLayout.viewportHeight();
        int thumbH = GuideBookLayout.thumbHeight(trackH, layoutHeight);
        int thumbY = GuideBookLayout.thumbY(contentScroll, maxScroll, trackTop, trackH, thumbH);
        int sx = x + CONTENT_SCROLLBAR_X;
        graphics.fill(sx, trackTop, sx + SCROLLBAR_WIDTH, trackTop + trackH, COLOR_TRACK);
        graphics.fill(sx, thumbY, sx + SCROLLBAR_WIDTH, thumbY + thumbH, COLOR_THUMB);
    }

    private void drawPageIndicator(GuiGraphics graphics, int x, int y) {
        int pageCount = currentEntry().map(entry -> entry.pages().size()).orElse(1);
        if (pageCount <= 1) return;
        String pageInfo = (Math.min(pageIndex, pageCount - 1) + 1) + " / " + pageCount;
        int gapLeft = x + LIST_X + BACK_BUTTON_WIDTH + 4;
        int gapRight = x + PREV_BUTTON_X - 4;
        graphics.drawCenteredString(font, pageInfo, x + (gapLeft + gapRight) / 2,
                y + BOTTOM_ROW_TOP + (BOTTOM_ROW_HEIGHT - 9) / 2, COLOR_DIM);
    }

    // ------------------------------------------------------------------
    // Page layout: variable-height blocks with cumulative offsets
    // ------------------------------------------------------------------

    /**
     * Builds (and caches) the block layout for the current page. Wrapped pieces stay
     * {@link FormattedCharSequence}s so the render pass can hand them straight to
     * {@code GuiGraphics.drawString}. All offsets are computed from the content pane width,
     * never from hard-coded screen coordinates.
     */
    private void ensureLayout() {
        Optional<GuideEntry> entryOpt = currentEntry();
        if (entryOpt.isEmpty()) {
            segments = List.of();
            layoutHeight = 0;
            layoutKey = "";
            return;
        }
        GuideEntry entry = entryOpt.get();
        int page = Math.min(pageIndex, entry.pages().size() - 1);
        String key = entry.id() + ":" + page;
        if (key.equals(layoutKey)) {
            contentScroll = GuideBookLayout.clampContentScroll(contentScroll, layoutHeight);
            return;
        }

        Font font = Minecraft.getInstance().font;
        List<GuideSegment> built = new ArrayList<>();
        int y = 0;
        List<GuideBlock> blocks = entry.pages().get(page).blocks();
        for (int i = 0; i < blocks.size(); i++) {
            GuideBlock block = blocks.get(i);
            if (i > 0) {
                // Breathing room between blocks; a bit more before headings.
                y += 4 + (block instanceof GuideBlock.Heading ? 4 : 0);
            }
            if (block instanceof GuideBlock.Sequence sequence) {
                y += addSequence(y, sequence, built);
            } else {
                y += addTextBlock(font, y, block, built);
            }
        }
        layoutHeight = y + 4; // bottom padding
        segments = List.copyOf(built);
        layoutKey = key;
        contentScroll = GuideBookLayout.clampContentScroll(contentScroll, layoutHeight);
    }

    /** Lays out a text block (heading/paragraph/bullet/callout/item) and records its height. */
    private int addTextBlock(Font font, int y, GuideBlock block, List<GuideSegment> out) {
        String text;
        int style = STYLE_PLAIN;
        boolean heading = false;
        String markerText = "";
        int color = COLOR_TEXT;
        int indent = 0;
        int rightInset = 0;
        ItemStack icon = ItemStack.EMPTY;
        int topPad = 0;
        int bottomPad = 0;

        switch (block) {
            case GuideBlock.Heading h -> {
                text = h.text();
                heading = true;
                color = COLOR_HEADING;
            }
            case GuideBlock.Paragraph p -> text = p.text();
            case GuideBlock.Bullet b -> {
                text = b.text();
                markerText = "• ";
            }
            case GuideBlock.Callout c -> {
                text = c.text();
                boolean tip = GuideBlock.TIP.equals(c.variant());
                style = tip ? STYLE_TIP : STYLE_WARNING;
                markerText = tip ? "Tip: " : "Warning: ";
                color = tip ? COLOR_TIP_TEXT : COLOR_WARNING_TEXT;
                indent = 8;
                rightInset = 6;
                topPad = 3;
                bottomPad = 3;
            }
            case GuideBlock.Item item -> {
                text = item.text();
                icon = resolveIcon(item.itemId());
                indent = 2;
                rightInset = 2;
                topPad = 2;
                bottomPad = 2;
            }
            case GuideBlock.Sequence s -> {
                return 0;
            }
        }

        boolean hasIcon = !icon.isEmpty();
        int markerWidth = markerText.isEmpty() ? 0 : font.width(markerText);
        int markerX = indent;
        int textX = markerX + (hasIcon ? GuideBookLayout.ICON_RESERVE : 0) + markerWidth;
        int width = Math.max(GuideBookLayout.MIN_WRAP_WIDTH, CONTENT_WIDTH - textX - rightInset);
        List<FormattedCharSequence> wrapped = text.isEmpty()
                ? List.of(FormattedCharSequence.EMPTY)
                : font.split(Component.literal(text), width);
        FormattedCharSequence markerSeq = markerText.isEmpty()
                ? null : FormattedCharSequence.forward(markerText, Style.EMPTY);
        List<GuideLine> lines = new ArrayList<>(wrapped.size());
        for (int i = 0; i < wrapped.size(); i++) {
            lines.add(new GuideLine(
                    i == 0 ? markerSeq : null,
                    wrapped.get(i),
                    markerX,
                    textX,
                    color,
                    i == 0 && hasIcon ? icon : null,
                    hasIcon ? indent : 0,
                    hasIcon));
        }
        int textHeight = (wrapped.isEmpty() ? 1 : wrapped.size()) * LINE_HEIGHT;
        int iconSpace = block instanceof GuideBlock.Item ? SEQ_SLOT_SIZE : 0;
        int height = topPad + Math.max(textHeight, iconSpace) + bottomPad;
        out.add(new GuideSegment(y, height, style, heading, topPad, lines,
                List.of(), List.of(), List.of()));
        return height;
    }

    /** Lays out an icon-sequence row (process visual) and records its height. */
    private int addSequence(int y, GuideBlock.Sequence sequence, List<GuideSegment> out) {
        List<ItemStack> slots = new ArrayList<>(sequence.itemIds().size());
        for (String id : sequence.itemIds()) {
            slots.add(resolveIcon(id));
        }
        int count = slots.size();
        int totalWidth = count * SEQ_SLOT_SIZE + (count - 1) * SEQ_SLOT_GAP;
        int startX = (CONTENT_WIDTH - totalWidth) / 2;
        List<Integer> xs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            xs.add(startX + i * (SEQ_SLOT_SIZE + SEQ_SLOT_GAP));
        }
        boolean hasLabels = !sequence.labels().isEmpty();
        int height = 4 + SEQ_SLOT_SIZE + (hasLabels ? 12 : 0) + 4;
        out.add(new GuideSegment(y, height, STYLE_PLAIN, false, 0,
                List.of(), slots, xs, List.copyOf(sequence.labels())));
        return height;
    }

    private ItemStack resolveIcon(String itemId) {
        try {
            ResourceLocation id = ResourceLocation.tryParse(itemId);
            if (id == null) return ItemStack.EMPTY;
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != null && item != Items.AIR) return new ItemStack(item);
            Block block = BuiltInRegistries.BLOCK.get(id);
            if (block != null) {
                Item blockItem = block.asItem();
                if (blockItem != null && blockItem != Items.AIR) return new ItemStack(blockItem);
            }
        } catch (RuntimeException ignored) {
            // Unresolvable ids render an empty slot.
        }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------
    // Layout records
    // ------------------------------------------------------------------

    /** One rendered content line: marker, wrapped text, optional slot-style icon, panel-relative offsets. */
    private record GuideLine(
            @Nullable FormattedCharSequence marker,
            @Nullable FormattedCharSequence text,
            int markerX,
            int textX,
            int color,
            @Nullable ItemStack icon,
            int iconX,
            boolean slotIcon) {
    }

    /** One laid-out content block at a cumulative vertical offset. */
    private record GuideSegment(
            int y,
            int height,
            int style,
            boolean heading,
            int linePad,
            List<GuideLine> lines,
            List<ItemStack> slots,
            List<Integer> slotXs,
            List<String> slotLabels) {

        boolean sequence() {
            return !slots.isEmpty();
        }
    }
}
