package com.plaguegiver132.btm.power;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.AbyssalSightAbility;
import com.plaguegiver132.btm.power.ability.EmberSoulAbility;
import com.plaguegiver132.btm.power.ability.FlightAbility;
import com.plaguegiver132.btm.power.ability.NightVisionAbility;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Turns equipped powers' passive parts on and off, and runs their tick and damage hooks. */
public final class PassiveAbilities {
    private PassiveAbilities() {}

    /**
     * Brings the applied passives in line with the powers equipped now. A passive whose slot, set and ability are unchanged is
     * left alone (no night-vision flicker, no flight toggling); every other btm power modifier is removed.
     */
    public static void refresh(ServerPlayer player) {
        boolean flying = player.getAbilities().flying;
        Map<ResourceLocation, Ability> wanted = usable(player);
        Map<ResourceLocation, Ability> old = player.getData(PowerAttachments.APPLIED_PASSIVES);
        boolean removed = false;
        for (Map.Entry<ResourceLocation, Ability> e : old.entrySet()) {
            if (e.getValue().equals(wanted.get(e.getKey()))) continue;
            e.getValue().remove(player, e.getKey());
            removed = true;
        }
        BuiltInRegistries.ATTRIBUTE.holders().forEach(attribute -> {
            AttributeInstance instance = player.getAttributes().hasAttribute(attribute) ? player.getAttribute(attribute) : null;
            if (instance == null) return;
            instance.getModifiers().stream().map(AttributeModifier::id)
                    .filter(id -> isPowerId(id) && !(old.containsKey(id) && old.get(id).equals(wanted.get(id)))).toList()
                    .forEach(instance::removeModifier);
        });
        // A removal can undo shared state a kept passive set (two flight powers share the flying speed); applying is idempotent.
        for (Map.Entry<ResourceLocation, Ability> e : wanted.entrySet()) {
            if (removed || !e.getValue().equals(old.get(e.getKey()))) e.getValue().apply(player, e.getKey());
        }
        player.setData(PowerAttachments.APPLIED_PASSIVES, wanted);

        // A night-vision power gone while the player was offline left nothing in APPLIED_PASSIVES to undo.
        if (wanted.values().stream().noneMatch(a -> a instanceof NightVisionAbility || a instanceof AbyssalSightAbility)) new NightVisionAbility().remove(player, null);
        if (wanted.values().stream().noneMatch(a -> a instanceof EmberSoulAbility)) EmberSoulAbility.removeOurs(player);
        // Flight's remove lands the player before apply grants flight again; keep them in the air if they still may fly.
        if (flying && player.mayFly() && !player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
    }

    /**
     * Login only (so another mod's flying speed isn't reset on every power change): a flight power gone while the player
     * was offline left its flying speed, and maybe flight, behind.
     */
    static void clearOrphanedFlight(ServerPlayer player) {
        if (player.getData(PowerAttachments.APPLIED_PASSIVES).values().stream().anyMatch(a -> a instanceof FlightAbility)) return;
        if (player.getAbilities().getFlyingSpeed() == FlightAbility.VANILLA_FLYING_SPEED && !(player.getAbilities().flying && !player.mayFly())) return;
        player.getAbilities().setFlyingSpeed(FlightAbility.VANILLA_FLYING_SPEED);
        if (!player.mayFly()) player.getAbilities().flying = false;
        player.onUpdateAbilities();
    }

    private static boolean isPowerId(ResourceLocation id) {
        return id.getNamespace().equals(BeyondTheMultiverse.MODID) && id.getPath().startsWith("power/");
    }

    /** Modifier id → ability, for every {@link #equipped} part. */
    private static Map<ResourceLocation, Ability> usable(ServerPlayer player) {
        Map<ResourceLocation, Ability> usable = new LinkedHashMap<>();
        for (Part part : equipped(player)) usable.put(part.id(), part.ability());
        return usable;
    }

    /** An equipped ability: its modifier id, the power it belongs to (credited for what it does), the ability. */
    private record Part(ResourceLocation id, ResourceLocation power, Ability ability) {}

    /**
     * The equipped powers' effective abilities that are not locked ({@code btm:power/<slot>/<set>/<i>}) and their bought
     * passive nodes ({@code btm:power/<slot>/node/<node id>}).
     */
    private static List<Part> equipped(ServerPlayer player) {
        List<Part> parts = new ArrayList<>();
        List<Optional<ResourceLocation>> slots = PowerService.get(player).slots(); // normalised: only powers that exist
        for (int slot = 0; slot < slots.size(); slot++) {
            if (slots.get(slot).isEmpty()) continue;
            ResourceLocation id = slots.get(slot).get();
            EffectivePower power = SkillService.effective(player, id);
            // Every set, not only the selected one: switching sets or powers never turns a passive off.
            for (int set = 0; set < power.power().sets().size(); set++) {
                List<Ability> abilities = power.power().sets().get(set).abilities();
                for (int i = 0; i < abilities.size(); i++) {
                    if (!power.locked(set, i)) parts.add(new Part(id(slot + "/" + set + "/" + i), id, abilities.get(i)));
                }
            }
            for (EffectivePower.NodePassive node : power.passives()) parts.add(new Part(id(slot + "/node/" + node.node()), id, node.ability()));
        }
        return parts;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "power/" + path);
    }

    private static PowerCredit.Credit credit(ServerPlayer player, Part part) {
        return PowerCredit.of(player, part.power(), part.ability());
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean slow = player.server.getTickCount() % 20 == 0;
        for (Part part : equipped(player)) {
            PowerCredit.run(credit(player, part), () -> part.ability().everyTick(player));
            if (slow) PowerCredit.run(credit(player, part), () -> part.ability().tick(player));
        }
        if (slow) {
            SkillService.everySecond(player);
            // At most one full sync a second from XP gains and quest counts: the payload carries trees and the whole codex.
            if (Boolean.TRUE.equals(player.removeData(PowerAttachments.SYNC_DUE))) PowerService.sync(player);
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        float amount = event.getAmount();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && attacker != event.getEntity()) {
            for (Part part : equipped(attacker)) {
                float in = amount;
                amount = PowerCredit.call(credit(attacker, part), () -> part.ability().modifyOutgoingDamage(attacker, event.getEntity(), event.getSource(), in));
            }
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            for (Part part : equipped(player)) {
                float in = amount;
                amount = PowerCredit.call(credit(player, part), () -> part.ability().modifyIncomingDamage(player, event.getSource(), in));
            }
        }
        if (amount != event.getAmount()) event.setAmount(amount);
    }

    /** Respawn makes a new player: passives back on, a fresh sync, and the HUD told that cooldowns were reset. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PowerService.changed(player);
        Registry<Power> powers = PowerService.powers(player);
        for (ResourceLocation id : PowerService.get(player).unlocked()) {
            if (powers.containsKey(id)) ActiveAbilities.sendCooldowns(player, id, SkillService.effective(player, id).power());
        }
    }

    // changed(), not refresh(): also re-syncs, so a powerSlots change made while online shows up.
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PowerService.changed(player);
    }
}
