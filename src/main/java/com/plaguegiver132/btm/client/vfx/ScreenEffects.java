package com.plaguegiver132.btm.client.vfx;

import com.plaguegiver132.btm.client.ClientConfig;
import com.plaguegiver132.btm.network.ScreenEffectPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** FOV kicks and camera shakes from {@link ScreenEffectPayload}; nothing at all when the screenEffects option is off. */
public final class ScreenEffects {
    private static float kick, kickTicks, kickAge;
    private static float shake, shakeTicks, shakeAge;

    private ScreenEffects() {}

    public static void handle(ScreenEffectPayload payload) {
        if (!ClientConfig.SCREEN_EFFECTS.get() || payload.ticks() <= 0) return;
        if (payload.shake()) {
            // A new shake replaces a weaker one already running, so stacked impacts don't add up to a seizure.
            float left = shakeAge < shakeTicks ? shake * (1 - shakeAge / shakeTicks) : 0;
            if (payload.strength() < left) return;
            shake = Math.min(payload.strength(), 6f);
            shakeTicks = payload.ticks();
            shakeAge = 0;
        } else {
            kick = Mth.clamp(payload.strength(), 0, 0.5f);
            kickTicks = payload.ticks();
            kickAge = 0;
        }
    }

    private static float time(float partialTick) {
        return Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() + partialTick;
    }

    public static void tick() {
        if (kickAge < kickTicks) kickAge++;
        if (shakeAge < shakeTicks) shakeAge++;
    }

    public static void onFov(ViewportEvent.ComputeFov event) {
        if (kickAge >= kickTicks) return;
        float t = Mth.clamp((kickAge + (float) event.getPartialTick()) / kickTicks, 0, 1);
        // Fast in (first 20%), eased out.
        float amount = t < 0.2f ? t / 0.2f : 1 - (t - 0.2f) / 0.8f;
        event.setFOV(event.getFOV() * (1 + kick * amount * amount));
    }

    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (shakeAge >= shakeTicks) return;
        float p = (float) event.getPartialTick();
        float fade = 1 - Mth.clamp((shakeAge + p) / shakeTicks, 0, 1);
        float s = shake * fade * fade, t = time(p);
        event.setYaw(event.getYaw() + s * (float) Math.sin(t * 2.9) * 0.6f);
        event.setPitch(event.getPitch() + s * (float) Math.sin(t * 3.7 + 1.3));
        event.setRoll(event.getRoll() + s * (float) Math.sin(t * 2.3 + 2.1) * 0.8f);
    }
}
