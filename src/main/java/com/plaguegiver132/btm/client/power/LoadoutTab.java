package com.plaguegiver132.btm.client.power;

import static com.plaguegiver132.btm.client.power.PowersUi.DIM;
import static com.plaguegiver132.btm.client.power.PowersUi.GOLD;
import static com.plaguegiver132.btm.client.power.PowersUi.LINE;
import static com.plaguegiver132.btm.client.power.PowersUi.TEXT;
import static com.plaguegiver132.btm.client.power.PowersUi.WHITE;
import static com.plaguegiver132.btm.client.power.PowersUi.inside;

import java.util.List;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.hologram.HologramRenderer;
import com.plaguegiver132.btm.network.EquipPowerPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.MasteryView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.SwitchPowerPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The equipped power sockets across the top; under them one power in detail (the hovered socket's or power, else the
 * picked one, else the selected one): mastery, its set's abilities as HUD slots, the set switcher; below, every owned
 * power in a wrapping grid. Pick a power, then a socket to equip it; a filled socket with nothing picked empties it.
 * Everything drawn comes from {@link ClientPowers}: a request only shows once the server's sync says it happened.
 */
final class LoadoutTab implements PowersTab {
    private static final int SOCKET = 36, SOCKET_ICON = 24, SOCKET_GAP = 12, CAP = 10;
    private static final int SLOT = 20, SLOT_STEP = 21, ABILITIES = BtmKeys.USE_ABILITY.length;
    private static final int CELL = 24, CELL_STEP = 28, ICON = 16, SCROLLBAR = 3;
    private static final int PAD = 5, GAP = 6, DETAIL_H = PAD + ICON + PAD + SLOT + PAD, ARROW_W = 10, ARROW_H = 16, MASTERY_W = 64;

    private final Font font = Minecraft.getInstance().font;
    /** The body rectangle of the last frame, for hit tests. */
    private int x, y, w, h;
    /** Grid rows scrolled away. */
    private int scroll;
    /** The picked power, by id so a new sync keeps it; null for none. */
    private ResourceLocation picked;
    /** The power of the socket or cell hovered last, while the mouse is still in the body; null for none. */
    private ResourceLocation hovered;
    /** Where the next-set arrow was drawn last frame; -1 when it was not. */
    private int arrowX = -1, arrowY;

    @Override
    public Component title() {
        return Component.translatable("screen.btm.powers.tab.loadout");
    }

    @Override
    public void refresh() {
        scroll = Math.min(scroll, maxScroll());
        if (picked != null && find(picked).isEmpty()) picked = null;
    }

    @Override
    public void hidden() {
        hovered = null;
    }

    // ---- layout ----

    private static List<PowerView> powers() {
        return ClientPowers.unlocked();
    }

    private static Optional<PowerView> find(ResourceLocation id) {
        return powers().stream().filter(view -> view.id().equals(id)).findFirst();
    }

    /** The power slot {@code power} is equipped in, or -1. */
    private static int slotOf(PowerView power) {
        for (int i = 0; i < ClientPowers.slots(); i++)
            if (ClientPowers.equipped(i).filter(view -> view.id().equals(power.id())).isPresent()) return i;
        return -1;
    }

    /** The set shown for {@code power}: its slot's selected set when equipped, else the first. */
    private static int setOf(PowerView power) {
        int slot = slotOf(power);
        return Mth.clamp(slot < 0 ? 0 : ClientPowers.setIndex(slot), 0, Math.max(0, power.sets().size() - 1));
    }

    private int socketX(int index) {
        return PowersLayout.slotX(index, ClientPowers.slots(), x + w / 2, SOCKET, SOCKET_GAP);
    }

    private int detailY() {
        return y + SOCKET + 2 + CAP + GAP; // the sockets and their number caps
    }

    private int captionY() {
        return detailY() + DETAIL_H + GAP;
    }

    private int gridY() {
        return captionY() + LINE + 2;
    }

    private int cols() {
        return Math.max(1, (w - SCROLLBAR - 2 + CELL_STEP - CELL) / CELL_STEP);
    }

    private int rows() {
        return Math.max(1, (y + h - gridY() + CELL_STEP - CELL) / CELL_STEP);
    }

    private int totalRows() {
        return (powers().size() + cols() - 1) / cols();
    }

    private int maxScroll() {
        return PowersLayout.maxScroll(totalRows(), rows());
    }

    private int socketAt(double mx, double my) {
        for (int i = 0; i < ClientPowers.slots(); i++)
            if (inside(mx, my, socketX(i), y, SOCKET, SOCKET)) return i;
        return -1;
    }

    /** The owned power under the mouse (the gap right and below a cell counts as the cell), or -1. */
    private int cellAt(double mx, double my) {
        if (mx < x || my < gridY()) return -1;
        int col = (int) ((mx - x) / CELL_STEP), row = (int) ((my - gridY()) / CELL_STEP);
        if (col >= cols() || row >= rows()) return -1;
        int index = (row + scroll) * cols() + col;
        return index < powers().size() ? index : -1;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        int cell = cellAt(mx, my);
        if (cell >= 0) {
            ResourceLocation id = powers().get(cell).id();
            picked = id.equals(picked) ? null : id; // clicking the picked power again un-picks it
            return true;
        }
        int socket = socketAt(mx, my);
        if (socket >= 0) {
            if (picked != null) {
                PacketDistributor.sendToServer(new EquipPowerPayload(socket, Optional.of(picked)));
                picked = null;
            } else if (ClientPowers.equipped(socket).isPresent()) {
                PacketDistributor.sendToServer(new EquipPowerPayload(socket, Optional.empty()));
            }
            return true;
        }
        if (arrowX >= 0 && inside(mx, my, arrowX, arrowY, ARROW_W, ARROW_H)) {
            PacketDistributor.sendToServer(new SwitchPowerPayload(true));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Mth.clamp(scroll - (int) Math.signum(sy), 0, maxScroll());
        return true;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        scroll = Math.min(scroll, maxScroll()); // the body may have grown
        List<PowerView> powers = powers();
        int hoveredSocket = socketAt(mouseX, mouseY), hoveredCell = cellAt(mouseX, mouseY);
        renderSockets(g, hoveredSocket);

        // A hovered socket or cell sets the power shown; it stays while the mouse is in the body, so its slots can be hovered.
        // shortcut: with no pick, moving up from a lower grid row to the detail crosses other cells and swaps the shown power; add a hover delay if players need it.
        if (hoveredSocket >= 0) hovered = ClientPowers.equipped(hoveredSocket).map(PowerView::id).orElse(null);
        else if (hoveredCell >= 0) hovered = powers.get(hoveredCell).id();
        else if (picked != null || !inside(mouseX, mouseY, x, y, w, h)) hovered = null; // with a pick, off sockets and cells shows it
        Optional<PowerView> shown = Optional.ofNullable(hovered).flatMap(LoadoutTab::find)
                .or(() -> Optional.ofNullable(picked).flatMap(LoadoutTab::find))
                .or(ClientPowers::selected);
        HologramRenderer.ui(g, "inset", x, detailY(), w, DETAIL_H);
        arrowX = -1;
        List<Component> card = null;
        if (shown.isPresent()) {
            card = renderDetail(g, shown.get(), mouseX, mouseY, partialTick);
            // Over the grid: how to equip, or what to do next once a power is picked.
            boolean waiting = picked != null;
            Component caption = Component.translatable(waiting ? "screen.btm.powers.hint_slot" : "screen.btm.powers.hint");
            g.drawString(font, PowersUi.fit(font, caption, w), x, captionY(), waiting ? GOLD : DIM);
        } else {
            PowersUi.drawWrapped(g, font, Component.translatable(powers.isEmpty() ? "screen.btm.powers.none" : "screen.btm.powers.hint"),
                    x + PAD, detailY() + PAD, w - 2 * PAD, powers.isEmpty() ? TEXT : DIM);
        }

        renderGrid(g, powers, hoveredCell);
        if (hoveredCell >= 0) card = about(powers.get(hoveredCell));
        if (card != null) PowersUi.card(g, font, card, mouseX, mouseY, g.guiWidth(), g.guiHeight());
    }

    private void renderSockets(GuiGraphics g, int hovered) {
        for (int i = 0; i < ClientPowers.slots(); i++) {
            int sx = socketX(i);
            Optional<PowerView> power = ClientPowers.equipped(i);
            boolean current = i == ClientPowers.selectedSlot() && power.isPresent();
            HologramRenderer.ui(g, current ? "socket_selected" : i == hovered || picked != null ? "socket_hover" : "socket", sx, y, SOCKET, SOCKET);
            power.ifPresent(view -> HologramRenderer.sprite(g, view.icon(), sx + (SOCKET - SOCKET_ICON) / 2, y + (SOCKET - SOCKET_ICON) / 2, SOCKET_ICON, SOCKET_ICON));
            // The number on a small cap under the socket.
            int cx = sx + SOCKET / 2, cy = y + SOCKET + 2;
            g.fill(cx - 5, cy, cx + 5, cy + CAP, current ? 0xC03A2A08 : 0xC0030A16);
            g.renderOutline(cx - 5, cy, 10, CAP, current ? 0xFFAA7A28 : PowerHud.CYAN_DIM);
            g.drawCenteredString(font, Integer.toString(i + 1), cx, cy + 1, current ? GOLD : TEXT);
        }
    }

    /** Draws {@code power} in the detail inset; returns the hover card for what the mouse is over there, or null. */
    private List<Component> renderDetail(GuiGraphics g, PowerView power, int mouseX, int mouseY, float partialTick) {
        int dx = x + PAD, dy = detailY() + PAD, right = x + w - PAD;
        List<Component> card = null;

        // Top line: icon and name; mastery level over its bar on the right.
        int nameRight = right;
        if (power.mastery().isPresent()) {
            MasteryView mastery = power.mastery().get();
            Component level = Component.translatable("screen.btm.powers.mastery", mastery.level());
            int mw = Math.max(MASTERY_W, font.width(level));
            g.drawString(font, level, right - mw, dy + 1, mastery.next() <= 0 ? GOLD : TEXT);
            PowersUi.masteryBar(g, right - mw, dy + 12, mw, mastery);
            nameRight = right - mw - 8;
        }
        HologramRenderer.sprite(g, power.icon(), dx, dy, ICON, ICON);
        g.drawString(font, PowersUi.fit(font, power.name(), nameRight - dx - ICON - 5), dx + ICON + 5, dy + 4, WHITE);
        if (inside(mouseX, mouseY, dx, dy, nameRight - dx, ICON)) card = about(power);

        // Under it: the shown set's abilities as HUD slots, then the set's name, its pips and the next-set arrow.
        int set = setOf(power), sy = dy + ICON + PAD;
        List<AbilityView> abilities = set < power.sets().size() ? power.sets().get(set).abilities() : List.of();
        for (int i = 0; i < ABILITIES; i++) {
            int ax = dx + i * SLOT_STEP;
            PowerHud.drawAbility(g, font, power, set, i, ax, sy, partialTick);
            if (i < abilities.size() && inside(mouseX, mouseY, ax, sy, SLOT, SLOT)) {
                AbilityView ability = abilities.get(i);
                card = ability.locked() ? List.of(ability.description(), Component.translatable("screen.btm.powers.locked").withColor(GOLD))
                        : List.of(ability.description());
            }
        }
        int sets = power.sets().size();
        if (sets > 1) {
            boolean switchable = ClientPowers.selected().filter(view -> view.id().equals(power.id())).isPresent();
            int lx = dx + ABILITIES * SLOT_STEP + 7;
            Component name = power.sets().get(set).name().orElse(Component.translatable("screen.btm.powers.set", set + 1));
            int room = right - lx - (switchable ? ARROW_W + 4 : 0);
            String label = PowersUi.fit(font, name, room);
            g.drawString(font, label, lx, sy + 3, GOLD);
            int step = Mth.clamp((room + 1) / sets, 2, 7); // many sets: narrower pips, so they never run under the arrow
            for (int s = 0; s < sets; s++) // one pip per set, the shown one gold, as on the HUD badge
                g.fill(lx + s * step, sy + 14, lx + s * step + step - 1, sy + 16, s == set ? GOLD : PowerHud.CYAN_DIM);
            if (switchable) {
                arrowX = lx + Math.max(font.width(label), sets * step - 1) + 4;
                arrowY = sy + 2;
                boolean hover = inside(mouseX, mouseY, arrowX, arrowY, ARROW_W, ARROW_H);
                HologramRenderer.ui(g, hover ? "arrow_right_hover" : "arrow_right", arrowX, arrowY, ARROW_W, ARROW_H);
            }
        }
        return card;
    }

    private void renderGrid(GuiGraphics g, List<PowerView> powers, int hovered) {
        int cols = cols(), rows = rows(), gy = gridY();
        for (int i = scroll * cols; i < Math.min(powers.size(), (scroll + rows) * cols); i++) {
            PowerView view = powers.get(i);
            int cx = x + i % cols * CELL_STEP, cy = gy + (i / cols - scroll) * CELL_STEP;
            HologramRenderer.ui(g, view.id().equals(picked) ? "socket_selected" : i == hovered ? "socket_hover" : "socket", cx, cy, CELL, CELL);
            HologramRenderer.sprite(g, view.icon(), cx + (CELL - ICON) / 2, cy + (CELL - ICON) / 2, ICON, ICON);
            int slot = slotOf(view);
            if (slot >= 0) PowerHud.keyCap(g, font, Integer.toString(slot + 1), cx + 1, cy + 1, CELL - 2); // equipped: its socket number
        }
        PowersUi.scrollbar(g, x + w - SCROLLBAR, gy, SCROLLBAR, rows * CELL_STEP - (CELL_STEP - CELL), rows, totalRows(), scroll, maxScroll());
    }

    /** A power's hover card: its name, and its description when it has one. */
    private static List<Component> about(PowerView power) {
        return power.description().map(description -> List.of(power.name(), description)).orElse(List.of(power.name()));
    }
}
