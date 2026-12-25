package com.plaguegiver132.btm.power;

import com.mojang.serialization.Codec;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** One part of a power. Implementations are records decoded by their {@link AbilityType}'s codec. */
public interface Ability {
    /** Decodes {@code {"type": "<ability type id>", ...settings}}. Lazy: implementing records initialise this interface, and must not need the registry. */
    Codec<Ability> CODEC = Codec.lazyInitialized(() -> BtmAbilities.REGISTRY.byNameCodec().dispatch(Ability::type, AbilityType::codec));

    AbilityType<?> type();
    default boolean active() { return false; }                     // fires from the slot key
    default int cooldown() { return 0; }                           // ticks, active abilities only
    default boolean activate(ServerPlayer p) { return false; }     // true = fired, start cooldown
    default void apply(ServerPlayer p, ResourceLocation id) {}     // passive on; id is unique per slot+set+ability, use it for modifiers
    default void remove(ServerPlayer p, ResourceLocation id) {}    // passive off
    default void tick(ServerPlayer p) {}                           // every 20 ticks while equipped
    default void everyTick(ServerPlayer p) {}                      // every tick while equipped: keep it cheap (particles, counters)
    default float modifyIncomingDamage(ServerPlayer p, DamageSource s, float amount) { return amount; }
    default float modifyOutgoingDamage(ServerPlayer p, LivingEntity target, DamageSource s, float amount) { return amount; } // p is the source's entity
    Component describe();                                          // one line for the Powers screen
}
