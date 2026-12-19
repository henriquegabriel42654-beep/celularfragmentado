package com.henriquegabriel.celular.net;

import com.henriquegabriel.celular.client.ClientSocial;
import com.henriquegabriel.celular.server.SocialServer;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Net {
    private static final String PROTOCOL = "1";

    private Net() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        registrar.playToServer(RequestRiftsPayload.TYPE, RequestRiftsPayload.STREAM_CODEC, RiftRadar::handle);
        registrar.playToClient(RiftListPayload.TYPE, RiftListPayload.STREAM_CODEC,
                (payload, context) -> RiftClientData.update(payload));
        registrar.playToServer(SocialAction.TYPE, SocialAction.STREAM_CODEC, SocialServer::handle);
        registrar.playToClient(SocialData.TYPE, SocialData.STREAM_CODEC,
                (payload, context) -> ClientSocial.handle(payload.kind(), payload.data()));
    }
}
