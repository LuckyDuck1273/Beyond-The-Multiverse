package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client: ability {@code ability} of set {@code set} of {@code power} is cooling down for {@code ticks}, for the HUD. */
public record PowerCooldownPayload(ResourceLocation power, int set, int ability, int ticks) implements CustomPacketPayload {
    public static final Type<PowerCooldownPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "power_cooldown"));
    public static final StreamCodec<ByteBuf, PowerCooldownPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, PowerCooldownPayload::power,
            ByteBufCodecs.VAR_INT, PowerCooldownPayload::set,
            ByteBufCodecs.VAR_INT, PowerCooldownPayload::ability,
            ByteBufCodecs.VAR_INT, PowerCooldownPayload::ticks,
            PowerCooldownPayload::new);

    @Override
    public Type<PowerCooldownPayload> type() {
        return TYPE;
    }
}
