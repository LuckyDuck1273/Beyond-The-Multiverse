package com.plaguegiver132.btm;

import com.plaguegiver132.btm.client.BtmKeys;
import com.plaguegiver132.btm.client.ClientConfig;
import com.plaguegiver132.btm.client.render.GlowOrbRenderer;
import com.plaguegiver132.btm.client.vfx.BeamRenderer;
import com.plaguegiver132.btm.client.vfx.GlowParticle;
import com.plaguegiver132.btm.client.vfx.ScreenEffects;
import com.plaguegiver132.btm.client.vfx.ThreatOutline;
import com.plaguegiver132.btm.client.vfx.ShockwaveParticle;
import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.client.DeviceAnimations;
import com.plaguegiver132.btm.client.particle.PortalSparkParticle;
import com.plaguegiver132.btm.client.power.ClientPowers;
import com.plaguegiver132.btm.client.power.PowerHud;
import com.plaguegiver132.btm.client.render.EnergyBlastRenderer;
import com.plaguegiver132.btm.client.render.PortalDeviceItemRenderer;
import com.plaguegiver132.btm.client.render.PortalRenderer;
import com.plaguegiver132.btm.client.render.WristHologramLayer;
import com.plaguegiver132.btm.compat.curios.client.WristCurioRenderer;

import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = BeyondTheMultiverse.MODID, dist = Dist.CLIENT)
public class BeyondTheMultiverseClient {
    public BeyondTheMultiverseClient(ModContainer container, IEventBus modEventBus) {
        // Mods screen > Beyond The Multiverse > Config. Option names come from en_us.json.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> {
                    event.registerEntityRenderer(BeyondTheMultiverse.PORTAL.get(), PortalRenderer::new);
                    event.registerEntityRenderer(BeyondTheMultiverse.ENERGY_BLAST.get(), EnergyBlastRenderer::new);
                    event.registerEntityRenderer(BeyondTheMultiverse.FIREBALL.get(), c -> new GlowOrbRenderer<>(c, "fireball", "fireball", 1.6f));
                    event.registerEntityRenderer(BeyondTheMultiverse.METEOR.get(), c -> new GlowOrbRenderer<>(c, "fireball", "meteor", 4.5f));
                });
        modEventBus.addListener(RegisterParticleProvidersEvent.class, event -> {
            event.registerSpriteSet(BeyondTheMultiverse.PORTAL_SPARK.get(), PortalSparkParticle.Provider::new);
            event.registerSpriteSet(BtmParticles.EMBER.get(), s -> new GlowParticle.Provider(s, GlowParticle.Style.EMBER));
            event.registerSpriteSet(BtmParticles.FLAME.get(), s -> new GlowParticle.Provider(s, GlowParticle.Style.FLAME));
            event.registerSpriteSet(BtmParticles.SPARK.get(), s -> new GlowParticle.Provider(s, GlowParticle.Style.SPARK));
            event.registerSpriteSet(BtmParticles.VOID_MOTE.get(), s -> new GlowParticle.Provider(s, GlowParticle.Style.VOID_MOTE));
            event.registerSpriteSet(BtmParticles.SHOCKWAVE.get(), ShockwaveParticle.Provider::new);
        });
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, BeyondTheMultiverseClient::addLayers);
        modEventBus.addListener(BtmKeys::register);
        modEventBus.addListener(RegisterGuiLayersEvent.class,
                event -> event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "powers"), PowerHud::render));
        // PAL's factory list is not thread-safe and setup runs in parallel, so register on the main thread.
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            DeviceAnimations.register();
            // Curios is optional: its renderer class only loads when Curios is here.
            if (ModList.get().isLoaded("curios")) WristCurioRenderer.register();
        }));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
            ClientPowers.clear();
            BeamRenderer.clear();
            ThreatOutline.clear();
        });
        NeoForge.EVENT_BUS.addListener(ClientPowers::coreTooltip);
        NeoForge.EVENT_BUS.addListener(BeamRenderer::render);
        NeoForge.EVENT_BUS.addListener(ThreatOutline::render);
        NeoForge.EVENT_BUS.addListener(ScreenEffects::onFov);
        NeoForge.EVENT_BUS.addListener(ScreenEffects::onCamera);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, PortalDeviceItemRenderer::onRenderHand);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            BtmKeys.tick();
            DeviceAnimations.tick();
            ScreenEffects.tick();
        });
    }

    private static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new WristHologramLayer(renderer, event.getContext().getItemInHandRenderer()));
            }
        }
    }
}
