package com.plaguegiver132.btm.client.power;

import static com.plaguegiver132.btm.client.power.PowersUi.DIM;
import static com.plaguegiver132.btm.client.power.PowersUi.GOLD;
import static com.plaguegiver132.btm.client.power.PowersUi.LINE;
import static com.plaguegiver132.btm.client.power.PowersUi.TEXT;
import static com.plaguegiver132.btm.client.power.PowersUi.WHITE;
import static com.plaguegiver132.btm.client.power.PowersUi.inside;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.plaguegiver132.btm.client.hologram.HologramRenderer;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.CodexView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.PowerSyncPayload.QuestView;
import com.plaguegiver132.btm.network.PowerSyncPayload.SetView;
import com.plaguegiver132.btm.network.PowerSyncPayload.UniverseView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Every power in the game in a list on the left, a locked one as a dark silhouette with its name dimmed; the shown one
 * (picked, else the selected power, else the first) in a scrolling detail inset on the right: an unlocked power's
 * description and every set's abilities with their keys, a locked one's "???" abilities, how to unlock it and its quest. Under both,
 * each universe's powers found. The wheel scrolls the list or the detail, whichever is under the mouse.
 */
final class CodexTab implements PowersTab {
    private static final int ROW_H = 20, ROW_STEP = 22, ICON = 16, SCROLLBAR = 3, BAR = 2, GAP = 6, PAD = 5, FRAME = 3, WHEEL = 20;
    private static final int KEY_MIN = 12, KEY_MAX = 40, STEP_W = 16, COLUMN_GAP = 12, FOOTER_ROWS = 2;

    private final Font font = Minecraft.getInstance().font;
    /** The body rectangle of the last frame, for hit tests. */
    private int x, y, w, h;
    private int listScroll;
    /** Detail pixels scrolled away, and the detail's content height last frame. */
    private int detailScroll, contentH;
    /** The picked power, by id so a new sync keeps it; null shows the selected power. */
    private ResourceLocation picked;
    /** The power shown last frame: when it changes the detail scrolls back to the top. */
    private ResourceLocation lastShown;

    @Override
    public Component title() {
        return Component.translatable("screen.btm.powers.tab.codex");
    }

    @Override
    public void refresh() {
        listScroll = Math.min(listScroll, maxListScroll());
        if (find(picked).isEmpty()) picked = null;
    }

    // ---- layout ----

    private static List<CodexView> powers() {
        return ClientPowers.codex();
    }

    private static Optional<CodexView> find(ResourceLocation id) {
        return powers().stream().filter(view -> view.id().equals(id)).findFirst();
    }

    private static Optional<CodexView> shown(ResourceLocation picked) {
        return find(picked).or(() -> ClientPowers.selected().flatMap(view -> find(view.id()))).or(() -> powers().stream().findFirst());
    }

    private static Component line(UniverseView universe) {
        return Component.translatable("screen.btm.codex.universe", universe.name(), universe.found(), universe.total());
    }

    /** Footer columns are as wide as the widest universe line, at most the body. */
    private int columnW() {
        int widest = 0;
        for (UniverseView universe : ClientPowers.universes()) widest = Math.max(widest, font.width(line(universe)));
        return Math.min(widest, w);
    }

    private int columns() {
        return Math.max(1, (w + COLUMN_GAP) / (columnW() + COLUMN_GAP));
    }

    private int footerRows() {
        return Math.min(FOOTER_ROWS, (ClientPowers.universes().size() + columns() - 1) / columns());
    }

    private int footerY() {
        return y + h - footerRows() * LINE + 2;
    }

    /** The list and the detail stand above the footer. */
    private int mainH() {
        return footerRows() == 0 ? h : footerY() - GAP - y;
    }

    private int listW() {
        return Mth.clamp(w * 2 / 5, 110, 150);
    }

    private int rows() {
        return Math.max(1, (mainH() + ROW_STEP - ROW_H) / ROW_STEP);
    }

    private int maxListScroll() {
        return PowersLayout.maxScroll(powers().size(), rows());
    }

    private int rowW() {
        return maxListScroll() > 0 ? listW() - SCROLLBAR - 2 : listW();
    }

    /** The list power under the mouse (the gap below a row counts as the row), or -1. */
    private int rowAt(double mx, double my) {
        if (mx < x || mx >= x + rowW() || my >= y + rows() * ROW_STEP) return -1;
        return PowersLayout.rowAt(my, y, ROW_STEP, listScroll, powers().size());
    }

    private int detailX() {
        return x + listW() + GAP;
    }

    private int detailW() {
        return w - listW() - GAP;
    }

    private int viewH() {
        return mainH() - 2 * PAD;
    }

    private int maxDetailScroll() {
        return Math.max(0, contentH - viewH());
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int row = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? rowAt(mx, my) : -1;
        if (row < 0) return false;
        picked = powers().get(row).id();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (inside(mx, my, x, y, listW(), mainH())) {
            listScroll = Mth.clamp(listScroll - (int) Math.signum(sy), 0, maxListScroll());
            return true;
        }
        if (inside(mx, my, detailX(), y, detailW(), mainH())) {
            detailScroll = Mth.clamp(detailScroll - (int) Math.signum(sy) * WHEEL, 0, maxDetailScroll());
            return true;
        }
        return false;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        if (powers().isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.btm.codex.empty"), x + w / 2, y + h / 2 - 4, TEXT);
            return;
        }
        Optional<CodexView> shown = shown(picked);
        ResourceLocation id = shown.map(CodexView::id).orElse(null);
        if (!Objects.equals(id, lastShown)) {
            lastShown = id;
            detailScroll = 0;
            int index = powers().indexOf(shown.orElse(null)); // scroll the list to it
            listScroll = Mth.clamp(listScroll, index - rows() + 1, Math.max(0, index));
        }
        listScroll = Mth.clamp(listScroll, 0, maxListScroll()); // the body may have grown
        detailScroll = Math.min(detailScroll, maxDetailScroll());

        renderList(g, id, rowAt(mouseX, mouseY));
        HologramRenderer.ui(g, "inset", detailX(), y, detailW(), mainH());
        shown.ifPresent(view -> renderDetail(g, view));
        List<Component> card = renderFooter(g, mouseX, mouseY);
        if (card != null) PowersUi.card(g, font, card, mouseX, mouseY, g.guiWidth(), g.guiHeight());
    }

    private void renderList(GuiGraphics g, ResourceLocation shown, int hovered) {
        List<CodexView> powers = powers();
        int rows = rows(), rw = rowW();
        for (int i = listScroll; i < Math.min(powers.size(), listScroll + rows); i++) {
            CodexView view = powers.get(i);
            int ry = y + (i - listScroll) * ROW_STEP;
            boolean current = view.id().equals(shown);
            HologramRenderer.ui(g, current ? "row_selected" : i == hovered ? "row_hover" : "row", x, ry, rw, ROW_H);
            icon(g, view, x + 6, ry + (ROW_H - ICON) / 2);
            g.drawString(font, PowersUi.fit(font, view.name(), rw - ICON - 14), x + ICON + 10, ry + (ROW_H - 8) / 2,
                    !view.unlocked() ? DIM : current ? GOLD : WHITE);
        }
        PowersUi.scrollbar(g, x + listW() - SCROLLBAR, y, SCROLLBAR, rows * ROW_STEP - (ROW_STEP - ROW_H), rows, powers.size(), listScroll, maxListScroll());
    }

    /** The detail, clipped to the inset and moved up by the scroll; measures its height for the next frame's scroll. */
    private void renderDetail(GuiGraphics g, CodexView view) {
        int ix = detailX(), iw = detailW(), ex = ix + PAD, ew = iw - 2 * PAD - BAR - 2, top = y + PAD;
        g.enableScissor(ix + FRAME, y + FRAME, ix + iw - FRAME, y + mainH() - FRAME);
        Optional<PowerView> power = ClientPowers.unlocked().stream().filter(p -> p.id().equals(view.id())).findFirst();
        int end = power.isPresent() ? renderPower(g, power.get(), ex, top - detailScroll, ew) : renderLocked(g, view, ex, top - detailScroll, ew);
        g.disableScissor();
        contentH = end + detailScroll - top;
        PowersUi.scrollbar(g, ix + iw - FRAME - BAR, top, BAR, viewH(), viewH(), contentH, detailScroll, maxDetailScroll());
    }

    /** Icon and name, the description, then each set's abilities with their key badges; returns the y under the last line. */
    private int renderPower(GuiGraphics g, PowerView power, int ex, int ey, int ew) {
        HologramRenderer.sprite(g, power.icon(), ex, ey, ICON, ICON);
        g.drawString(font, PowersUi.fit(font, power.name(), ew - ICON - 4), ex + ICON + 4, ey + 4, WHITE);
        ey += 18;
        if (power.description().isPresent()) ey = PowersUi.drawWrapped(g, font, power.description().get(), ex, ey + 2, ew, TEXT);
        // Key badge column: as wide as the widest key name of the abilities shown.
        int keyW = KEY_MIN;
        for (SetView set : power.sets())
            for (int i = 0; i < set.abilities().size(); i++)
                if (set.abilities().get(i).active()) keyW = Math.max(keyW, Math.min(KEY_MAX, font.width(PowersUi.keyName(i)) + 6));
        boolean named = power.sets().size() > 1;
        for (int s = 0; s < power.sets().size(); s++) {
            SetView set = power.sets().get(s);
            ey = section(g, named ? set.name().orElse(Component.translatable("screen.btm.powers.set", s + 1))
                    : Component.translatable("screen.btm.powers.abilities"), named, ex, ey + 5, ew);
            for (int i = 0; i < set.abilities().size(); i++) {
                AbilityView ability = set.abilities().get(i);
                ey += 3;
                PowersUi.keyBadge(g, font, ability.active() ? PowersUi.keyName(i) : null, ex, ey - 1, keyW);
                ey = PowersUi.drawWrapped(g, font, ability.description(), ex + keyW + 4, ey, ew - keyW - 4, ability.locked() ? DIM : TEXT);
            }
        }
        return ey;
    }

    /** Silhouette and name, a "???" line under an empty key cap per ability, then how to unlock it and its quest; returns the y under it. */
    private int renderLocked(GuiGraphics g, CodexView view, int ex, int ey, int ew) {
        icon(g, view, ex, ey);
        g.drawString(font, PowersUi.fit(font, view.name(), ew - ICON - 4), ex + ICON + 4, ey + 4, DIM);
        ey += 18;
        if (view.abilities() > 0) {
            ey = section(g, Component.translatable("screen.btm.powers.abilities"), false, ex, ey + 5, ew);
            Component unknown = Component.translatable("screen.btm.codex.unknown");
            for (int i = 0; i < view.abilities(); i++) {
                ey += 3;
                PowersUi.keyBadge(g, font, Component.empty(), ex, ey - 1, KEY_MIN);
                g.drawString(font, unknown, ex + KEY_MIN + 4, ey, DIM);
                ey += LINE;
            }
        }
        Component unlock = Component.translatable("screen.btm.codex.unlock", view.hint().copy().withColor(TEXT));
        ey = PowersUi.drawWrapped(g, font, unlock, ex, ey + 5, ew, GOLD);
        return view.quest().isPresent() ? renderQuest(g, view.quest().get(), ex, ey, ew) : ey;
    }

    /** The quest's numbered steps: finished ones gold, the current one white with its count, "???" for later ones; returns the y under them. */
    private int renderQuest(GuiGraphics g, QuestView quest, int ex, int ey, int ew) {
        ey = section(g, Component.translatable("screen.btm.codex.quest"), false, ex, ey + 5, ew);
        int current = quest.steps().size() - 1;
        for (int i = 0; i < quest.total(); i++) {
            Component text = i < current ? quest.steps().get(i)
                    : i == current ? Component.translatable("screen.btm.codex.quest_step", quest.steps().get(i), quest.count(), quest.needed())
                    : Component.translatable("screen.btm.codex.unknown");
            ey += 3;
            PowersUi.keyBadge(g, font, Component.literal(Integer.toString(i + 1)), ex, ey - 1, STEP_W);
            ey = PowersUi.drawWrapped(g, font, text, ex + STEP_W + 4, ey, ew - STEP_W - 4, i < current ? GOLD : i == current ? WHITE : DIM);
        }
        return ey;
    }

    /** A set's title bar: gold for a named set, else cyan; returns the y under it. */
    private int section(GuiGraphics g, Component name, boolean named, int ex, int ey, int ew) {
        g.fill(ex - 2, ey, ex + ew + 2, ey + 11, 0x7014406E);
        g.fill(ex - 2, ey, ex, ey + 11, named ? GOLD : PowerHud.CYAN);
        g.drawString(font, PowersUi.fit(font, name, ew - 6), ex + 3, ey + 2, named ? GOLD : WHITE);
        return ey + 11;
    }

    /**
     * Each universe's "name found/total" in columns, gold once all are found; past {@link #FOOTER_ROWS} rows the last cell
     * is an ellipsis and hovering the footer lists them all. Returns that card, or null.
     */
    private List<Component> renderFooter(GuiGraphics g, int mouseX, int mouseY) {
        List<UniverseView> universes = ClientPowers.universes();
        int rows = footerRows(), cols = columns(), colW = columnW(), fy = footerY(), cells = rows * cols;
        boolean more = universes.size() > cells;
        for (int i = 0; i < Math.min(universes.size(), cells); i++) {
            int cx = x + i % cols * (colW + COLUMN_GAP), cy = fy + i / cols * LINE;
            if (more && i == cells - 1) {
                g.drawString(font, "\u2026", cx, cy, DIM);
                break;
            }
            UniverseView universe = universes.get(i);
            g.drawString(font, PowersUi.fit(font, line(universe), colW), cx, cy, universe.found() >= universe.total() ? GOLD : TEXT);
        }
        return more && inside(mouseX, mouseY, x, fy, w, rows * LINE) ? universes.stream().map(CodexTab::line).toList() : null;
    }

    /** A power's icon, or a dark silhouette of it while it is locked. */
    private static void icon(GuiGraphics g, CodexView view, int x, int y) {
        if (!view.unlocked()) g.setColor(0.05f, 0.1f, 0.16f, 1f);
        HologramRenderer.sprite(g, view.icon(), x, y, ICON, ICON);
        if (!view.unlocked()) g.setColor(1, 1, 1, 1);
    }
}
