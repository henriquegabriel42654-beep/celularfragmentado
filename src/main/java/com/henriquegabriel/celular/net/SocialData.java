package com.henriquegabriel.celular.net;

import com.henriquegabriel.celular.CelularMod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Servidor -> cliente: uma resposta ou novidade da rede social, com os dados em NBT. */
public record SocialData(String kind, CompoundTag data) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SocialData> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "social_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SocialData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SocialData::kind,
            ByteBufCodecs.COMPOUND_TAG, SocialData::data,
            SocialData::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
