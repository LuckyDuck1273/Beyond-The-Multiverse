package com.plaguegiver132.btm.network;

import java.util.Optional;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: put {@code power} in {@code slot}, or empty it. */
public record EquipPowerPayload(int slot, Optional<ResourceLocation> power) implements CustomPacketPayload {
    public static final Type<EquipPowerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "equip_power"));
    public static final StreamCodec<ByteBuf, EquipPowerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EquipPowerPayload::slot,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs::optional), EquipPowerPayload::power,
            EquipPowerPayload::new);

    @Override
    public Type<EquipPowerPayload> type() {
        return TYPE;
    }
}
