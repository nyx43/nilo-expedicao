# Nilo para Fabric

**Minecraft Java 1.21.1 · Nilo 0.5.0-alpha.1 · Java 21**

O Nilo viaja com você, carrega uma mochila de 36 espaços e atende ao apito. Perto de uma floresta, ele já consegue sair de mãos vazias e voltar com uma bancada e cinco ferramentas.

![Nilo com a aparência original na floresta](docs/nilo.png)

## Comece a jogar

No Linux, abra o terminal na pasta do projeto e execute `./nilo jogar`. O cliente de teste usa o nome local `NiloTeste` e guarda os mundos em `run/cliente/saves`. Escolha **Um jogador**, crie um mundo de tipo **Normal** e comece em Sobrevivência. A primeira execução pode baixar o jogo e as dependências.

Para jogar pelo SKlauncher ou outro launcher, use um perfil de **Minecraft Java 1.21.1** com [Fabric Loader 0.19.3 ou superior](https://fabricmc.net/use/installer/) e Java 21. Extraia o ZIP de instalação e copie os quatro JARs de `mods/` para a pasta `mods` do perfil. Também pode usar os arquivos de `instalar/mods/` depois de executar `./nilo compilar`.

- Ao atualizar, substitua o JAR antigo do Nilo. Mantenha só uma cópia da [Fabric API 0.116.19+1.21.1](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.116.19+1.21.1/), já incluída no ZIP.
- Em multijogador, instale os quatro JARs nos clientes e no servidor Fabric. O Nilo é uma entidade do jogo e dispensa uma conta própria e o processo do bot JavaScript.
- Faça uma cópia de segurança antes de instalar ou remover mods em um mundo que queira preservar. Mundos de versões posteriores do Minecraft não devem ser abertos na 1.21.1.

## Primeiros passos

**Controle pelo chat.** Digite `/nilo` ou `/nilo ajuda`. Azul abre uma consulta, amarelo prepara o comando para editar e enviar. Experimente `/nilo agora`, `/nilo menu companheiro` e `/nilo monitor ligar`. Veja o [guia de comandos](docs/COMANDOS-DE-TESTE.md) e as [condições de teste](docs/TESTES-COM-JOAO.md).

1. Faça uma cópia do mundo. Instale a mesma versão no servidor e nos clientes. No modpack, confira Nilo, PlayerEngine do pacote, Fabric API e Architectury. Aproveite as dependências compatíveis já instaladas. Mantenha uma única versão de cada mod.
2. Ao gerar `config/nilo.properties`, a 0.5.0-alpha.1 ativa a entrada automática. Um arquivo antigo mantém a escolha salva e a ausência da chave nesse arquivo vale como desligado. Para ativar, use `autoJoin=true` antes de reabrir o mundo. Se faltar chão seguro, vá até uma clareira. O aviso vem pelo chat privado e o jogo tenta de novo por até 30 segundos.
3. O apito leva uma pena, um graveto e um lingote de cobre em qualquer posição da grade. Use-o para chamar o primeiro Nilo, recuperar um Nilo descarregado ou abrir o painel se ele estiver presente. Com o apito no ar, agachar alterna entre seguir e esperar.
4. Abra o painel pelo botão no inventário, com o apito, com um clique direito no Nilo ou com `/nilo painel`. O dono pode consultar e interromper o trabalho à distância na mesma dimensão com a entidade carregada. Para mover itens, fique a até oito blocos dele. **Chamar** traz o companheiro para perto e pausa um pedido de madeira.
5. Em **Pedidos**, clique no botão **Madeira >** para trocar de recurso, pedir o conjunto completo, procurar uma floresta escura ou um sino e abrir as obras. Para madeira, digite `137` ou `2p+9` e pressione Enter. O total inclui os troncos comuns na mochila. Se tiver 12 e pedir 30, faltam 18. O progresso fica no painel. A última árvore pode render a mais. Em **Configurações**, escolha a aparência e o destino da madeira.

![Painel de pedidos com mochila de 36 espaços](docs/painel-040.png)

## IA opcional

O Nilo continua funcionando sem IA. Com a [ponte experimental](ia/README.md), use `/nilo ia inicio`, `viagem`, `pausa`, `perigo` ou `aventura` para pedir uma decisão. `/nilo ia cancelar` interrompe a consulta. O servidor autoriza o jogador e revalida cada resposta. A ponte usa a CLI Antigravity em Linux x86_64 e consome cota. O modelo padrão é Helium Low e pode ser alterado nos dois lados.

## Pedidos e entregas

Em uma exploração por coordenadas, a meta do painel é a distância horizontal da partida ao destino do pedido, arredondada ao bloco mais próximo. O progresso desconta a distância restante. Desvios podem reduzir o número. A busca por bioma usa o raio configurado. Durante a volta, o painel mostra “Voltando para você” até três blocos de distância. Você pode enviar outro pedido manual mesmo antes do reencontro.

Use `/nilo` para ver sugestões clicáveis. A fila aceita até oito próximos pedidos de madeira além do atual. Ao cancelar, o Nilo guarda os itens e espera. Use **Continuar** ou `/nilo continuar` para retomar a fila. Só ordens de madeira têm saldo persistente. Um corte ativo em mundo solo com entrada automática pode recomeçar com o dono. A espera escolhida pelo jogador continua valendo.

| Comando | Efeito |
| --- | --- |
| `/nilo status` | Mostra atividade, localização e saldo quando disponíveis. Se o Nilo estiver descarregado, informa a última posição registrada. |
| `/nilo madeira 10 packs` | Pede até 640 troncos. Aceita de 1 a 640, pilhas inteiras e combinações. |
| `/nilo pausar` e `/nilo continuar` | Pausam ou retomam a madeira. |
| `/nilo cancelar` | Interrompe o pedido ativo, descarta seu saldo ou cancela uma prévia de obra. |
| `/nilo fila 1 editar 2p+9` | Edita a primeira vaga. Também aceita `subir`, `descer`, `pausar` ou `remover` após a posição. |
| `/nilo base` | Mostra os depósitos marcados. Use `/nilo base esquecer` perto dos depósitos para liberar os vínculos. |
| `/nilo entrega base` | Usa o depósito. Outras opções são `jogador` e `mochila`. |

Agache e use o apito sobre um baú ou barril próprio para marcar ou remover o bloco. Marque até quatro na mesma dimensão, um lado por vez em baús duplos. O último marcado vira o principal. O Nilo leva a madeira até o destino, descarrega e tenta outra viagem quando necessário. Com entrega pessoal, mantém o excedente. No depósito, também guarda o excedente. Sem depósito marcado, o destino base guarda na mochila. A autorização de depósito não permite retirar insumos para fabricar itens.

A coleta começa perto e avança por setores. Inclui acácias naturais com tronco inclinado. Árvores desconhecidas, trechos suspeitos de construção, ninhos e locais sem rota podem impedir o corte. Ainda não há seleção de um perímetro para derrubada.

## Fabricação e mineração

Em **Criar**, escolha itens individuais ou o conjunto com os materiais da mochila. Para obter insumos, use **Buscar e fabricar** em pedra, ferro ou diamante. O kit automático de madeira pode buscar troncos. Ouro só aceita fabricação com os materiais disponíveis. Para incluir a armadura, use **Kit ferro + armadura** no seletor de tarefas ou o comando abaixo.

| Comando | Resultado |
| --- | --- |
| `/nilo kit ferro completo` | Capacete, peitoral, calças, botas, espada, enxada, picareta, machado e pá. Aproveita as peças presentes. |
| `/nilo kit ferro basico` | Picareta, machado e pá. |
| `/nilo kit ferro` | Cinco ferramentas. Os conjuntos normal e básico também aceitam `madeira`, `pedra` ou `diamante`. |
| `/nilo armadura ferro` | Só as quatro peças da armadura. |
| `/nilo minerar ferro 12` | Reunir 12 unidades de ferro bruto. Aceita também `pedra`, `carvao`, `ouro` e `diamante`. |

Para testar sem itens, deixe árvores e blocos acessíveis perto da partida. A mineração verifica minério exposto até 16 blocos em X e Z e seis em altura, a partir da posição inicial do Nilo, conforme ferramenta, alcance e permissão. Não escava túneis. Com receitas comuns, o conjunto de ferro completo requer 35 lingotes. O Nilo pode preparar picaretas de madeira e pedra, bancada e fornalha. A fornalha trabalha na mochila com carvão mineral ou vegetal. O minério de `/nilo minerar` fica na mochila.

Antes de pedir `/nilo kit` ou `/nilo armadura ferro`, escolha `/nilo entrega jogador`, `base` ou `mochila`. Isso vale também para **Buscar e fabricar** e **Kit ferro + armadura**. O Nilo leva uma peça de cada tipo solicitado, aproveitando as que já tem. A bancada, a fornalha e as sobras ficam na mochila. A fabricação direta em **Criar** continua na mochila.

O conjunto precisa caber inteiro nas vagas comuns do jogador ou em um único depósito autorizado. Se o principal estiver cheio, o Nilo tenta os demais. Sem espaço, as peças permanecem na mochila. Libere espaço e repita o pedido para aproveitar o kit pronto.

## Exploração e defesa

- `/nilo explorar -150 230` define X e Z absolutos. `/nilo bioma minecraft:dark_forest` procura uma floresta escura por amostragem e verifica no destino. O status guarda a última descoberta. A busca pode falhar em desníveis, cavernas, água e trechos descarregados. Se ele travar, use o apito e **Chamar**.
- `/nilo defesa ligar` e `/nilo defesa desligar` controlam a defesa próxima. Em modo seguir e sem outra tarefa, ele enfrenta monstros que miram o dono ou o próprio Nilo. Evita lutar perto de creepers, ignora o Warden e o Wither e deixa de atacar se houver mais de três ameaças válidas ou menos de seis pontos de vida. A defesa inicial é corpo a corpo, sem equipar a armadura produzida.
- `/nilo aldeia` indica o sino mais próximo em área carregada até 96 blocos, respeitando o raio configurado. Um sino sozinho não garante aldeões ou uma vila.

## Obras e horta

Coloque os materiais na mochila, fique em terreno plano e olhe na direção desejada. A prévia mostra partículas e o centro a cinco blocos à frente. Confira os blocos e use `/nilo obra confirmar` em até um minuto de jogo, a até 12 blocos do centro. `/nilo cancelar` descarta a prévia ou interrompe o trabalho. Os blocos já colocados ficam no mundo.

| Prévia | Materiais e local |
| --- | --- |
| `/nilo obra caminho` | Sete lajes de carvalho em linha. |
| `/nilo obra luzes` | Oito cercas de carvalho e quatro tochas para os cantos de um quadrado de 5×5. |
| `/nilo obra horta` | 24 sementes de trigo, terreno arado de 5×5 com água no lugar do bloco central do solo. |

Use `/nilo colher` perto da última horta concluída para colher o trigo maduro e reservar uma semente por replantio. Cada ordem realiza uma passagem. Ainda não há fazendas industriais, construção automática de aldeias ou rotina de colheita contínua. Teste permissões em cópia do mundo antes de usar com mods de proteção de terreno.

## Configuração do servidor ou mundo solo

Edite `config/nilo.properties` e reinicie o servidor ou reabra o mundo. Novos arquivos recebem estes valores.

```properties
defaultSkin=nilo
autoJoin=true
woodRadius=1000
loadWorkChunks=true
autoDeposit=true
```

O raio de madeira e exploração aceita 16 a 1.000 blocos e limita a busca. Para evitar geração de terreno longe do jogador, use `loadWorkChunks=false`. Um único carregamento temporário acompanha cada companheiro trabalhando quando a opção está ativa. Use `autoDeposit=false` para desligar o depósito automático.

## Aparência

A aba **Configurações** oferece nove retratos. Passe o cursor para ver o nome e clique para trocar. O contorno dourado indica a seleção salva no mundo.

As seis novas imagens foram enviadas pelo jogador para uso pessoal. Consulte os autores antes de publicar um modpack com essas imagens. Os [créditos](src/main/resources/NILO-CREDITS.txt) identificam os arquivos de origem.

### Configuração de modpacks

Ao iniciar o servidor ou abrir um mundo local, o Nilo cria `config/nilo.properties`. Altere a linha `defaultSkin=nilo`, por exemplo para `defaultSkin=ruby`, e reinicie o servidor ou reabra o mundo. Isso define a aparência de novos companheiros. Uma escolha salva continua valendo. Nomes inválidos usam o visual original.

Os identificadores aceitos são `nilo`, `explorer`, `explorer_slim`, `yuta`, `doubt`, `spider`, `ruby`, `in_the_end` e `femme_soule`. O pacote opcional permite trocar texturas e traduzir os nomes exibidos sem recompilar. Use a mesma versão do Nilo no servidor e nos clientes.

### Exploradores da versão 0.2.0

| Masculina · braços clássicos | Feminina · braços finos |
| --- | --- |
| ![Explorador de jaqueta verde](docs/masculina.png) | ![Exploradora de roupa turquesa](docs/feminina.png) |
| [Green Jacket Explorer](https://www.minecraftlibrary.com/en/skins/yesil-ceketli-kasif) | [Turquoise Explorer Girl](https://www.minecraftlibrary.com/en/skins/turkuaz-kasif-kiz-2) |

As duas skins são do Minecraft Library e foram disponibilizadas sob [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). Os arquivos originais ficam no mod, junto da aparência clássica do Nilo. Veja os [créditos e hashes](src/main/resources/NILO-CREDITS.txt). A textura original continua sendo o padrão para mundos anteriores.

Para usar seu próprio PNG de 64 × 64 pixels, extraia o pacote opcional `Nilo-Skins-1.21.1-0.5.0-alpha.1.zip` em `resourcepacks/Nilo-Skins/`. Siga o [guia de personalização](skins/COMO-USAR.txt). O servidor sincroniza a variante escolhida. As imagens de um pacote de recursos só aparecem nos clientes que o ativarem.

## Vida e vínculo

Cada jogador tem um Nilo e só o dono pode abrir a mochila. Em modo de acompanhamento, o Nilo começa a andar quando você passa de quatro blocos de distância. Após o trabalho, tenta voltar a cerca de dois blocos. Se ficar preso sem avançar, avisa e espera pelo apito.

O apito procura solo seguro e tenta trazer o mesmo companheiro inclusive de regiões descarregadas ou de outra dimensão. Se não o encontrar, informa a última posição conhecida e evita criar uma segunda cópia.

Quando faltam ao menos quatro pontos de vida, o Nilo pode comer um pão comum da mochila e recuperar quatro pontos. O intervalo mínimo é de dez segundos de jogo. Se morrer, deixa os itens no chão, onde podem desaparecer ou ser destruídos. O próximo chamado cria um novo companheiro com a mochila vazia.

## Diagnóstico de expedições

Use `/nilo motor diagnostico` para consultar seu Nilo. O chat mostra até quatro eventos e a duração das atualizações do motor. O histórico completo disponível vai para o log do servidor, com intervalo de cinco segundos de jogo entre exportações manuais. O registro guarda até 96 eventos dos últimos 1.200 ticks. Em morte durante a missão ou pausa por comida, o log recebe os eventos recentes. O kit também registra uma amostra quando passam 1.200 ticks ativos sem mudança nos diamantes, custo ou peças encantadas.

O campo `últimaDecisãoKit` descreve a última intenção do kit. Compare com a cadeia vencedora e a ação realmente executada. O tempo medido inclui a chamada de atualização do motor na thread do servidor. Para medir o custo adicional do diagnóstico, compare execuções equivalentes com e sem a instrumentação.

## Desenvolvimento

Para retomar com uma equipe nova, consulte [o estado do projeto](CONTEXTO.md) e [o guia de colaboração](equipe/README.md). O comando `./nilo equipe` mostra as rodadas sem acionar os editores.

Use um JDK 21. O script procura em `JAVA_HOME`, no PATH, nos JDKs do sistema e no runtime Java 21 do SKlauncher. O Gradle Wrapper acompanha o projeto.

| Linux | Tarefa do Gradle | Resultado |
| --- | --- | --- |
| `./nilo testar` | `-PgameTests test runGameTest` | Testes de lógica e de integração no Minecraft |
| `./nilo compilar` | `build` | JARs em `instalar/mods/` e pacotes em `build/distributions/` |
| `./nilo jogar` | `jogar` | Cliente isolado com os JARs de produção |

A lógica de acompanhamento em `core/` usa Java puro. Entidade, coleta, fabricação e mochila em `world/` usam classes do Minecraft. A integração com o carregador fica em `fabric/`. A tela, os modelos e as texturas ficam em `src/client/`. Os testes entram em um mod separado, ausente do pacote de instalação.

Esta etapa cobre Fabric 1.21.1. A mineração, a construção e o combate são iniciais. Campanha, personalidade e NeoForge ficam para depois. Consulte [os testes e limites desta versão](docs/TESTES.md).
