package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: the device screen was closed without travelling, so the arm comes down. */
public record DeviceClosedPayload() implements CustomPacketPayload {
    public static final Type<DeviceClosedPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "device_closed"));

    public static final StreamCodec<ByteBuf, DeviceClosedPayload> STREAM_CODEC = StreamCodec.unit(new DeviceClosedPayload());

    @Override
    public Type<DeviceClosedPayload> type() {
        return TYPE;
    }
}
