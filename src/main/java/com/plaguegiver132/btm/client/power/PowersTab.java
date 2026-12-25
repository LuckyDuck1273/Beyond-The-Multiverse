package com.plaguegiver132.btm.client.power;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * One tab of {@link PowersScreen}: draws itself in the body rectangle it is given each frame (remembering it for hit
 * tests) and handles input there; an input method returns false to let the screen handle it.
 */
interface PowersTab {
    Component title();

    void render(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float partialTick);

    default boolean mouseClicked(double mx, double my, int button) {
        return false;
    }

    default boolean mouseReleased(double mx, double my, int button) {
        return false;
    }

    default boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return false;
    }

    default boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return false;
    }

    /** A new sync arrived or the screen was resized: drop picks and scroll that no longer fit. */
    default void refresh() {}

    /** The screen switched away from this tab: forget presses and hovers, as their release or move goes elsewhere. */
    default void hidden() {}
}
