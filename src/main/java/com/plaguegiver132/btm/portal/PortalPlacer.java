package com.plaguegiver132.btm.portal;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where a new portal stands. */
public final class PortalPlacer {
    private PortalPlacer() {}

    /**
     * The feet position up to 3 blocks ahead along the player's horizontal look: the farthest spot with room for the
     * portal and ground within 2 blocks below it, not past anything in the way; else the player's own position.
     */
    public static Vec3 place(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 best = player.position();
        for (int distance = 1; distance <= 3; distance++) {
            Vec3 feet = player.position().add(ahead.scale(distance));
            AABB box = BeyondTheMultiverse.PORTAL.get().getDimensions().makeBoundingBox(feet);
            // Stepping out from the player, so a wall in front stops the search instead of the portal opening behind it.
            if (!level.noCollision(box)) break;
            if (!level.noCollision(new AABB(box.minX, feet.y - 2, box.minZ, box.maxX, feet.y, box.maxZ))) best = feet;
        }
        return best;
    }
}
