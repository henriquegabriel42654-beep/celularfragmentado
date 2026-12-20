package com.henriquegabriel.celular;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Configuração do servidor (celularfragmentado-common.toml). */
public final class CelularConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue MAX_FOTOS = BUILDER
            .comment("Máximo de fotos guardadas por jogador.")
            .defineInRange("maxFotosPorJogador", 40, 1, 500);

    public static final ModConfigSpec.IntValue MAX_FOTO_KB = BUILDER
            .comment("Tamanho máximo de uma foto, em KB.")
            .defineInRange("tamanhoMaximoFotoKB", 400, 50, 900);

    public static final ModConfigSpec.IntValue MAX_VIDEO_KB = BUILDER
            .comment("Tamanho máximo de um vídeo, em KB.")
            .defineInRange("tamanhoMaximoVideoKB", 6000, 500, 20000);

    public static final ModConfigSpec.IntValue MENSAGENS_POR_MINUTO = BUILDER
            .comment("Limite de mensagens, comentários e posts por jogador por minuto (contra spam).")
            .defineInRange("mensagensPorMinuto", 30, 1, 600);

    public static final ModConfigSpec.IntValue POSTS_NO_FEED = BUILDER
            .comment("Quantos posts o feed mostra (os mais novos).")
            .defineInRange("postsNoFeed", 40, 5, 200);

    public static final ModConfigSpec.IntValue MAX_POSTS_GUARDADOS = BUILDER
            .comment("Máximo de posts guardados no mundo; os mais antigos são apagados.")
            .defineInRange("maxPostsGuardados", 500, 20, 5000);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private CelularConfig() {
    }
}
