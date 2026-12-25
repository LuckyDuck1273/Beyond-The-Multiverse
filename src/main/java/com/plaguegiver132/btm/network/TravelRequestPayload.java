package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Client to server: travel to this planet of this universe. The server re-checks everything. */
public record TravelRequestPayload(ResourceLocation universe, ResourceKey<Level> dimension) implements CustomPacketPayload {
    public static final Type<TravelRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "travel_request"));

    public static final StreamCodec<ByteBuf, TravelRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, TravelRequestPayload::universe,
            ResourceKey.streamCodec(Registries.DIMENSION), TravelRequestPayload::dimension,
            TravelRequestPayload::new);

    @Override
    public Type<TravelRequestPayload> type() {
        return TYPE;
    }
}
