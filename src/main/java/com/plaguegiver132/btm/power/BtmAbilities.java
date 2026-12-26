package com.plaguegiver132.btm.power;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.ability.ChainLightningAbility;
import com.plaguegiver132.btm.power.ability.DamageResistanceAbility;
import com.plaguegiver132.btm.power.ability.LightningBoltAbility;
import com.plaguegiver132.btm.power.ability.StaticChargeAbility;
import com.plaguegiver132.btm.power.ability.StormShieldAbility;
import com.plaguegiver132.btm.power.ability.AbyssalSightAbility;
import com.plaguegiver132.btm.power.ability.ShadowCloakAbility;
import com.plaguegiver132.btm.power.ability.GravityWellAbility;
import com.plaguegiver132.btm.power.ability.VoidLanceAbility;
import com.plaguegiver132.btm.power.ability.VoidStepAbility;
import com.plaguegiver132.btm.power.ability.ThunderLeapAbility;
import com.plaguegiver132.btm.power.ability.EmberSoulAbility;
import com.plaguegiver132.btm.power.ability.EnergyBlastAbility;
import com.plaguegiver132.btm.power.ability.FireballAbility;
import com.plaguegiver132.btm.power.ability.FlameDashAbility;
import com.plaguegiver132.btm.power.ability.HealAbility;
import com.plaguegiver132.btm.power.ability.InfernoRingAbility;
import com.plaguegiver132.btm.power.ability.MeteorAbility;
import com.plaguegiver132.btm.power.ability.FlightAbility;
import com.plaguegiver132.btm.power.ability.LeapAbility;
import com.plaguegiver132.btm.power.ability.NightVisionAbility;
import com.plaguegiver132.btm.power.ability.ShortTeleportAbility;
import com.plaguegiver132.btm.power.ability.ShieldAbility;
import com.plaguegiver132.btm.power.ability.SpeedAbility;
import com.plaguegiver132.btm.power.ability.SummonAbility;
import com.plaguegiver132.btm.power.ability.StrengthAbility;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/** The {@code btm:ability_type} registry. Modders add types with {@code DeferredRegister.create(BtmAbilities.REGISTRY_KEY, modid)}. */
public final class BtmAbilities {
    public static final ResourceKey<Registry<AbilityType<?>>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "ability_type"));
    // Not synced: clients never decode power files.
    public static final Registry<AbilityType<?>> REGISTRY = new RegistryBuilder<>(REGISTRY_KEY).create();

    public static final DeferredRegister<AbilityType<?>> TYPES = DeferredRegister.create(REGISTRY_KEY, BeyondTheMultiverse.MODID);
    public static final DeferredHolder<AbilityType<?>, AbilityType<FlightAbility>> FLIGHT = TYPES.register("flight", () -> new AbilityType<>(FlightAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<StrengthAbility>> STRENGTH = TYPES.register("strength", () -> new AbilityType<>(StrengthAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<SpeedAbility>> SPEED = TYPES.register("speed", () -> new AbilityType<>(SpeedAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<DamageResistanceAbility>> DAMAGE_RESISTANCE = TYPES.register("damage_resistance", () -> new AbilityType<>(DamageResistanceAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<NightVisionAbility>> NIGHT_VISION = TYPES.register("night_vision", () -> new AbilityType<>(NightVisionAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<LeapAbility>> LEAP = TYPES.register("leap", () -> new AbilityType<>(LeapAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<EnergyBlastAbility>> ENERGY_BLAST = TYPES.register("energy_blast", () -> new AbilityType<>(EnergyBlastAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<ShortTeleportAbility>> SHORT_TELEPORT = TYPES.register("short_teleport", () -> new AbilityType<>(ShortTeleportAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<HealAbility>> HEAL = TYPES.register("heal", () -> new AbilityType<>(HealAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<ShieldAbility>> SHIELD = TYPES.register("shield", () -> new AbilityType<>(ShieldAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<SummonAbility>> SUMMON = TYPES.register("summon", () -> new AbilityType<>(SummonAbility.CODEC));

    // The Pyromancer's abilities.
    public static final DeferredHolder<AbilityType<?>, AbilityType<FireballAbility>> FIREBALL = TYPES.register("fireball", () -> new AbilityType<>(FireballAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<FlameDashAbility>> FLAME_DASH = TYPES.register("flame_dash", () -> new AbilityType<>(FlameDashAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<InfernoRingAbility>> INFERNO_RING = TYPES.register("inferno_ring", () -> new AbilityType<>(InfernoRingAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<MeteorAbility>> METEOR = TYPES.register("meteor", () -> new AbilityType<>(MeteorAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<EmberSoulAbility>> EMBER_SOUL = TYPES.register("ember_soul", () -> new AbilityType<>(EmberSoulAbility.CODEC));

    // The Stormcaller's abilities.
    public static final DeferredHolder<AbilityType<?>, AbilityType<LightningBoltAbility>> LIGHTNING_BOLT = TYPES.register("lightning_bolt", () -> new AbilityType<>(LightningBoltAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<ChainLightningAbility>> CHAIN_LIGHTNING = TYPES.register("chain_lightning", () -> new AbilityType<>(ChainLightningAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<ThunderLeapAbility>> THUNDER_LEAP = TYPES.register("thunder_leap", () -> new AbilityType<>(ThunderLeapAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<StormShieldAbility>> STORM_SHIELD = TYPES.register("storm_shield", () -> new AbilityType<>(StormShieldAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<StaticChargeAbility>> STATIC_CHARGE = TYPES.register("static_charge", () -> new AbilityType<>(StaticChargeAbility.CODEC));

    // The Voidwalker's abilities.
    public static final DeferredHolder<AbilityType<?>, AbilityType<VoidStepAbility>> VOID_STEP = TYPES.register("void_step", () -> new AbilityType<>(VoidStepAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<VoidLanceAbility>> VOID_LANCE = TYPES.register("void_lance", () -> new AbilityType<>(VoidLanceAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<GravityWellAbility>> GRAVITY_WELL = TYPES.register("gravity_well", () -> new AbilityType<>(GravityWellAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<ShadowCloakAbility>> SHADOW_CLOAK = TYPES.register("shadow_cloak", () -> new AbilityType<>(ShadowCloakAbility.CODEC));
    public static final DeferredHolder<AbilityType<?>, AbilityType<AbyssalSightAbility>> ABYSSAL_SIGHT = TYPES.register("abyssal_sight", () -> new AbilityType<>(AbyssalSightAbility.CODEC));

    private BtmAbilities() {}

    public static void register(NewRegistryEvent event) {
        event.register(REGISTRY);
    }
}
