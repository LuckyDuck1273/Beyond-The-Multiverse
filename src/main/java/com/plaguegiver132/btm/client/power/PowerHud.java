package com.plaguegiver132.btm.client.power;

import java.util.List;
import java.util.Optional;

import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.hologram.HologramRenderer;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/**
 * Left of the hotbar, one framed bar: a pip per power slot (gold = selected), the selected power's badge (with a pip per
 * ability set under the icon for a many-set power, and a 1 px mastery bar along its inner bottom), then the 5 ability slots of its selected set with key names (or an
 * always-on glyph) in their corners and a rising cooldown fill with the seconds left, or a padlock while still locked.
 */
public final class PowerHud {
    private static final int PAD = 2, PIPS_W = 3, BADGE = 24, SLOT = 20, SLOT_GAP = 1, DIVIDER = 4, ICON = 16, GAP = 3;
    private static final int ABILITIES = BtmKeys.USE_ABILITY.length;
    /** 141 at 5 abilities: fits left of the hotbar on a 480-wide GUI (1920x1080 at GUI scale 4). */
    private static final int WIDTH = PAD + PIPS_W + 2 + BADGE + DIVIDER + ABILITIES * SLOT + (ABILITIES - 1) * SLOT_GAP + PAD;
    private static final int HEIGHT = BADGE + 2 * PAD;
    static final int GOLD = 0xFFFFD27A, CYAN = 0xFF4FB8F0, CYAN_DIM = 0xFF2E6E9E, SHADE = 0xB0020814;

    private PowerHud() {}

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (minecraft.options.hideGui || player == null || player.isSpectator() || ClientPowers.unlocked().isEmpty()) return;
        // Vanilla hotbar: 182 wide, centred; the off-hand slot sits 29 px left of it when the off hand is on the left.
        int right = graphics.guiWidth() / 2 - 91 - GAP;
        if (!player.getOffhandItem().isEmpty() && player.getMainArm().getOpposite() == HumanoidArm.LEFT) right -= 29;
        int y = graphics.guiHeight() - HEIGHT;
        if (right - WIDTH < 2) {
            // No room left of the hotbar: lift the bar above it, left-aligned with it, clear of hearts, armour and the action-bar text.
            right = graphics.guiWidth() / 2 - 91 + WIDTH;
            y = graphics.guiHeight() - 59 - HEIGHT - 16;
        }
        int left = right - WIDTH;
        Optional<PowerView> power = ClientPowers.selected();
        int selected = ClientPowers.selectedSlot();
        HologramRenderer.ui(graphics, "hud_frame", left, y, WIDTH, HEIGHT);

        // Power slot pips, a column left of the badge.
        int slots = ClientPowers.slots(), pipH = slots <= 3 ? 5 : 2, pipGap = slots <= 3 ? 2 : 1;
        int py = y + (HEIGHT - (slots * pipH + (slots - 1) * pipGap)) / 2, px = left + PAD + 1;
        for (int i = 0; i < slots; i++) {
            int colour = i == selected && power.isPresent() ? GOLD : ClientPowers.equipped(i).isPresent() ? CYAN : 0x50A0D8FF;
            graphics.fill(px, py, px + PIPS_W, py + pipH, colour);
            py += pipH + pipGap;
        }

        // The selected power's badge, and its set pips.
        int bx = left + PAD + PIPS_W + 2, by = y + PAD;
        HologramRenderer.ui(graphics, power.isPresent() ? "hud_badge" : "hud_slot_empty", bx, by, BADGE, BADGE);
        if (power.isPresent()) {
            HologramRenderer.sprite(graphics, power.get().icon(), bx + (BADGE - ICON) / 2, by + 2, ICON, ICON);
            int sets = power.get().sets().size();
            if (sets > 1) {
                int seg = Math.max(1, (ICON - (sets - 1)) / sets), total = sets * seg + sets - 1, sx = bx + (BADGE - total) / 2;
                for (int s = 0; s < sets; s++) {
                    graphics.fill(sx, by + 19, sx + seg, by + 21, s == ClientPowers.setIndex(selected) ? GOLD : CYAN_DIM);
                    sx += seg + 1;
                }
            }
            power.get().mastery().ifPresent(m -> PowersUi.masteryBar(graphics, bx + 3, by + BADGE - 3, BADGE - 6, 1, m));
        }
        int divider = bx + BADGE + DIVIDER / 2 - 1;
        graphics.fill(divider, y + 6, divider + 1, y + HEIGHT - 6, 0x804FB8F0);

        // Its selected set's abilities.
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        int set = ClientPowers.setIndex(selected);
        for (int i = 0; i < ABILITIES; i++) {
            int x = bx + BADGE + DIVIDER + i * (SLOT + SLOT_GAP), sy = y + (HEIGHT - SLOT) / 2;
            if (power.isPresent()) drawAbility(graphics, minecraft.font, power.get(), set, i, x, sy, partialTick);
            else HologramRenderer.ui(graphics, "hud_slot_empty", x, sy, SLOT, SLOT);
        }
    }

    /**
     * One 20x20 ability slot: ability {@code index} of set {@code set} of {@code power} (an empty slot past its last
     * ability), with its key name (or the always-on glyph) and cooldown; a locked ability is shaded under a padlock instead.
     */
    static void drawAbility(GuiGraphics graphics, Font font, PowerView power, int set, int index, int x, int y, float partialTick) {
        List<AbilityView> abilities = set >= 0 && set < power.sets().size() ? power.sets().get(set).abilities() : List.of();
        if (index < 0 || index >= abilities.size()) {
            HologramRenderer.ui(graphics, "hud_slot_empty", x, y, SLOT, SLOT);
            return;
        }
        AbilityView ability = abilities.get(index);
        HologramRenderer.ui(graphics, "hud_slot", x, y, SLOT, SLOT);
        int ix = x + (SLOT - ICON) / 2, iy = y + (SLOT - ICON) / 2;
        HologramRenderer.sprite(graphics, ClientPowers.icon(power, ability), ix, iy, ICON, ICON);
        if (ability.locked()) {
            graphics.fill(ix, iy, ix + ICON, iy + ICON, SHADE);
            HologramRenderer.ui(graphics, "padlock", x + (SLOT - 7) / 2, y + (SLOT - 9) / 2, 7, 9);
        } else if (ability.active()) {
            float fraction = ClientPowers.cooldownFraction(power.id(), set, index, partialTick);
            int shade = (int) Math.ceil(ICON * fraction);
            if (shade > 0) {
                // Cooling down: dark from the top, the ready part rising from the bottom under a cyan edge.
                graphics.fill(ix, iy, ix + ICON, iy + shade, SHADE);
                if (shade < ICON) graphics.fill(ix, iy + shade, ix + ICON, iy + shade + 1, CYAN);
                long ticks = ClientPowers.cooldownTicks(power.id(), set, index);
                if (ticks >= 20) graphics.drawCenteredString(font, Long.toString((ticks + 19) / 20), x + SLOT / 2, y + 7, 0xFFFFFFFF);
            }
            KeyMapping key = BtmKeys.USE_ABILITY[index];
            if (!key.isUnbound()) keyCap(graphics, font, key.getTranslatedKeyMessage().getString(), x + 1, y + 1, SLOT - 2);
        } else {
            HologramRenderer.ui(graphics, "passive", x + 1, y + 1, 11, 7); // always on
        }
    }

    /** A key name at half size on a dark cap, in a slot's top-left corner, cut to {@code maxWidth} px. */
    static void keyCap(GuiGraphics graphics, Font font, String name, int x, int y, int maxWidth) {
        String text = font.plainSubstrByWidth(name, (maxWidth - 2) * 2);
        int w = (font.width(text) + 1) / 2 + 2;
        graphics.fill(x, y, x + w, y + 6, 0xD0030A16);
        graphics.pose().pushPose();
        graphics.pose().translate(x + 1, y + 1, 0);
        graphics.pose().scale(0.5f, 0.5f, 1);
        graphics.drawString(font, text, 0, 0, 0xFFD8F4FF, false);
        graphics.pose().popPose();
    }
}
