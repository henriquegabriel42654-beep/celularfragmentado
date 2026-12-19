package com.henriquegabriel.celular.client;

import net.minecraft.client.Minecraft;

/** Ponto de entrada do cliente. Só é carregada quando o jogador usa o item no cliente. */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void openPhone() {
        Minecraft.getInstance().setScreen(new PhoneScreen());
    }
}
