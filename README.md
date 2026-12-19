# Celular Fragmentado

Um celular dentro do jogo para o modpack **Fragmentado** (Minecraft 1.21.1, NeoForge 21.1.268, Java 21).

- **Fendas**: radar das fendas do mod Fendas do Colapso.
- **Eras**: progresso das eras (History Stages).
- **Câmera, Galeria e Rede social**: em desenvolvimento.

Cada push gera uma Release com o jar em [Releases](../../releases). Baixe o jar e coloque na pasta `mods`.

Veja o [CHANGELOG](CHANGELOG.md).


## Ponte com o Discord (0.4.0)
1. Em https://discord.com/developers/applications crie um aplicativo, vá em **Bot**, copie o **token** e ligue **Message Content Intent**.
2. Em **OAuth2 > URL Generator** marque `bot` e as permissões *Ver canais*, *Enviar mensagens* e *Anexar arquivos*; abra o link e adicione o bot ao seu servidor.
3. No Discord ligue o **Modo desenvolvedor** (Configurações > Avançado), clique com o botão direito no canal e **Copiar ID**.
4. Abra o mundo/servidor uma vez, feche, e edite `config/celularfragmentado-common.toml`: preencha `discordToken` e `discordCanal`. Reinicie.
Só preencha o token no servidor (ou no mundo que serve de host), nunca distribua o arquivo.
