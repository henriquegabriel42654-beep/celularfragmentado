package com.henriquegabriel.celular.server;

import java.util.UUID;

import com.henriquegabriel.celular.CelularMod;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Liga as chamadas ao Simple Voice Chat: cada chamada vira um grupo privado só com os dois.
 * Esta classe só é carregada se o Voice Chat estiver instalado (veja {@link CallServer}).
 */
@ForgeVoicechatPlugin
public class VoiceBridge implements VoicechatPlugin {
    private static VoicechatServerApi api;

    @Override
    public String getPluginId() {
        return CelularMod.MODID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> api = event.getVoicechat());
    }

    /** Põe os dois jogadores num grupo isolado. Devolve false se algum deles não está conectado ao Voice Chat. */
    static boolean join(ServerPlayer a, ServerPlayer b) {
        if (api == null) {
            return false;
        }
        try {
            VoicechatConnection ca = api.getConnectionOf(a.getUUID());
            VoicechatConnection cb = api.getConnectionOf(b.getUUID());
            if (ca == null || cb == null) {
                return false;
            }
            Group group = api.groupBuilder()
                    .setPersistent(false)
                    .setName("Chamada")
                    .setType(Group.Type.ISOLATED)
                    .build();
            ca.setGroup(group);
            cb.setGroup(group);
            return true;
        } catch (RuntimeException | LinkageError e) {
            CelularMod.LOGGER.warn("Não consegui criar o grupo de chamada no Voice Chat.", e);
            return false;
        }
    }

    static void leave(UUID player) {
        if (api == null) {
            return;
        }
        try {
            VoicechatConnection c = api.getConnectionOf(player);
            if (c != null && c.isInGroup()) {
                c.setGroup(null);
            }
        } catch (RuntimeException | LinkageError e) {
            CelularMod.LOGGER.debug("Falha ao sair do grupo de chamada", e);
        }
    }
}
