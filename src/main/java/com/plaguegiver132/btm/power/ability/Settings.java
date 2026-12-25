package com.plaguegiver132.btm.power.ability;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Optional, range-checked ability settings whose errors name the setting (Codec.floatRange's do not).
 * They always encode their value, even the default, so skill-tree upgrades can patch the encoded JSON.
 */
public final class Settings {
    private Settings() {}

    /** Adds a transient (unsaved) modifier; passives are re-applied on login, respawn and dimension change. */
    static void addModifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double value, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.addOrUpdateTransientModifier(new AttributeModifier(id, value, op));
    }

    static void removeModifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(id);
    }

    public static MapCodec<Float> floatSetting(String name, float min, float max, float def) {
        return setting(Codec.FLOAT.validate(v -> v >= min && v <= max
                ? DataResult.success(v)
                : DataResult.error(() -> name + " must be between " + num(min) + " and " + num(max) + ", got " + v)), name, def);
    }

    public static MapCodec<Integer> intSetting(String name, int min, int max, int def) {
        return setting(intRange(name, min, max), name, def);
    }

    /** An int from min to max whose error names it, for a required field or one without a default. */
    public static Codec<Integer> intRange(String name, int min, int max) {
        return Codec.INT.validate(v -> v >= min && v <= max
                ? DataResult.success(v)
                : DataResult.error(() -> name + " must be between " + min + " and " + max + ", got " + v));
    }

    public static MapCodec<Integer> colorSetting(String name, int def) {
        return setting(COLOR, name, def);
    }

    /** Unlike optionalFieldOf(name, def), writes the value even when it equals the default. */
    private static <T> MapCodec<T> setting(Codec<T> codec, String name, T def) {
        return codec.optionalFieldOf(name).xmap(o -> o.orElse(def), Optional::of);
    }

    /** "#RRGGBB" to 0xRRGGBB. */
    public static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(
            s -> s.matches("#[0-9A-Fa-f]{6}")
                    ? DataResult.success(Integer.parseInt(s.substring(1), 16))
                    : DataResult.error(() -> "color must look like \"#RRGGBB\", got \"" + s + "\""),
            c -> String.format("#%06X", c));

    /** 6.0 -> "6", 1.5 -> "1.5". */
    public static String num(float v) {
        return v == (int) v ? Integer.toString((int) v) : Float.toString(v);
    }

    public static String seconds(int ticks) {
        return num(ticks / 20f);
    }

    public static String percent(float fraction) {
        return num(Math.round(fraction * 1000) / 10f) + "%";
    }
}
