package com.plaguegiver132.btm.power.ability;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.Abyss;
import com.plaguegiver132.btm.power.Ability;
import com.plaguegiver132.btm.power.AbilityType;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Active: {@code duration} ticks of invisibility (no particles) and +{@code speed} movement speed, wrapped in a burst of
 * shadow smoke on the way in and out. Mobs hunting the player lose track of them. Dealing damage ends it early.
 */
public record ShadowCloakAbility(int duration, float speed, int cooldown) implements Ability {
    public static final MapCodec<ShadowCloakAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Settings.intSetting("duration", 1, 1200, 100).forGetter(ShadowCloakAbility::duration),
            Settings.floatSetting("speed", 0f, 5f, 0.3f).forGetter(ShadowCloakAbility::speed),
            Settings.intSetting("cooldown", 0, 6000, 360).forGetter(ShadowCloakAbility::cooldown)
    ).apply(i, ShadowCloakAbility::new));

    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "shadow_cloak");
    // Player -> game time the cloak ends. Not saved: after a restart only the invisibility effect remains.
    private static final Map<UUID, Long> CLOAKED = new ConcurrentHashMap<>();

    public static boolean cloaked(ServerPlayer player) {
        return CLOAKED.containsKey(player.getUUID());
    }

    @Override
    public AbilityType<?> type() {
        return BtmAbilities.SHADOW_CLOAK.get();
    }

    @Override
    public boolean active() {
        return true;
    }

    @Override
    public boolean activate(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, false, false, true));
        Settings.addModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        CLOAKED.put(player.getUUID(), level.getGameTime() + duration);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) mob.setTarget(null);
        smoke(level, player);
        Vfx.fovKick(player, 0.08f, 10);
        Vfx.sound(level, player.position(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1f, 0.8f);
        Vfx.sound(level, player.position(), SoundEvents.FIRE_EXTINGUISH, 0.6f, 0.5f);
        Vfx.sound(level, player.position(), SoundEvents.PHANTOM_FLAP, 1f, 0.6f);
        return true;
    }

    @Override
    public void everyTick(ServerPlayer player) {
        Long until = CLOAKED.get(player.getUUID());
        if (until == null) return;
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now >= until || now < until - duration - 1 || !player.isAlive() || !player.hasEffect(MobEffects.INVISIBILITY)) {
            end(player);
            return;
        }
        // A faint shadow trail at the feet: a hint for sharp eyes, not a beacon.
        if (now % 4 == 0) Vfx.burst(level, Abyss.DARK, player.position().add(0, 0.15, 0), 1, 0.2, 0.0);
        if (now % 9 == 0) Vfx.burst(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), Abyss.GLOW), player.position().add(0, 0.3, 0), 1, 0.25, 0.01);
    }

    @Override
    public float modifyOutgoingDamage(ServerPlayer player, LivingEntity target, DamageSource source, float amount) {
        if (cloaked(player)) end(player);
        return amount;
    }

    @Override
    public void remove(ServerPlayer player, ResourceLocation id) {
        if (cloaked(player)) end(player);
    }

    /** Drops the cloak: our invisibility (a potion's, which shows particles, is kept), the speed, and a puff of smoke. */
    private static void end(ServerPlayer player) {
        CLOAKED.remove(player.getUUID());
        MobEffectInstance invis = player.getEffect(MobEffects.INVISIBILITY);
        if (invis != null && !invis.isVisible() && !invis.isAmbient()) player.removeEffect(MobEffects.INVISIBILITY);
        Settings.removeModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID);
        ServerLevel level = player.serverLevel();
        smoke(level, player);
        Vfx.sound(level, player.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 0.7f);
        Vfx.sound(level, player.position(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.5f, 0.5f);
    }

    /** A swirling burst of shadow: dark dust and smoke rolling outwards, violet motes spiralling up through it. */
    private static void smoke(ServerLevel level, ServerPlayer player) {
        Vec3 feet = player.position(), c = player.getBoundingBox().getCenter();
        Vfx.circle(level, ParticleTypes.LARGE_SMOKE, feet.add(0, 0.2, 0), 0.4, 16, 0.18, 0.02);
        Vfx.circle(level, Abyss.BLACK, feet.add(0, 0.4, 0), 0.5, 14, 0.12, 0.03);
        Vfx.burst(level, ParticleTypes.LARGE_SMOKE, c, 18, 0.45, 0.03);
        Vfx.burst(level, ParticleTypes.SQUID_INK, c, 10, 0.4, 0.05);
        Vfx.burst(level, Abyss.DARK, c, 20, 0.5, 0.02);
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            Vec3 at = feet.add(Math.cos(a) * 0.7, k * 0.16, Math.sin(a) * 0.7);
            Vfx.moving(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), k % 3 == 0 ? Abyss.PALE : Abyss.GLOW), at, new Vec3(-Math.sin(a) * 0.1, 0.06, Math.cos(a) * 0.1));
        }
        Vfx.ring(level, feet, Abyss.DEEP, 2f, 8);
    }

    @Override
    public Component describe() {
        return Component.translatable("ability.btm.shadow_cloak", Settings.seconds(duration), Settings.percent(speed), Settings.seconds(cooldown));
    }
}
