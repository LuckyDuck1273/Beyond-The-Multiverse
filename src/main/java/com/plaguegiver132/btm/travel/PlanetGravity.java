package com.plaguegiver132.btm.travel;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.universe.UniverseIndexHolder;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Scales a player's gravity to the planet they are on. Registered for dimension change, login and respawn. */
public final class PlanetGravity {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "planet_gravity");

    private PlanetGravity() {}

    public static void apply(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        float gravity = UniverseIndexHolder.planet(player.server, player.level().dimension()).gravity();
        AttributeInstance attribute = player.getAttribute(Attributes.GRAVITY);
        attribute.removeModifier(ID);
        if (gravity != 1.0f) {
            attribute.addTransientModifier(new AttributeModifier(ID, gravity - 1.0f, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
