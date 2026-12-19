package com.henriquegabriel.celular.net;

import java.util.ArrayList;
import java.util.List;

import com.henriquegabriel.celular.CelularMod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Servidor -> cliente: as fendas carregadas na dimensão do jogador.
 *
 * @param available false se o mod Fendas do Colapso não está instalado no servidor
 */
public record RiftListPayload(boolean available, List<RiftInfo> rifts) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RiftListPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(CelularMod.MODID, "rift_list"));

    public static final StreamCodec<FriendlyByteBuf, RiftListPayload> STREAM_CODEC =
            StreamCodec.<FriendlyByteBuf, RiftListPayload>of(RiftListPayload::encode, RiftListPayload::decode);

    /** Uma fenda: posição, nome do tipo, cor (RGB) e se é de território (tem chefe). */
    public record RiftInfo(int x, int y, int z, String name, int color, boolean territory) {
    }

    private static void encode(FriendlyByteBuf buf, RiftListPayload payload) {
        buf.writeBoolean(payload.available);
        buf.writeVarInt(payload.rifts.size());
        for (RiftInfo r : payload.rifts) {
            buf.writeInt(r.x());
            buf.writeInt(r.y());
            buf.writeInt(r.z());
            buf.writeUtf(r.name(), 64);
            buf.writeInt(r.color());
            buf.writeBoolean(r.territory());
        }
    }

    private static RiftListPayload decode(FriendlyByteBuf buf) {
        boolean available = buf.readBoolean();
        int n = buf.readVarInt();
        List<RiftInfo> list = new ArrayList<>(Math.min(n, 64));
        for (int i = 0; i < n; i++) {
            int x = buf.readInt();
            int y = buf.readInt();
            int z = buf.readInt();
            String name = buf.readUtf(64);
            int color = buf.readInt();
            boolean territory = buf.readBoolean();
            list.add(new RiftInfo(x, y, z, name, color, territory));
        }
        return new RiftListPayload(available, list);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
