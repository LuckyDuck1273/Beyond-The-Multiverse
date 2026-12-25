package com.plaguegiver132.btm.network;

import java.util.List;

import com.plaguegiver132.btm.BeyondTheMultiverse;
import com.plaguegiver132.btm.travel.TravelService.VisiblePlanet;
import com.plaguegiver132.btm.travel.TravelService.VisibleUniverse;
import com.plaguegiver132.btm.universe.BtmRegistries;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Server to client: open the device screen with what this player may see. */
public record OpenDevicePayload(List<VisibleUniverse> universes) implements CustomPacketPayload {
    public static final Type<OpenDevicePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BeyondTheMultiverse.MODID, "open_device"));

    private static final StreamCodec<RegistryFriendlyByteBuf, VisiblePlanet> PLANET = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), VisiblePlanet::dimension,
            ComponentSerialization.TRUSTED_STREAM_CODEC, VisiblePlanet::name,
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC, VisiblePlanet::description,
            ByteBufCodecs.FLOAT, VisiblePlanet::gravity,
            ByteBufCodecs.BOOL, VisiblePlanet::breathable,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs::optional), VisiblePlanet::hologram,
            VisiblePlanet::new);

    private static final StreamCodec<RegistryFriendlyByteBuf, VisibleUniverse> UNIVERSE = StreamCodec.composite(
            ResourceKey.streamCodec(BtmRegistries.UNIVERSE), VisibleUniverse::id,
            ByteBufCodecs.STRING_UTF8, VisibleUniverse::number,
            ByteBufCodecs.STRING_UTF8, VisibleUniverse::name,
            PLANET.apply(ByteBufCodecs.list()), VisibleUniverse::planets,
            ByteBufCodecs.VAR_INT, VisibleUniverse::powersFound,
            ByteBufCodecs.VAR_INT, VisibleUniverse::powersTotal,
            VisibleUniverse::new);

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenDevicePayload> STREAM_CODEC =
            UNIVERSE.apply(ByteBufCodecs.list()).map(OpenDevicePayload::new, OpenDevicePayload::universes);

    @Override
    public Type<OpenDevicePayload> type() {
        return TYPE;
    }
}
