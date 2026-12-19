package com.henriquegabriel.celular.server;

import java.util.Collection;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Comandos de operador: /celular chat limpar e /celular apagar <jogador>. */
public final class CelularCommand {
    private CelularCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("celular")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("chat")
                        .then(Commands.literal("limpar").executes(CelularCommand::clearChat)))
                .then(Commands.literal("apagar")
                        .then(Commands.argument("jogador", GameProfileArgument.gameProfile())
                                .executes(CelularCommand::purge))));
    }

    private static int clearChat(CommandContext<CommandSourceStack> ctx) {
        SocialStore store = SocialStore.get();
        if (store == null) {
            ctx.getSource().sendFailure(Component.literal("A rede social ainda não carregou."));
            return 0;
        }
        int n = store.chat().size();
        store.clearChat();
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            SocialServer.send(p, "chat", new net.minecraft.nbt.CompoundTag());
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Chat geral limpo (" + n + " mensagens)."), true);
        return n;
    }

    private static int purge(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        SocialStore store = SocialStore.get();
        if (store == null) {
            ctx.getSource().sendFailure(Component.literal("A rede social ainda não carregou."));
            return 0;
        }
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "jogador");
        int total = 0;
        for (GameProfile profile : profiles) {
            total += store.purgePlayer(profile.getId().toString());
        }
        int result = total;
        ctx.getSource().sendSuccess(
                () -> Component.literal("Apagados " + result + " itens (fotos, posts e comentários) de " + profiles.size()
                        + " jogador(es)."),
                true);
        return total;
    }
}
