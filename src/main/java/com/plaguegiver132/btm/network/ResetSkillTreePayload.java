package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: reset {@code power}'s skill tree (the client already asked for a confirming click). */
public record ResetSkillTreePayload(ResourceLocation power) implements CustomPacketPayload {
    public static final Type<ResetSkillTreePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "reset_skill_tree"));
    public static final StreamCodec<ByteBuf, ResetSkillTreePayload> STREAM_CODEC =
            ResourceLocation.STREAM_CODEC.map(ResetSkillTreePayload::new, ResetSkillTreePayload::power);

    @Override
    public Type<ResetSkillTreePayload> type() {
        return TYPE;
    }
}
