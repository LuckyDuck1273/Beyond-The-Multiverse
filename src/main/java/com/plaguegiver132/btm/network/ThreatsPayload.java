package com.plaguegiver132.btm.network;

import java.util.List;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to one client (Abyssal Sight): the entity ids of mobs hunting that player, outlined for them only. Empty clears. */
public record ThreatsPayload(List<Integer> ids) implements CustomPacketPayload {
    public static final Type<ThreatsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "threats"));
    public static final StreamCodec<ByteBuf, ThreatsPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(256))
            .map(ThreatsPayload::new, ThreatsPayload::ids);

    @Override
    public Type<ThreatsPayload> type() {
        return TYPE;
    }
}
