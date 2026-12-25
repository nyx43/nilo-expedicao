# Nilo • passagem entre conversas e revisão da Fase 1

**Ponto de partida em 24/12/2026.** Esta nota registra a situação anterior ao commit e à repetição da expedição da bruxa. Para saber o que já aconteceu depois, confira Git, [CONTEXTO.md](../CONTEXTO.md) e o relatório mais recente do ensaio. Se o Neon já estiver conduzindo a rodada, deixe a execução com ele. Evite abrir outra instância, repetir o commit ou editar os mesmos arquivos.

## Para a próxima conversa

Responda em português brasileiro. Comece verificando a revisão, as mudanças locais e a tarefa que o jogador acabou de pedir. O próximo marco é **avaliar o Trabalhador em uma expedição natural com diagnóstico antes da Fase 2**. O jogador pediu um prompt para o Neon conduzir o commit local e o ensaio. A Fase 2 aguarda a avaliação dos resultados e autorização do jogador. A discussão sobre JavaScript é exploratória.

A raiz de integração contém `nilo-mod/` e `playerengine/`. Nesta máquina, fica em

`/home/joaovt/Documents/Codex/2026-12-24/retome-o-desenvolvimento-do-nilo-em/work/integracao`

1. Na raiz, confira `git status -sb`, `git log -3 --oneline`, `git diff --stat`, o índice e arquivos novos. Leia [AGENTS.md da raiz](../../AGENTS.md), [regras da integração](../AGENTS.md), [contexto](../CONTEXTO.md) e [roteiro de cinco fases](RUMO-A-1.0.md). A cópia Nilo-Mod da Área de Trabalho é anterior. Preserve as alterações locais.
2. Em `nilo-mod/`, consulte `./nilo equipe`, [painel](../equipe/README.md), [modelos](../equipe/MODELOS.md) e [resumo de cada rodada](../equipe/direcao.md). Neon High planeja e revisa, Helium High executa no Orchestrator, OpenCode pode revisar trabalhos independentes e Codex revisa os resultados. Confira disponibilidade real. Evite repetir delegações e executar Gradle ou Minecraft em concorrência. Perto de 10% da janela de cota mais apertada, salve o ponto de retomada e pause. Nunca estime um saldo desconhecido.
3. Só faça ensaio de gameplay em ambiente descartável, com cliente visível e câmera de espectador confirmada no Nilo antes da missão. O jogador acompanha e controla a velocidade. Preserve perfis, mundos e logs antigos. Ao terminar, registre revisão, ações, evidências, limites e próximo passo no contexto. Mantenha logs brutos, credenciais e dados de conta fora do Git.

## O que estamos construindo

Minecraft Java 1.21.1, Fabric, JDK 21, Fabric API, Architectury e fork próprio do PlayerEngine. O motor planeja e navega. A integração preserva o estado da missão. O servidor autoriza as ações e confirma o resultado. Ao mudar o fork, reconstrua seu JAR antes de validar o mod. A ordem de validação é regressão direcionada, `./nilo testar`, `./nilo compilar`, ambiente isolado de produção. Para o painel, use `python3 -B -m unittest equipe.test_painel equipe.test_edicao`.

O objetivo é ter um companheiro divertido, confiável, eficiente no trabalho e convincente em combate. Progresso útil, segurança e autonomia valem mais que velocidade. Os modos compartilham capacidades. Trabalhador recebe pedidos, Companheiro acompanha e protege, Sobrevivente começa como laboratório. A futura IA assíncrona interpreta objetivos e conversa. A execução local precisa funcionar sem esperar um modelo a cada ação.

A Fase 2 trata de ordens, reservas, mochila cheia, depósitos, entregas, pausa e retomada. A Fase 3 cuida de comida, luz, equipamento e preparação adaptativa, inclusive outras tarefas perto da fornalha. A Fase 4 aborda água, barcos, subida, combate e comparação de fuga, cobertura existente, construção e esquiva conforme tempo e efeitos. A Fase 5 integra os modos e amplia os testes de modpacks. Casa funcional, horta e curral são missões experimentais futuras. As decisões sobre permissões, vilas, excedentes e correções de pedidos estão no roteiro.

## Situação da prévia 0.5.0-alpha.1

Antes do commit, a base era `c74319e0771e60aba45c3558d49cbacf295a212f`, 23 commits locais à frente de origin/main. O Neon concluiu a implementação da Fase 1 e entregou alterações locais para revisão. O fork permaneceu limpo. Foram conferidos nos artefatos locais 112 JUnit sem falhas, 188 GameTests aprovados e os hashes dos quatro JARs de produção. O Neon relatou 10 testes Python aprovados. O JAR do Nilo validado tem SHA-256 `837a2d0f19f5b871909505f27f39a179da432001de864cd48bb38b6bc16a27e5`. Se o código mudar, revalide e registre os novos hashes.

O trabalho inclui MissionTrace, interrupções e retomadas, motivos de decisões do kit, diagnóstico do dono em espectador e pós-morte, correções de inventário, isolamento de arenas, mensagens de asserção curtas, empacotamento sem duplicatas e direção compartilhada no painel. A falha de iluminação da suíte envolvia arenas sobrepostas e itens deixados por outro teste. O problema observado pelo jogador na subida de uma mina continua em investigação.

## Ressalvas a preservar

| Evidência da Fase 1 | O que ainda precisa ser demonstrado |
| --- | --- |
| O teste de subida chega perto do topo com tochas ativadas. | Medir colocação, quebra, recolocação e atraso. Chegar ao topo ainda permite um ciclo de desperdício. |
| O servidor carregou um datapack com tocha exigindo estrela do Nether. O teste de receita ausente injeta uma tarefa nula. | Fazer o Nilo descobrir e tentar a receita alterada de verdade, conferir ingredientes, resultado e ausência de repetição infinita. Usar outro ensaio para isso. |
| O detector genérico aceita deslocamento de dois blocos ou mudança na soma dos itens. O teste do kit chama observeProgress com tempos simulados. | Exercitar 1.200 ticks reais, ida e volta sem avanço, trocas de itens com mesmo total e esperas legítimas. Medir o saldo do objetivo. |
| Fabulously Optimized conectou com 48 mods adicionais após retirar rrls. A falha apareceu com Controlify, rrls e entrada rápida. | Comparar pacote original com entrada manual, rápida e controle sem Nilo antes de atribuir a causa. Avaliar modpack de conteúdo e proteção territorial. |
| Duas amostras de seis testes por versão deram médias de 11,75 s e 10,65 s. O motor suspenso teve mediana de 0,009 ms. | Essas medidas não isolam o custo do diagnóstico nem provam ganho de velocidade. Investigar p95 ativo relatado de 18,8 a 33,5 ms, buscas de minério e insumos, tickets de WorkChunks na suspensão e sincronização do inventário ao salvar. |
| MissionTrace guarda até 96 eventos em 1.200 ticks. O resumo pós-morte em memória é temporário. | Exportar durante a expedição e antes de reiniciar ou vincular outro Nilo. Indicar trechos perdidos. Avaliar depois um histórico estratégico de marcos para missões longas. |

## Expedição de referência

Em mundo normal, semente `109467310836404550`, Nilo iniciou em `-22.5 67 -6.5` sem itens. A missão era encantar nove peças. Às 19h33min35s, aos 20.908 ticks ativos, apareciam 14 diamantes, picareta de diamante, 25 lápis-lazúlis, 116 pontos de XP, 11 de vida e 0/9 encantadas. Às 19h33min44s morreu por magia de uma bruxa em `-120.21 79 53.4`. Lentidão foi observada pelo jogador. O log antigo não permite reconstruir toda a sequência de poções ou provar a causa do atraso do peitoral.

O contador mede peças encantadas. Na receita original ainda faltavam 20 diamantes para o conjunto e a mesa após considerar a picareta e o estoque. Fabricar o peitoral já era possível em condições controladas. Os testes demonstram que combate ou alimentação podem interromper e depois devolver o controle à fabricação. Os 14 diamantes são um caso observado, nunca uma regra para começar a se equipar.

Referências locais relativas à raiz de integração:

- `../../outputs/ensaio.md`, `../../outputs/validacao.md` e `../../outputs/logs-ensaio/aleatorio-servidor.log`.
- `../ensaio/` contém scripts e mundo antigos a preservar. O script antigo deixa a seed aleatória vazia, usa identificador de dono fixo e reutiliza nomes de logs. Adapte cópias em outra pasta.
- `../../../caht-olhe-o-projeto-do-nilo/outputs/` contém `Nilo-evidencias-rodada.txt`, um rascunho histórico de direção e o prompt `Neon-commit-e-expedicao.txt`. O roteiro versionado prevalece sobre o rascunho.

## JavaScript, trilha opcional

Nesta máquina existe um Nilo JavaScript separado em `~/Área de trabalho/bot/`. O arquivo `src/session.js` cria uma conexão Mineflayer e carrega navegação e ferramentas. Há memória, planejador, ações e perfil 1.21.1. O mod Fabric usa NiloEntity, EngineTask, APIs do servidor e PlayerEngine. A versão JS pode reaproveitar especificações, cenários e regras de decisão. Um cliente externo precisaria de outra execução e confirmação das ações. O menu do plugin Paper é uma integração separada. Nenhuma migração ou nova conexão a servidor foi solicitada nesta etapa.
