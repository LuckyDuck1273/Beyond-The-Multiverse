package com.plaguegiver132.btm.client.vfx;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plaguegiver132.btm.network.ThreatsPayload;
import com.plaguegiver132.btm.power.Abyss;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Abyssal Sight: outlines the mobs hunting this player in violet, for this player only. Renders them a second time into the
 * vanilla entity-outline buffer after the entities pass and asks the level renderer to draw the outline effect, the same
 * way the Glowing effect is drawn, without touching the entities' synced glowing flag.
 */
public final class ThreatOutline {
    private static final int STALE_TICKS = 40; // the server resends every 5 ticks while there are hunters
    private static List<Integer> ids = List.of();
    private static long received;

    private ThreatOutline() {}

    public static void handle(ThreatsPayload payload) {
        var level = Minecraft.getInstance().level;
        ids = payload.ids();
        received = level == null ? 0 : level.getGameTime();
    }

    public static void clear() {
        ids = List.of();
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ids.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        var level = mc.level;
        if (level == null || level.getGameTime() - received > STALE_TICKS || level.getGameTime() < received) {
            ids = List.of();
            return;
        }
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        OutlineBufferSource outline = mc.renderBuffers().outlineBufferSource();
        outline.setColor((Abyss.GLOW >> 16) & 255, (Abyss.GLOW >> 8) & 255, Abyss.GLOW & 255, 255);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean any = false;
        dispatcher.setRenderShadow(false); // the normal pass already drew it
        for (int id : ids) {
            Entity e = level.getEntity(id);
            if (e == null || e.isRemoved() || !event.getFrustum().isVisible(e.getBoundingBoxForCulling())) continue;
            double x = Mth.lerp(partial, e.xOld, e.getX()), y = Mth.lerp(partial, e.yOld, e.getY()), z = Mth.lerp(partial, e.zOld, e.getZ());
            dispatcher.render(e, x - cam.x, y - cam.y, z - cam.z, Mth.lerp(partial, e.yRotO, e.getYRot()), partial, pose, outline, dispatcher.getPackedLightCoords(e, partial));
            any = true;
        }
        dispatcher.setRenderShadow(true);
        // Flushed with the vanilla outline batch right after this stage; the effect pass then draws the outline.
        if (any) event.getLevelRenderer().requestOutlineEffect();
    }
}
