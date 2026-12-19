package com.henriquegabriel.celular.net;

import com.henriquegabriel.celular.CelularMod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Cliente -> servidor: "me mande a lista de fendas carregadas". */
public record RequestRiftsPayload() implements CustomPacketPayload {
    public static final RequestRiftsPayload INSTANCE = new RequestRiftsPayload();

    public static final CustomPacketPayload.Type<RequestRiftsPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "request_rifts"));

    public static final StreamCodec<ByteBuf, RequestRiftsPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
