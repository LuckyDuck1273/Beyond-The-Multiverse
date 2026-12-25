package com.plaguegiver132.btm.vfx;

import com.plaguegiver132.btm.network.BeamPayload;
import com.plaguegiver132.btm.network.ScreenEffectPayload;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side VFX helpers. Everything is sent to every player near the spot (the caster included), so other players see the
 * same effect. Particles go to players within {@link #RANGE} blocks, past the vanilla 32-block particle limit.
 */
public final class Vfx {
    public static final double RANGE = 64;

    private Vfx() {}

    /** A tinted EMBER/FLAME/SPARK/VOID_MOTE particle; {@code rgb} is 0xRRGGBB. */
    public static ColorParticleOption tint(ParticleType<ColorParticleOption> type, int rgb) {
        return ColorParticleOption.create(type, 0xFF000000 | rgb);
    }

    /** Vanilla sendParticles semantics: count > 0 scatters by {@code spread} with random speed {@code speed}; count 0 sends one particle moving (dx, dy, dz) * speed. */
    public static void send(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) < RANGE * RANGE) level.sendParticles(player, particle, true, x, y, z, count, dx, dy, dz, speed);
        }
    }

    /** {@code count} particles scattered round {@code pos} (one packet per player). */
    public static void burst(ServerLevel level, ParticleOptions particle, Vec3 pos, int count, double spread, double speed) {
        send(level, particle, pos.x, pos.y, pos.z, count, spread, spread, spread, speed);
    }

    /** One particle at {@code pos} moving at {@code velocity} blocks/tick. */
    public static void moving(ServerLevel level, ParticleOptions particle, Vec3 pos, Vec3 velocity) {
        send(level, particle, pos.x, pos.y, pos.z, 0, velocity.x, velocity.y, velocity.z, 1);
    }

    /** {@code points} particles round a horizontal circle, each moving {@code outward} blocks/tick away from the centre and {@code up} upwards. */
    public static void circle(ServerLevel level, ParticleOptions particle, Vec3 centre, double radius, int points, double outward, double up) {
        double offset = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < points; i++) {
            double a = offset + i * Math.PI * 2 / points;
            double cos = Math.cos(a), sin = Math.sin(a);
            moving(level, particle, centre.add(cos * radius, 0, sin * radius), new Vec3(cos * outward, up, sin * outward));
        }
    }

    /** Particles every {@code step} blocks from {@code a} to {@code b}, each scattered by {@code spread}. */
    public static void line(ServerLevel level, ParticleOptions particle, Vec3 a, Vec3 b, double step, double spread) {
        int n = Math.max(1, (int) Math.ceil(a.distanceTo(b) / step));
        for (int i = 0; i <= n; i++) burst(level, particle, a.lerp(b, i / (double) n), 1, spread, 0.01);
    }

    /** A flat ring on the ground at {@code centre} growing to {@code radius} over {@code lifetime} ticks. */
    public static void ring(ServerLevel level, Vec3 centre, int rgb, float radius, int lifetime) {
        send(level, new RingParticleOptions(rgb, radius, lifetime), centre.x, centre.y + 0.05, centre.z, 1, 0, 0, 0, 0);
    }

    /** A glowing beam (jag 0) or lightning arc (jag > 0, the zig-zag size in blocks) drawn for {@code ticks} by the client beam renderer. */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to, int rgb, float width, int ticks, float jag) {
        Vec3 mid = from.lerp(to, 0.5);
        PacketDistributor.sendToPlayersNear(level, null, mid.x, mid.y, mid.z, RANGE + from.distanceTo(to) / 2,
                new BeamPayload(from, to, rgb, width, ticks, jag));
    }

    /** A dark beam: drawn alpha-blended (not additive) in {@code rgb} with no white core, for void cores inside a glowing {@link #beam}. Sent as a negative width. */
    public static void darkBeam(ServerLevel level, Vec3 from, Vec3 to, int rgb, float width, int ticks) {
        beam(level, from, to, rgb, -width, ticks, 0);
    }

    /** Camera shake for players within {@code radius}: {@code degrees} at the centre, falling to 0 at the edge. */
    public static void shake(ServerLevel level, Vec3 centre, double radius, float degrees, int ticks) {
        for (ServerPlayer player : level.players()) {
            double d = player.position().distanceTo(centre);
            if (d < radius) PacketDistributor.sendToPlayer(player, new ScreenEffectPayload(true, (float) (degrees * (1 - d / radius)), ticks));
        }
    }

    /** A brief FOV widening for this player only ({@code amount} 0.1 = 10% wider at the peak). */
    public static void fovKick(ServerPlayer player, float amount, int ticks) {
        PacketDistributor.sendToPlayer(player, new ScreenEffectPayload(false, amount, ticks));
    }

    /** One sound layer, heard by everyone nearby (the caster included). Stack calls with different pitches for layered sounds. */
    public static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }
}
