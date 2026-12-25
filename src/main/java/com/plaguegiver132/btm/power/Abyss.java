package com.plaguegiver132.btm.power;

import org.joml.Vector3f;

import com.plaguegiver132.btm.vfx.BtmParticles;
import com.plaguegiver132.btm.vfx.Vfx;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The Voidwalker's colours and shared bits: rift tears, swirling motes, the dark dust that makes a void core. */
public final class Abyss {
    public static final int GLOW = 0x9B5CFF, DEEP = 0x2A0B4A, PALE = 0xE2CCFF;
    /** Opaque (not additive) dark-violet dust: additive particles can't be dark, so cores and smoke use this. */
    public static final DustParticleOptions DARK = new DustParticleOptions(new Vector3f(0x2A / 255f, 0x0B / 255f, 0x4A / 255f), 1.6f);
    public static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.05f, 0.01f, 0.09f), 2.2f);

    private Abyss() {}

    /** A burst of violet and pale motes with portal sparkle. */
    public static void motes(ServerLevel level, Vec3 at, int count, double spread, double speed) {
        Vfx.burst(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), GLOW), at, count, spread, speed);
        Vfx.burst(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), PALE), at, count / 2 + 1, spread * 0.6, speed * 0.6);
        Vfx.burst(level, ParticleTypes.REVERSE_PORTAL, at, count / 2 + 1, spread, speed * 0.5);
    }

    /**
     * {@code count} motes on a spiral round {@code centre} at {@code radius}, each flying inwards while circling, so they
     * visibly get sucked in. {@code spin} turns the spiral between calls (pass a tick count).
     */
    public static void inward(ServerLevel level, Vec3 centre, double radius, int count, double spin, double speed) {
        for (int i = 0; i < count; i++) {
            double a = spin * 0.35 + i * Math.PI * 2 / count;
            double tilt = Math.sin(a * 1.7 + spin * 0.1) * 0.35;
            Vec3 at = centre.add(Math.cos(a) * radius, tilt * radius, Math.sin(a) * radius);
            Vec3 in = centre.subtract(at).normalize(), side = new Vec3(-Math.sin(a), 0, Math.cos(a));
            Vfx.moving(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), i % 3 == 0 ? PALE : GLOW), at, in.scale(speed).add(side.scale(speed * 0.8)));
        }
    }

    /**
     * A rift tear standing at {@code feet}: a jagged violet slit with a dark core, {@code height} tall, that crackles for
     * {@code ticks}, with motes and portal particles pouring into it.
     */
    public static void rift(ServerLevel level, Vec3 feet, double height, int ticks) {
        Vec3 bottom = feet.add(0, 0.1, 0), top = feet.add(0, 0.1 + height, 0);
        Vfx.beam(level, bottom, top, GLOW, 0.22f, ticks, 0.16f);
        Vfx.beam(level, bottom, top, PALE, 0.06f, ticks - 2, 0.1f);
        Vfx.darkBeam(level, bottom.add(0, 0.15, 0), top.subtract(0, 0.15, 0), DEEP, 0.16f, ticks);
        Vec3 mid = bottom.lerp(top, 0.5);
        for (int i = 0; i < 14; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, r = 0.9 + level.random.nextDouble() * 0.7;
            Vec3 off = new Vec3(Math.cos(a) * r, (level.random.nextDouble() - 0.5) * height, Math.sin(a) * r);
            // vanilla portal particles start at pos + velocity and drift back to pos: an implosion into the slit
            Vfx.send(level, ParticleTypes.PORTAL, mid.x, mid.y, mid.z, 0, off.x, off.y, off.z, 1);
        }
        Vfx.burst(level, DARK, mid, 10, 0.12, 0.01);
        Vfx.burst(level, Vfx.tint(BtmParticles.VOID_MOTE.get(), GLOW), mid, 8, 0.2, 0.06);
    }
}
