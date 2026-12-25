# Validação do Nilo 0.4.0

> Consulte primeiro [Testes com João](TESTES-COM-JOAO.md) para as condições de participação, comandos e monitor. Este arquivo registra validações históricas.

Veja a [validação da rodada 15](VALIDACAO-15.md) para os testes de cliente e os limites das partidas no End.

Minecraft Java 1.21.1, JDK 21 e Fabric em ambientes descartáveis. O cliente usa Loader 0.19.3 e o servidor local usa Loader 0.20.1. O GameTest usa Loader 0.19.3 e gerador normal, com blocos controlados. As sessões anteriores na savana incluíram uma cópia do Fabulously Optimized. Na rodada 12, usamos apenas Nilo e Fabric API, com viagens em velocidade normal e acelerada. Todos os perfis e mundos pessoais permaneceram intactos.

## Sessões de cliente e servidor

- Um pedido de 2p+9 iniciou em 137. Cancelar remotamente preservou seis troncos. O pedido seguinte foi editado para 16 e terminou com 17. O kit de madeira consumiu seis. Ao reabrir, a identidade, a skin Ruby e os 11 troncos na vaga 36 continuavam presentes.
- Depois de marcar um barril e pedir duas pilhas, o jogador permaneceu na base. Foram duas viagens com 76 e 57 troncos. As 133 unidades incluíam 11 iniciais e 122 novas. O barril guardou 98 de acácia e 35 de carvalho. A conferência dos blocos salvos consta em equipe/rodadas/08/resultado.md.
- Na savana normal, a navegação anterior parava perto de (-1544, 68, 1768). Na [rodada 12](../equipe/rodadas/12/resultado.md), o Nilo contornou o paredão a oeste, registrou a floresta em (-1551, 62, 1886), saiu pela margem e voltou ao dono sem apito. Com o JAR final, a distância ao dono foi de 1,59 bloco a 20 ticks/s e 0,87 bloco a 76 ticks/s. O mesmo companheiro terminou com 20 pontos de vida, ordem de seguir e descoberta preservada.
- O cliente permitiu escolher ferro, visualizar os atalhos de obras e abrir Criar com Buscar e fabricar. Mouse e teclado foram utilizados. O mod Controlify teve um aviso de mapeamento. Controle físico não validado.
- Em outra cópia da savana, uma pista preparada tinha minério de diamante em ardósia a 16 blocos e minério de diamante a 17. A mochila recebeu picareta de ferro, sete lingotes e três troncos. Com `/nilo entrega jogador` e `/nilo minerar diamante 2`, o Nilo extraiu uma unidade e encerrou a procura com `NO_ORE`. O segundo bloco permaneceu intacto. Com `/nilo kit ferro basico`, o jogador recebeu picareta, machado e pá. O diamante e a bancada ficaram na mochila.

## Cenários GameTest de destaque

- Paredão com passagem lateral, paredão fechado e dois retornos pela margem. A margem longa inclui 18 blocos de nado lateral e uma crista que atrasa a aproximação em terra. A rota possível exige descoberta, continuidade do carregamento remoto, volta a até três blocos do dono parado e liberação da região. A parede fechada exige `NO_PATH`.
- Dez viagens automáticas de 64 troncos com regeneração controlada das árvores entre elas. Um único pedido, 640 de desgaste e 640 troncos no depósito. Esse cenário não demonstra 640 numa floresta natural.
- Um kit básico de ferro e um kit completo em testes distintos com mochila vazia. No completo, havia três árvores, 11 blocos de pedra, cinco minérios de carvão e 35 de ferro expostos. A suíte verifica as nove peças, a bancada e a fornalha, o desaparecimento dos 35 blocos e a ausência de ferro restante.
- Negação de mineração, cancelamento durante fundição, estoque existente, entrega pessoal, outra pessoa tentando acessar o depósito, troca do bloco e inventário cheio.
- Defesa contra zumbi que mira o jogador e desligamento. Sino presente ou removido. Uma prévia de caminho recusa um baú no local e não consome itens. Quatro postes completos. Plantio de 24 pés de trigo, colheita e replantio do maduro sem tocar no trigo vizinho.
- Limite da mineração a partir do ponto de partida, entrega do kit básico ao dono, falta de vagas, nove peças num único barril, retirada de uma peça em trânsito e substituição de um depósito autorizado.

## Para repetir em uma cópia

Para a viagem, use um mundo descartável com gerador normal e semente `370967819161315177`. Ative `autoJoin=true`, `woodRadius=1000` e `loadWorkChunks=true` apenas no ambiente de teste. Na savana, deixe o jogador junto a (-1551, 86, 887) e confira que o Nilo parte do bloco (-1551, 86, 888). Peça `/nilo explorar -1551 1888`, mantenha o jogador parado e confira a descoberta e a volta pelo painel ou por `/nilo status`. A distância inicial de 1.000 blocos é medida a partir do Nilo. A chegada aceita um raio de 2,5 blocos.

Execute `./nilo testar` e `./nilo compilar`. O GameTest usa uma configuração própria de 16 blocos, sem entrada automática generalizada, para não misturar casos vizinhos. Na cópia do modpack, instale o JAR e ative `autoJoin=true`. Use uma savana, marque um barril com o apito enquanto agachado e peça `/nilo madeira 2 packs`. Confira a mochila e o barril antes e depois. Para o kit de ferro, selecione `/nilo entrega mochila` e use o seletor em Pedidos ou `/nilo kit ferro completo`. Os minérios precisam estar expostos. Confira as nove peças. Mude para `/nilo entrega jogador`, libere nove vagas comuns e repita o pedido. Confira o conjunto no inventário e a bancada e a fornalha na mochila.

## Histórico de versões anteriores

# Validação do Nilo 0.3.3

Em 23/12/2026 UTC, o projeto da Área de Trabalho passou nos 20 testes JUnit, 60 GameTests e 9 testes do painel em ambiente isolado. O JAR de produção tem SHA-256 `98832ac5ed0f58f32e92e2a239f78907ecf6bd1e7536c606c892c83211b593a3`.

## Regressões

Os quatro casos abaixo falharam na 0.3.2 antes da correção.

- Com três lingotes e sem madeira, o kit de ferro pedia madeira para a primeira ferramenta sem verificar o ferro do conjunto. Agora a contagem inclui todas as peças que faltam.
- A mochila com quatro pilhas de pedra podia iniciar uma coleta mesmo sem espaço para a bancada e as cinco ferramentas. Agora o Nilo recusa o pedido e preserva a carga.
- Se seis troncos de bétula apareciam na mochila durante o corte, o Nilo ainda derrubava o carvalho. Agora termina o kit com a bétula e deixa a árvore em pé.
- Quando um evento de proteção afastava o dono 45 blocos durante a consulta, ainda havia corte no mesmo tick. O teste confirmou a parada sem derrubar a árvore ou gastar o machado.

## Teste em jogo com receita modificada

Cliente com cópia do Fabulously Optimized, 50 outros JARs, Minecraft 1.21.1, Loader 0.19.3 e Java 21. Servidor local com Loader 0.20.1 e Fabric API 0.116.19. O mundo de Sobrevivência usou geração normal e uma cópia do mesmo bosque de savana da 0.3.2. Um pacote de dados de teste reduziu o rendimento de duas tábuas de quatro gravetos para um. A alteração valeu apenas no laboratório.

1. O console forneceu os itens do teste de ferro. Com três lingotes na mochila, cliquei em Montar kit. A tela mostrou “Ferro • faltam 8”. Acrescentei uma picareta de ferro e mais quatro lingotes. A tela passou a “Ferro • falta 1” sem novo clique. Após mais um lingote o aviso sumiu. Com cinco troncos de bétula, um novo pedido completou as quatro peças que faltavam e uma bancada. A mochila ficou com uma única picareta, as demais ferramentas e duas tábuas.
2. Retirei todo o conteúdo da mochila e pedi o kit automático de madeira. Durante parte da coleta o console acelerou o servidor para 110 ticks por segundo. O jogador permaneceu no mesmo lugar. A comparação dos blocos salvos mostrou 17 troncos de acácia removidos em duas árvores naturais. Nove troncos renderam 36 tábuas. A bancada usou quatro, os nove gravetos custaram 18 e as cinco ferramentas usaram 11. Conferi a bancada, as cinco ferramentas, oito troncos e três tábuas na mochila.
3. O cliente e o servidor encerraram normalmente. Nenhum perfil ou mundo pessoal foi alterado.

## Limites

A verificação inicial garante espaço mínimo para bancada e ferramentas. Sobras de diferentes receitas ainda podem exigir mais espaços e impedir a fabricação. O Nilo conserva a madeira coletada. A busca para o kit continua limitada a uma viagem com meta de oito troncos e termina a árvore inteira. Receitas muito caras podem exigir mais madeira do jogador. O teste alterou o rendimento dos gravetos e manteve o desenho da receita. A coleta automática de minério e o uso de máquinas de outros mods continuam pendentes. O Controlify registrou o erro de mixin já visto na versão anterior. O teste usou mouse e teclado.

---

# Validação do Nilo 0.3.2

Em 23/12/2026 UTC, em Linux, com Java 21, Minecraft 1.21.1 e Fabric API 0.116.19. A cópia principal passou nos 20 testes JUnit, 56 GameTests do Minecraft e 9 testes do painel com editores simulados. O JAR de produção tem SHA-256 `43ad36249ccc79cd6ebc2ce49f0f946d094291be4e7669fea4312c2328448f44`.

## O que foi reproduzido

- Antes da correção, os cenários de entrada sem espaço, acácia inclinada e proteção de ponta deslocada falharam. A primeira implementação reconhecia a árvore de teste, mas ainda recusava o bosque natural. Acrescentamos um caso com bifurcação baixa e outro com colmeia.
- No evento de quebra após o primeiro depósito, o apito deixava um tronco na mochila e zero no saldo. Agora o teste de 65 troncos confirma um recebido, um uso do machado e a pausa. Cancelar apaga o pedido e preserva o item.
- Também passamos pelos cenários de desconexão durante a espera, fim das tentativas após 600 ticks, configuração com escape Unicode incompleto, colisões entre os códigos de botões e rejeição de índices inválidos.

## Jogo com o pacote de mods

O cliente usou uma cópia isolada do Fabulously Optimized com os outros 50 JARs e Loader 0.19.3. O servidor local com Loader 0.20.1 usou o mesmo JAR do Nilo. O Controlify registrou um erro de mixin sem impedir o teste por mouse e teclado. Controle e leitor de tela ficaram fora do teste.

1. Em Sobrevivência, no mundo normal de semente `370967819161315177`, o console posicionou o jogador na savana em (-1537.5, 85, 887.5), deu o apito, manteve o dia e suspendeu o surgimento de criaturas. Durante a coleta aceleramos o servidor até 110 ticks por segundo. As árvores eram da geração natural.
2. Do mesmo ponto e sem machado, `/nilo madeira 16` rendeu 17 troncos em duas acácias. O jogador permaneceu parado. A diferença dos blocos salvos conferiu com a mochila. O kit de madeira usou seis troncos e deixou onze, três tábuas, três gravetos, bancada e cinco ferramentas. O UUID foi preservado.
3. Em outro mundo normal, um jogador novo surgiu sobre um único bloco com `autoJoin=true`. O histórico do chat recebeu um aviso e o servidor confirmou que o jogador não tinha itens e o Nilo ainda não existia. Ao criar chão em frente, apareceu um único Nilo a dois blocos, sem apito. O UUID continuou igual na segunda consulta.

O teste cobre esse bosque e essa causa de falha de entrada. Não identifica o que ocorreu no mundo pessoal. Permanecem os limites de 16 blocos de busca e 32 de distância do jogador. Acácias misturadas, com mais de uma bifurcação, mais de nove níveis ou mais de doze troncos podem ser recusadas. A coleta de recursos para kits de outros materiais continua pendente.

Para repetir a suíte com o JDK 21 local, use `./nilo testar --no-daemon` e `./nilo compilar --no-daemon`. A opção evita reutilizar um processo Gradle iniciado com outro runtime.

---

# Validação do Nilo 0.3.0

Os testes foram feitos em 22 e 23/12/2026 UTC, no Linux com Minecraft Java 1.21.1, JDK 21, Fabric Loader 0.20.1 e Fabric API 0.116.19+1.21.1. O Java do cliente veio do runtime do SKlauncher. Foram usados mundos separados dos perfis pessoais.

## Verificações da versão

| Teste | Resultado |
| --- | --- |
| JUnit | 19 de 19 passaram. Oito de comportamento, seis de configuração e cinco de saldo. |
| Minecraft GameTest | 47 de 47 passaram. O gerador é normal com cenários de teste instalados na altura 220. |
| Painel da equipe | 9 de 9 passaram. O teste em clone temporário incluiu editores simulados, isolamento, revisão dos patches e execução da suíte do Minecraft. |
| Entrega | Foram conferidos os dois JARs, os ZIPs, as nove skins e as chaves de tradução. O JAR do Nilo nos testes finais e no pacote tem SHA-256 `67381fad8ae56d3950eecca64c14815837a6f245a257036bde0943cc2296b82f`. |

## Entrada, apito e mochila

- Em um servidor Fabric restrito ao computador local, `autoJoin=true` fez aparecer um único Nilo Ruby. A espera, a posição, o vínculo e três diamantes sobreviveram ao reinício. Depois de mandar seguir, o mesmo UUID voltou de uma região descarregada e do Nether.
- Um servidor com arquivo antigo contendo só `defaultSkin=ruby` não criou o Nilo no login. O arquivo ficou intacto. O apito chamou um companheiro Ruby e o servidor contou uma entidade.
- Na floresta próxima de (85, 65, 197), a meta de 16 rendeu 10 troncos de carvalho e 6 de bétula em três árvores. O kit de madeira consumiu seis troncos e deixou cinco ferramentas, uma bancada, três gravetos e três tábuas. Cancelar uma coleta de 32 manteve o estoque.
- Em Um jogador, no mundo novo de semente `-8101020025213131464`, o Nilo entrou em Sobrevivência sem cheats. Fez o kit a partir das mochilas vazias. Os dados salvos antes e depois de reabrir confirmaram o mesmo vínculo, UUID, aparência e itens.
- O comando `/nilo madeira 10 packs` trouxe 42 troncos no primeiro bosque desse mundo. Ao reabrir, a mochila indicava 42 de 640. O Nilo aguardou a ordem de continuar. A tela virtual caiu durante uma tentativa posterior. Reabri o mundo, conferi os mesmos 42 e cancelei pelo botão. O saldo desapareceu e permaneceram 36 troncos de carvalho, seis de bétula e o machado com desgaste 42. O chat recusou uma nova tentativa de continuar. O cliente salvou e fechou normalmente.
- Os atalhos de Pedidos abriram o chat e preencheram o texto. O envio depende de Enter. O jogador dos testes de produção não tinha privilégios de operador. O narrador de voz ficou fora dos testes porque a biblioteca de voz do ambiente estava indisponível.

## Dez pilhas

O GameTest com 16 carvalhos de quatro troncos por viagem recompõe as árvores entre as dez viagens. Verificou 640 troncos transferidos para o jogador, desgaste 640 do machado de diamante e encerramento do saldo. Outros cenários cobrem falta de espaço, excesso da última árvore, cancelamento, proteção de blocos, desconexão e recarga.

O teste seguinte usa árvores naturais em uma cópia do mundo de semente `370967819161315177` em Sobrevivência. O console deu o apito e o machado, manteve o dia, suspendeu o surgimento de criaturas, posicionou o jogador entre áreas e ajustou o relógio do servidor para até 170 ticks por segundo durante a coleta. As árvores vieram da geração do mundo. O cliente usou o apito, digitou os pedidos e retirou os troncos com Shift + clique. Os locais foram escolhidos pelo teste. O Nilo ainda depende do jogador para mudar de área, esvaziar a mochila e pedir a próxima viagem.

Em 11 viagens, o Nilo cortou 117 árvores e entregou 643 troncos, sendo 446 de carvalho, 160 de bétula e 37 de pinheiro. A última árvore inteira rendeu três troncos a mais que os 640 pedidos. A sétima viagem terminou em 406. Uma interrupção do ambiente encerrou a sessão de teste após salvar. O mesmo pedido continuou no servidor reiniciado. A comparação dos blocos antes e depois conferiu cada espécie com o inventário do jogador e o desgaste do machado. O Nilo manteve o mesmo UUID e um único vínculo. O saldo sumiu ao terminar. O jogo recusou outra tentativa de continuar.

| Viagem | Carvalho | Bétula | Pinheiro | Entrega | Acumulado |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 47 | 18 | 0 | 65 | 65 |
| 2 | 61 | 6 | 0 | 67 | 132 |
| 3 | 38 | 26 | 0 | 64 | 196 |
| 4 | 46 | 18 | 0 | 64 | 260 |
| 5 | 8 | 6 | 0 | 14 | 274 |
| 6 | 55 | 11 | 0 | 66 | 340 |
| 7 | 41 | 25 | 0 | 66 | 406 |
| 8 | 45 | 23 | 0 | 68 | 474 |
| 9 | 51 | 13 | 0 | 64 | 538 |
| 10 | 54 | 14 | 0 | 68 | 606 |
| 11 | 0 | 0 | 37 | 37 | 643 |

![Transferência final para o inventário](dez-pilhas.png)

# Validação do Nilo 0.2.1

A atualização de aparências foi verificada no Fabric 1.21.1 com Java 21 em 22/12/2026. Passaram 30 GameTests e 10 testes JUnit.

- As nove variantes são selecionadas pelo menu e salvas pelo identificador. O teste recarrega cada uma, verifica o acesso do dono e rejeita um índice inválido. A faixa de botões das skins é separada da de fabricação.
- A configuração cria um arquivo padrão, aceita os nove nomes e usa a aparência original se o identificador for desconhecido, preservando o arquivo do modpack.
- No servidor local de Sobrevivência com geração normal, o Nilo anterior manteve a aparência de explorador. O primeiro chamado de outro jogador criou um companheiro com Ruby, definida por `defaultSkin=ruby`. Os seis novos retratos foram selecionados no cliente com os JARs de produção.
- As imagens fornecidas foram mantidas sem alteração. O PNG da área de transferência é idêntico a Femme Soule. O mod inclui uma única cópia dessa variante.

# Validação do Nilo 0.2.0

Em 22/12/2026, o projeto foi testado em Linux com Minecraft Java 1.21.1, Java 21, Fabric Loader 0.20.1 e Fabric API 0.116.19+1.21.1.

## Resultado

| Verificação | Resultado |
| --- | --- |
| Lógica Java | 8 testes passaram |
| GameTests do Minecraft | 30 testes passaram com gerador normal |
| Jogo em Sobrevivência | 8 árvores naturais e 43 troncos conferidos nos dados do mundo ao longo das rodadas de desenvolvimento |
| Troca de aparência | Três variantes, seleção persistente e substituição de PNG por pacote de recursos |
| Fabricação | 25 combinações de ferramenta e material verificadas nos GameTests. Kits de madeira e ferro e uma picareta de diamante conferidos no cliente |

## Teste em floresta natural

O cliente e o servidor dedicado usaram os JARs de produção em um ambiente isolado na máquina local. O cliente foi iniciado pelo Gradle com o Java 21 do SKlauncher e uma tela virtual. Os perfis e mundos pessoais ficaram separados. O mundo de teste usou a semente `370967819161315177`, tipo `minecraft:normal`, gerador `minecraft:noise`, dificuldade normal e jogador de Sobrevivência sem privilégios de operador.

O console forneceu o apito, posicionou o jogador para observar as árvores e manteve a luz do dia. Os troncos vieram das árvores da floresta. Para testar as receitas avançadas, o console forneceu 11 lingotes de ferro e 3 diamantes ao jogador, que os transferiu para a mochila pelo menu.

![O Nilo cortando a bétula na floresta](corte.png)

| Rodada | Bases das árvores em X, Y, Z | O que aconteceu |
| --- | --- | --- |
| Primeiro kit de madeira | (81, 65, 192) e (85, 65, 197) | Dois carvalhos de 4 e 5 blocos. Seis troncos viraram um kit, restaram três troncos, três tábuas e três gravetos. |
| Coleta com machado de madeira | (83, 65, 186) e (90, 64, 189) | A pilha subiu de 3 para 14 troncos e o machado sofreu 11 pontos de desgaste. |
| Desconexão durante o desenvolvimento | (90, 65, 197) | Uma ordem voltou a rodar depois da reconexão e consumiu os 6 troncos da bétula. O problema foi corrigido e testado de novo. |
| Kit na versão corrigida | (93, 65, 182) | A bétula de 7 blocos rendeu as cinco ferramentas, uma bancada, um tronco, três tábuas e três gravetos. O inventário do dono ficou intacto. |
| Coleta com machado de ferro | (96, 65, 179) e (98, 64, 183) | Dez troncos de carvalho na mochila e dez pontos de desgaste no machado de ferro. |

As posições foram comparadas com a região salva antes dos cortes. A mochila, os componentes de desgaste, a ordem, a aparência e o identificador do companheiro também foram consultados no servidor.

- O pedido de um kit de ferro sem lingotes retornou um aviso e manteve os itens. Depois de receber os 11 lingotes, o Nilo fez as cinco ferramentas usando a bancada e a madeira que restavam. Os dois gravetos restantes e três diamantes viraram uma picareta de diamante.
- Ao sair do jogo com o corte em 53% após a correção e reconectar ao mesmo servidor, o Nilo continuou parado. Após 29 segundos de simulação com o jogador presente, a mochila seguia vazia e os troncos estavam intactos. Usar o apito em pé só o trouxe de volta.
- A pausa com o apito durante uma viagem preservou o machado e a mochila. Após reiniciar o servidor, o identificador, a ordem de esperar, a posição, a aparência e os itens nos mesmos espaços persistiram.
- Durante uma pausa de quase quatro horas com o menu aberto e sem nova ordem, o cliente e o servidor continuaram ativos. Os itens, a posição e a vida do Nilo e o total de troncos retirados não mudaram.
- A troca das três aparências funcionou pelo menu. Uma cópia de teste do pacote substituiu a imagem masculina pela original. A mudança apareceu no personagem e no retrato. Restaurar o PNG e recarregar com F3 + T trouxe de volta a jaqueta verde.

## Como repetir

Execute `./nilo testar` com JDK 21. Os testes Java estão em `src/test`. A integração em `src/gametest` usa o servidor de GameTest do Minecraft. Um mixin exclusivo de teste seleciona o gerador normal e posiciona as estruturas controladas na altura 220, acima do terreno. A suíte confere o tipo do gerador em execução. Nem as estruturas nem o mixin entram no JAR instalado.

| Área | Casos cobertos |
| --- | --- |
| Acompanhamento e apito | Seguir, pausar, retomar, voltar ao alcance de interação, rota bloqueada, desnível, parede, terreno perigoso e dois jogadores |
| Mochila e aparência | Dono, persistência, mundos sem a chave de skin, botões inválidos, ingredientes especiais, cura, morte, itens soltos e troca de pilhas |
| Fabricação | Receitas reais, 5 ferramentas × 5 materiais, madeira de duas espécies, kits completos, saldo, falha sem consumo parcial e falta de espaço |
| Coleta | Rota diagonal, desgaste, último uso do machado, pausa, desconexão, distância, recarga, mudança durante o corte, pilhas compatíveis, proteção do Fabric, regras do mundo, construções e colmeias |

Para uma rodada manual, execute `./nilo jogar`, crie um mundo **Normal** e siga a primeira viagem do README. Tente interromper a coleta antes de cair a árvore. A árvore atual deve permanecer e os troncos de árvores já terminadas devem continuar na mochila.

## Limites

A geração natural foi verificada em uma floresta com carvalhos e bétulas. As regras também reconhecem pinheiros e árvores da selva simples. A detecção é por formato e não identifica a intenção de quem plantou uma árvore. Não foram validados todos os biomas, modpacks de terceiros, servidores públicos, NeoForge ou outras versões do Minecraft. O cliente de laboratório não tinha a biblioteca de narração `libflite`. A leitura em voz alta não foi validada.
