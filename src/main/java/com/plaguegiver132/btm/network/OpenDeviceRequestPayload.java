package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: the open key was pressed. The server finds the device itself. */
public record OpenDeviceRequestPayload() implements CustomPacketPayload {
    public static final Type<OpenDeviceRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "open_device_request"));

    public static final StreamCodec<ByteBuf, OpenDeviceRequestPayload> STREAM_CODEC = StreamCodec.unit(new OpenDeviceRequestPayload());

    @Override
    public Type<OpenDeviceRequestPayload> type() {
        return TYPE;
    }
}
