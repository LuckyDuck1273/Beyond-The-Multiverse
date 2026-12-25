package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: fire the ability in ability slot {@code slot} (0-4) of the selected power's selected set. */
public record UsePowerPayload(int slot) implements CustomPacketPayload {
    public static final Type<UsePowerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "use_power"));
    public static final StreamCodec<ByteBuf, UsePowerPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(UsePowerPayload::new, UsePowerPayload::slot);

    @Override
    public Type<UsePowerPayload> type() {
        return TYPE;
    }
}
