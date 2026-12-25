package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

/** Server to client: the player {@code entityId} raised (or lowered) their Portal Device on {@code arm}. */
public record DeviceAnimPayload(int entityId, boolean raised, HumanoidArm arm) implements CustomPacketPayload {
    public static final Type<DeviceAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "device_anim"));

    public static final StreamCodec<ByteBuf, DeviceAnimPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DeviceAnimPayload::entityId,
            ByteBufCodecs.BOOL, DeviceAnimPayload::raised,
            ByteBufCodecs.idMapper(HumanoidArm.BY_ID, HumanoidArm::getId), DeviceAnimPayload::arm,
            DeviceAnimPayload::new);

    @Override
    public Type<DeviceAnimPayload> type() {
        return TYPE;
    }
}
