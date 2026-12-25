package com.plaguegiver132.btm.client.power;

import java.util.ArrayList;
import java.util.List;

import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.hologram.HologramRenderer;
import com.plaguegiver132.btm.network.PowerSyncPayload.MasteryView;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Drawing helpers shared by the Powers screen's tabs. */
final class PowersUi {
    static final int WHITE = 0xFFFFFFFF, TEXT = 0xFFBFE4FF, DIM = 0xFF7FB2DA, GOLD = PowerHud.GOLD, LINE = 10;
    private static final int CARD_PAD = 5, CARD_WRAP = 180;

    private PowersUi() {}

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** {@code text} cut to {@code maxWidth} px with an ellipsis when it is too long. */
    static String fit(Font font, Component text, int maxWidth) {
        String s = text.getString();
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, maxWidth - font.width("\u2026")) + "\u2026";
    }

    /** Returns the y under the last line. */
    static int drawWrapped(GuiGraphics graphics, Font font, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            graphics.drawString(font, line, x, y, colour);
            y += LINE;
        }
        return y;
    }

    /** A key name on a framed cap, or the always-on glyph for a passive ({@code key} null). */
    static void keyBadge(GuiGraphics graphics, Font font, Component key, int x, int y, int w) {
        if (key == null) {
            HologramRenderer.ui(graphics, "passive", x + (w - 11) / 2, y + 2, 11, 7);
            return;
        }
        graphics.fill(x, y, x + w, y + 10, 0xC0030A16);
        graphics.renderOutline(x, y, w, 10, PowerHud.CYAN_DIM);
        graphics.drawCenteredString(font, fit(font, key, w - 2), x + w / 2, y + 1, WHITE);
    }

    static Component keyName(int slot) {
        KeyMapping key = BtmKeys.USE_ABILITY[slot];
        return key.isUnbound() ? Component.literal("-") : key.getTranslatedKeyMessage();
    }

    /**
     * A hover card beside the mouse on the {@code inset} sprite, flipped and clamped to stay on screen: the first line
     * white, the rest light blue (a line's own colour wins), each wrapped at 180 px. Draw it last.
     */
    static void card(GuiGraphics graphics, Font font, List<Component> lines, int mouseX, int mouseY, int screenW, int screenH) {
        List<FormattedCharSequence> rows = new ArrayList<>();
        int head = 0, w = 0;
        for (int i = 0; i < lines.size(); i++) {
            for (FormattedCharSequence row : font.split(lines.get(i), CARD_WRAP)) {
                rows.add(row);
                w = Math.max(w, font.width(row));
            }
            if (i == 0) head = rows.size();
        }
        if (rows.isEmpty()) return;
        w += 2 * CARD_PAD;
        int h = rows.size() * LINE - 2 + 2 * CARD_PAD;
        int x = mouseX + 12 + w > screenW - 2 ? mouseX - 12 - w : mouseX + 12;
        x = Mth.clamp(x, 2, Math.max(2, screenW - 2 - w));
        int y = Mth.clamp(mouseY - 12, 2, Math.max(2, screenH - 2 - h));
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400); // above everything the screen drew
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, PowerHud.SHADE); // the inset is translucent: keep the text readable
        HologramRenderer.ui(graphics, "inset", x, y, w, h);
        for (int i = 0; i < rows.size(); i++)
            graphics.drawString(font, rows.get(i), x + CARD_PAD, y + CARD_PAD + i * LINE, i < head ? WHITE : TEXT);
        graphics.pose().popPose();
    }

    /** A 2 px bar on a dim track: the cyan part is the XP into the level, all gold at max level ({@code next} 0). */
    static void masteryBar(GuiGraphics graphics, int x, int y, int w, MasteryView mastery) {
        masteryBar(graphics, x, y, w, 2, mastery);
    }

    /** The same bar {@code h} px tall (the HUD badge uses 1). */
    static void masteryBar(GuiGraphics graphics, int x, int y, int w, int h, MasteryView mastery) {
        graphics.fill(x, y, x + w, y + h, 0x702E6E9E);
        boolean max = mastery.next() <= 0;
        // In double: next can be near Long.MAX_VALUE with a steep growth, so w * xp would overflow.
        int fill = max ? w : (int) (w * Mth.clamp((double) mastery.xp() / mastery.next(), 0, 1));
        if (fill > 0) graphics.fill(x, y, x + fill, y + h, max ? GOLD : PowerHud.CYAN);
    }

    /** A thumb on a dark track, sized by how much of {@code total} is {@code visible}; nothing when it all fits. */
    static void scrollbar(GuiGraphics g, int x, int y, int w, int trackH, int visible, int total, int scroll, int max) {
        if (max <= 0) return;
        int thumbH = Math.max(8, trackH * visible / total), thumbY = y + (trackH - thumbH) * scroll / max;
        g.fill(x, y, x + w, y + trackH, 0xA0030A16);
        g.fill(x, thumbY, x + w, thumbY + thumbH, PowerHud.CYAN);
    }
}
