package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to one client: a camera effect for that player only, skipped when their {@code screenEffects} client option is off.
 * {@code shake} false = FOV kick ({@code strength} is the FOV multiplier added at the peak, e.g. 0.15), true = camera shake
 * ({@code strength} in degrees). Both ease out over {@code ticks}.
 */
public record ScreenEffectPayload(boolean shake, float strength, int ticks) implements CustomPacketPayload {
    public static final Type<ScreenEffectPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "screen_effect"));
    public static final StreamCodec<ByteBuf, ScreenEffectPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ScreenEffectPayload::shake,
            ByteBufCodecs.FLOAT, ScreenEffectPayload::strength,
            ByteBufCodecs.VAR_INT, ScreenEffectPayload::ticks,
            ScreenEffectPayload::new);

    @Override
    public Type<ScreenEffectPayload> type() {
        return TYPE;
    }
}
