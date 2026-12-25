package com.plaguegiver132.btm.compat.curios.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.client.render.PortalDeviceItemRenderer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/** The Portal Device worn in the Wrist slot, on the left forearm. Client only, and only when Curios is loaded. */
public final class WristCurioRenderer implements ICurioRenderer {
    public static void register() {
        CuriosRendererRegistry.register(BeyondTheMultiverse.PORTAL_DEVICE.get(), WristCurioRenderer::new);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext slotContext, PoseStack poseStack,
            RenderLayerParent<T, M> renderLayerParent, MultiBufferSource buffer, int light, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        LivingEntity wearer = slotContext.entity();
        // A device held in the left hand is already drawn on the left forearm by WristHologramLayer.
        ItemStack left = wearer.getMainArm() == HumanoidArm.LEFT ? wearer.getMainHandItem() : wearer.getOffhandItem();
        if (left.is(BeyondTheMultiverse.PORTAL_DEVICE)) return;
        if (renderLayerParent.getModel() instanceof HumanoidModel<?> model) {
            PortalDeviceItemRenderer.renderOnArm(model, HumanoidArm.LEFT, stack, wearer, poseStack, buffer, light);
        }
    }
}
