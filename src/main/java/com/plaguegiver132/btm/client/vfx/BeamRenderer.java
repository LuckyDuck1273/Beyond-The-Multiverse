package com.plaguegiver132.btm.client.vfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plaguegiver132.btm.network.BeamPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws {@link BeamPayload} beams and arcs: camera-facing ribbons in three layers (wide faint glow, coloured body, white
 * core) with the lightning render type, which is additive and writes depth, so clouds and weather drawn later don't wash
 * them out. A negative width is a dark beam ({@code Vfx.darkBeam}): alpha-blended, no white core. Arcs (jag > 0) re-roll their zig-zag every 2 ticks so they crackle, and fork into short side branches. Also usable directly with {@link #add}.
 */
public final class BeamRenderer {
    private static final int MAX_BEAMS = 64;

    private record Beam(Vec3 from, Vec3 to, float r, float g, float b, float width, int ticks, float jag, long seed, long born) {}

    private static final List<Beam> BEAMS = new ArrayList<>();

    private BeamRenderer() {}

    public static void handle(BeamPayload p) {
        add(p.from(), p.to(), p.color(), p.width(), p.ticks(), p.jag());
    }

    public static void add(Vec3 from, Vec3 to, int rgb, float width, int ticks, float jag) {
        var level = Minecraft.getInstance().level;
        if (level == null || ticks <= 0) return;
        if (BEAMS.size() >= MAX_BEAMS) BEAMS.remove(0);
        BEAMS.add(new Beam(from, to, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f,
                width, ticks, jag, level.random.nextLong(), level.getGameTime()));
    }

    public static void clear() {
        BEAMS.clear();
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BEAMS.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) {
            BEAMS.clear();
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = level.getGameTime() + partial;
        BEAMS.removeIf(b -> now - b.born > b.ticks + 1 || now < b.born - 1);
        if (BEAMS.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        for (Beam beam : BEAMS) {
            if (beam.width < 0) continue; // dark beams: second pass
            double age = Math.max(0, now - beam.born);
            float life = (float) (age / beam.ticks);
            float fade = life < 0.6f ? 1 : Math.max(0, 1 - (life - 0.6f) / 0.4f);
            float grow = Math.min(1, (float) age / 1.5f + 0.35f); // snaps out over the first tick and a half
            long flicker = (long) (age / 2);
            List<Vec3> points = points(beam, flicker);
            draw(out, m, cam, points, beam, beam.width * grow, fade);
            // Arcs fork: thinner, fainter side branches off the main path, re-rolled with it.
            for (List<Vec3> fork : forks(beam, points, flicker)) draw(out, m, cam, fork, beam, beam.width * grow * 0.5f, fade * 0.75f);
        }
        buffers.endBatch(RenderType.lightning());
        // Dark beams: alpha-blended over the glow (additive light can't darken), a solid core and a softer rim.
        VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
        for (Beam beam : BEAMS) {
            if (beam.width >= 0) continue;
            double age = Math.max(0, now - beam.born);
            float life = (float) (age / beam.ticks);
            float fade = life < 0.6f ? 1 : Math.max(0, 1 - (life - 0.6f) / 0.4f);
            float width = -beam.width * Math.min(1, (float) age / 1.5f + 0.35f);
            Vec3 a = beam.from.subtract(cam), b = beam.to.subtract(cam);
            ribbon(dark, m, a, b, width * 1.5f, beam.r, beam.g, beam.b, 0.3f * fade);
            ribbon(dark, m, a, b, width, beam.r * 0.4f, beam.g * 0.4f, beam.b * 0.4f, 0.6f * fade);
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    private static void draw(VertexConsumer out, Matrix4f m, Vec3 cam, List<Vec3> points, Beam beam, float width, float fade) {
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 a = points.get(i).subtract(cam), b = points.get(i + 1).subtract(cam);
            ribbon(out, m, a, b, width * 3.2f, beam.r, beam.g, beam.b, 0.22f * fade);
            ribbon(out, m, a, b, width * 1.4f, beam.r, beam.g, beam.b, 0.65f * fade);
            ribbon(out, m, a, b, width * 0.45f, 1, 1, 1, 0.9f * fade);
        }
    }

    /** Up to 3 short jagged branches (one per 3 blocks of arc) leaving the path at random joints, angled off its direction. */
    private static List<List<Vec3>> forks(Beam beam, List<Vec3> path, long flicker) {
        List<List<Vec3>> forks = new ArrayList<>();
        double len = beam.from.distanceTo(beam.to);
        int count = beam.jag > 0 && path.size() > 3 ? Math.min(3, (int) (len / 3)) : 0;
        Random r = new Random(beam.seed * 7 + flicker * 131);
        for (int f = 0; f < count; f++) {
            int at = 1 + r.nextInt(path.size() - 2);
            Vec3 start = path.get(at), dir = path.get(at + 1).subtract(path.get(at - 1)).normalize();
            Vec3 kick = new Vec3(r.nextDouble() - 0.5, r.nextDouble() - 0.5, r.nextDouble() - 0.5).normalize();
            Vec3 d = dir.add(kick.scale(0.9)).normalize().scale(len * (0.12 + r.nextDouble() * 0.15));
            List<Vec3> fork = new ArrayList<>();
            fork.add(start);
            int n = 3 + r.nextInt(2);
            for (int i = 1; i <= n; i++) {
                double wobble = i < n ? beam.jag * 0.6 : 0;
                fork.add(start.add(d.scale(i / (double) n)).add((r.nextDouble() - 0.5) * wobble, (r.nextDouble() - 0.5) * wobble, (r.nextDouble() - 0.5) * wobble));
            }
            forks.add(fork);
        }
        return forks;
    }

    /** The beam's path: two points for a straight beam, a zig-zag with fixed ends (and a fork-free taper) for an arc. */
    private static List<Vec3> points(Beam beam, long flicker) {
        List<Vec3> points = new ArrayList<>();
        points.add(beam.from);
        if (beam.jag > 0) {
            Vec3 d = beam.to.subtract(beam.from);
            double len = d.length();
            int n = Math.max(2, Math.min(24, (int) (len / 0.8)));
            Vec3 axis = d.normalize();
            Vec3 side = Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : axis.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up = side.cross(axis);
            Random r = new Random(beam.seed + flicker * 31);
            for (int i = 1; i < n; i++) {
                double t = i / (double) n, taper = Math.sin(t * Math.PI); // ends stay put
                points.add(beam.from.add(d.scale(t)).add(side.scale((r.nextDouble() - 0.5) * 2 * beam.jag * taper))
                        .add(up.scale((r.nextDouble() - 0.5) * 2 * beam.jag * taper)));
            }
        }
        points.add(beam.to);
        return points;
    }

    /** A quad from a to b (camera-relative), turned to face the camera, {@code width} wide. */
    private static void ribbon(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, float width, float r, float g, float bl, float alpha) {
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 side = b.subtract(a).cross(mid);
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(width / 2);
        // Extend each segment by half a width so joints of a zig-zag overlap instead of leaving gaps.
        Vec3 ext = b.subtract(a).normalize().scale(width / 2);
        Vec3 a2 = a.subtract(ext), b2 = b.add(ext);
        out.addVertex(m, (float) (a2.x - side.x), (float) (a2.y - side.y), (float) (a2.z - side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (b2.x - side.x), (float) (b2.y - side.y), (float) (b2.z - side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (b2.x + side.x), (float) (b2.y + side.y), (float) (b2.z + side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (a2.x + side.x), (float) (a2.y + side.y), (float) (a2.z + side.z)).setColor(r, g, bl, alpha);
        // The other winding: the lightning type culls back faces.
        out.addVertex(m, (float) (a2.x + side.x), (float) (a2.y + side.y), (float) (a2.z + side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (b2.x + side.x), (float) (b2.y + side.y), (float) (b2.z + side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (b2.x - side.x), (float) (b2.y - side.y), (float) (b2.z - side.z)).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) (a2.x - side.x), (float) (a2.y - side.y), (float) (a2.z - side.z)).setColor(r, g, bl, alpha);
    }
}
