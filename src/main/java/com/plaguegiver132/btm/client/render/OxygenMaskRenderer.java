package com.plaguegiver132.btm.client.render;

import java.util.function.Consumer;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/** The worn Oxygen Mask's GeckoLib model (geo/armor, textures/armor). In the inventory and in a hand it is a flat icon. */
public final class OxygenMaskRenderer {
    private OxygenMaskRenderer() {}

    public static void provide(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GeoArmorRenderer<?> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(T entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<T> original) {
                if (renderer == null) renderer = new GeoArmorRenderer<>(BeyondTheMultiverse.OXYGEN_MASK.get());
                return renderer;
            }
        });
    }
}
