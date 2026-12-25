package com.plaguegiver132.btm.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * A fullbright, translucent (depth-writing, so clouds and water don't cover it) GeckoLib orb whose nose follows its motion:
 * the fireball and the meteor. {@code geo} names geo/entity/&lt;geo&gt;.geo.json and its animation file; {@code texture}
 * names textures/entity/&lt;texture&gt;.png, so one model can wear several skins.
 */
public class GlowOrbRenderer<T extends Entity & GeoEntity> extends GeoEntityRenderer<T> {
    private static final float CENTRE_Y = 4 / 16f; // the model's pivot height

    public GlowOrbRenderer(EntityRendererProvider.Context context, String geo, String texture, float scale) {
        super(context, new GeoModel<T>() {
            private final ResourceLocation model = id("geo/entity/" + geo + ".geo.json");
            private final ResourceLocation tex = id("textures/entity/" + texture + ".png");
            private final ResourceLocation anim = id("animations/entity/" + geo + ".animation.json");

            @Override
            public ResourceLocation getModelResource(T animatable) {
                return model;
            }

            @Override
            public ResourceLocation getTextureResource(T animatable) {
                return tex;
            }

            @Override
            public ResourceLocation getAnimationResource(T animatable) {
                return anim;
            }
        });
        withScale(scale);
        shadowRadius = 0;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, path);
    }

    @Override
    public RenderType getRenderType(T entity, ResourceLocation texture, MultiBufferSource buffer, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light) {
        // Spawned round the shooter's eye: skip the first ticks right next to the camera.
        Entity camera = entityRenderDispatcher.camera.getEntity();
        if (entity.tickCount < 2 && camera != null && camera.distanceToSqr(entity) < 3.5 * 3.5) return;
        super.render(entity, yaw, partialTick, poseStack, buffer, LightTexture.FULL_BRIGHT);
    }

    // The model's nose is +Z; aim it along the (constant) velocity.
    @Override
    protected void applyRotations(T entity, PoseStack poseStack, float ageInTicks, float yaw, float partialTick, float nativeScale) {
        Vec3 v = entity.getDeltaMovement();
        if (v.lengthSqr() < 1e-6) return;
        poseStack.translate(0, CENTRE_Y, 0);
        poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(v.x, v.z)));
        poseStack.mulPose(Axis.XP.rotation((float) -Mth.atan2(v.y, v.horizontalDistance())));
        poseStack.translate(0, -CENTRE_Y, 0);
    }
}
