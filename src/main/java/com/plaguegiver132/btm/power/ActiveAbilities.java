package com.plaguegiver132.btm.power;

import java.util.Map;

import com.plaguegiver132.btm.network.PowerCooldownPayload;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** The ability keys: slot i fires ability i of the selected power's selected set, if it is active and off cooldown. */
public final class ActiveAbilities {
    private ActiveAbilities() {}

    /** False, with no message, for a dead or spectating player, no selected power, an out-of-range, empty, locked or passive slot, a cooldown, or if it did not fire. */
    public static boolean use(ServerPlayer player, int slot) {
        if (!player.isAlive() || player.isSpectator() || slot < 0 || slot >= AbilitySet.MAX_ABILITIES) return false;
        PlayerPowers data = PowerService.get(player);
        if (data.selectedPower().isEmpty()) return false;
        ResourceLocation id = data.selectedPower().get();
        int set = data.selectedSet();
        EffectivePower power = SkillService.effective(player, id);
        AbilitySet abilities = power.power().sets().get(set);
        if (slot >= abilities.abilities().size() || power.locked(set, slot)) return false;
        Ability ability = abilities.abilities().get(slot);
        Map<String, Long> cooldowns = player.getData(PowerAttachments.COOLDOWNS);
        long now = player.server.getTickCount();
        String key = key(id, set, slot);
        if (!ability.active() || now < cooldowns.getOrDefault(key, 0L)) return false;
        if (!PowerCredit.call(PowerCredit.of(player, id, ability), () -> ability.activate(player))) return false;
        cooldowns.put(key, now + Math.max(1, ability.cooldown())); // at most once a tick, even at cooldown 0
        sendCooldown(player, id, set, slot, ability);
        SkillService.onUse(player, id, ability);
        return true;
    }

    /** The cooldown key: per (power, set, ability), so switching away and back keeps it running. */
    static String key(ResourceLocation power, int set, int ability) {
        return power + "#" + set + "#" + ability;
    }

    /** Tells the HUD how long the ability has left. */
    static void sendCooldown(ServerPlayer player, ResourceLocation id, int set, int index, Ability ability) {
        long left = player.getData(PowerAttachments.COOLDOWNS).getOrDefault(key(id, set, index), 0L) - player.server.getTickCount();
        // An ability at cooldown 0 holds a 1-tick floor; report it as 0 so the HUD shows no shade.
        int ticks = ability.cooldown() == 0 ? 0 : (int) Math.max(0, left);
        PacketDistributor.sendToPlayer(player, new PowerCooldownPayload(id, set, index, ticks));
    }

    /** Sends every active ability's cooldown of {@code power}: after respawn, so the HUD forgets the old ones. */
    static void sendCooldowns(ServerPlayer player, ResourceLocation id, Power power) {
        for (int set = 0; set < power.sets().size(); set++) {
            AbilitySet abilities = power.sets().get(set);
            for (int i = 0; i < abilities.abilities().size(); i++) {
                if (abilities.abilities().get(i).active()) sendCooldown(player, id, set, i, abilities.abilities().get(i));
            }
        }
    }
}
