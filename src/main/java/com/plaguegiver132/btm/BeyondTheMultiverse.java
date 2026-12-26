package com.plaguegiver132.btm;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.plaguegiver132.btm.check.CheckCommand;
import com.plaguegiver132.btm.device.PortalDeviceItem;
import com.plaguegiver132.btm.network.BtmNetwork;
import com.plaguegiver132.btm.portal.PortalEntity;
import com.plaguegiver132.btm.power.AbilityTrigger;
import com.plaguegiver132.btm.power.BtmAbilities;
import com.plaguegiver132.btm.power.PassiveAbilities;
import com.plaguegiver132.btm.power.EnergyBlastEntity;
import com.plaguegiver132.btm.power.FireballEntity;
import com.plaguegiver132.btm.power.MeteorEntity;
import com.plaguegiver132.btm.power.PowerAttachments;
import com.plaguegiver132.btm.power.PowerCommands;
import com.plaguegiver132.btm.power.PowerCoreItem;
import com.plaguegiver132.btm.power.PowerCredit;
import com.plaguegiver132.btm.power.PowerService;
import com.plaguegiver132.btm.power.QuestService;
import com.plaguegiver132.btm.power.Quests;
import com.plaguegiver132.btm.power.SkillCommands;
import com.plaguegiver132.btm.power.SkillService;
import com.plaguegiver132.btm.power.SkillTrees;
import com.plaguegiver132.btm.power.Summons;
import com.plaguegiver132.btm.travel.OxygenMaskItem;
import com.plaguegiver132.btm.travel.PlanetAir;
import com.plaguegiver132.btm.travel.PlanetGravity;
import com.plaguegiver132.btm.universe.BtmRegistries;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;
import com.plaguegiver132.btm.universe.UniversePacks;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Scheduler;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(BeyondTheMultiverse.MODID)
public class BeyondTheMultiverse {
    public static final String MODID = "btm";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<PortalDeviceItem> PORTAL_DEVICE =
            ITEMS.registerItem("portal_device", PortalDeviceItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<PowerCoreItem> POWER_CORE = ITEMS.registerItem("power_core", PowerCoreItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<OxygenMaskItem> OXYGEN_MASK = ITEMS.registerItem("oxygen_mask", OxygenMaskItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, MODID);
    /** No armour points, and no layers: GeckoLib draws the mask, so vanilla must not look for an armour texture. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> MASK_MATERIAL = ARMOR_MATERIALS.register("oxygen_mask",
            () -> new ArmorMaterial(Map.of(), 0, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY, List.of(), 0, 0));

    public static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    /** {@code btm:power}: the id of the power a Power Core unlocks. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> POWER_COMPONENT = DATA_COMPONENTS.registerComponentType("power",
            builder -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<PortalEntity>> PORTAL = ENTITY_TYPES.register("portal",
            () -> EntityType.Builder.<PortalEntity>of(PortalEntity::new, MobCategory.MISC).sized(1.5f, 2.5f).fireImmune().noSave().clientTrackingRange(8).build("portal"));

    public static final DeferredHolder<EntityType<?>, EntityType<EnergyBlastEntity>> ENERGY_BLAST = ENTITY_TYPES.register("energy_blast",
            () -> EntityType.Builder.<EnergyBlastEntity>of(EnergyBlastEntity::new, MobCategory.MISC).sized(0.3f, 0.3f).noSave()
                    .clientTrackingRange(4).updateInterval(1).build("energy_blast"));

    public static final DeferredHolder<EntityType<?>, EntityType<FireballEntity>> FIREBALL = ENTITY_TYPES.register("fireball",
            () -> EntityType.Builder.<FireballEntity>of(FireballEntity::new, MobCategory.MISC).sized(0.4f, 0.4f).noSave()
                    .clientTrackingRange(6).updateInterval(1).build("fireball"));

    public static final DeferredHolder<EntityType<?>, EntityType<MeteorEntity>> METEOR = ENTITY_TYPES.register("meteor",
            () -> EntityType.Builder.<MeteorEntity>of(MeteorEntity::new, MobCategory.MISC).sized(1.2f, 1.2f).fireImmune().noSave()
                    .clientTrackingRange(10).updateInterval(1).build("meteor"));

    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    /** Only a marker: {@link PlanetAir} stops whoever has it from breathing. */
    public static final DeferredHolder<MobEffect, MobEffect> OXYGEN_DEPRIVATION =
            MOB_EFFECTS.register("oxygen_deprivation", () -> new MobEffect(MobEffectCategory.HARMFUL, 0x6B7FA8) {});

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, MODID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PORTAL_SPARK =
            PARTICLE_TYPES.register("portal_spark", () -> new SimpleParticleType(false));

    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS = DeferredRegister.create(Registries.TRIGGER_TYPE, MODID);
    public static final DeferredHolder<CriterionTrigger<?>, AbilityTrigger> ABILITY_USED = TRIGGERS.register("ability_used", () -> new AbilityTrigger(false));
    public static final DeferredHolder<CriterionTrigger<?>, AbilityTrigger> ABILITY_KILL = TRIGGERS.register("ability_kill", () -> new AbilityTrigger(true));

    public BeyondTheMultiverse(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(BtmRegistries::register);
        modEventBus.addListener(BtmAbilities::register);
        BtmAbilities.TYPES.register(modEventBus);
        PowerAttachments.TYPES.register(modEventBus);
        ITEMS.register(modEventBus);
        ARMOR_MATERIALS.register(modEventBus);
        DATA_COMPONENTS.register(modEventBus);
        ENTITY_TYPES.register(modEventBus);
        MOB_EFFECTS.register(modEventBus);
        PARTICLE_TYPES.register(modEventBus);
        TRIGGERS.register(modEventBus);
        BtmParticles.TYPES.register(modEventBus);
        modEventBus.addListener(BeyondTheMultiverse::addCreative);
        modEventBus.addListener(BtmNetwork::register);
        modEventBus.addListener(UniversePacks::onAddPackFinders);
        NeoForge.EVENT_BUS.addListener(UniverseIndexHolder::onServerStarted);
        NeoForge.EVENT_BUS.addListener(UniverseIndexHolder::onServerStopped);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, PlanetGravity::apply);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, PlanetGravity::apply);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, PlanetGravity::apply);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, PlanetAir::onArrive);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, PlanetAir::onArrive);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, PlanetAir::onArrive);
        NeoForge.EVENT_BUS.addListener(PlanetAir::onTick);
        NeoForge.EVENT_BUS.addListener(PlanetAir::onEffectAdded);
        NeoForge.EVENT_BUS.addListener(PlanetAir::onBreathe);
        NeoForge.EVENT_BUS.addListener(PlanetAir::onDrown);
        NeoForge.EVENT_BUS.addListener(PowerService::onAdvancementProgress);
        NeoForge.EVENT_BUS.addListener(PowerService::onLogin);
        NeoForge.EVENT_BUS.addListener(PowerCommands::register);
        NeoForge.EVENT_BUS.addListener(SkillCommands::register);
        NeoForge.EVENT_BUS.addListener(CheckCommand::register);
        NeoForge.EVENT_BUS.addListener(SkillTrees::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> SkillTrees.warnMissingAdvancements(event.getServer()));
        NeoForge.EVENT_BUS.addListener(SkillService::onAdvancementProgress);
        NeoForge.EVENT_BUS.addListener(SkillService::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(Quests::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(QuestService::onAdvancementProgress);
        NeoForge.EVENT_BUS.addListener(PassiveAbilities::onTick);
        NeoForge.EVENT_BUS.addListener(PassiveAbilities::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(PassiveAbilities::onRespawn);
        NeoForge.EVENT_BUS.addListener(PassiveAbilities::onChangedDimension);
        NeoForge.EVENT_BUS.addListener(BtmNetwork::onStartTracking);
        NeoForge.EVENT_BUS.addListener(PowerCredit::onDeath);
        Summons.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(Scheduler::onServerTick);
        NeoForge.EVENT_BUS.addListener(Scheduler::onServerStopped);

        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.TOOLS_AND_UTILITIES) return;
        event.accept(PORTAL_DEVICE);
        event.accept(OXYGEN_MASK);
    }
}
