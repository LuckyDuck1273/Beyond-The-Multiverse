package com.plaguegiver132.btm.network;

import java.util.List;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.check.PackChecker;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to the player who ran {@code /btm check}: the names and textures the checked files use, to look up in their resource packs. */
public record CheckAssetsPayload(List<PackChecker.Assets> files) implements CustomPacketPayload {
    public static final Type<CheckAssetsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "check_assets"));
    public static final StreamCodec<ByteBuf, CheckAssetsPayload> STREAM_CODEC = PackChecker.Assets.STREAM_CODEC.apply(ByteBufCodecs.list())
            .map(CheckAssetsPayload::new, CheckAssetsPayload::files);

    @Override
    public Type<CheckAssetsPayload> type() {
        return TYPE;
    }
}
