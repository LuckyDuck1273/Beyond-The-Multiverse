package com.plaguegiver132.btm.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.power.EnergyBlastEntity;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/** The energy blast's GeckoLib model: translucent (depth-writing), fullbright, tinted with the ability's colour, nose along its motion. */
public class EnergyBlastRenderer extends GeoEntityRenderer<EnergyBlastEntity> {
    private static final float CENTRE_Y = 3 / 16f; // the model's pivot height; turn about it, not the entity's feet

    public EnergyBlastRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "energy_blast")));
        withScale(1.5f);
        shadowRadius = 0;
    }

    @Override
    public RenderType getRenderType(EnergyBlastEntity blast, ResourceLocation texture, MultiBufferSource buffer, float partialTick) {
        // Not entityTranslucentEmissive: it writes no depth, so clouds, water and weather drawn after entities covered the orb.
        // Lit full-bright in render(), this looks the same but keeps its depth.
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(EnergyBlastEntity blast, float partialTick, int packedLight) {
        return Color.ofOpaque(blast.color()); // the texture's own alpha makes the shell see-through
    }

    @Override
    public void render(EnergyBlastEntity blast, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light) {
        // Like vanilla's thrown items: it spawns round the shooter's eye, so skip the first ticks next to the camera.
        Entity camera = entityRenderDispatcher.camera.getEntity();
        if (blast.tickCount < 2 && camera != null && camera.distanceToSqr(blast) < 3.5 * 3.5) return;
        super.render(blast, yaw, partialTick, poseStack, buffer, LightTexture.FULL_BRIGHT);
    }

    // The model's nose is +Z. Aim it from the velocity (constant: no gravity or drag), not the entity's yaw/pitch,
    // which start in the player's convention and only drift to the projectile's over a few ticks.
    @Override
    protected void applyRotations(EnergyBlastEntity blast, PoseStack poseStack, float ageInTicks, float yaw, float partialTick, float nativeScale) {
        Vec3 v = blast.getDeltaMovement();
        poseStack.translate(0, CENTRE_Y, 0);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(v.x, v.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Mth.atan2(v.y, v.horizontalDistance())));
        poseStack.translate(0, -CENTRE_Y, 0);
    }
}
