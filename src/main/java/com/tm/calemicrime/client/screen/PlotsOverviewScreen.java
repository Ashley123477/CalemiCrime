package com.tm.calemicrime.client.screen;

import com.tm.calemicrime.packet.*;
import com.tm.calemicrime.plots.PlotsDistance;
import com.tm.calemicrime.plots.PlotsQuery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Read-only public availability and the viewer's CPlots team rentals, across dimensions. */
public final class PlotsOverviewScreen extends Screen {
    private static final String[] TABS = {"My/team rentals", "Available", "All rented", "By type"};
    private static final String[] SORTS = {"Name", "Nearest", "Lowest rent", "Expiring soon"};
    private static final int TOP = 110;
    private PacketPlotsOverview snapshot;
    private PlotsQuery query;
    private EditBox search;
    private final List<PlotTabButton> tabs = new ArrayList<>();
    private Button previous, next, sort, type, clear;
    private int revision, ticks, debounce, left, panelWidth, rowHeight;
    private boolean dirty;
    private boolean previewOpen;
    private long received, lastRequest;

    private PlotsOverviewScreen(PacketPlotsOverview value) {
        super(Component.literal("Plots"));
        snapshot = value; query = value.query(); revision = value.revision();
        received = net.minecraft.Util.getMillis();
    }

    public static void receive(PacketPlotsOverview value, Connection connection) {
        var mc = Minecraft.getInstance(); var listener = mc.getConnection();
        if (mc.player == null || !mc.player.getUUID().equals(value.reader()) || listener == null
                || listener.getConnection() != connection) return;
        if (value.open()) { mc.setScreen(new PlotsOverviewScreen(value)); return; }
        if (mc.screen instanceof PlotsOverviewScreen screen
                && screen.snapshot.session().equals(value.session()) && screen.revision == value.revision()) {
            screen.snapshot = value;
            screen.query = value.query(); // The server may clamp the last page after a rental changes.
            screen.received = net.minecraft.Util.getMillis();
            screen.updateControls();
        }
    }

    private boolean loading() { return revision != snapshot.revision(); }
    private int capacity() { return Math.max(1, Math.min(PlotsQuery.MAX_ROWS, (height - 38 - TOP) / rowHeight)); }
    private boolean byType() { return query.tab() == 3; }
    private void queue() { revision++; dirty = true; debounce = 4; updateControls(); }
    private void change(int tab, String text, String filter, int order) {
        query = new PlotsQuery(0, capacity(), tab, text, filter, tab == 1 && order == 3 ? 0 : order);
        queue();
    }

    @Override protected void init() {
        previewOpen = false;
        panelWidth = Math.min(960, width - 24); left = (width - panelWidth) / 2;
        rowHeight = panelWidth >= 440 ? 26 : 36;
        tabs.clear();
        int buttonWidth = (panelWidth - 12) / 4;
        for (int i = 0; i < 4; i++) {
            final int chosen = i;
            String label = panelWidth < 440 && i == 0 ? "My rentals" : TABS[i];
            PlotTabButton tab = new PlotTabButton(left + i * (buttonWidth + 4), 44, buttonWidth,
                    Component.literal(label), b -> {
                if (chosen != query.tab()) change(chosen, query.search(), query.type(), query.sort());
            });
            tab.setTooltip(Tooltip.create(Component.literal(TABS[i])));
            tabs.add(addRenderableWidget(tab));
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(left + panelWidth - 48, 12, 48, 18).build());
        search = new EditBox(font, left, 70, panelWidth - 46, 18, Component.literal("Search plots, type, tenant, dimension or coordinates"));
        search.setMaxLength(80); search.setValue(query.search());
        search.setHint(Component.literal("Search name, type, tenant, dimension, coordinates"));
        search.setResponder(value -> change(query.tab(), value, query.type(), query.sort()));
        addRenderableWidget(search);
        clear = addRenderableWidget(Button.builder(Component.literal("Clear"), b -> {
            if (!search.getValue().isEmpty()) search.setValue("");
            change(query.tab(), "", "", query.sort());
        }).bounds(left + panelWidth - 42, 70, 42, 18).build());
        int half = (panelWidth - 4) / 2;
        type = addRenderableWidget(Button.builder(Component.empty(), b -> {
            if (query.type().isEmpty()) change(3, query.search(), "", query.sort());
            else change(query.tab(), query.search(), "", query.sort());
        }).bounds(left, 92, half, 16).build());
        sort = addRenderableWidget(Button.builder(Component.empty(), b ->
                change(query.tab(), query.search(), query.type(), (query.sort() + 1) % SORTS.length))
                .bounds(left + half + 4, 92, half, 16).tooltip(Tooltip.create(Component.literal(
                        "Click to change sort. Nearest uses horizontal distance in your dimension first. Lowest rent compares the price for the displayed rental term."))).build());
        previous = addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> navigate(-1))
                .bounds(left, height - 28, 54, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal("Next >"), b -> navigate(1))
                .bounds(left + panelWidth - 54, height - 28, 54, 20).build());
        // Resize without replacing a typed search with the last server snapshot.
        if (query.pageSize() != capacity()) {
            query = new PlotsQuery(0, capacity(), query.tab(), query.search(), query.type(), query.sort());
            queue();
        }
        updateControls();
    }

    private void updateControls() {
        if (previous == null) return;
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).selected = i == query.tab();
        type.setMessage(Component.literal(query.type().isEmpty() ? "Type: all (browse)" : "Type: " + font.plainSubstrByWidth(query.type(), type.getWidth() - 64) + " [x]"));
        type.setTooltip(Tooltip.create(Component.literal(query.type().isEmpty()
                ? "Browse types across all plots matching your search. Click a type to see its available plots or rentals."
                : "Filtering: " + query.type() + ". Click to remove this filter.")));
        sort.setMessage(Component.literal("Sort: " + SORTS[query.sort()])); sort.active = !byType();
        clear.active = !query.search().isEmpty() || !query.type().isEmpty();
        previous.active = !loading() && query.page() > 0;
        next.active = !loading() && query.page() < snapshot.pages() - 1;
    }

    private void navigate(int direction) {
        if (loading()) return;
        int page = Math.max(0, Math.min(snapshot.pages() - 1, query.page() + direction));
        if (page != query.page()) { query = query.withPage(page); queue(); }
    }

    @Override public void tick() {
        ticks++; if (debounce > 0) debounce--;
        long now = net.minecraft.Util.getMillis();
        if (debounce == 0 && (dirty || loading() && now - lastRequest >= 1000 || ticks % 100 == 0) && now - lastRequest >= 300) {
            lastRequest = now; dirty = false;
            CCPacketHandler.INSTANCE.sendToServer(new PacketPlotsRequest(snapshot.session(), revision, query, false));
        }
    }

    private String duration(long seconds) {
        if (seconds >= 86400) return seconds / 86400 + "d " + seconds / 3600 % 24 + "h";
        if (seconds >= 3600) return seconds / 3600 + "h " + seconds / 60 % 60 + "m";
        return seconds / 60 + "m " + seconds % 60 + "s";
    }
    private String expiryLabel(long seconds) {
        if (seconds == 0) return snapshot.paused() ? "Rent paused" : "Expired";
        // Round up so a live lease never reads "Expires in 0m".
        long minutes = 1 + (seconds - 1) / 60;
        String time = minutes >= 1440 ? minutes / 1440 + "d " + minutes / 60 % 24 + "h"
                : minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
        return (snapshot.paused() ? "Paused: " : "Expires in ") + time;
    }
    private void expiryBadge(GuiGraphics g, String label, long remaining, int y) {
        boolean urgent = !snapshot.paused() && remaining < 900;
        boolean soon = !snapshot.paused() && remaining < 3600;
        int border = snapshot.paused() ? 0xFF8FAAA9 : urgent ? 0xFFED8A80 : soon ? 0xFFE7B45C : 0xFF94B67C;
        int background = snapshot.paused() ? 0xFF293D40 : urgent ? 0xFF692D2A : soon ? 0xFF59421D : 0xFF2E4528;
        int color = snapshot.paused() ? 0xFFD2E4E3 : urgent ? 0xFFFFE0DC : soon ? 0xFFFFE6AE : 0xFFE2F1CE;
        int edge = left + panelWidth - 6, x = edge - font.width(label) - 12;
        g.fill(x, y, edge, y + 14, border);
        g.fill(x + 1, y + 1, edge - 1, y + 13, background);
        g.drawString(font, label, x + 6, y + 3, color, false);
    }
    private String money(long cost) { return String.format(Locale.UK, "%,d RC", cost); }
    private String term(float hours) {
        if (hours >= 24 && hours % 24 == 0) return String.format(Locale.ROOT, "%.0fd", hours / 24);
        return String.format(Locale.ROOT, hours == (long) hours ? "%.0fh" : "%.1fh", hours);
    }
    private String dimension(String dimension) {
        return switch (dimension) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "The End";
            default -> dimension;
        };
    }
    private void text(GuiGraphics g, String value, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        String shown = font.width(value) <= maxWidth ? value : font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("..."))) + "...";
        g.drawString(font, shown, x, y, color, false);
    }
    private void right(GuiGraphics g, String value, int edge, int y, int maxWidth, int color) {
        String shown = font.plainSubstrByWidth(value, maxWidth);
        g.drawString(font, shown, edge - font.width(shown), y, color, false);
    }
    private int rowAt(double x, double y) {
        if (x < left || x >= left + panelWidth || y < TOP || y >= TOP + capacity() * rowHeight) return -1;
        return (int) ((y - TOP) / rowHeight);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        // FancyMenu decorates Screen.render; draw sharp foreground after its blur pass.
        super.render(g, mx, my, delta);
        g.fill(left - 6, 6, left + panelWidth + 6, height - 4, 0xF216221C);
        text(g, snapshot.paused() ? "Plots - rent clocks paused" : "Plots", left + 2, 14, panelWidth - 56, 0xF0E9CE);
        text(g, snapshot.total() + " total   " + snapshot.rented() + " rented   " + snapshot.available() + " available", left + 2, 30, panelWidth - 4, 0xB8D1AC);
        int hover = rowAt(mx, my); List<Component> tooltip = null;
        if (loading()) text(g, "Loading plots...", left + 8, TOP + 10, panelWidth - 16, 0xD8D2B9);
        else if (byType()) {
            if (snapshot.counts().isEmpty()) text(g, "No plot types match your search.", left + 8, TOP + 10, panelWidth - 16, 0xD8D2B9);
            for (int i = 0; i < snapshot.counts().size(); i++) {
                var row = snapshot.counts().get(i); int y = TOP + i * rowHeight;
                g.fill(left, y, left + panelWidth, y + rowHeight - 2, hover == i ? 0xFF364D3C : i % 2 == 0 ? 0xFF24382D : 0xFF203128);
                String name = row.type().isBlank() ? "Unspecified" : row.type();
                text(g, "> " + name, left + 6, y + 3, panelWidth - 12, 0xE2DDC4);
                text(g, row.available() + " available / " + row.rented() + " rented / " + row.total() + " total", left + 6, y + 14, panelWidth - 12, 0xB9D7B3);
                if (hover == i) tooltip = List.of(Component.literal(name), Component.literal("All matching plots, across rental tabs."),
                        Component.literal("Click to browse " + (row.available() > 0 ? "available plots" : "rentals") + " of this type."));
            }
        } else {
            if (snapshot.rows().isEmpty()) {
                text(g, query.tab() == 0 ? "No rentals for your current team." : "No matching plots.", left + 8, TOP + 10, panelWidth - 16, 0xD8D2B9);
                text(g, query.search().isEmpty() && query.type().isEmpty() ? "Try another tab." : "Clear the search or type filter to see more plots.", left + 8, TOP + 24, panelWidth - 16, 0xABB9AE);
            }
            long elapsed = snapshot.paused() ? 0 : (net.minecraft.Util.getMillis() - received) / 1000;
            for (int i = 0; i < snapshot.rows().size(); i++) {
                var row = snapshot.rows().get(i); int y = TOP + i * rowHeight;
                g.fill(left, y, left + panelWidth, y + rowHeight - 2, hover == i ? 0xFF364D3C : i % 2 == 0 ? 0xFF24382D : 0xFF203128);
                if (row.mine()) g.fill(left, y, left + 2, y + rowHeight - 2, 0xFFD7E8A1);
                String name = row.name().replace('_', ' ') + " - " + row.type();
                String rent = money(row.cost()) + " / " + term(row.hours());
                var viewer = minecraft == null ? null : minecraft.player;
                String distance = PlotsDistance.label(row.dimension(), row.x(), row.z(),
                        viewer == null ? null : viewer.level().dimension().location().toString(),
                        viewer == null ? 0 : viewer.getX(), viewer == null ? 0 : viewer.getZ());
                String location = distance + " | " + dimension(row.dimension()) + "  " + row.x() + ", " + row.y() + ", " + row.z();
                long remaining = Math.max(0, row.remaining() - elapsed);
                String status = row.state() == 1 ? (snapshot.paused() ? "Paused: " : "Left: ") + duration(remaining) + " | " + row.tenant()
                        : row.state() == 0 ? "Available" : "Unavailable";
                boolean teamRental = row.mine() && row.state() == 1;
                String badge = teamRental ? expiryLabel(remaining) : "";
                int badgeWidth = teamRental ? font.width(badge) + 12 : 0;
                if (rowHeight == 26) {
                    int detailWidth = Math.min(210, panelWidth * 2 / 5);
                    text(g, name, left + 6, y + 3, panelWidth - detailWidth - 20, row.mine() ? 0xD7E8A1 : 0xE2DDC4);
                    right(g, rent, left + panelWidth - 6, y + 3, detailWidth, 0xD8D2B9);
                    text(g, location, left + 6, y + 14, panelWidth - Math.max(detailWidth, badgeWidth) - 20, 0xABB9AE);
                    if (teamRental) expiryBadge(g, badge, remaining, y + 11);
                    else right(g, status, left + panelWidth - 6, y + 14, detailWidth, row.state() == 1 && remaining < 3600 ? 0xF1B782 : 0xB9D7B3);
                } else {
                    text(g, name, left + 6, y + 3, panelWidth - 12, row.mine() ? 0xD7E8A1 : 0xE2DDC4);
                    text(g, location, left + 6, y + 14, panelWidth - 12, 0xABB9AE);
                    if (teamRental) {
                        text(g, rent, left + 6, y + 24, panelWidth - badgeWidth - 20, 0xD8D2B9);
                        expiryBadge(g, badge, remaining, y + 21);
                    } else text(g, rent + " | " + status, left + 6, y + 25, panelWidth - 12, 0xB9D7B3);
                }
                if (hover == i) tooltip = List.of(Component.literal(row.name()), Component.literal("Type: " + row.type()),
                        Component.literal(row.dimension() + "  " + row.x() + ", " + row.y() + ", " + row.z()),
                        Component.literal("Horizontal distance: " + distance),
                        Component.literal("Rent: " + rent), Component.literal(status),
                        Component.literal("Click to inspect the building and highlighted rental space."),
                        Component.literal("Visit the plot's rent acceptor to rent or manage it."));
            }
        }
        int page = query.page(), pages = snapshot.pages();
        String footer = loading() ? "Updating..." : "Page " + (page + 1) + "/" + pages + " | "
                + (byType() ? snapshot.matched() + " types" : snapshot.matched() + (snapshot.matched() == 1 ? " plot" : " plots"));
        text(g, footer, left + 60, height - 22, panelWidth - 120, 0xC3CEB9);
        for (var control : renderables) control.render(g, mx, my, delta);
        if (mx >= left && mx < left + panelWidth && my >= 28 && my < 40)
            tooltip = List.of(Component.literal("All persisted plots, across dimensions:"),
                    Component.literal(snapshot.available() + " available, " + snapshot.rented() + " rented, "
                            + (snapshot.total() - snapshot.rented() - snapshot.available()) + " unavailable."),
                    Component.literal("Unavailable plots include missing definitions and maintenance."));
        if (tooltip != null && !loading()) g.renderComponentTooltip(font, tooltip, mx, my);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!byType() && !loading() && button == 0) {
            int index = rowAt(x, y);
            if (index >= 0 && index < snapshot.rows().size()) {
                previewOpen = true;
                minecraft.setScreen(new PlotPreviewScreen(this, snapshot.session(), snapshot.rows().get(index)));
                return true;
            }
        }
        if (byType() && !loading() && button == 0) {
            int index = rowAt(x, y);
            if (index >= 0 && index < snapshot.counts().size()) {
                var row = snapshot.counts().get(index);
                if (!row.type().isBlank()) {
                    change(row.available() > 0 ? 1 : 2, query.search(), row.type(), query.sort());
                    return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (rowAt(x, y) >= 0 && vertical != 0) { navigate(vertical < 0 ? 1 : -1); return true; }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!search.isFocused() && (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)) {
            navigate(key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1); return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public boolean isPauseScreen() { return false; }

    /** Burgundy and brass selection stays distinct from disabled controls and keyboard focus. */
    private static final class PlotTabButton extends Button {
        private boolean selected;

        private PlotTabButton(int x, int y, int width, Component message, OnPress onPress) {
            super(x, y, width, 20, message, onPress, DEFAULT_NARRATION);
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY(), right = x + getWidth(), bottom = y + getHeight();
            boolean highlighted = isHoveredOrFocused();
            int border = isFocused() ? 0xFFF5EBD8 : selected ? 0xFFD6AE62 : 0xFF646059;
            int fill = selected ? (highlighted ? 0xFF96343E : 0xFF7C2933)
                    : (highlighted ? 0xFF3B302D : 0xFF252725);
            g.fill(x, y, right, bottom, border);
            g.fill(x + 1, y + 1, right - 1, bottom - 1, fill);
            if (selected) g.fill(x + 1, bottom - 3, right - 1, bottom - 1, 0xFFD6AE62);
            renderScrollingString(g, Minecraft.getInstance().font, 6,
                    selected ? 0xFFFFF1D6 : highlighted ? 0xFFF5EBD8 : 0xFFCECAC0);
        }

        @Override protected MutableComponent createNarrationMessage() {
            MutableComponent message = super.createNarrationMessage();
            return selected ? message.append(Component.literal(", selected tab")) : message;
        }
    }

    @Override public void removed() {
        if (!previewOpen) closeSession();
        super.removed();
    }
    void closeSession() {
        if (minecraft != null && minecraft.getConnection() != null)
            CCPacketHandler.INSTANCE.sendToServer(new PacketPlotsRequest(snapshot.session(), revision, query, true));
    }
}
