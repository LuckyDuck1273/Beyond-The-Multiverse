package com.plaguegiver132.btm.client.render;

import javax.annotation.Nullable;

import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.client.DeviceAnimations;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Other players with their device raised: a small spinning hologram cube above the device wrist (they never see your menu).
 * Every player: a device held in a hand, worn on that forearm. For the local player in third person, while raised:
 * where the emitter is on screen (first person: PortalDeviceItemRenderer.onRenderHand).
 * <p>
 * It extends PlayerItemInHandLayer only because PAL's first-person pass skips every other layer.
 */
public class WristHologramLayer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation MODEL = id("geo/hologram/planet_cube.geo.json");
    private static final ResourceLocation ANIMATION = id("animations/hologram/planet_cube.animation.json");
    private static final ResourceLocation TEXTURE = id("textures/hologram/planet/default.png");
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("animation.planet_cube.spin");
    /** Cube size in blocks: the model is a 16 px cube. */
    private static final float SIZE = 0.25f;
    /** Px from the forearm centre line, along the outer side: past the screen and raised emitter (4.1 px) plus half the cube. */
    private static final float ABOVE_SCREEN = 7;
    private static final float WRIST = 7;

    @Nullable private static Vector2f emitterOnScreen;

    private static final HologramCube CUBE = new HologramCube();
    private static final GeoObjectRenderer<HologramCube> CUBE_RENDERER = new GeoObjectRenderer<>(new GeoModel<>() {
        @Override
        public ResourceLocation getModelResource(HologramCube cube) {
            return MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(HologramCube cube) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(HologramCube cube) {
            return ANIMATION;
        }

        @Override
        public RenderType getRenderType(HologramCube cube, ResourceLocation texture) {
            return RenderType.entityTranslucentEmissive(texture);
        }
    });

    public WristHologramLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer itemInHandRenderer) {
        super(parent, itemInHandRenderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        // A device in a hand is worn on that forearm (its item renderer draws nothing in the fist).
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.is(BeyondTheMultiverse.PORTAL_DEVICE)) {
                HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
                PortalDeviceItemRenderer.renderOnArm(getParentModel(), arm, stack, player, poseStack, buffer, light);
            }
        }
        if (player == Minecraft.getInstance().player) {
            if (DeviceAnimations.isRaised(player)) captureEmitter(getParentModel(), poseStack, DeviceAnimations.arm(player));
            return;
        }
        // Missing GeckoLib assets throw while rendering, so draw nothing until the hologram art is loaded.
        if (!DeviceAnimations.isRaised(player) || !GeckoLibCache.getBakedModels().containsKey(MODEL)
                || !GeckoLibCache.getBakedAnimations().containsKey(ANIMATION)) return;
        // Grows out of the screen while the emitter rises, over the end of the raise.
        float grow = Mth.clamp((DeviceAnimations.raisedTicks(player, partialTick) - 6) / 9, 0, 1);
        if (grow <= 0) return;

        HumanoidArm arm = DeviceAnimations.arm(player);
        poseStack.pushPose();
        getParentModel().translateToHand(arm, poseStack);
        poseStack.translate((arm == HumanoidArm.LEFT ? 1 : -1) * (1 + ABOVE_SCREEN) / 16, WRIST / 16, 0);
        Vector3f at = poseStack.last().pose().getTranslation(new Vector3f());
        poseStack.popPose();

        // Keep the body's rotation, not the arm's, so the cube stays upright and spins about the vertical.
        poseStack.pushPose();
        poseStack.last().pose().setTranslation(at);
        float size = SIZE * grow;
        poseStack.scale(-size, -size, size); // model space is upside down
        // Cancel the object renderer's (0.5, 0.51, 0.5): the planet_cube model is centred on its origin.
        poseStack.translate(-0.5f, -0.51f, -0.5f);
        CUBE_RENDERER.render(poseStack, CUBE, buffer, null, null, LightTexture.FULL_BRIGHT, partialTick);
        poseStack.popPose();
    }

    /**
     * The local player's raised emitter tip in normalised device coordinates (x right, y up, -1..1), as drawn this frame,
     * or null if it was not drawn since the last call. The hologram screen anchors itself there.
     */
    @Nullable
    public static Vector2f takeEmitterOnScreen() {
        Vector2f at = emitterOnScreen;
        emitterOnScreen = null;
        return at;
    }

    /** Projects the emitter tip with the matrices {@code poseStack}'s vertices are drawn with (world or first-person hand projection). */
    static void captureEmitter(HumanoidModel<?> model, PoseStack poseStack, HumanoidArm arm) {
        // An orthographic projection is a GUI render of the player (inventory doll, HUD): not where the wrist is on screen.
        if (RenderSystem.getProjectionMatrix().m33() == 1) return;
        poseStack.pushPose();
        PortalDeviceItemRenderer.toEmitter(model, arm, poseStack);
        Vector4f clip = new Vector4f(0, 0, 0, 1).mul(poseStack.last().pose());
        poseStack.popPose();
        clip.mul(RenderSystem.getModelViewMatrix()).mul(RenderSystem.getProjectionMatrix());
        if (clip.w > 0) emitterOnScreen = new Vector2f(clip.x / clip.w, clip.y / clip.w); // behind the camera: no anchor
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, path);
    }

    /** One shared animatable: every wrist cube spins in step. */
    private static final class HologramCube implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "spin", 0, state -> state.setAndContinue(SPIN)));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return RenderUtil.getCurrentTick();
        }
    }
}
