package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: buy {@code node} of {@code power}'s skill tree. The server checks every rule. */
public record BuySkillPayload(ResourceLocation power, String node) implements CustomPacketPayload {
    public static final Type<BuySkillPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "buy_skill"));
    public static final StreamCodec<ByteBuf, BuySkillPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, BuySkillPayload::power,
            ByteBufCodecs.stringUtf8(64), BuySkillPayload::node,
            BuySkillPayload::new);

    @Override
    public Type<BuySkillPayload> type() {
        return TYPE;
    }
}
