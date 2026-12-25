package com.plaguegiver132.btm.client.power;

import static com.plaguegiver132.btm.client.power.PowersUi.DIM;
import static com.plaguegiver132.btm.client.power.PowersUi.GOLD;
import static com.plaguegiver132.btm.client.power.PowersUi.WHITE;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;
import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.hologram.HologramRenderer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The K screen: a hologram panel sized to the GUI with a header, a row of tabs and the current tab's body. Click a tab,
 * or use Left/Right or Tab/Shift+Tab; the last tab is remembered until the game closes. Input goes to the current tab
 * first.
 */
public class PowersScreen extends Screen {
    private static final int HEADER_H = 18, TAB_H = 16, TAB_GAP = 2, TAB_PAD = 10, TAB_MIN_W = 60, MARGIN = 8;

    /** The tab shown last, kept for the rest of the game session. */
    private static int lastTab;

    private final List<PowersTab> tabs = List.of(new LoadoutTab(), new SkillTreeTab(), new CodexTab());
    private int tab = Math.min(lastTab, tabs.size() - 1);
    /** False while K is still held from opening the screen: its key-repeat must not close it. */
    private boolean openKeyArmed = !keyDown(BtmKeys.OPEN_POWERS);

    public PowersScreen() {
        super(Component.translatable("screen.btm.powers.title"));
    }

    private static boolean keyDown(KeyMapping mapping) {
        InputConstants.Key key = mapping.getKey(); // a mouse button or unbound key has no keysym to poll
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0
                && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key.getValue());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // No dim, no blur: the world stays visible.
    }

    @Override
    protected void init() {
        refresh(); // a resize changes what fits
    }

    /** Called by {@link ClientPowers} when a sync arrives: every tab drops what no longer exists. */
    void refresh() {
        tabs.forEach(PowersTab::refresh);
    }

    private PowersTab current() {
        return tabs.get(tab);
    }

    private void show(int index) {
        if (index != tab) current().hidden();
        tab = lastTab = index;
    }

    // ---- layout ----

    private int panelW() {
        return PowersLayout.panelWidth(width);
    }

    private int panelH() {
        return PowersLayout.panelHeight(height);
    }

    private int left() {
        return (width - panelW()) / 2;
    }

    private int top() {
        return (height - panelH()) / 2;
    }

    private int tabY() {
        return top() + 4 + HEADER_H + 3;
    }

    /** Every tab is as wide as the widest title needs. */
    private int tabW() {
        int w = TAB_MIN_W;
        for (PowersTab t : tabs) w = Math.max(w, font.width(t.title()) + 2 * TAB_PAD);
        return w;
    }

    private int tabX(int index) {
        return left() + MARGIN + index * (tabW() + TAB_GAP);
    }

    private int tabAt(double mx, double my) {
        for (int i = 0; i < tabs.size(); i++)
            if (PowersUi.inside(mx, my, tabX(i), tabY(), tabW(), TAB_H)) return i;
        return -1;
    }

    private int bodyY() {
        return tabY() + TAB_H + 5;
    }

    // ---- input ----

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (BtmKeys.OPEN_POWERS.matches(keyCode, scanCode)) {
            if (openKeyArmed) onClose();
            return true;
        }
        int step = switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_RIGHT -> 1;
            case GLFW.GLFW_KEY_TAB -> hasShiftDown() ? -1 : 1;
            default -> 0;
        };
        if (step != 0) { // before super: it would move widget focus with these keys
            show(PowersLayout.nextTab(tab, step, tabs.size()));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers); // Escape closes
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (BtmKeys.OPEN_POWERS.matches(keyCode, scanCode)) openKeyArmed = true;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (current().mouseClicked(mouseX, mouseY, button)) return true;
        int clicked = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? tabAt(mouseX, mouseY) : -1;
        if (clicked >= 0) {
            show(clicked);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return current().mouseReleased(mouseX, mouseY, button) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return current().mouseDragged(mouseX, mouseY, button, dragX, dragY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return current().mouseScrolled(mouseX, mouseY, scrollX, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick); // no widgets; keeps NeoForge's screen render hooks
        int x = left(), y = top(), w = panelW(), h = panelH();
        HologramRenderer.ui(graphics, "panel", x, y, w, h);
        HologramRenderer.scanlines(graphics, x + 2, y + 2, w - 4, h - 4);

        // Header: title left, found count right.
        HologramRenderer.ui(graphics, "header", x + 4, y + 4, w - 8, HEADER_H);
        graphics.drawString(font, title, x + 14, y + 4 + (HEADER_H - 8) / 2, WHITE);
        Component found = Component.translatable("screen.btm.powers.found", ClientPowers.found(), ClientPowers.total());
        graphics.drawString(font, found, x + w - 14 - font.width(found), y + 4 + (HEADER_H - 8) / 2, DIM);

        // Tabs on a line that is open under the current one, so it joins the body.
        int ty = tabY(), tw = tabW(), hovered = tabAt(mouseX, mouseY), line = ty + TAB_H - 1;
        for (int i = 0; i < tabs.size(); i++) {
            int tx = tabX(i);
            HologramRenderer.ui(graphics, i == tab ? "tab_selected" : i == hovered ? "tab_hover" : "tab", tx, ty, tw, TAB_H);
            graphics.drawCenteredString(font, tabs.get(i).title(), tx + tw / 2, ty + (TAB_H - 8) / 2, i == tab ? GOLD : i == hovered ? WHITE : DIM);
        }
        graphics.fill(x + 4, line, tabX(tab), line + 1, PowerHud.CYAN_DIM);
        graphics.fill(tabX(tab) + tw, line, x + w - 4, line + 1, PowerHud.CYAN_DIM);

        int by = bodyY();
        current().render(graphics, x + MARGIN, by, w - 2 * MARGIN, y + h - MARGIN - by, mouseX, mouseY, partialTick);
    }
}
