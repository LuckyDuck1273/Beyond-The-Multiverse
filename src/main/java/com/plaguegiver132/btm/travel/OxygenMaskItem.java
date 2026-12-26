package com.plaguegiver132.btm.travel;

import java.util.List;
import java.util.function.Consumer;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.client.render.OxygenMaskRenderer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Basic breathing gear, worn as a helmet: the tag {@link PlanetAir#BREATHING_GEAR} is what makes it work. No durability, so it never breaks and the table can't enchant it. */
public class OxygenMaskItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public OxygenMaskItem(Properties properties) {
        super(BeyondTheMultiverse.MASK_MATERIAL, Type.HELMET, properties);
    }

    /** None, or the tooltip would have an empty "When on Head" section. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return ItemAttributeModifiers.EMPTY;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.btm.oxygen_mask.tooltip").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    // GeckoLib only calls this on a physical client, so the client-only renderer class never loads on a server.
    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        OxygenMaskRenderer.provide(consumer);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
