package com.plaguegiver132.btm.client.render;

import java.util.function.Consumer;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.client.DeviceAnimations;
import com.plaguegiver132.btm.device.DeviceAccess;
import com.plaguegiver132.btm.device.PortalDeviceItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The Portal Device's GeckoLib model, with its blue parts glowing (portal_device_glowmask.png). */
public class PortalDeviceItemRenderer extends GeoItemRenderer<PortalDeviceItem> {
    /** How far down the arm the device sits, in px from the shoulder pivot (the Task 4 arm poses assume it). */
    private static final float WRIST = 7;
    /** The raised emitter's tip above the forearm centre line, in device px (lens top 3.5 + the project raise 0.6). */
    private static final float EMITTER = 4.1f;
    /** The arm pivot's px below the model origin, and the forearm centre line's px out from model x 0 (pivot 5 + 1). */
    private static final float SHOULDER_Y = 2, DEVICE_X = 6;
    /** First person: ticks for the forearm to rise into view. */
    private static final float RAISE_TICKS = 10;

    public PortalDeviceItemRenderer() {
        super(BeyondTheMultiverse.PORTAL_DEVICE.get());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    public static void provide(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private PortalDeviceItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) renderer = new PortalDeviceItemRenderer();
                return renderer;
            }
        });
    }

    // Held in a hand, the device is drawn on that forearm by WristHologramLayer, not in the fist.
    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int light, int overlay) {
        if (context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return;
        super.renderByItem(stack, context, poseStack, buffer, light, overlay);
    }

    /**
     * Draws {@code stack} worn around the forearm of {@code arm}, screen on the arm's outer face. The pose stack must be in
     * {@code model}'s space, as in a render layer.
     */
    public static void renderOnArm(HumanoidModel<?> model, HumanoidArm arm, ItemStack stack, LivingEntity wearer,
                                   PoseStack poseStack, MultiBufferSource buffer, int light) {
        poseStack.pushPose();
        toDevice(model, arm, poseStack);
        Minecraft.getInstance().getItemRenderer().renderStatic(wearer, stack, ItemDisplayContext.NONE, false, poseStack, buffer,
                wearer.level(), light, OverlayTexture.NO_OVERLAY, wearer.getId());
        poseStack.popPose();
    }

    /**
     * First person. Arm down: draws the bare arm holding the device with the device on its wrist, in place of the item in
     * the fist. Raised: the device forearm across the lower view, screen up, and no free empty hand.
     */
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = minecraft.player;
        ItemStack stack = event.getItemStack();
        if (player == null || player.isInvisible()) return;
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        if (DeviceAnimations.isRaised(player)) {
            if (arm == DeviceAnimations.arm(player)) renderRaisedArm(event, player, arm);
            else if (!stack.isEmpty()) return; // an item in the free hand stays
            event.setCanceled(true); // the vanilla arm would take PAL's hold pose
            return;
        }
        if (!stack.is(BeyondTheMultiverse.PORTAL_DEVICE)) return;
        event.setCanceled(true);
        PoseStack poseStack = event.getPoseStack();
        float swing = event.getSwingProgress(), f = arm == HumanoidArm.RIGHT ? 1 : -1, root = Mth.sqrt(swing);
        // ItemInHandRenderer.renderPlayerArm (private): the empty-hand arm pose, swing included.
        poseStack.pushPose();
        poseStack.translate(f * (-0.3f * Mth.sin(root * Mth.PI) + 0.64000005f), 0.4f * Mth.sin(root * Mth.TWO_PI) - 0.6f
                + event.getEquipProgress() * -0.6f, -0.4f * Mth.sin(swing * Mth.PI) - 0.71999997f);
        poseStack.mulPose(Axis.YP.rotationDegrees(f * 45));
        poseStack.mulPose(Axis.YP.rotationDegrees(f * Mth.sin(root * Mth.PI) * 70));
        poseStack.mulPose(Axis.ZP.rotationDegrees(f * Mth.sin(swing * swing * Mth.PI) * -20));
        poseStack.translate(f * -1, 3.6f, 3.5f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(f * 120));
        poseStack.mulPose(Axis.XP.rotationDegrees(200));
        poseStack.mulPose(Axis.YP.rotationDegrees(f * -135));
        poseStack.translate(f * 5.6f, 0, 0);
        PlayerRenderer renderer = (PlayerRenderer) minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (arm == HumanoidArm.RIGHT) renderer.renderRightHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
        else renderer.renderLeftHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
        renderOnArm(renderer.getModel(), arm, stack, player, poseStack, event.getMultiBufferSource(), event.getPackedLight());
        poseStack.popPose();
    }

    /** The device forearm raised into the first-person view (hand-render space: x right, y up, -z ahead), and its emitter's screen spot. */
    private static void renderRaisedArm(RenderHandEvent event, AbstractClientPlayer player, HumanoidArm arm) {
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ItemStack device = event.getItemStack().is(BeyondTheMultiverse.PORTAL_DEVICE) ? event.getItemStack() : DeviceAccess.find(player).orElse(ItemStack.EMPTY);
        float f = arm == HumanoidArm.RIGHT ? 1 : -1;
        float t = Mth.clamp(DeviceAnimations.raisedTicks(player, event.getPartialTick()) / RAISE_TICKS, 0, 1), up = t * t * (3 - 2 * t);
        // The forearm runs in from the bottom corner towards the centre; the device screen (the arm's outer side) faces up and back.
        Vector3f along = new Vector3f(-f, 0.2f, -0.35f).normalize(); // model +y, shoulder to hand
        Vector3f face = new Vector3f(0, 0.85f, 0.5f);
        face.sub(new Vector3f(along).mul(face.dot(along))).normalize();
        Vector3f x = face.mul(-f); // model +x is the left arm's outer side, the right arm's inner side
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(f * 0.2f, -0.3f - 0.6f * (1 - up), -0.7f); // the device, rising from below the view
        poseStack.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(x, along, new Vector3f(x).cross(along))));
        poseStack.translate(f * DEVICE_X / 16, -(SHOULDER_Y + WRIST) / 16, 0); // model space, its origin at the device
        ModelPart part = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm, sleeve = arm == HumanoidArm.LEFT ? model.leftSleeve : model.rightSleeve;
        part.resetPose(); // PAL leaves its hold pose on the model
        sleeve.resetPose();
        ResourceLocation skin = player.getSkin().texture();
        MultiBufferSource buffer = event.getMultiBufferSource();
        part.render(poseStack, buffer.getBuffer(RenderType.entitySolid(skin)), event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        sleeve.render(poseStack, buffer.getBuffer(RenderType.entityTranslucent(skin)), event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        if (!device.isEmpty()) renderOnArm(model, arm, device, player, poseStack, buffer, event.getPackedLight());
        WristHologramLayer.captureEmitter(model, poseStack, arm);
        poseStack.popPose();
    }

    /** Moves {@code poseStack} from {@code model}'s space to the raised emitter tip, in device space (+y out of the screen). */
    public static void toEmitter(HumanoidModel<?> model, HumanoidArm arm, PoseStack poseStack) {
        toDevice(model, arm, poseStack);
        poseStack.translate(0, EMITTER / 16, 0);
    }

    private static void toDevice(HumanoidModel<?> model, HumanoidArm arm, PoseStack poseStack) {
        int out = arm == HumanoidArm.LEFT ? 1 : -1; // the arm's outer side along model x
        model.translateToHand(arm, poseStack); // also centres slim arms
        poseStack.translate(out / 16f, WRIST / 16f, 0); // forearm centre line, in px
        // Model space has y down the arm. The device model has its screen on +y and its hand end on -z:
        // turn its +y to the outer side and its -z down the arm.
        poseStack.mulPose(Axis.YP.rotationDegrees(out * 90));
        poseStack.mulPose(Axis.XP.rotationDegrees(90));
    }
}
