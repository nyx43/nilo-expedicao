# Rodada 12 — Viagem de mil blocos e entrega de kits

O Codex desenvolveu e validou a rodada na cópia principal. O Antigravity Orchestrator Neon avaliou o fechamento. A [conferência das ressalvas](../12b/resultado.md) confirmou os quatro testes de navegação e a viagem sem apito nem teleporte. A base era `2df2ec8` em `main`. Não houve patch externo.

## Reprodução e correção

A primeira execução de `./nilo testar` encontrou uma falha ao iniciar a JVM do GameTest. Sem encerrar o daemon anterior, o comando `./nilo testar --no-daemon --rerun-tasks --offline --console=plain` passou em 91 JUnit e 80 GameTests na base, com saída normal do Gradle.

Em cópia descartável da savana, o pedido `/nilo explorar -1551 1888` parava perto de (-1544, 68, 1768), com Z máximo de 1769,58 e `NO_PATH`. O Nilo até retornava, mas sem descobrir o lugar. Por isso os testes exigem a descoberta antes do reencontro. A navegação original falhou nas passagens do paredão e da margem e desistiu corretamente diante de uma parede fechada.

- Em `08f7349`, `Travel` consulta saídas laterais em uma busca limitada quando o caminho direto é parcial ou há imobilidade. A tolerância de três blocos vale para trechos intermediários. A chegada continua com o critério de `Expedition`. O Nilo segue a rota de nado até uma margem com espaço para caminhar. O impulso para subir o degrau depende de colisão na água perto da saída escolhida. O piso usa a mesma verificação de segurança de `CompanionArrival`.
- A primeira correção de terra alcançou a floresta, mas a volta travou em Z 1870. Depois da mudança na água, uma viagem a 76 ticks/s passou e outra a 20 ticks/s voltou a falhar. O mundo salvo confirmou `BLOCKED` perto de (-1555, 62, 1874). A saída da água consumia quase todo o tempo para recuperar o progresso.
- Em `0290329`, o primeiro passo em terra volta a mirar o destino e reinicia a contagem de progresso. Continua o limite de dois desvios antes de ganhar terreno. Uma entre dez variações do início do nado falhou antes, todas passaram depois. Outras doze variações de terreno foram ensaiadas com mais espaço entre os cenários para evitar interferência. A rota com 18 blocos de nado lateral e uma crista falhou antes e passou depois. Ela compõe a suíte com o paredão aberto, o fechado e a margem curta.

## Mundo normal

Minecraft Java 1.21.1, JDK 21, Fabric API 0.116.19. Cliente de produção via `./nilo jogar` com Loader 0.19.3 e servidor local com Loader 0.20.1. Cópias descartáveis em Sobrevivência com gerador normal, semente `370967819161315177`, dia fixo, sem geração de criaturas e sem modpack. Configuração de teste com `autoJoin=true`, `woodRadius=1000` e `loadWorkChunks=true`.

O jogador permaneceu na savana perto de (-1551, 86, 887). O Nilo partiu do bloco (-1551, 86, 888), a exatamente 1.000 blocos do alvo em X e Z. A rota natural foi percorrida sem editar o terreno, usar apito, teletransportar ou mover o jogador por comandos.

As duas viagens com o JAR final registraram `minecraft:forest` em (-1551, 62, 1886), dentro da tolerância de 2,5 blocos. O mesmo Nilo reencontrou o jogador com `FOUND`, `FOLLOW` e vida 20/20. Cliente e servidor encerraram com código 0 nas duas execuções.

| Velocidade | Distância final ao dono | Deslocamento líquido do jogador |
| --- | ---: | ---: |
| 20 ticks/s | 1,59 bloco | 0,14 bloco |
| 76 ticks/s | 0,87 bloco | 0,51 bloco |

Uma execução adicional a 76 ticks/s foi interrompida com código 143 após a descoberta. Ela foi excluída da contagem de viagens concluídas.

## Mineração e entrega

A busca considera blocos expostos até 16 em X e Z e seis em Y a partir da posição inicial. O destino definido para madeira também se aplica às ordens de kit e armadura. A entrega exige um conjunto inteiro e espaço num único destino. O inventário pessoal usa as 36 vagas comuns. A permissão do depósito é verificada na chegada. Fabricação direta e minério bruto continuam na mochila.

Os quatro primeiros testes de recursos falharam antes da mudança. Os seis cenários acrescentados verificam o limite de busca, a chegada ao dono, o inventário com espaço insuficiente, nove peças em um único depósito, retirada de uma peça durante a entrega e troca de barril. A entrega de madeira continua aceitando parcelas.

Em outra savana descartável, o laboratório preparou uma pista, dois minérios de diamante e uma mochila com picareta de ferro, sete lingotes e três troncos. Com `/nilo entrega jogador` e `/nilo minerar diamante 2`, o bloco a 16 foi minerado e o de 17 ficou intacto. O pedido terminou com uma unidade e `NO_ORE`. Em seguida, `/nilo kit ferro basico` entregou picareta, machado e pá ao dono. A bancada e o diamante permaneceram na mochila. O cenário verifica a entrega com insumos controlados. A fabricação das nove peças a partir da mochila vazia tem cobertura própria em GameTest.

## Fechamento

- Duas execuções finais na cópia principal passaram em 91 JUnit e 90 GameTests, sem falhas e com o Gradle encerrado normalmente. `./nilo compilar --offline --no-daemon --console=plain` passou.
- SHA-256 do JAR 0.4.0 usado no cliente e no servidor e conferido em `instalar/mods` — `880f02fdb53ee91b4ec03aab2764f6e04dd5ac10a575458226ef18b028ea3fde`.
- Próxima rodada livre, 13. Uma validação útil é pedir o kit completo de ferro em outra região natural com mochila vazia e entrega na base, sem preparar os minérios. A navegação permanece limitada a trechos e pode desistir em relevo sem caminho acessível.
