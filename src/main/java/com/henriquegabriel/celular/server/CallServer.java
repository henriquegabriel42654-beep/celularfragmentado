package com.henriquegabriel.celular.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Chamadas de voz e vídeo entre dois jogadores. O áudio vai pelo Simple Voice Chat (grupo privado). */
public final class CallServer {
    private static final long RING_MS = 30_000L;
    private static final long FRAME_GAP_MS = 80L;
    private static final int MAX_FRAME = 30_000;

    private static final class Call {
        final UUID caller;
        final UUID callee;
        final boolean video;
        boolean active;
        long since = System.currentTimeMillis();

        Call(UUID caller, UUID callee, boolean video) {
            this.caller = caller;
            this.callee = callee;
            this.video = video;
        }

        UUID other(UUID me) {
            return me.equals(caller) ? callee : caller;
        }
    }

    private static final Map<UUID, Call> CALLS = new HashMap<>();
    private static final Map<UUID, Long> LAST_FRAME = new HashMap<>();
    private static int ticks;

    private CallServer() {
    }

    private static ServerPlayer find(ServerPlayer from, UUID id) {
        return from.server.getPlayerList().getPlayer(id);
    }

    private static void state(ServerPlayer to, String state, ServerPlayer other, boolean video, boolean voice,
            String msg) {
        CompoundTag t = new CompoundTag();
        t.putString("state", state);
        t.putBoolean("video", video);
        t.putBoolean("voice", voice);
        t.putString("msg", msg);
        if (other != null) {
            t.putString("uuid", other.getStringUUID());
            t.putString("name", other.getGameProfile().getName());
        }
        SocialServer.send(to, "call", t);
    }

    public static void start(ServerPlayer caller, String targetId, boolean video) {
        UUID target;
        try {
            target = UUID.fromString(targetId);
        } catch (IllegalArgumentException e) {
            return;
        }
        ServerPlayer callee = find(caller, target);
        if (callee == null || callee == caller) {
            SocialServer.toast(caller, "Essa pessoa não está online.");
            return;
        }
        if (CALLS.containsKey(caller.getUUID())) {
            SocialServer.toast(caller, "Você já está em uma chamada.");
            return;
        }
        if (CALLS.containsKey(target)) {
            SocialServer.toast(caller, callee.getGameProfile().getName() + " está ocupado(a).");
            return;
        }
        Call call = new Call(caller.getUUID(), target, video);
        CALLS.put(caller.getUUID(), call);
        CALLS.put(target, call);
        state(caller, "out", callee, video, false, "");
        state(callee, "in", caller, video, false, "");
    }

    public static void accept(ServerPlayer player) {
        Call call = CALLS.get(player.getUUID());
        if (call == null || call.active || !call.callee.equals(player.getUUID())) {
            return;
        }
        ServerPlayer caller = find(player, call.caller);
        if (caller == null) {
            end(player, "A pessoa saiu do jogo.");
            return;
        }
        call.active = true;
        call.since = System.currentTimeMillis();
        boolean voice = voiceAvailable() && VoiceBridge.join(caller, player);
        state(caller, "active", player, call.video, voice, voice ? "" : "Sem Voice Chat: só imagem.");
        state(player, "active", caller, call.video, voice, voice ? "" : "Sem Voice Chat: só imagem.");
    }

    /** Encerra a chamada em que o jogador está (recusar, cancelar ou desligar). */
    public static void end(ServerPlayer player, String message) {
        Call call = CALLS.remove(player.getUUID());
        if (call == null) {
            return;
        }
        UUID otherId = call.other(player.getUUID());
        CALLS.remove(otherId);
        LAST_FRAME.remove(player.getUUID());
        LAST_FRAME.remove(otherId);
        if (voiceAvailable()) {
            VoiceBridge.leave(player.getUUID());
            VoiceBridge.leave(otherId);
        }
        state(player, "ended", null, false, false, "");
        ServerPlayer other = find(player, otherId);
        if (other != null) {
            String why = call.active ? "Chamada encerrada." : message.equals("Chamada encerrada.")
                    ? (call.caller.equals(player.getUUID()) ? "Chamada cancelada." : "Chamada recusada.") : message;
            state(other, "ended", null, false, false, why);
        }
    }

    /** Repassa um quadro da vídeo chamada para a outra pessoa. */
    public static void relayFrame(ServerPlayer player, byte[] jpeg) {
        Call call = CALLS.get(player.getUUID());
        if (call == null || !call.active || !call.video || jpeg.length == 0 || jpeg.length > MAX_FRAME) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_FRAME.get(player.getUUID());
        if (last != null && now - last < FRAME_GAP_MS) {
            return;
        }
        LAST_FRAME.put(player.getUUID(), now);
        ServerPlayer other = find(player, call.other(player.getUUID()));
        if (other != null) {
            CompoundTag t = new CompoundTag();
            t.putByteArray("d", jpeg);
            SocialServer.send(other, "vframe", t);
        }
    }

    /** Chamado todo tick do servidor: derruba chamadas que tocaram demais sem resposta. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        if (++ticks < 20 || CALLS.isEmpty()) {
            return;
        }
        ticks = 0;
        long now = System.currentTimeMillis();
        for (Call call : new java.util.HashSet<>(CALLS.values())) {
            if (!call.active && now - call.since > RING_MS) {
                ServerPlayer caller = server.getPlayerList().getPlayer(call.caller);
                if (caller != null) {
                    end(caller, "Ninguém atendeu.");
                } else {
                    CALLS.remove(call.caller);
                    CALLS.remove(call.callee);
                }
            }
        }
    }

    private static boolean voiceAvailable() {
        return ModList.get().isLoaded("voicechat");
    }
}
