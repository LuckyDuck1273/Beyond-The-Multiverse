package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: select the next equipped power, or with {@code set} the selected power's next ability set. */
public record SwitchPowerPayload(boolean set) implements CustomPacketPayload {
    public static final Type<SwitchPowerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "switch_power"));
    public static final StreamCodec<ByteBuf, SwitchPowerPayload> STREAM_CODEC = ByteBufCodecs.BOOL.map(SwitchPowerPayload::new, SwitchPowerPayload::set);

    @Override
    public Type<SwitchPowerPayload> type() {
        return TYPE;
    }
}
