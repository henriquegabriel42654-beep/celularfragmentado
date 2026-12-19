package com.henriquegabriel.celular.net;

/** Última lista de fendas recebida do servidor. Sem classes do cliente do Minecraft, para ser seguro no servidor. */
public final class RiftClientData {
    private static volatile RiftListPayload last;

    private RiftClientData() {
    }

    public static void update(RiftListPayload payload) {
        last = payload;
    }

    public static void clear() {
        last = null;
    }

    /** Null enquanto o servidor ainda não respondeu. */
    public static RiftListPayload get() {
        return last;
    }
}
