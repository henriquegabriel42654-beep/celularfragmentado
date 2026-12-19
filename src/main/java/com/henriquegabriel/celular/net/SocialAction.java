package com.henriquegabriel.celular.net;

import com.henriquegabriel.celular.CelularMod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: uma ação do celular (foto, post, curtir, mensagem...) com argumentos em NBT. */
public record SocialAction(String action, CompoundTag args) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SocialAction> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "social_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SocialAction> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SocialAction::action,
            ByteBufCodecs.COMPOUND_TAG, SocialAction::args,
            SocialAction::new);

    public SocialAction(String action) {
        this(action, new CompoundTag());
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
