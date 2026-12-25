package com.plaguegiver132.btm.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.portal.PortalEntity;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The portal's GeckoLib model: translucent with back-face culling (each plane has a front and a back face), fullbright,
 * untinted, with portal_glowmask.png glowing. Animations come from {@link PortalEntity#registerControllers}.
 */
public class PortalRenderer extends GeoEntityRenderer<PortalEntity> {
    public PortalRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "portal")));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        shadowRadius = 0;
    }

    @Override
    public RenderType getRenderType(PortalEntity portal, ResourceLocation texture, MultiBufferSource buffer, float partialTick) {
        return RenderType.entityTranslucentCull(texture);
    }

    @Override
    public void render(PortalEntity portal, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int light) {
        super.render(portal, yaw, partialTick, poseStack, buffer, LightTexture.FULL_BRIGHT);
    }

    // GeckoLib only turns living entities (it passes yaw 0 otherwise). Model -Z ends up along the portal's yaw, toward its opener.
    @Override
    protected void applyRotations(PortalEntity portal, PoseStack poseStack, float ageInTicks, float yaw, float partialTick, float nativeScale) {
        super.applyRotations(portal, poseStack, ageInTicks, portal.getYRot(), partialTick, nativeScale);
    }
}
