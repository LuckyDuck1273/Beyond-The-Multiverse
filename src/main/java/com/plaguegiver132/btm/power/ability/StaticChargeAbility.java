package com.plaguegiver132.btm.power.ability;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.AreaDamage;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.PowerCredit;
import com.plaguegiver132.btm.power.Storm;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Passive: +{@code speed} x base movement speed, and every {@code hits}th melee hit discharges an arc into the target for
 * {@code damage} extra damage. The player crackles when the next hit will discharge.
 */
public record StaticChargeAbility(float speed, int hits, float damage) implements Ability {
    public static final MapCodec<StaticChargeAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.floatSetting("speed", 0f, 5f, 0.2f).forGetter(StaticChargeAbility::speed),
            Settings.intSetting("hits", 1, 100, 6).forGetter(StaticChargeAbility::hits),
            Settings.floatSetting("damage", 0f, 100f, 4f).forGetter(StaticChargeAbility::damage)
    ).apply(i, StaticChargeAbility::new));

    // Player -> melee hits landed since the last discharge. Not saved.
    private static final Map<UUID, Integer> CHARGE = new ConcurrentHashMap<>();

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.STATIC_CHARGE.get();
    }

    @Override
    public void apply(ServerPlayer player, ResourceLocation id) {
        Settings.addModifier(player, Attributes.MOVEMENT_SPEED, id, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        Settings.removeModifier(player, Attributes.MOVEMENT_SPEED, id);
        CHARGE.remove(player.getUUID());
    }

    @Override
    public float modifyOutgoingDamage(ServerPlayer player, LivingEntity target, DamageSource source, float amount) {
        // A real melee swing that will land (not one swallowed by the target's hurt cooldown).
        if (!source.is(DamageTypes.PLAYER_ATTACK) || source.getDirectEntity() != player || target.invulnerableTime > 10 || !AreaDamage.canHit(player, target))
            return amount;
        int n = CHARGE.merge(player.getUUID(), 1, Integer::sum);
        if (n < hits) return amount;
        CHARGE.remove(player.getUUID());
        PowerCredit.hit(target); // the discharge is this power's damage; the swing it rides on is not
        ServerLevel level = player.serverLevel();
        Vec3 to = target.getBoundingBox().getCenter();
        Vfx.beam(level, Storm.hand(player), to, Storm.GLOW, 0.1f, 6, 0.25f);
        Vfx.beam(level, to.add(0, 1.6, 0), to, Storm.CORE, 0.06f, 4, 0.3f);
        Storm.sparks(level, to, 16, 0.35);
        Vfx.ring(level, target.position(), Storm.GLOW, 1.6f, 6);
        Vfx.sound(level, to, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.7f, 1.6f);
        Vfx.sound(level, to, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7f, 1.2f);
        return amount + damage;
    }

    @Override
    public void everyTick(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (CHARGE.getOrDefault(player.getUUID(), 0) == hits - 1 && player.tickCount % 3 == 0) {
            Vec3 hand = Storm.hand(player);
            Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), player.tickCount % 2 == 0 ? Storm.CORE : Storm.GLOW), hand, 2, 0.12, 0.08);
            if (player.tickCount % 9 == 0) Vfx.beam(level, hand, hand.add((level.random.nextDouble() - 0.5) * 0.8, -0.5, (level.random.nextDouble() - 0.5) * 0.8), Storm.GLOW, 0.03f, 2, 0.12f);
        }
        if (player.isSprinting() && player.tickCount % 4 == 0)
            Vfx.burst(level, Vfx.tint(BtmParticles.SPARK.get(), Storm.GLOW), player.position().add(0, 0.1, 0), 1, 0.2, 0.05);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.static_charge", Settings.percent(speed), Settings.num(hits), Settings.num(damage));
    }
}
