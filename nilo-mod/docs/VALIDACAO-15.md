# Nilo 0.4.0 · Validação de 23/12/2026

Minecraft Java 1.21.1, Fabric e JDK 21. As sessões desta rodada usaram `./nilo jogar`, perfil NiloTeste descartável, cliente de produção e servidor local no loopback. Mundos novos com gerador normal, Sobrevivência e taxa configurada de 20 ticks/s. O console serviu para preparar os cenários e medir resultados. Os comandos do jogador foram digitados no cliente. Os testes não instalaram arquivos em launchers pessoais.

## Painel e jogabilidade

| Caso observado no cliente | Como reproduzir e o que aconteceu |
| --- | --- |
| Exploração por coordenadas | Semente 370967819161315177, início do Nilo em (-1551, 86, 889). Com raio 1000, use /nilo explorar -1551 1009 e /nilo painel. O progresso mostrou 20 / 120. O registro de descoberta indicou minecraft:river em (-1551, 62, 1007). |
| Reencontro | Deixe o jogador parado. Sem apito nem teleporte, o mesmo UUID voltou a 1,45 bloco, com deslocamento do dono de 0,11 bloco. O painel exibiu Voltando para você, depois Seguindo e Perto. |
| Novo pedido durante a volta | No segundo mundo, /nilo explorar -1551 946, depois /nilo status na volta. Ainda a mais de 50 blocos, /nilo explorar -1551 920 iniciou outra rota, então de 16 blocos, e registrou nova descoberta em (-1551, 80, 922). |
| Alcance | Em pista preparada após o reencontro, posição inicial (-1551, 86, 888), picareta de ferro e dois minérios expostos em (-1535, 86, 888) e (-1534, 86, 890). /nilo minerar diamante 2 anunciou 16 na horizontal e 6 na vertical. O console confirmou ar em X+16 e minério em X+17. A mochila recebeu um diamante e a picareta teve um uso. |
| Kit indivisível | Em outro mundo da mesma semente, autorize com o apito dois barris em (-1547, 87, 887) e (-1554, 87, 887) com 25 e 26 pilhas de pedra respectivamente. Com sete lingotes de ferro e cinco troncos de carvalho na mochila, /nilo entrega base e /nilo kit ferro basico. O painel mostrou Depósito cheio e as três ferramentas. As listas completas dos barris ficaram idênticas. Ao liberar duas vagas no principal e repetir o pedido, as três foram para ele, preservando o reserva. |

Nos dois laboratórios acima o relógio permaneceu de dia e a geração de criaturas foi desligada. A descoberta e a mineração usaram o JAR 5c0d52aa. Os barris, o novo pedido remoto e a primeira experiência de IA usaram f3890480. O JAR 5202a9c9 acrescentou verificações e a revisão do transporte de IA.

## IA no cliente

Na primeira consulta, a CLI reuniu mais de uma resposta JSON ao validar o esquema. Para reproduzir de forma determinística, forneça duas linhas iguais ao campo response na prova de ia/test_ponte.py. A versão anterior recusava a decisão inteira. A atual exige concordância de cada linha com o objeto estruturado. Se houver divergência, a ação é recusada.

Com a ponte, /nilo ia pausa produziu ESPERAR em 9,0 s, viagem produziu SEGUIR em 9,4 s e inicio produziu KIT_MADEIRA em 9,7 s. O inventário do jogador recebeu picareta, machado e pá. O total informado pela CLI foi 30591, 4837 e 4840 tokens, respectivamente. Esses dados incluem contexto da CLI e podem incluir cache. Não medem custo por agente. Sem a ponte, o cliente informou indisponibilidade e não mudou a ordem.

Para testar concorrência, peça pausa e imediatamente /nilo defesa desligar. A ponte respondeu ESPERAR após 12 s. O Nilo continuou seguindo e a defesa ficou desligada. O cancelamento foi repetido com o protocolo final e a ponte detectou a desconexão. No mundo do portal, iniciar manualmente um kit durante a decisão da IA invalidou a resposta de kit pendente. Houve apenas uma entrega dessa ordem.

## Ensaios controlados no End, inválidos como partida autônoma

Na [semente divulgada para Java 1.21](https://www.reddit.com/r/minecraftseeds/comments/1kd5cxs), confirmei a geração dos nove blocos de portal em uma cópia de reconhecimento. A semente é 2040984539113960933. Em outro mundo novo com a mesma semente, ajustei apenas o ponto de início para (1370, 129, 1419) e a dispersão de nascimento para zero. O portal ativo fica logo abaixo, em Y -2. O reconhecimento prévio e a partida sobre a fortaleza dispensaram procurar olhos e atravessar o Nether. Esta tentativa usou o JAR 5202a9c9.

Com o inventário e a mochila vazios, use /nilo entrega jogador e /nilo ia inicio. O Helium Low escolheu KIT_MADEIRA em 9,3 s. O Nilo coletou carvalho, fez a bancada e entregou as ferramentas. Outros dois pedidos manuais de kit básico forneceram picaretas para o poço. Uma segunda decisão KIT_MADEIRA, em 8,2 s, foi descartada porque a ordem manual já havia começado. O cancelamento da consulta perigo interrompeu o processo da ponte. Depois de desligar a defesa, perigo retornou DEFESA em 10,1 s e a ativou. A CLI informou 30368, 30505 e 4352 tokens nas três respostas concluídas.

- Sem itens fornecidos, abri o poço no bloco inicial com as ferramentas do Nilo. O companheiro não desceu pela passagem vertical de um bloco e ficou em espera na superfície. O aviso de falta de caminho é esperado. No fim do poço, reativei Seguir no painel antes de quebrar o teto da sala.
- A travessia registrou o progresso É o fim? na plataforma (100, 49, 0). /nilo status ainda indicava o mundo normal. Reconectar o mesmo jogador com autoJoin trouxe o Nilo para (98, 49, 0) com os materiais restantes. A troca de dimensão sozinha não fez isso. A restrição de reencontro sem chamada foi testada na exploração por coordenadas, separadamente.
- Abri o teto, subi com pedregulho, construí uma ponte até a ilha e usei Chamar no painel para trazer o companheiro da plataforma inferior. O Nilo me acompanhou até (31, 64, 6), com 20 de vida. Eu estava perto de (29, 64, 5) e morri por magia do Dragão em (28, 64, 6). A última leitura do chefe foi 200/200. Sem vitória ou dano confirmado nessa partida. A defesa do Nilo não seleciona o Dragão como alvo.

### Erro encontrado durante a travessia

Ao reconectar com o Nilo seguindo em outra dimensão ou usar Chamar com chão livre à frente, o chat exibia apenas “Voltar”. CompanionArrival usava a mesma chave de tradução do botão de navegação. A nova chave nilo.reunited anuncia “Voltei! Estou aqui na sua frente.” e preserva o botão. O JAR 4f11481a exibiu a frase corrigida após Chamar em mundo novo, depois do reencontro natural e da mineração.

### Repetição no pacote final

O JAR 4f11481a repetiu a ida de 120 blocos e o reencontro sem intervenção a 1,54 bloco do dono, com o mesmo UUID, além da mineração nos limites 16 e 17. Os dois barris também foram testados novamente. O Nilo aproveitou a picareta já usada, completou o kit e preservou o diamante após a entrega. O teste confirmou as listas intactas durante a recusa e a entrega completa no segundo pedido.

### Correção sobre as tentativas anteriores

**Nenhuma das duas partidas acima ou abaixo vale como uma tentativa autônoma sem cheats.** Na primeira, o coordenador fixou o nascimento e controlou o jogador. O Helium decidiu algumas ações do companheiro. Os resultados continuam úteis para reproduzir a falha da mensagem de reencontro.

Na segunda partida, em novo mundo (4f11481a), o coordenador usou a console para fornecer recursos, inclusive 64 maçãs douradas encantadas, equipamento e materiais, e para abrir uma passagem. O Nilo produziu e entregou nove peças de ferro com recursos fornecidos. O jogador morreu por queda e por lava na preparação, chegou ao End, chamou o Nilo e fez disparos. A sessão foi encerrada. Não houve vitória. As maçãs não foram obtidas pelo Helium. Este ensaio foi invalidado, e nenhuma concessão faz parte do modo autônomo.

## O que foi verificado só pela suíte

A diagonal de 15 blocos com raio de 16, o progresso mínimo zero, o raio de busca de bioma e a rejeição de decisões inválidas ou vencidas foram cobertos por testes automatizados. Os casos com sockets simulados exercitam os limites e a rejeição de mensagens truncadas, conflitantes ou com invocação de ferramenta. Os limites verticais de +6 e +7 não foram medidos fisicamente no cliente. A mensagem observada de 6 usa a própria constante da busca.
