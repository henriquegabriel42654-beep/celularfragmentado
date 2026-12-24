# Histórico de versões

## 0.6.0
- Novo: **Story**. Bolinhas com os jogadores no topo do Feed do Fragram. Toque na sua para postar uma foto ou vídeo da Galeria; o story some depois de 24 horas. Tocar numa bolinha abre em tela cheia, avança sozinho (toque na esquerda volta, no resto avança) e mostra o tempo. O dono vê quem viu e pode apagar.
- Novo: app **Chamadas**. Lista quem está online, com botões **Voz** e **Vídeo**. Quem recebe vê "Atender" e "Recusar" (o celular abre sozinho e toca um som). Chamada sem resposta cai em 30 segundos.
- Chamada de voz usa o **Simple Voice Chat**: os dois entram num grupo privado, isolado do resto, e saem ao desligar. Sem o Voice Chat instalado a chamada funciona, mas sem áudio.
- Vídeo chamada: a câmera do jogo vai para a **terceira pessoa** e a tela de cada jogador (sem o celular na frente) é mandada em quadros pequenos (192x108, ~6 por segundo) para a outra pessoa. O áudio vai pelo Voice Chat.

## 0.5.1
- Removido: a ponte com o Discord (0.4.0) e as opções `discordToken`, `discordCanal` e `discordAvisarEntrada`. O chat e os posts do Fragram ficam só dentro do jogo.

## 0.5.0
- Novo: **vídeo**. No modo câmera, **V** começa a gravar e **V** de novo para (máximo 10 segundos, 480 de largura, 10 quadros por segundo). Durante a gravação a interface some; um clique soa ao começar e outro ao parar. O vídeo é codificado em MP4 (H.264) e enviado ao servidor. **Sem som.**
- Vídeos aparecem na Galeria e no Feed com um botão de play, e tocam em loop dentro do celular ao abrir. Dá para postar vídeo pelo **+ câmera**, e no Discord ele vai como arquivo MP4 de verdade.
- Config nova: `tamanhoMaximoVideoKB` (padrão 6000).
- O jar agora inclui a biblioteca JCodec (licença BSD) para codificar e tocar o vídeo.

## 0.4.1
- Corrigido: as linhas brancas (grade e mira) e o aviso do visor saíam nas fotos. Agora o visor some no instante da captura.
- Corrigido: Esc dentro da câmera abria a tela de pausa. Agora só sai do modo câmera.
- Novo: câmera frontal (selfie). Aperte **R** no modo câmera para trocar entre a de trás e a da frente.
- Mudado: o botão Postar saiu da Galeria. No Fragram, o botão **+ câmera** no topo do Feed deixa escolher uma foto, escrever a legenda e publicar.

## 0.4.0
- Novo: **ponte com o Discord**. O chat geral do Fragram e os posts com foto vão para um canal do Discord, e o que escreverem nesse canal aparece no chat do jogo (como "Nome (Discord)"). Opcional: avisar quando alguém entra ou sai.
- Configuração no servidor, em `celularfragmentado-common.toml`: `discordToken` (token do bot), `discordCanal` (ID do canal) e `discordAvisarEntrada`. Vazio = desligado. Veja o passo a passo no README.

## 0.3.0
- Novo: app **Câmera**. Fecha o celular e liga o visor (grade, cantos e mira); clique para fotografar, Esc para sair. A foto sai sem a interface do jogo, é reduzida e enviada ao servidor.
- Novo: app **Galeria**. Suas fotos em grade (limite configurável, padrão 40), com ver, **Postar** (com legenda) e **Apagar**.
- Novo: app **Fragram**, a rede social do pack: **Feed** com fotos, curtidas e comentários; **Chat** geral do servidor; **Msgs** (mensagens diretas entre jogadores, com aviso de não lidas); **Eu**/perfis com os posts de cada jogador.
- Novo: comandos de operador `/celular chat limpar` e `/celular apagar <jogador>`. Operadores também podem apagar qualquer post ou comentário.
- Novo: arquivo de configuração (`celularfragmentado-common.toml`) com limites de fotos, tamanho e mensagens por minuto.
- Os dados ficam no mundo (`celularfragmentado/`), então precisa do mod instalado no servidor e nos clientes.

## 0.1.0
- Novo: o item **Celular** (aba "Celular Fragmentado" no criativo). Clique com o botão direito para abrir a tela. Receita: 5 barras de ferro, 1 vidraça, 1 quartzo e 1 redstone.
- Novo: visual moderno, com moldura arredondada, barra de status (hora do jogo, sinal e bateria), papel de parede em degradê e ícones de apps. Esc ou a barra de baixo voltam para a tela inicial.
- Novo: app **Fendas**. Lista as fendas carregadas na sua dimensão, da mais perto para a mais longe, com tipo, se é de território ou aleatória, distância, direção (seta) e coordenadas. Clicar numa fenda copia as coordenadas. A lista atualiza sozinha a cada 5 segundos.
- Novo: app **Eras**. Mostra a linha do tempo das 7 eras do pack (lida do History Stages), quantas já abriram e qual chefe abre a próxima. Clicar numa era mostra o que ela abre.
- Câmera, Galeria e Rede social aparecem na tela inicial como "em breve" (chegam nas próximas versões).
- O Fendas do Colapso e o History Stages são opcionais: sem eles o celular abre, e os apps avisam que faltam dados.
