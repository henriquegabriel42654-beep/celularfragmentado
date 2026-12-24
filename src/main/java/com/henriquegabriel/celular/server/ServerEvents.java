package com.henriquegabriel.celular.server;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Liga o armazenamento da rede social ao ciclo de vida do servidor. */
public final class ServerEvents {
    private static int ticks;

    private ServerEvents() {
    }

    public static void onStarted(ServerStartedEvent event) {
        SocialStore.start(event.getServer());
    }

    public static void onStopping(ServerStoppingEvent event) {
        SocialStore.stop();
    }

    /** Salva os dados a cada 10 segundos, se algo mudou. */
    public static void onTick(ServerTickEvent.Post event) {
        CallServer.tick(event.getServer());
        if (++ticks >= 200) {
            ticks = 0;
            SocialStore store = SocialStore.get();
            if (store != null) {
                store.saveIfDirty();
            }
        }
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SocialServer.playerJoined(player);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SocialServer.playerLeft(player);
        }
    }
}
