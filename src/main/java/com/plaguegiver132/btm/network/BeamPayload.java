package com.plaguegiver132.btm.network;

import com.plaguegiver132.btm.BeyondTheMultiverse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Server to nearby clients: draw a glowing beam from {@code from} to {@code to} for {@code ticks} ticks. {@code color} is
 * 0xRRGGBB, {@code width} its core width in blocks, {@code jag} 0 for a straight beam or the zig-zag size of a lightning arc.
 */
public record BeamPayload(Vec3 from, Vec3 to, int color, float width, int ticks, float jag) implements CustomPacketPayload {
    public static final Type<BeamPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "beam"));
    public static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.of(
            (buf, v) -> buf.writeDouble(v.x).writeDouble(v.y).writeDouble(v.z),
            buf -> new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
    public static final StreamCodec<ByteBuf, BeamPayload> STREAM_CODEC = StreamCodec.composite(
            VEC3, BeamPayload::from,
            VEC3, BeamPayload::to,
            ByteBufCodecs.INT, BeamPayload::color,
            ByteBufCodecs.FLOAT, BeamPayload::width,
            ByteBufCodecs.VAR_INT, BeamPayload::ticks,
            ByteBufCodecs.FLOAT, BeamPayload::jag,
            BeamPayload::new);

    @Override
    public Type<BeamPayload> type() {
        return TYPE;
    }
}
