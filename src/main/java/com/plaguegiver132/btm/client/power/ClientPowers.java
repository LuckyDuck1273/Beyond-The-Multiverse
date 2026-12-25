package com.plaguegiver132.btm.client.power;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.network.PowerCooldownPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload;
import com.plaguegiver132.btm.network.PowerSyncPayload.AbilityView;
import com.plaguegiver132.btm.network.PowerSyncPayload.CodexView;
import com.plaguegiver132.btm.network.PowerSyncPayload.PowerView;
import com.plaguegiver132.btm.network.PowerSyncPayload.SetView;
import com.plaguegiver132.btm.network.PowerSyncPayload.UniverseView;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Client side: the last power sync from the server, and each ability's running cooldown. */
public final class ClientPowers {
    /** {@code readyTick} is in client level game ticks. */
    public record Cooldown(long readyTick, int total) {}

    private static PowerSyncPayload last;
    /** By {@code "<power>#<set>#<ability>"}, as the server keys them. */
    private static final Map<String, Cooldown> COOLDOWNS = new HashMap<>();
    /** Whether each ability icon texture exists in the client's resource packs. shortcut: not re-checked on F3+T, only after relogging. */
    private static final Map<ResourceLocation, Boolean> ICON_EXISTS = new HashMap<>();

    private ClientPowers() {}

    public static void onSync(PowerSyncPayload payload) {
        last = payload;
        if (Minecraft.getInstance().screen instanceof PowersScreen screen) screen.refresh();
    }

    public static void onCooldown(PowerCooldownPayload payload) {
        if (Minecraft.getInstance().level == null) return;
        COOLDOWNS.put(payload.power() + "#" + payload.set() + "#" + payload.ability(), new Cooldown(Minecraft.getInstance().level.getGameTime() + payload.ticks(), payload.ticks()));
    }

    /** On logout: forget everything from the old server. */
    public static void clear() {
        last = null;
        COOLDOWNS.clear();
        ICON_EXISTS.clear();
    }

    /** Null until the first sync. */
    public static PowerSyncPayload last() {
        return last;
    }

    public static int slots() {
        return last == null ? 0 : last.slots();
    }

    /** The power in a slot; empty for an empty or out-of-range slot. */
    public static Optional<PowerView> equipped(int slot) {
        if (last == null || slot < 0 || slot >= last.equipped().size()) return Optional.empty();
        return last.equipped().get(slot).flatMap(id -> unlocked().stream().filter(view -> view.id().equals(id)).findFirst());
    }

    /** The selected power slot (0 until the first sync). */
    public static int selectedSlot() {
        return last == null ? 0 : last.selected();
    }

    public static Optional<PowerView> selected() {
        return equipped(selectedSlot());
    }

    /** The selected set index of power slot {@code slot}. */
    public static int setIndex(int slot) {
        return last == null || slot < 0 || slot >= last.sets().size() ? 0 : last.sets().get(slot);
    }

    /** The selected power's selected set. */
    public static Optional<SetView> selectedSet() {
        int set = setIndex(selectedSlot());
        return selected().filter(view -> set < view.sets().size()).map(view -> view.sets().get(set));
    }

    /** The ability in ability slot {@code slot} (0-4) of the selected set; empty past its last ability. */
    public static Optional<AbilityView> ability(int slot) {
        return selectedSet().filter(set -> slot >= 0 && slot < set.abilities().size()).map(set -> set.abilities().get(slot));
    }

    /** The ability's own icon, or the power's when that texture is not in any resource pack. */
    public static ResourceLocation icon(PowerView power, AbilityView ability) {
        return icon(power, ability.icon());
    }

    /** {@code icon} (an ability's or a skill node's), or the power's when that texture is not in any resource pack. */
    public static ResourceLocation icon(PowerView power, ResourceLocation icon) {
        boolean exists = ICON_EXISTS.computeIfAbsent(icon, id -> Minecraft.getInstance().getResourceManager().getResource(id).isPresent());
        return exists ? icon : power.icon();
    }

    public static List<PowerView> unlocked() {
        return last == null ? List.of() : last.unlocked();
    }

    /** Every power, sorted by id, unlocked or not. */
    public static List<CodexView> codex() {
        return last == null ? List.of() : last.codex();
    }

    /** Under a Power Core's name: its power (the raw id if this server has no such power) and whether it is already unlocked. */
    public static void coreTooltip(ItemTooltipEvent event) {
        ResourceLocation id = event.getItemStack().get(BeyondTheMultiverse.POWER_COMPONENT);
        if (id == null || !event.getItemStack().is(BeyondTheMultiverse.POWER_CORE)) return;
        Optional<CodexView> power = codex().stream().filter(view -> view.id().equals(id)).findFirst();
        event.getToolTip().add(1, power.map(CodexView::name).orElse(Component.literal(id.toString())).copy().withStyle(ChatFormatting.AQUA));
        if (power.filter(CodexView::unlocked).isPresent())
            event.getToolTip().add(2, Component.translatable("item.btm.power_core.owned").withStyle(ChatFormatting.GRAY));
    }

    /** Powers found per universe, for universes that list any. */
    public static List<UniverseView> universes() {
        return last == null ? List.of() : last.universes();
    }

    /** Powers unlocked out of all powers. */
    public static int found() {
        return last == null ? 0 : last.found();
    }

    public static int total() {
        return last == null ? 0 : last.total();
    }

    /** Game ticks until the ability is ready; 0 when it is (or has no cooldown). */
    public static long cooldownTicks(ResourceLocation power, int set, int ability) {
        Cooldown cooldown = COOLDOWNS.get(power + "#" + set + "#" + ability);
        Minecraft minecraft = Minecraft.getInstance();
        if (cooldown == null || minecraft.level == null) return 0;
        return Math.max(0, cooldown.readyTick() - minecraft.level.getGameTime());
    }

    /** 1 when the cooldown has just started, falling to 0 when the ability is ready (also 0 with no cooldown). */
    public static float cooldownFraction(ResourceLocation power, int set, int ability, float partialTick) {
        Cooldown cooldown = COOLDOWNS.get(power + "#" + set + "#" + ability);
        Minecraft minecraft = Minecraft.getInstance();
        if (cooldown == null || cooldown.total() <= 0 || minecraft.level == null) return 0;
        float left = cooldown.readyTick() - (minecraft.level.getGameTime() + partialTick);
        return Mth.clamp(left / cooldown.total(), 0, 1);
    }
}
