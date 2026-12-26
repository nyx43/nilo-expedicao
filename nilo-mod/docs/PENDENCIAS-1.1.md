# Nilo · Pendências conhecidas e guia de execução

> **Chat e planejamento em 25/12** · Seção 16. Consultar o [guia de controle](COMANDOS-DE-TESTE.md) e [projetos futuros](PROJETOS-E-ARQUITETURA.md).

> [Testes com João](TESTES-COM-JOAO.md) vale também para as seções 10 e 14. Confirmar somente o espectador deixa a preparação incompleta.

> **Estado em 25/12 após `ae8ecc3`**. A tabela e a seção 15 registram a revisão integrada. As seções anteriores preservam o diagnóstico de cada época. O protótipo da seção 13 já foi integrado. Não reaplicar o patch.

> **Atualização da auditoria isolada de 25/12 — seção 12.** Três rodadas, 7.200 ticks de uma entidade com motor ativo. A publicação parcial do scanner ultrapassou o limite regional de 40 posições por tipo e gerou cópias repetidas. Para quem trabalha na 1.1C, consultar AU2 antes de alterar a escolha de picaretas. Evidências medidas e propostas de teste no fim do arquivo. O levantamento original e a ordem de execução da 1.1C foram preservados.

**Referência de 25/12/2026** — Minecraft Java 1.21.1, Fabric, JDK 21. Base local em `main`: `1.1B` em `5864c80` e **`1.1B.1` revisada e consolidada localmente em `6eb658b`** (sem push; versão `0.5.0-alpha.1` e política `A3` preservadas). Atualize o estado de cada item conforme o Git e a execução real. Os caminhos do projeto partem da raiz da integração.

**Estado em `e716c2e`** — B2, C1 e C5 passaram na suíte local. No ensaio em arena com IA livre, o esqueleto ainda perseguia o Nilo ao fim de 240 ticks. Falta observar em terreno natural (§14). Seguir com C2, C6, C3 e C4. A seção 13 registra medições independentes de isolamento de missões e de descarregamento de regiões.

> **Sequência oficial e papéis:** `1.1B.1 (6eb658b) → 1.1C → 1.1D → 1.1E → 1.1E.2 → 1.1F → 1.2` (antes da Fase 2; preserva as 5 fases oficiais, versão `0.5.0-alpha.1` e política `A3`). Papéis: **Neon** (líder técnico/planejador), **Helium** (executor), **OpenCode** (revisor independente), **Codex/Astra** (auditor). Segurança de concorrência do `BlockScanner` (`E1`) obrigatória antes de expedições longas; medições `1.1E` com controle `0` Nilo (`0, 1, 3, 5, 10`); isolamento de missões (`E4`) e extrações graduais (`1.1E.2`). Recuperação de itens fica exclusivamente na `1.2`.

## 0. Como usar este registro

Os identificadores abaixo servem para o planejamento, testes e ponto de retomada. Uma ocorrência antiga não prova que o problema existe hoje. Uma hipótese não deve virar uma mudança de comportamento sem teste. Em caso de divergência, preserve o episódio histórico e registre à parte o que foi observado na revisão atual.

| ID | Problema ou pergunta | Evidência atual | Quando agir | Onde ler |
|---|---|---|---|---|
| B1 | Revisão e inclusão completa da 1.1B.1 | **Consolidada (`6eb658b`)**: 2 defeitos corrigidos na revisão; 124 JUnit / 248 GameTests / 10 Python | Concluído | §0.2, §7 |
| B2 | Fuga de arqueiro | Recuo e disparo confirmados em arena. Ainda perseguido no tick 240 | Provar em terreno natural | §7 e §14 |
| B3 | Configuração de esquiva, tipo de projétil e coordenadas | **Corrigido (`6eb658b`)**: `isDodgeProjectiles=false` + `alreadyCovered` + centro `(x+0.5, y, z+0.5)` | Concluído | §7 |
| B4 | Tiro curvo, água, fogo, área e cobertura real | Limitações conhecidas | 1.1F e Fase 4 | §7 |
| C1 | Orçamento e retomada de minério | Correção local ampliada para alvo substituído durante pausa. Uma cobrança por tentativa iniciada e coleta do próximo minério | Revisar | §1 |
| C2 | Acesso lateral, suporte e repetição entre alvos | Proteção de bordas e teto testada. Falta validar acesso em terreno natural | 1.1C | §1.2 e §15 |
| C3 | Ferro ignorado e oportunidades de coleta | Resumo mostra amostra e motivo. Reproduzir o ferro ignorado | 1.1C | §1.3 e §15 |
| C4 | Queda para picareta de madeira e reposição | Rota considera a mochila. Colheita e desgaste testados. Falta reposição após quebra | 1.1C | §1.4 e §15 |
| C5 | Movimento, inventário ou reinício de quebra mascarando estagnação | Correção local por totais de alvos, tipo de interrupção e melhor porcentagem por bloco. Indicador apenas diagnóstico | Revisar | §2 |
| C6 | Parada de aproximadamente 880 ticks | Alternância entre frentes testada. Causa dos 880 ticks aberta | 1.1C e 1.1F | §2.2 e §15 |
| D1 | Tocha competindo com apoio durante subida | Apoios reservados protegidos. Repetir em subida natural | 1.1D | §6 e §15 |
| D2 | Reposição de uma unidade por vez e decisão antecipada | Fabricação em lotes pela tarefa ativa testada | 1.1D | §6 e §15 |
| D3 | Receita alterada, ausente, reserva e espaço | Receita ativa e reserva consideradas. Falta validar modpacks e sobras | 1.1D e 1.1F | §6, §10 e §15 |
| E1 | Scanner acessa chunks em outra thread | Varredura regional incremental no servidor | Regressão e campo | §4 e §15 |
| E2 | Varreduras, alocações e picos no tempo de execução | Medição de uma entidade. Falta comparação pareada e com grupos | 1.1E | §4 e §15 |
| E3 | Sincronizações repetidas, edição concorrente e salvamento | Caminhos confirmados, custo a medir | 1.1E e 1.1E.2 | §5 |
| E4 | Estado compartilhado nas buscas de portal | Busca isolada por missão. Cinco casos passaram | Regressão e campo | §13 e §15 |
| E5 | Responsabilidades concentradas e dependência de nomes | Observado | 1.1E.2 | §3 e §8 |
| E6 | Janela do histórico, limpeza e custo do diagnóstico | Limites conhecidos | 1.1E e 1.1F | §8, §10 |
| A3 | Dono ausente, morto, distante e retenção de chunks | Ouvintes liberados ao descarregar. Política de retenção em aberto | Medir antes da 1.1F | §9 e §15 |
| F1 | Expedição de referência e sequência da bruxa | Resultado natural pendente após correções | 1.1F | §10 |
| F2 | Fabulously Optimized, receitas, proteção, pacote | Validação parcial | 1.1F | §10 |
| R1 | Morte, renascimento único e recuperação | Especificada, sem implementação nesta rodada | 1.2 | §9 e §10.3 |
| V1 | Trabalhador, preparação, navegação e missões compostas | Metas posteriores, fora do conserto atual | Fases 2–5 | §10 |
| AU1 | Publicação parcial e reconstrução do cache do scanner | Cache limitado antes da publicação. Medir com grupos | 1.1E, prioridade alta | §12.1–2 e §15 |
| AU2 | Comandos e inventário durante avaliação de prioridades | Chamadas confirmadas, testar conflitos | 1.1C e 1.1E.2 | §12.3 |
| AU3 | Cache de exploração em bordas negativas | Conversão corrigida e testada em borda negativa | Regressão e campo | §12.4 e §15 |
| AU4 | Dependências e ordem de refatoração | Inventário estrutural | 1.1E.2 | §12.5 |

### 0.1 Localização das fontes e limites de responsabilidade

| Sigla usada para localizar arquivos | Diretório relativo |
|---|---|
| N | `nilo-mod/src/main/java/br/com/joaovt/nilo/world/` |
| G | `nilo-mod/src/gametest/java/br/com/joaovt/nilo/world/` |
| J | `nilo-mod/src/test/java/` |
| P | `playerengine/common/src/main/java/com/player2/playerengine/` |

- **Nilo** representa a missão do jogador, o vínculo, as reservas, o acesso e a confirmação real no servidor. **PlayerEngine** planeja, coordena prioridades e navega. Preservar a direção de dependência. O fork não deve importar classes do Nilo.
- **Fontes de estado** — `AGENTS.md`, `nilo-mod/AGENTS.md`, `nilo-mod/CONTEXTO.md` de cima para baixo, `nilo-mod/docs/RUMO-A-1.0.md`, `REVISAO-ARQUITETURA-1.1.md`, `PASSAGEM-FASE-1.md`, `TESTES.md` e `nilo-mod/equipe/direcao.md`. A passagem da Fase 1 e as notas antigas são históricas. A 1.1B já foi consolidada. Conferir o Git antes de usar qualquer hash antigo.
- **Evidência histórica** — expedição da semente `109467310836404550` registrada em `nilo-mod/CONTEXTO.md` (seção de 24/12/2026) e no histórico Git (`db4ccb3`). Não versionar logs brutos, credenciais, conversas ou caminhos privados de launcher.
- **Regra de trabalho** — executar uma mudança de comportamento por vez. Antes de editar, registrar entrada, resultado esperado e falha atual. Depois repetir o controle e o caso defeituoso. Se uma hipótese cair, registrar a evidência e não alterar aquela regra só para corresponder ao plano.

### 0.2 B1 · O que revisar e consolidar

Na coleta havia oito arquivos rastreados modificados e um novo. Conferir conteúdo, não apenas nomes.

| Arquivo | Responsabilidade da mudança e revisão |
|---|---|
| `P/util/helpers/ProjectileHelper.java` | Trajetória comum por segmentos. Conferir gravidade, arrasto após deslocamento, segmentos futuros, finitude e custo nas consultas de navegação. |
| `P/util/baritone/CachedProjectile.java` | Remoção do ponto de impacto compartilhado entre destinos. Verificar referências a métodos removidos no fork e consumidores. |
| `P/util/baritone/GoalDodgeProjectiles.java` | Teste de segurança e heurística usam a mesma previsão. Afastar-se deve diminuir o custo. Verificar que chamar um não altera o outro. |
| `P/trackers/EntityTracker.java` | Lista publicada em uma única atualização. `List.copyOf` protege a estrutura, mas cada amostra ainda tem campos mutáveis. Garantir que nenhuma amostra seja modificada depois da publicação. A busca não deve atualizar o mundo fora da thread do servidor. |
| `P/tasks/construction/ProjectileWallPlanner.java` | Substituição da comparação entre distâncias nas pontas do tick. Validar a escolha entre ameaças simultâneas e a estimativa de tempo disponível. |
| `P/chains/MobDefenseChain.java` | Margens compartilhadas e término da espera após veto só na execução vencedora. Conferir interrupções e limpeza. |
| `G/EngineProjectileDefense11BGameTests.java` | Controle atingido, esquiva, flecha realmente presa na cobertura, queda distante e preservação da espera ao perder a disputa. |
| `J/com/player2/playerengine/util/baritone/GoalDodgeProjectilesTest.java` | **Arquivo novo**. Incluir explicitamente. Um commit apenas com arquivos já rastreados perde essa regressão. |
| `nilo-mod/CONTEXTO.md` | Evidências, limitações e ponto de retomada da 1.1B.1. Não incluir a implementação da 1.1C neste commit. |

**Já corrigido na base ou na árvore local.** A igualdade genérica da parede, a tarefa encerrada retida, a construção recursiva, a mira, coordenadas negativas, o ponto compartilhado por diferentes destinos, o sinal de Y e a divisão por zero em quedas verticais têm correções e testes. Revalidar antes do commit. Também preservar as regressões anteriores de escudo e pausas, alimentação e reservas, saque e autorização do baú, ferraria, menu e coleta, transação de gravetos e tochas, cancelamento e inicialização de `motor zerar`. A3 continua aberto. Evitar reabrir os demais como se ainda fossem falhas demonstradas.

**Prova de trajetória.** Alvo parado em (0,65,0). Usar gravidade de flecha, sem obstáculos. Conferir separadamente a decisão de perigo e a possibilidade física de agir a tempo.

| Posição inicial | Velocidade por tick | Resposta esperada |
|---|---|---|
| (−1,66,0) | (1,0,0) | Frontal perigosa |
| (−1,66,0) | (3,0,0) | Perigosa mesmo terminando mais longe |
| (5,70,0) | (0,−1,0) | Lateral segura, sem construção |
| (0,70,0) | (0,−1,0) | Queda sobre o corpo, sem NaN |
| (−6,72,0) | (1,−1,0) | Diagonal perigosa |
| (5,66,0) | (1,0,0) | Afastamento sem perigo futuro |

Consultar também x=4 e x=10 nas duas ordens para a mesma flecha iniciada em (0,65,0) com velocidade (2,0,0). Intercalar a heurística e um destino lateral. Ambos os nós na linha continuam perigosos no cenário de referência. Conferir valores próximos de zero e coordenadas negativas. Registrar que a nova faixa vai de um bloco abaixo a 2,5 acima dos pés, com raio horizontal 2. Medir falsos positivos e negativos antes de mudar essas margens.

### 0.3 Como interpretar a evidência

- **Reproduzido** indica que há um ensaio ou uma ocorrência registrada. Quando a causa ainda é desconhecida, isso é dito explicitamente.
- **Visível no código** indica uma operação ou dependência que a leitura confirma. A frequência e o efeito durante uma expedição podem variar.
- **A medir ou testar** indica uma hipótese. Os números de operações são contagens dos laços, sem conversão automática em milissegundos, memória ou FPS.

## 1. Lógica de decisão e mineração · 1.1C

**Reproduzido.** O `TaskRunner` consulta todas as prioridades e só depois executa a vencedora. Em `EngineOre.java:51–148`, a consulta pode instalar uma escavação, consumir uma das 12 oportunidades e iniciar o prazo de 100 ticks. Ao encerrar, `onTaskFinish` pode bloquear o alvo por 1.200 ticks. Na sonda registrada no contexto, a mineração perdeu para uma prioridade 60, não chegou ao primeiro tick e o saldo caiu de 12 para 11. O ferro continuou no lugar.

**Mudança pequena.** Preservar o mecanismo de prioridades. Durante a consulta, guardar apenas a posição candidata, o tipo de minério, a dimensão e a validade da proposta. O intervalo para repetir uma busca cara pode existir separadamente do orçamento de execução. Se a cadeia vencer, revalidar dono, posição, ferramenta, permissões, bloco e condições de perigo. Só então instalar a tarefa. Registrar uma tentativa uma única vez quando a escavação for realmente iniciada. Em `EngineDig.onStart` há retornos antecipados, então cobrar antes dessas verificações ainda produziria erros.

| Situação | Tentativas restantes a partir de 12 | Tratamento do alvo |
|---|---:|---|
| Perde a disputa ou é cancelada antes do início | 12 | Continua elegível |
| O bloco desaparece ou muda antes do início | 12 | Invalidar a proposta e reavaliar |
| Inicia, interrompe por combate e retoma a mesma tentativa | 11 | Preservar o progresso e revalidar |
| Inicia e esgota o prazo sem conseguir quebrar | 11 | Registrar a causa e aplicar espera limitada se a falha for do alvo |
| Quebra o minério, mas não recolhe o item | 11 | Distinguir bloco removido de recurso obtido |

**Detalhe importante.** `EngineDig.result()` confirma área vazia. Isso pode ser suficiente para uma ordem de escavação. A missão de obter ferro precisa também verificar o ganho do recurso. Preservar a distinção evita mudar a semântica de todas as escavações.

**Regressão mínima.** Repetir a disputa contra prioridade 60, cancelar antes do primeiro tick, conferir orçamento, prazo, alvo e bloco, e oferecer o mesmo minério em seguida. Depois permitir a vitória, interromper, retomar e verificar uma única cobrança. Incluir troca do minério por outro bloco no intervalo entre seleção e execução.

**Revisão de C1 em 25/12.** O fim de uma tentativa inválida dependia de a mineração voltar a vencer a arbitragem. Se outro agente trocasse o bloco durante a pausa, o alvo obsoleto impedia iniciar o próximo desvio. Agora `EngineTask` chama `EngineOre.prepareTick` antes da arbitragem. Alteração do material esperado, dimensão diferente ou área indisponível liberam a tentativa sem punir o local por uma mudança externa. Uma quebra já concluída segue para a finalização normal. Na retomada, conferir permissões, condições do entorno e ferramenta. Em `replacedDuringInterruptionReleasesOldTargetAndCollectsNext`, duas tentativas iniciadas deixam 10 de 12 desvios e o segundo minério chega à mochila. Repetir junto de `interruptedOreResumesSameAttemptWithoutDoubleCharging`.

### 1.1 C1 · Roteiro de implementação por responsabilidade

**Fluxo a percorrer no depurador.** `N/EngineTask.tick` → `P/PlayerEngineController.serverTick` → `P/tasks/base/TaskRunner.tick` → `N/EngineOre.getPriority` → cadeia escolhida → `P/chains/SingleTaskChain.onTick` → `N/EngineDig.onStart`. Em `SingleTaskChain.setTask`, substituir a tarefa pode parar a anterior e reiniciar a nova. Portanto, mover apenas o decremento e deixar `setTask` durante a avaliação mantém parte do defeito.

1. **Escrever a prova antes do conserto.** Em G, reaproveitar o padrão de cadeia concorrente de `defenseSelectionControlRecordsDefeatedProposalWithoutExecution`. Preparar dono com controle, vida e fome seguras, ferramenta correta, espaço livre, missão ativa que permita desvios e ferro exposto em linha de visão. Sem hostis, fundição, movimento perigoso ou escavação explícita. Demonstrar que o minério seria elegível em um controle sem concorrente. Conferir a prioridade 51 da oportunidade.
2. **Perder a disputa.** Adicionar uma candidata controlada de prioridade 60. Executar o seletor normal uma vez. Cancelar antes de o desvio começar. Ler o saldo, prazo, posição ativa, espera por falha, guarda de quebra, tarefa instalada e estado do bloco. Não voltar a chamar a função de prioridade para descobrir o resultado. Na sonda histórica os valores depois da perda foram saldo 11, prazo 105 e bloqueio até 1.207. Os ticks absolutos variam. Testar diferenças relativas ao início e o motivo.
3. **Separar observação e execução.** A proposta temporária pode expirar a cada tick. Se houver uma espera para consultar o ambiente, distingui-la da espera após tentativa. Uma proposta derrotada não pode impedir artificialmente a oportunidade seguinte. Uma proposta nova nunca substitui uma tarefa ativa durante a consulta. Preservar a ordem e o desempate do seletor.
4. **Revalidar no ramo vencedor.** Usar uma posição imutável. Revalidar tipo e estado do bloco, dimensão, dono, autorização, risco, ferramenta, capacidade e disponibilidade do controlador. Se o ferro virou outro sólido, não executar uma escavação genérica no substituto. Consultar as proteções reais também no momento da ação. Evitar chamar duas vezes um evento de proteção com efeitos observáveis.
5. **Cobrar uma vez.** Usar o começo confirmado da operação, depois dos retornos antecipados de `EngineDig.onStart`. Uma opção é expor um sinal de início no próprio `EngineDig` e observá-lo no coordenador no mesmo tick. O caminho de escavação explícita compartilha a classe e não deve gastar o orçamento de coleta incidental. Se a mesma tarefa puder reiniciar após interrupção, guardar a identidade da tentativa e o tempo ativo restante. Não adotar o simples número de chamadas de `onStart` como contador de tentativas.
6. **Encerrar com causa.** Distinguir perda da disputa, cancelamento, suspensão, perda de permissão, alvo removido por terceiro, falha de acesso, limite atingido e sucesso. Uma falha atribuível ao alvo pode gerar espera. Um episódio de fome ou combate não comprova inacessibilidade. Liberar exatamente uma vez as regras adquiridas, restaurar a guarda anterior, preservar os demais controles e retomar a missão original.
7. **Provar repetição.** Fazer a candidata perder várias vezes, vencer depois, ser interrompida e retomar. Comparar as duas execuções e verificar que o usuário não perdeu o pedido. Para testes com prazo, conferir os limites imediatamente antes e depois do vencimento. Não exigir que uma tentativa legítima perdure se o alvo deixou de existir.

**Critério de saída deste primeiro lote.** Uma falha reproduzida antes e teste verde depois, com controle positivo de coleta, cancelamento antes do primeiro tick e resultado material. Não é preciso terminar toda a 1.1C para apresentar esse primeiro resultado. Registrar o que sobrou da fase.

### 1.2 C2 · Apoio lateral, blocos protegidos e rejeições

**Onde.** `N/EngineTask.checkRemoveSupport`, `N/EngineDig.check` e `canBreak`, `P/tasks/resources/MineAndCollectTask.java` em especial a busca de apoio lateral, a escolha de posição e `rejectTarget`. Estudar também `P/tasks/construction/DestroyBlockTask.java`. Há proteção existente contra quebra do próprio apoio no modo autônomo e do piso de jogadores. Identificar cada modo antes de alterar a regra.

**Problema.** A navegação pode planejar remover um obstáculo enquanto o alvo da coleta é outro. O estado físico ou o dono podem mudar entre o planejamento e a ação. O piso de uma entidade pode envolver mais de um bloco na borda. Selecionar repetidamente uma posição que a autorização final veta gera paralisação.

**Como executar.** Repetir os casos A e B de `supportBreakRefusalDistinguishedFromPendingRouteTarget` e `obstacleClearanceDistinguishedFromCollection`. Registrar posição dos pés, caixa do corpo, alvo lógico, bloco efetivamente tentado, motivo da recusa, destino da navegação e responsável pela ordem. Tentar primeiro um apoio lateral existente com piso estável, cabeça livre e sem risco de líquido, queda ou soterramento. Chegar fisicamente antes de quebrar. Revalidar se o apoio sumir. Se for preciso construir, usar o caminho autorizado, respeitar blocos reservados para receitas e entrega, testar alcance e confirmar o resultado antes de pisar. Se não houver saída segura, tentar outro acesso limitado ou explicar a pendência.

**Aceite.** Testar pés na borda, jogador sobre o alvo, apoio que some, cascalho acima, água/lava lateral, base protegida, falta de blocos e interrupção após escolher o apoio. Não criar um buraco sob o corpo, não gastar material em operação vetada e não bloquear para sempre um alvo que se tornou acessível.

### 1.3 C3 · Por que o Nilo passa ao lado de ferro

**O que se sabe.** `N/EngineOre.java:80–145` examina deslocamentos limitados por (2,1,2), descarta altura abaixo dos pés, distância ao quadrado maior que 6,25, estoque já suficiente, falta de espaço ou ferramenta, ausência de visada e restrições do mundo. Há espera entre buscas e após a finalização. O registro antigo de ferro ignorado não identifica qual filtro eliminou cada bloco.

**Estratégia.** Montar uma matriz com ferro na altura dos pés, um nível acima, um nível abaixo mas lateral, fora de alcance, atrás da parede, perto de lava e sobre apoio protegido. Variar o estoque, a capacidade, a ferramenta e o objetivo. Confrontar o resumo de rejeições com a posição do candidato. Um veto correto é um resultado esperado. Só depois considerar ampliar a busca ou permitir descer até um acesso lateral seguro. Não retirar em bloco as proteções de altura e distância.

**Regra proposta.** Preferir um recurso que resolve uma necessidade concreta da missão ou sobrevivência, com desvio curto e reversível. Respeitar a reserva, o espaço e o custo de retornar. Tratar a oportunidade vizinha como limitada, para não trocar uma ordem do jogador por mineração interminável. Se o minério for removido sem o item entrar na mochila, registrar o drop disponível e a tentativa real de coleta. Medir ganho do recurso pedido e tempo adicional de rota em comparação com desvios desativados.

### 1.4 C4 · Economia, desgaste e reposição de picaretas

**Evidência.** A picareta de pedra quebrou por volta de t=6.600–6.640 na expedição. Em seguida apareceu madeira. Não se sabe se havia ferro utilizável na mochila. Madeira pode ser uma escolha legítima para pedra comum. Ela é inadequada se impede a obtenção do recurso alvo.

**Onde.** `N/EngineTask` replica a opção de economia. `P/automaton/utils/ToolSet.java` avalia ferramenta e pode considerar apenas os nove primeiros slots. `P/tasks/resources/MineAndCollectTask.java` calcula reserva e confecção de sobressalentes. `G/EngineDiagnosticsPhase11AGameTests.inventoryDistinguishesMissingPickaxeFromEconomyReservedIron` já distingue ferro ausente e ferro poupado. Ampliar até a quebra e coleta físicas.

**Experimento.** Cruzar economia ligada e desligada, ferro na barra, fora dela ou ausente, pedra com um uso restante e blocos com exigências diferentes. Registrar ferramenta disponível, selecionada, efetivamente equipada, desgaste, drop, motivo de economia e suprimentos para nova ferramenta. O planejamento da rota e a execução podem consultar conjuntos diferentes de slots. Conferir a transferência antes de concluir que não há picareta.

**Correção se confirmada.** Priorizar a ferramenta capaz de trazer o drop, depois considerar custo, durabilidade e tempo. Reavaliar após quebra e troca de equipamento. Se necessário, obter uma substituta com receita válida e orçamento limitado. Não fabricar sobressalentes em laço, sacrificar reservas de entrega ou insistir com ferramenta que destruiria o recurso. Conferir que o resultado efetivo respeita a configuração em ambos os modos.

## 2. Detecção de progresso e recuperação de travamentos · 1.1C

**Visível no código.** `EngineTask.java:513–548` compara a posição e a contagem total de itens a cada 20 ticks. Um deslocamento de dois blocos ou uma mudança da soma reinicia o relógio. Andar entre A e B ou consumir comida pode mascarar a estagnação. Uma transformação com a mesma contagem pode passar despercebida. O detector genérico registra um diagnóstico. Sozinho, ele não resolve a rota.

**Solução em duas entregas.** Primeiro, emitir em paralelo um indicador de avanço da etapa e comparar com o atual, sem cancelar ordens. Depois de verificar os falsos alarmes, permitir recuperação limitada.

| Etapa | Evidência de avanço | Armadilha a evitar |
|---|---|---|
| Ir a um bloco | Novo trecho útil da rota ou melhora sustentada até o alvo | Um desvio legítimo pode afastar o Nilo temporariamente |
| Minerar | Avanço da quebra do mesmo bloco, remoção e coleta registrados separadamente | Trocar de alvo sem fim não deve renovar o prazo global |
| Fundir | Progresso da fornalha ou saída confirmada | Esperar parado pode ser correto |
| Fabricar | Componente que faltava ou produto efetivamente recebido | Consumir combustível não comprova produção |
| Fugir | Menor exposição ao perigo, distância ou cobertura verificável | Correr em círculos ainda pode manter o inimigo próximo |

Guardar só uma janela limitada de posições, etapas, alvos e resultados. Pausar o relógio da missão principal enquanto outra ação obrigatória a interrompe. Ao voltar, preservar o histórico da tentativa. Diante de repetição, tentar nova rota, depois outro acesso autorizado e por fim parar com motivo específico. O número de novas tentativas deve vir de testes por atividade.

**Prova.** Comparar corredor bloqueado, ciclo A–B–A, alimentação sem avanço, caminho em U, fundição demorada e interrupção por combate. Exigir alerta nos dois primeiros casos, impedir que alimentação apague o histórico e evitar abandono dos três últimos.

**Revisão de C5 em 25/12.** A assinatura antiga dependia dos slots e podia anunciar recuperação mesmo sem produção. Agora `EngineTask.targetStock` soma os itens aceitos pelos alvos de `ResourceTask`, inclusive alvos com quantidade zero. O indicador compara ganhos por tipo já acompanhado. Troca de slot, divisão, perda e item alheio à etapa não contam. `mandatoryInterruption` reconhece defesa, alimentação, sobrevivência e queda pelo tipo da cadeia. `UsefulProgressTracker` guarda as melhores porcentagens de até 24 blocos. Reiniciar a quebra em zero não apaga o alerta. Continuar tratando como diagnóstico, sem cancelar uma missão por esse indicador. Essa memória limitada não comprova detecção de ciclos maiores.

### 2.1 C5 · Corrigir a prova de recuperação sem perder cobertura

Em `G/EngineDiagnosticsPhase11AGameTests.java:521–558`, o cenário `productiveFurnaceWaitDistinguishedFromRealStallAndRecovery` já deixa o Nilo preso em bedrock durante mais de 1.200 ticks. O problema atual é o segundo passo. Ele adiciona um pedregulho ao inventário e aceita o evento de recuperação mesmo com a caixa fechada. Essa prova valida o critério genérico antigo, mas não demonstra que a rota voltou a funcionar.

1. Preservar a comprovação do alerta após a janela. Usar ticks de jogo reais no GameTest, com tempo suficiente para as demais etapas.
2. Ainda preso, inserir um item irrelevante, consumir comida ou alterar a pilha sem mudar o objetivo. Aguardar ao menos uma nova amostragem de 20 ticks. A missão de deslocamento continua bloqueada.
3. Abrir uma saída controlada na arena e oferecer destino alcançável. Exigir retomada da rota e deslocamento útil. Só depois aceitar o evento de recuperação. Conferir os eventos novos pelo tick e tentativa, evitando reutilizar uma mensagem anterior.
4. Para uma missão de coleta, trocar um item de outro tipo pelo recurso solicitado mantendo a mesma soma. Confirmar ganho útil. Fazer a troca inversa como controle. Manter o teste separado de fornalha produtiva e acrescentar um cenário com fornalha sem combustível cujo processamento não avança.
5. No zigue-zague, sincronizar parte dos movimentos com a amostragem de 20 ticks e variar a fase para evitar que a prova dependa de coincidência. Registrar a execução atual e a proposta em paralelo antes de ativar a recuperação automática.

### 2.2 C6 · Parada de aproximadamente 880 ticks

**Histórico.** No intervalo t=6.786–7.666, próximo de (−24,41,−12), o registro indicava `DestroyBlockTask` e destino ausente. O alvo exato não estava disponível. A hipótese de rejeições consecutivas a cada 120 ticks ainda não foi demonstrada.

**Distinguir três fluxos.** O detector genérico de `EngineTask` tem janela de 1.200 ticks. `P/util/progresscheck/MiningProgressChecker.java` usa 120 ticks para movimento e 200 para quebra, guarda posições já visitadas e o melhor avanço por bloco. `MineAndCollectTask.rejectTarget` registra rejeição, aplica espera ao alvo e reinicia a pesquisa. O desvio de `EngineOre` tem contadores próprios. Uma pausa de 880 ticks não identifica automaticamente nenhum desses mecanismos.

**Teste.** Colocar vários minérios próximos atrás da mesma barreira e outro acessível por rota diferente. Registrar sequência de alvos, tempos sem progresso, melhor quebra, cancelamentos, pausas, motivo de rejeição e recursos obtidos. Variar uma barreira removida no meio da busca e um alvo vizinho acessível. Se a troca de bloco reiniciar o relógio indefinidamente, preservar um orçamento por objetivo ou por causa de acesso compartilhada. Só agrupar alvos depois de demonstrar que o mesmo impedimento vale para todos. Reabrir a oportunidade após mudança relevante. Exigir saída limitada, sem perder o vizinho acessível nem abandonar uma quebra lenta que continua progredindo.

## 3. Arquitetura e organização · 1.1E.2

**Visível no código.** `NiloEntity` tem 1.095 linhas e coordena entidade, necessidades, ordens, persistência e ciclo de vida. `EngineTask` tem 994 e reúne execução, autorização, inventário, progresso e apresentação. A dificuldade é a quantidade de regras que podem ser afetadas pela mesma alteração.

**Divisão proposta.** Manter o PlayerEngine responsável por planejar e navegar. Manter as permissões e a confirmação do resultado no servidor do Nilo. Extrair um componente por vez, mantendo um só responsável por iniciar e encerrar cada operação.

1. Extrair de `EngineTask` a construção dos eventos e textos de diagnóstico. O componente recebe dados já observados. Ele não chama novamente `getPriority()`.
2. Isolar o acompanhamento de progresso depois de validar os critérios da 1.1C. O monitor sinaliza repetição. O coordenador decide se deve redirecionar ou parar.
3. Encapsular a sincronização de mochila com testes de conservação antes de remover chamadas.
4. Em `NiloEntity`, separar primeiro necessidades e exaustão. Preservar o ciclo nativo de entidade, morte e salvamento até haver testes específicos da ordem desses eventos.
5. Em `MobDefenseChain`, extrair uma estratégia de cada vez apenas quando houver regras que possam ser testadas isoladamente. A cadeia continua escolhendo e liberando os controles.

**Critério de qualidade.** A mesma missão deve manter as decisões, permissões, itens e recursos liberados antes e depois de cada extração. Uma classe menor que apenas repassa 30 parâmetros não traz benefício.

## 4. Desempenho e concorrência · segurança antes das expedições, medição na 1.1E

**Visível no código.** `PlayerEngineController.serverTick()` chama o scanner. Em `BlockScanner.java:314–354`, a busca próxima percorre 17 × 16 × 17 = 4.624 posições por chamada ativa, inclusive parado. Constrói conjuntos e usa uma fila para selecionar até 40 posições por tipo. O limite de 40 vale para a seleção e não reduz o volume inicial da varredura. Em 20 ticks por segundo isso representa até 92.480 visitas por segundo por controlador ativo nesse trecho.

Há ainda uma busca periódica separada em `BlockScanner.java:291–310, 373–380, 441–460`. Ela cria uma thread quando o temporizador permite e a busca anterior terminou. Essa thread lê diretamente chunks carregados. Os bloqueios dos mapas internos não garantem que o mundo continue estável durante a leitura. Há um risco de concorrência. Esta leitura não identificou um crash causado por ele.

**Ordem recomendada.**

- Registrar custo por etapa e obter uma linha de base curta no laboratório.
- Fazer o servidor capturar dados de regiões carregadas em pequenas parcelas. Se for útil manter trabalho em segundo plano, enviar apenas dados independentes do mundo para classificação. Outra opção mais simples é repartir tudo em pequenos lotes no servidor. Comparar as duas abordagens pelo tempo por tick e atraso dos resultados.
- Descartar resultados de uma dimensão, missão ou controlador anterior. Interromper o trabalho pendente ao encerrar a missão. Evitar acumular pedidos se a varredura anterior ainda estiver em andamento.
- Quando o Nilo anda um bloco em X, apenas uma face de 16 × 17 = 272 posições entra no cubo. Atualizar a faixa nova e retirar a antiga. As 272 posições representam a parte nova da geometria, sem incluir invalidações, reordenação ou custo de manutenção.
- Invalidar alterações próximas, inclusive as feitas por outros jogadores e pelo ambiente. Manter uma atualização periódica de segurança. Revalidar o bloco e as permissões antes de agir. Um cache não concede autorização.

**Estudo de desempenho proposto.** Usar o mesmo JDK, mundo inicial, distância de simulação e carga do servidor. Fazer aquecimento e pelo menos três repetições comparáveis por cenário, com 0, 1, 3, 5 e 10 Nilos. Separar Nilo parado com motor ativo, caminhada, mineração, combate e grupo no mesmo lugar ou disperso. Registrar tempo por tick no servidor, mediana, p95, p99, alocações, pausas de coleta de lixo, threads, chunks carregados, idade dos resultados e tempo para concluir a missão. Um p95 de 40 ms significa que 95% das amostras ficaram em até 40 ms. A 20 TPS, o orçamento de 50 ms pertence ao servidor inteiro.

Usar JFR para localizar o custo e contadores locais para explicar quantas buscas e posições o produziram. A medição de `engineTask.tick()` já existente em `NiloEntity` não inclui toda a execução da entidade, o restante do servidor ou o trabalho das threads auxiliares. Só aceitar uma otimização que preserve resultados e mostre ganho repetível ou elimine um risco comprovado.

### 4.1 Plano de testes para o scanner e o custo ativo

A expedição antiga registrou amostras do motor com p50 de 1,7–2,3 ms, p95 de 46,9–70,3 ms e p99 de 94,8–104,9 ms. São amostras daquela revisão e carga, com alterações da velocidade de jogo pelo usuário. Não atribuir os picos ao scanner a partir desses dados. A mediana histórica com motor suspenso e a duração de pequenos lotes de testes não medem o custo atual de uma missão ativa.

Inspecionar `P/commands/BlockScanner.tick`, `rescan`, `scanChunk`, `publishSnapshot`, `reset` e `dispose`. Interromper uma busca durante troca de dimensão e depois de destruir o controlador. Verificar que uma publicação atrasada não recoloca blocos da região anterior e que a assinatura de eventos foi liberada. Testar o mesmo bloco quebrado ou colocado por outro jogador, passagem por limite de chunk e mudança de mundo sem mudança de coordenadas. Um resultado antigo só serve para escolher onde olhar. A ação usa o estado do servidor.

Medir também as buscas de `EngineTorchRestock.hasNearbyInputs`, `EnchantDiamondKit.hasAdjacentDiamondOre`, o custo de entidades por região, quantidade de nós da navegação e número de previsões de trajetória por tick. O problema da lista de projéteis foi tratado na 1.1B.1. O custo das varreduras de entidades e a segurança de outros acessos continuam sujeitos a medição. Preservar reações urgentes a cada tick. Comparar a mesma carga com diagnóstico normal e detalhado.

## 5. Mochila, inventário e interrupções · manter garantias antes de otimizar

**Visível no código.** `EngineTask.tick()` chama `copyEngineToBag()` e `NiloEntity.tick()` pode voltar a sincronizar após `super.tick()` e a atualização da fome. Há verificações de revisão da mochila, igualdade dos itens e cópias independentes. Duas passagens pelos slots não significam duas gravações de todos os itens. Entre elas podem ocorrer alterações legítimas.

**Solução.** Contar comparações, cópias e alterações efetivas por origem. Definir o responsável por cada transição de inventário e o que fazer se mochila e motor forem alterados no mesmo intervalo. Uma revisão só permite pular a sincronização se todos os pontos que alteram itens, inclusive contagens dentro de uma pilha, forem observáveis. Preservar a comparação completa como caminho de segurança enquanto isso não for demonstrado.

**Prova.** Testar mochila cheia, coleta durante combate, menu aberto, troca manual no mesmo tick, devolução de recipiente, itens com nome ou encantamento, recusa de depósito, cancelamento e morte. Somar os itens reais entre mochila, menus, equipamento, baús e chão, descontando consumo e produção confirmados. O espelho do motor não entra como um segundo estoque. Depois da morte não pode haver cópia tardia para a mochila.

## 6. Iluminação e reposição de tochas · 1.1D

**Visível no código.** `EngineTorchRestock` já desconta uma tentativa em `onStart`, com proteção contra retomada. Ainda pode instalar tarefa e definir espera durante `getPriority()`. `EngineLights.tick()` também tenta fabricar com excedentes. Os dois caminhos compartilham a função que simula a fabricação em cópias, uma proteção que deve ser mantida. Um caminho aceita duas tábuas como indicação de insumo e a preparação direta de gravetos exige seis. Isso pode representar uma reserva intencional. É preciso explicitar essa política e testar o caminho alternativo.

**Custo possível.** `hasNearbyInputs()` pode visitar 33 × 33 × 13 = 14.157 posições em uma consulta completa. Há intervalo de 200 ticks e saída antecipada. Não se deve multiplicar esse valor por 20 como se fosse uma consulta executada a cada tick.

**Solução.** Separar a necessidade de iluminação da fabricação. Calcular o déficit usando a receita ativa, o rendimento, o combustível reservado e a capacidade para resultado e sobras. Centralizar a decisão de iniciar um lote e a explicação de por que ele foi recusado. Evitar solicitar carvão repetidamente se o verdadeiro obstáculo for falta de espaço ou receita inválida. Antes de colocar uma tocha, conferir se a navegação precisa daquela posição como apoio imediato. Adiar a tentativa e reconsiderar após a subida.

**Prova.** Subir um poço escuro sem quebrar e recolocar a mesma tocha. Testar uma unidade de carvão por vez, combustível reservado, duas a cinco tábuas, mochila cheia, receitas ausentes ou modificadas, interrupção por combate e proposta derrotada. Confirmar o ganho físico e limitar repetições sem ganho.

### 6.1 Reproduções prioritárias de iluminação

Na expedição houve oscilação de tochas na coluna próxima de (−28,43…63,−9), em t=3.344–4.264, e oito disparos de reposição. A chegada ao topo pode coexistir com desperdício. Correlacionar cada posição, tentativa de iluminação, apoio pela navegação, quebra, item coletado, saldo líquido e tempo. Reaproveitar `G/EngineDiagnosticsPhase11AGameTests.torchPlaceBreakReplaceCycleAndSeparatePickup`. Comparar iluminação ligada e desligada no mesmo poço. Além da altura final, limitar o tempo e exigir ausência de recolocação repetida no mesmo ponto ainda necessário à subida.

Em `N/EngineTorchRestock.java`, conferir a meta `initialCoal + 1`, as oito tentativas e a espera de 200 ticks. Em `N/EngineLights.java`, conferir limiar 20, reserva de carvão 6 e tentativa com excedente a cada 100 ticks. O lote encerra após uma fabricação bem-sucedida. Na receita comum uma fabricação fornece quatro tochas. Testar estoque pequeno, quase suficiente e acima da meta. A quantidade de operações deve respeitar necessidade, rendimento confirmado, teto de risco, combustível reservado e slots. Não exigir uma viagem grande se uma coleta curta resolve o pedido. Cruzar com a navegação em `P/automaton/pathing/movement/movements/MovementPillar.java`. Não impedir pilares de emergência nem gastar materiais protegidos.

## 7. Defesa e navegação · preservar a 1.1B.1

**Comprovado na última rodada.** A parede interceptou uma flecha. A esquiva tirou o Nilo da linha de tiro antes do impacto enquanto o controle parado foi atingido. As seis trajetórias iniciais passaram. A previsão usa até 24 ticks, com gravidade e arrasto para flechas no ar. Não simula todas as colisões, a água ou a aceleração de bolas de fogo.

**Histórico de B2 antes da correção local.** Passou nas execuções limpas da `1.1B.1` (`6eb658b`), mas a análise e experimento controlado (revertido antes do commit) identificaram duas causas estruturais abertas em `P/util/baritone/GoalRunAwayFromEntities.java` e `P/tasks/movement/RunAwayFromHostilesTask.java`: (a) a heurística `0.8 / cost` fica ordens de magnitude abaixo de `g / COEFFICIENTS[max]` em áreas confinadas `< 30m` sem queda segura na água, fazendo `bestSoFar` não sair do nó inicial (`No path found`); (b) `xzOnly = false` permite que o A* prefira cavar o piso rumo a `Y=62` quando a arena está elevada (`cliff` em `Y=220`). O experimento foi revertido sem enfraquecer asserções para não misturar escopo no commit da `1.1B.1`.

**Correção local de B2 em 25/12.** `MobDefenseChain` preserva a fuga de um arqueiro ainda hostil ao ultrapassar o raio de planejamento da parede. Quando a vida está baixa, também reconhece a fuga genérica que começa antes da mira. `RunAwayFromHostilesTask` cria trechos de até quatro blocos de ganho horizontal até a distância pedida. `GoalRetreat` recebe uma cópia das posições das ameaças. Descer em Y não melhora o custo. A navegação dessa fuga restringe quebrar e colocar blocos e restaura as regras na saída. Uma tentativa de parede inviável não é reaberta no primeiro passo só porque surgiu apoio atrás do Nilo. Projéteis em voo continuam sujeitos à decisão de esquiva ou cobertura.

**Como verificar B2.** Manter os critérios originais de tempo, deslocamento e itens. Em `noSupportTerminatesBoundedSearchAndFallsBackToFlee` observar também os 120 ticks seguintes com mira fixa. A prova anterior à mira congela o atirador de propósito. Em `skeletonFindsCompanionAndFiresWithoutForcedTarget` o esqueleto está com IA ligada. Ele precisa escolher o Nilo, enxergá-lo, puxar o arco e produzir uma flecha de sua autoria. O jogador de controle fica em criativo. O recuo deve ocorrer no sentido contrário ao esqueleto. Na partida com IA livre, um atirador móvel pode contornar a cobertura e o Nilo pode gastar blocos para fechar outra linha de tiro. O inventário intacto é critério do caso sem apoio estático.

**Experimento adicional.** Repetir cruzando mundo novo e reutilizado com a arena atual e uma versão que tenha corredor seguro suficiente para alcançar o destino. Manter as mesmas posições iniciais relativas e registrar início, resultado e cancelamento da rota, destino parcial, primeira entrada de movimento, deslocamento e vida. Conservar o teste difícil mesmo se o corredor amplo passar. Ele ajuda a descobrir se faltam respostas para ambientes confinados.

**Verificações concluídas na revisão da `1.1B.1` (`6eb658b`).** Removido o bloco órfão `if (threat.projectileInFlight())` fora de `if (mod.getModSettings().isDodgeProjectiles())` em `MobDefenseChain.java` (que tirava o Nilo de trás de uma parede já pronta em `alreadyCovered` e ignorava `isDodgeProjectiles=false`), coberto por `coveredCompanionStaysBehindWallWhileArrowIsInFlight` e `dodgeProjectilesSettingOffDisablesWallAndDodge`. Em `GoalDodgeProjectiles.java`, `isInGoal` e `heuristic` passaram a usar o centro do bloco `(x + 0.5, y, z + 0.5)`, coberto por `usesBlockCenterConsistentlyInPositiveAndNegativeCoordinates`. O planejador mantém o filtro intencional (`Arrow`/`SpectralArrow`/`SmallFireball`, excluindo `ThrownPotion` AoE e `LargeFireball` rebatida por forcefield), enquanto `GoalDodgeProjectiles` esquiva dos projéteis rastreados quando a esquiva está ativa.

## 8. Diagnóstico e manutenção

**Visível no código.** `MissionTrace` já limita eventos e marcos e evita mensagens repetidas. Em `EngineTask.java:696–724, 806–821`, parte da classificação depende de trechos de nomes de classes e textos. Uma renomeação pode mudar a descrição exibida ao jogador mesmo quando a tarefa continua correta.

**Solução.** Emitir identificadores estáveis de atividade e resultado nos pontos que conhecem a operação. Traduzir para texto só na apresentação. Migrar aos poucos, mantendo uma descrição genérica para tarefas antigas. Associar proposta, execução, interrupção e resultado ao mesmo identificador de tentativa. Não consultar prioridade uma segunda vez para alimentar logs.

**Prova.** A mesma missão com diagnóstico normal e detalhado deve escolher as mesmas tarefas e consumir os mesmos itens. Verificar que uma proposta derrotada não aparece como execução. Repetir várias ordens no mesmo processo e conferir se ouvintes, pausas, tickets e regras de navegação voltam ao nível inicial. Se a suspeita for memória retida, medir o heap separadamente.

## 9. Vários Nilos e persistência

**Risco visível no código.** Em `BeatMinecraftTask.java:120–121, 177`, a tarefa de localizar o portal e o indicador de abertura usam campos estáticos mutáveis. `EngineCommands.java:190` instancia essa missão para o Nilo do jogador. Criar outra instância pode substituir a referência compartilhada. Ainda falta reproduzir um efeito físico com dois personagens.

**Solução.** Criar dois controladores no mesmo processo, iniciar a missão A, iniciar B e cancelar B. Conferir se A preserva sua tarefa, dono, dimensão e etapa. Transferir os campos que representam progresso para a instância da missão. Manter globais apenas os dados realmente comuns ao servidor. Repetir em dimensões diferentes. Verificar que a solução não quebra dependências que realmente exigem coordenação no mesmo mundo.

**A3, cenário obrigatório de comparação.** O teste existente cobre 170 ticks de suspensão, retomada e liberação. Em `N/NiloEntity.tick` o acompanhamento de chunks ocorre antes da execução de `EngineTask.tick`, que pode suspender a ordem por perda de controle. Conferir `N/WorkChunks.follow` e `release`. Testar dono morto, desconectado, longe, em outra dimensão e reconectando, com e sem outro jogador por perto. Verificar se o chunk fica carregado, se a entidade de fato recebe ticks, se o inventário e a ordem permanecem coerentes e se um cancelamento libera o ticket. Uma câmera em espectador também pode afetar o resultado. Registrar a exposição a dano e o custo por duração. Diferenciar missão vinculada ao dono e trabalho autônomo autorizado.

**Política do dono ausente.** Manter a suspensão atual enquanto se mede duração e custo dos tickets de `WorkChunks`. A decisão sobre quanto tempo o Nilo deve manter a região carregada envolve experiência de jogo. Uma pausa curta favorece retomada rápida. Liberar depois de um prazo limita custo, mas exige garantir que a missão sobreviva ao descarregamento. Comparar os cenários antes de trocar a política.

**Recuperação de itens.** Continuar na 1.2. Registrar a intenção de recuperação separadamente do histórico temporário de diagnóstico. Retomar pelo vínculo correto, verificar dimensão, condições de retorno e itens realmente disponíveis. Nunca recriar itens com base no registro da morte.

## 10. Validação integrada, compatibilidade e continuidade

### 10.1 E6 e F1 · Expedição natural

**O que repetir.** Mundo descartável com semente `109467310836404550`. O registro de 24/12 descreve início em t=891, morte por flecha de esqueleto em t=9.297 e zero das nove peças produzidas na execução acompanhada. A morte anterior atribuída à bruxa é de outra rodada, com dados incompletos. Não atribuir a causa de uma à outra. Os ensaios de bancada com 14 diamantes demonstram casos específicos de equipamento e retomada. Eles não provam a missão inteira.

**Preparar.** Fixar revisão, hashes dos JARs, ambiente, estado inicial, dificuldade, equipamento, opções e taxa de ticks. No ensaio de gameplay com o usuário, deixar o cliente visível e confirmar a câmera em espectador acompanhando o Nilo antes da missão. Preservar o controle de velocidade pelo jogador, anotando alterações. Não misturar medidas a 20, 60 e 200 ticks por segundo como se fossem equivalentes. Não usar a expedição manual para substituir uma regressão determinística.

**Observar.** Capturar ordem, etapa, equipamento disponível e usado, posição, recursos, motivo de rejeição, perigo, fuga, dano, recuperação e saldo do kit. A janela atual de `MissionTrace` é de 1.200 ticks com até 96 eventos e 32 marcos. A 60 ticks por segundo, a janela temporal corresponde a cerca de 20 segundos e pode lotar antes. Exportar informações em transições e antes de reiniciar, morrer ou refazer o vínculo quando possível. Registrar descartes e deduplicações. O resumo em memória não é persistência de recuperação.

**Resultado.** Comparar tempo ativo, tentativas úteis, blocos consumidos, peças obtidas, equipadas e encantadas, recuos e causa de interrupção. Conferir o mundo e o inventário. Uma morte é evidência para análise. Não encerrar a investigação de uma falha específica com base em uma única sobrevivência.

### 10.2 F2 · Compatibilidade e empacotamento

**Ambientes.** Fabric mínimo, Fabulously Optimized completo e um ambiente com conteúdo, receitas e proteção territorial alterados. O cenário anterior de Fabulously Optimized com 48 mods adicionais após retirar `rrls` é compatibilidade parcial. Investigar `rrls`, Controlify e entrada rápida sem assumir de antemão quem causa a falha.

| Experimento | Variar uma condição por vez | Verificação |
|---|---|---|
| Entrada no servidor | Entrada manual e `--quickPlayMultiplayer`, com e sem Nilo, configuração completa e componentes isolados quando viável | Carregamento, conexão, erro exato, versão e conjunto mínimo que reproduz |
| Receita alterada | Controle vanilla, tocha com ingrediente alternativo, rendimento diferente e receita removida | Pedido real do Nilo, descoberta, produção correta quando suportada ou recusa explícita e limitada sem consumir insumos |
| Proteção | Território permitido, negado e permissão revogada entre planejamento e ação | Bloco, item, baú e ferramenta preservados em caso de veto |
| Persistência | Mundo novo, salvar ativo, reiniciar suspenso e retomar | Entidade única, dono, saldo, itens e ausência de tickets ou tarefas órfãos |
| Pacote | JARs de produção do mesmo estado e dependências únicas | Inicialização, conexão, execução de uma ordem, salvamento e recarga em ambiente isolado |

O teste antigo com receita nula não equivale a pedir a produção com a receita modificada no servidor. A função atual consulta o gerenciador de receitas, mas monta uma combinação específica de ingredientes. Demonstrar o que ocorre quando o servidor exige outra combinação, inclusive se a resposta adequada for informar que ela ainda não é suportada. Preservar a distribuição de referência. Empacotar apenas na fase correspondente.

### 10.3 R1 · Plano de ensaios da 1.2

O mecanismo futuro deve manter um identificador de morte por vínculo, dimensão, posição, instante, causa, risco, missão interrompida e itens efetivamente liberados. Registrar mudanças de estado sem confundir uma segunda morte com a anterior. Distinguir o pedido de retorno da criação do novo companheiro. Tornar repetição após reconexão idempotente.

- Comparar morte com chunks ativos, descarregados, espectador distante ou próximo e tickets de trabalho. Medir a idade real dos `ItemEntity`. Tratar 6.000 ticks como referência vanilla a verificar, sem prometer minutos de relógio.
- Estimar risco, tempo de viagem e vida restante. Obter comida, arma, escudo ou apoio já disponível com autorização, com limite curto de preparo. Reavaliar antes de entrar no local.
- Testar coleta parcial, mochila cheia, fogo, lava, itens recolhidos por terceiros, pilhas mescladas, mudança de dimensão, cancelamento, ajuda do dono, reinício e segunda morte. Conciliar itens existentes, destruídos, recolhidos e faltantes. Nunca gerar substitutos pelo histórico.
- Encerrar após limite de risco ou tentativas, explicar o saldo e retomar a missão anterior somente se continuar válida. Nenhuma dessas ações é autorizada como implementação durante a 1.1C.

### 10.4 V1 · Necessidades posteriores que devem continuar no planejamento

| Fase oficial | Limitação ou meta | Estratégia e aceite futuro |
|---|---|---|
| 2 · Trabalhador | Coleta e entrega sob distância, capacidade e proteção. Teste de 640 troncos com regeneração controlada não prova floresta natural. Formatos complexos de árvores e construções próximas exigem cautela. | Pedir materiais do zero, respeitar a área autorizada, testar florestas mistas, entregas parciais, baú cheio e retomada sem perder saldo. Não cortar construção por semelhança de formato. |
| 3 · Preparação | Alimentação, reservas de missão e fundição podem competir por recursos. | Medir decisões antes de fome crítica, preparo de ferramentas e retorno à fornalha. Preservar pedidos e comparar estoques variados. Não fixar 14 diamantes como regra geral. |
| 4 · Deslocamento e defesa | Água, barcos, pilares, mira, recarga, cobertura e poções de área. | Comparar fuga, escudo, parede e cobertura existente com obstáculos, pouca vida, risco de confinamento e efeitos persistentes. Para bruxas medir a área de impacto e dano residual, inclusive quando há uma parede. |
| 5 · Experiência | Ordens compostas, modos de jogo, compatibilidade e IA opcional. | Validar cada subobjetivo no mundo, preservar progresso parcial, confirmar mudanças em bens alheios, ignorar respostas atrasadas após troca de ordem e manter a execução local durante indisponibilidade da IA. |

## 11. Procedimento de entrega e manutenção

### 11.1 Antes e depois de alterar código

Executar a partir da integração. Não misturar um fork antigo com os testes atuais. Usar o JDK 21 e o cache local disponível. Se houver erro de ambiente, registrar o comando e o bloqueio. Uma compilação isolada não substitui o servidor.

```bash
git status -sb --untracked-files=all
git log -3 --oneline
git diff --stat
git diff --cached --stat
(cd nilo-mod && ./nilo equipe)
(cd playerengine && ./gradlew :fabric:remapJar --offline --no-daemon --max-workers=2 --console=plain)
(cd nilo-mod && ./gradlew test --tests '*GoalDodgeProjectilesTest' --tests '*ProjectileWallPlannerTest' --offline --no-daemon --max-workers=2 --console=plain --no-build-cache)
(cd nilo-mod && ./nilo testar --offline --no-daemon --max-workers=2 --console=plain --no-build-cache)
git diff --check
git diff --cached --check
```

Executar os testes focados pertinentes ao lote, além dos controles necessários. Se uma classe GameTest nova for criada, confirmar seu registro em `nilo-mod/src/gametest/resources/fabric.mod.json`. Conferir os XML em `nilo-mod/build/test-results/test/` e o encerramento do servidor em `nilo-mod/build/run/gameTestNormal/logs/latest.log`. Preservar os logs anteriores e isolar apenas mundos descartáveis de teste. Não alterar o perfil pessoal, as distribuições instaladas nem a versão. Se mudar o painel, validar também os testes Python da equipe.

**Separação de entregas.** Validar e fazer o commit local somente da 1.1B.1, seletivamente, incluindo o novo arquivo. Confirmar com `git show --stat HEAD`, `git status -sb --untracked-files=all` e o conteúdo do commit. Atualizar o planejamento e trabalhar na 1.1C em seguida, deixando essas alterações posteriores para revisão. Cada lote deve dizer o que mudou de comportamento, como reproduzir e quais evidências sobreviveram. Sem push.

### 11.2 Formato de atualização por pendência

| Campo | Preencher ao trabalhar |
|---|---|
| ID e estado | A investigar, reproduzido, em correção, validado localmente, consolidado ou decisão do jogador |
| Revisão e ambiente | Hash, mudanças locais relevantes, JDK, hashes dos JARs, tipo de mundo, semente e taxa de ticks |
| Antes | Caso mínimo, resultado esperado, resultado observado e controle positivo |
| Mudança | Arquivos, regra alterada, riscos e comportamento que precisa permanecer |
| Depois | Testes focados e completos, contagens, falhas, repetições, resultado físico e custo se medido |
| Retomada | Próximo passo executável, hipótese que falta confirmar e decisão real em aberto |

**Pronto para revisão da 1.1C** quando o orçamento só for usado em início efetivo, o saldo sobreviver às interrupções, os controles positivos e negativos de progresso passarem, o suporte e as ferramentas forem revalidados no servidor e os episódios de minério ignorado e parada prolongada tiverem reprodução ou investigação documentada. Um item sem causa comprovada permanece explicitamente aberto. O primeiro lote de orçamento sozinho não encerra a fase.

## 12. Auditoria isolada de desempenho e arquitetura · 25/12/2026

**Conclusão para quem retomar a 1.1E.** A primeira intervenção a experimentar é limitar o conjunto de posições **antes** de cada publicação do scanner e eliminar a reconstrução integral a cada tick. Na versão medida, a publicação parcial entrega centenas de milhares de posições ao servidor e a busca próxima as copia repetidamente. Reduzir apenas o cubo de 4.624 posições deixaria a outra fonte de custo intacta.

**Para a 1.1C em andamento**, ver AU2 sobre seleção de ferramentas e AU3 sobre coordenadas negativas. São descobertas da auditoria para orientar testes. Não juntar essas mudanças ao commit da 1.1B.1. Este registro acrescenta evidências às pendências E1, E2, E3, E5 e C4. A auditoria não implementou correções de produção.

### 12.1 Método e limites das medidas

- Referência isolada em `5864c80f392fb360181fa0ee1650729a6b1b4ca7` com a árvore local da 1.1B.1, inclusive o teste novo. 1.051 arquivos copiados sem vínculo físico com a origem e um JAR do fork identificado por SHA-256 `c19e8c96a2616544721acd8da939b86970bd20e9ec62898a781cd3d64af7a463`. Os 1.052 checksums foram conferidos de novo depois do laboratório. Nenhuma alteração no código do Neon.
- Três processos de GameTest concluídos com sucesso, com três mundos descartáveis diferentes. Um cenário de auditoria por processo, para **um Nilo** com dono simulado, defesa ligada, iluminação e desvios incidentais de minério desligados. A entidade permaneceu viva. Na caminhada foram observadas de quatro a cinco chegadas ao destino alternado por janela. Isso controla se houve movimento. Não avalia a capacidade de concluir uma expedição.
- Cada processo teve 550 ticks iniciais de aquecimento do motor. Houve 12 janelas de 200 ticks, com 80 de estabilização antes de cada uma. Quatro condições, cada uma repetida três vezes em ordem variada. Piso plano em espera ativa, a mesma espera com diagnóstico detalhado, corredor com paredes densas de pedra e caminhada alternada. Total de **7.200 ticks medidos**. O terreno, a geração do mundo e a fase da varredura de fundo variam. Não interpretar diferenças entre rodadas como melhorias nem comparar o efeito do diagnóstico exclusivamente pelo tempo total.
- JDK 21, Gradle offline com cache separado e prioridade baixa, um trabalhador de compilação, JVM do teste com três processadores lógicos visíveis e heap máximo de 1.500 MiB. Java Flight Recorder com amostragem de execução e de alocação, mais medições diretas por mixins exclusivos de GameTest. As sondas não trocam o algoritmo. R1 mede as etapas. R2 soma os tamanhos por tipo. R3 acompanha também a origem do sinal de publicação. O servidor emite um aviso de ausência de data fixer para `custom_fishing_bobber` durante a inicialização. Não impediu os ensaios.
- Tempos obtidos com relógio monotônico na thread do servidor. Incluem esperas, pausas e efeito da instrumentação. Bytes obtidos pelo contador de alocações da thread. A alocação inclui objetos temporários e não comprova vazamento ou pressão permanente no heap. Os tempos são inclusivos. Não somar pai e filho, como scanner e busca próxima. O denominador é o intervalo de `NiloEntity.tick`, não o servidor inteiro. O trabalho em segundo plano aparece à parte nas amostras do JFR.
- O servidor de GameTest avança em ritmo próprio. Não converter estes resultados em FPS, TPS, tempo em produção, limite de Nilos ou percentual de ganho garantido. Não foram repetidos os 369 testes funcionais do marco anterior. Ainda faltam cenário sem Nilo, grupo de Nilos, mineração real, combate, cliente, cargas prolongadas e comparação controlada depois de uma correção.

| Medida por processo | R1 | R2 | R3 |
|---|---:|---:|---:|
| Fração acumulada do tempo da entidade dentro de BlockScanner.tick | 95,26% | 95,72% | 96,28% |
| Fração acumulada dos bytes alocados nesse intervalo | 99,39% | 99,40% | 99,41% |
| Mediana do scanner | 0,80 ms | 0,66 ms | 1,02 ms |
| p95 do scanner | 17,09 ms | 28,01 ms | 39,08 ms |
| Ticks da entidade que passaram de 50 ms, em 2.400 | 24 | 44 | 74 |
| Tempo de recordPhaseIfChanged dentro da entidade | 0,50% | 0,43% | 0,56% |
| Tempo de copyEngineToBag dentro da entidade | 0,022% | 0,015% | 0,011% |

O p95 é o tempo que cobre 95% das amostras ordenadas. O contraste com a mediana indica picos intermitentes. Uma média única esconde a frequência e a intensidade desses picos. Os dois últimos métodos representam apenas partes do diagnóstico e do inventário. `copyEngineToBag` foi chamado exatamente duas vezes por tick em média neste ensaio, 14.400 chamadas somadas. Não há razão de desempenho aqui para remover proteções de inventário sem investigar cenários de transferência real.

### 12.2 AU1 · Publicação parcial sem o limite por tipo e cópia repetida

**Evidência medida, prioridade alta.** `P/commands/BlockScanner.java` é chamado por `P/PlayerEngineController.serverTick`. A sequência observada tem duas etapas de custo independentes.

1. `scanChunk`, linhas 441–475, acrescenta posições a conjuntos por bloco. Os chunks próximos podem ultrapassar a condição de tamanho aplicada aos demais. A busca começa nos chunks prioritários.
2. `rescan`, linhas 356–414, sinaliza disponibilidade ao passar da distância Manhattan 2, antes de aplicar `getFirstFewPositions` aos conjuntos do resultado final. O sinal aponta para dados que continuam sendo preenchidos. O limite de 40 por tipo é aplicado ao final.
3. `publishSnapshot`, linhas 264–276, clona os conjuntos para `cachedScannedBlocks`. O servidor pode receber os conjuntos parciais ainda grandes. O fato de o sinal ser publicado sob um bloqueio não limita o número de entradas nem congela o conteúdo no instante do sinal.
4. `scanCloseBlocks`, linhas 314–354, começa limpando e preenchendo `trackedBlocks` a partir dessa cópia por meio de `clear` e `addAll`. Repete isso inclusive em ticks sem nova publicação. Depois ainda varre o cubo local e seleciona posições por distância. A lista unificada pode legítima e temporariamente ter mais de 40 entradas por tipo por juntar fontes. O excesso foi medido diretamente em **cachedScannedBlocks**, antes dessa união.
5. Em `tick`, linhas 287–309, também pode haver uma segunda publicação no mesmo tick. Na R3 foram cinco ticks com duas chamadas. O efeito deve ser coberto pelo teste de regressão.

**Tamanho e custo quando não houve publicação no tick.** As duas condições apareceram nas 12 janelas de cada rodada instrumentada. O limite diz respeito ao maior conjunto de um único tipo. A coluna de posições é a mediana do total no cache publicado. As demais medianas se referem exclusivamente a `scanCloseBlocks`.

| Rodada e condição | Ticks | Posições em cache | Tempo mediano | Alocação mediana por chamada |
|---|---:|---:|---:|---:|
| R2 até 40 por tipo | 2.204 | 1.932 | 0,638 ms | 0,210 MiB |
| R2 acima de 40 | 152 | 630.738 | 28,162 ms | 26,498 MiB |
| R3 até 40 por tipo | 2.043 | 2.070 | 0,950 ms | 0,214 MiB |
| R3 acima de 40 | 286 | 450.287 | 16,453 ms | 13,898 MiB |

Na R2 o pico foi de 653.854 entradas totais e até 344.907 para um tipo. Na R3, 34 ticks de publicação com o último sinal parcial tinham entre 449.679 e 499.930 entradas. Todos excederam o limite por tipo. Os 37 ticks de publicação com o último sinal final ficaram em 2.070 entradas e dentro do limite por tipo. Em dois casos a contagem no momento da publicação parcial diferiu da contagem no sinal. A sonda registra o último sinal observado e o tamanho real da cópia. Não havia identificador de versão no código medido.

**Exemplo da R3, janela 10.** Com o Nilo parado, a amostra 2.056 começou com 2.070 entradas. O sinal parcial foi observado com 450.330 e o cache publicado chegou a 499.930. O tick da entidade levou 85,9 ms. Nas dez amostras seguintes não houve publicação e a busca próxima ainda alocou cerca de 15,41 MiB por tick. Na 2.067 chegou a lista final. Na 2.068 o tempo da entidade voltou a 0,89 ms. Na R3, os 357 ticks com publicação ou cache acima do limite concentraram 83,6% do tempo acumulado do scanner.

O JFR reforça a localização. Na R3, 1.598 das 2.182 amostras de execução da thread principal nas janelas foram classificadas em `scanCloseBlocks`, e 273 em `publishSnapshot`. Entre os objetos amostrados em pilhas do scanner apareceram 1.934 eventos de `HashMap$Node`. São eventos amostrados, não contagens de todos os objetos nem percentuais ponderados por bytes. A observação justifica atacar a cópia primeiro, sem descartar o custo da varredura local e da busca em segundo plano.

**Estratégia para a próxima etapa, ainda não implementada.**

1. Criar um teste determinístico com muitos blocos comuns e um recurso raro. Suspender no laboratório o avanço do produtor depois da região prioritária e antes do corte final. Confirmar que o consumidor vê uma lista excessiva na versão atual. Testar o caso em que o sinal final chega antes de o parcial ser consumido.
2. Experimentalmente, publicar resultados parciais e finais já limitados e independentes do conjunto em construção. Preservar os melhores candidatos conforme a heurística e considerar o melhor conjunto global. Evitar copiar centenas de milhares de posições no servidor apenas para reduzi-las em seguida. Comparar também uma prova sem resultado parcial, medindo o atraso até o primeiro recurso descoberto.
3. Manter um identificador de geração para missão, dimensão e consulta. Consumir no máximo uma nova versão relevante por tick. Manter separados os candidatos regionais, dados locais e alterações recentes. Revisar os acessos que esperam conjuntos mutáveis e a remoção de tipos ausentes na nova versão. Não alterar uma coleção já publicada. Revalidar estado, disponibilidade e permissões no servidor.
4. Tratar E1 separadamente. Reduzir o cache publicado não torna seguro ler chunks vivos fora da thread do servidor. Medir uma captura em lotes pelo servidor e classificação sobre dados independentes. Só depois avaliar busca incremental das 4.624 posições.
5. **Aceite funcional** — todas as versões publicadas respeitam o limite do cache regional, nenhum resultado antigo reaparece após troca de dimensão, há descoberta do minério raro e atualização quando outro jogador remove ou coloca um bloco. Manter o acesso próximo e a rota válida. Nenhum carregamento forçado para consultar região indisponível.
6. **Aceite de desempenho** — repetir com o mesmo mundo inicial e cenário em pares, coletar p50, p95, p99, alocações e tempo até o recurso útil. Conferir ticks sem publicação e com publicação separadamente. Exigir a eliminação do caminho que reconstrói conjuntos gigantes nos ticks intermediários. Registrar o resultado negativo caso o custo apenas migre para outra etapa. O teste A/B da correção ainda está pendente.

### 12.3 AU2 · Efeitos durante a escolha da tarefa

**Leitura estrutural e inspeção manual.** O parser do JDK percorreu 736 arquivos Java de produção em `nilo-mod/src/main/java` e `playerengine/common/src/main/java`. Encontrou 67 declarações de primeiro nível no primeiro conjunto e 669 no segundo. Nove das 67 tinham importações explícitas do motor. Não houve importação explícita do Nilo no conjunto common do motor. Não é prova de ausência de dependências indiretas, reflexão ou acoplamento de comportamento.

Além dos dois casos já conhecidos de `EngineOre` e `EngineTorchRestock`, encontrei sete cadeias do fork com chamadas diretas a pelo menos uma das operações procuradas em `getPriority`. Elas são instanciadas por `PlayerEngineController`. O seletor em `P/tasks/base/TaskRunner.java:24–60` consulta os candidatos antes de executar o vencedor. A presença da chamada é confirmada. Os conflitos abaixo precisam de testes de disputa antes de qualquer mudança.

| Fonte em P/chains | Efeito a conferir | Prova recomendada |
|---|---|---|
| PlayerInteractionFixChain.java:46–118 | Pode equipar ferramenta, liberar agachamento, atualizar inventário e clicar em slots ou fora da janela, mesmo retornando prioridade negativa infinita. Seu onTick é vazio. | Cruzar quebra, ferramenta nos slots 0–8 ou 9+, cursor ocupado, bolsa cheia e defesa concorrente. Comparar equipamento, cursor, chão, reservas e cancelamento. |
| WorldSurvivalChain.java:44–60 e 139–153 | Controla salto ao evitar afogamento e instala tarefas de fuga. | Provocar afogamento com outro candidato vencedor. Confirmar sobrevivência, tempo de resposta e liberação do comando ao sair da água. |
| MLGBucketFallChain.java:37–114 | Pode instalar tarefa de balde e pressionar ou liberar uso durante a avaliação. | Queda com cobertura concorrente, pausa de interação de outra ação e cancelamento. Medir dano e posse do controle depois da aterrissagem. |
| FoodChain.java:140–217 | Pode trocar ou limpar tarefa de obtenção de comida. | Fome, combate e retorno à refeição. Checar itens, tentativa e retomada da missão original. |
| ForceEquipShieldArmorChain.java:66–69 | Pode preparar equipamento antes da escolha final. | Confrontar prioridade de defesa com troca de armadura. Medir item efetivamente equipado e proteção do item de entrega. |
| PlayerDefenseChain.java:136–166 | Pode alterar alvo e instalar uma tarefa contra jogador. | Verificar as permissões de defesa, alvo desaparecido ou indisponível e preservação da ordem do dono. Usar entidades simuladas. |
| UnstuckChain.java:36–112 | Pode propor instalação de fuga, destruição ou deslocamento. | Travamento junto a apoio obrigatório, veto de quebra e perigo simultâneo. Conferir que o piso permanece e a ordem válida pode prosseguir. |

**Indicação para a 1.1C.** Seguir `PlayerInteractionFixChain` → `StorageHelper.getBestToolSlot` → `ToolSet.getBestSlotInInventory` → `forceEquipItem`. O método auxiliar pede busca no inventário inteiro, e a correção de interação compara o tipo dos itens antes de tentar a troca. Incluir duas picaretas do mesmo tipo com desgastes ou componentes diferentes. Registrar o slot na proposta e na execução. O caminho existe, mas não sabemos se explica a queda para madeira na expedição histórica.

**Como corrigir sem perder segurança.** Classificar cada ação como proposta exclusiva, proteção que precisa coexistir com outra ação ou manutenção de inventário. Uma ação exclusiva só adquire recursos ao vencer e revalidar. Uma proteção urgente pode exigir um passo explícito executado uma vez por tick, com proprietário do comando, regra de conflito e limpeza. Mover indiscriminadamente tudo para o vencedor poderia impedir o Nilo de saltar para respirar. Tratar um caso por vez com controles de sobrevivência e conservação.

### 12.4 AU3 · Registro de exploração em coordenadas negativas

**Erro de conversão reproduzido em prova aritmética.** Em `P/trackers/CacheTracker.java:16–24`, X e Z são convertidos em inteiros por truncamento. `P/automaton/cache/WorldData.java:83–91` converte blocos para chunks com deslocamento de quatro bits. `P/automaton/process/ExploreProcess.java:197–206` consulta o conjunto para classificar áreas já exploradas. O truncamento difere do piso em coordenadas negativas fracionárias, o que muda o chunk em certos limites.

| Posição em um eixo | Chunk registrado pela fórmula atual | Chunk que contém a posição |
|---:|---:|---:|
| −32,5 | −2 | −3 |
| −16,25 | −1 | −2 |
| −16,0 | −1 | −1 |
| −0,5 | 0 | −1 |
| 15,99 | 0 | 0 |
| 16,0 | 1 | 1 |

A prova executou as expressões extraídas dos fontes em Java, variando ambos os eixos em 11 casos escolhidos. Três divergiram. Não é uma taxa estimada para o jogo. Falta observar o efeito na navegação. Usar a posição de bloco da entidade ou piso matemático em ambos os eixos. Testar as bordas em X e Z independentemente, registrar antes da passagem, aguardar atualização e conferir se o chunk vizinho ainda não visitado permanece disponível. A amostragem do CacheTracker usa relógio monotônico de um segundo. O scanner usa outro temporizador. Não assumir equivalência entre 20 ticks acelerados e um segundo de relógio.

### 12.5 AU4 · Ordem recomendada das extrações

| Classe | Campos diretos | Métodos e construtores com corpo | Maior método e extensão aproximada |
|---|---:|---:|---|
| BeatMinecraftTask | 62 | 54 | onTick, 581 linhas |
| EngineTask | 54 | 49 | recordPhaseIfChanged, 101 linhas |
| NiloEntity | 47 | 85 | customServerAiStep, 65 linhas |
| MobDefenseChain | 22 | 38 | observeAndPropose, 156 linhas |
| EngineOre | 20 | 9 | getPriority, 101 linhas |
| BlockScanner | 17 | 33 | rescan, 61 linhas |

As contagens se referem à declaração externa e excluem membros de classes aninhadas. Tamanho orienta a investigação. A prioridade do scanner vem das medições. A de EngineOre vem da falha reproduzida. Para a missão de portal, isolar o estado compartilhado E4 antes de dividir o método maior. Em EngineTask, extrair apresentação e observação após estabilizar o critério de progresso. Em NiloEntity, preservar a ordem de atualização e suspensão. Não antecipar uma refatoração da mochila por motivo de velocidade com estes dados.

### 12.6 Retomada e artefatos

As evidências brutas da auditoria (CSVs por tick/janela, resumos JFR, inventário estrutural e sondas do laboratório) ficam fora do repositório versionado; este documento incorpora as conclusões e métricas consolidadas (`AU1–AU4`). Não foi incorporado ao mod. Se o guia já tiver sido copiado para o repositório por outro agente, transportar apenas os registros AU1–AU4 e suas evidências, preservando o estado atualizado dos demais itens.

**Encerramento desta seção** — auditoria de desempenho e arquitetura concluída para os cenários descritos. Não houve implementação de otimizações, mudanças de produção ou ensaio multiplayer. A etapa seguinte é investigar concorrência e isolamento entre agentes em outra sessão. Depois, experimentar a correção do scanner com uma comparação controlada.

## 13. Isolamento de missões · laboratório da Astra · 25/12/2026

### 13.1 E4 · uma segunda missão substitui a busca da primeira

**Reprodução.** No laboratório `work/isolamento-nilo`, sobre a referência da §12 e JAR `c19e8c96…`, o controle com uma missão passou. Com dois donos simulados de UUIDs distintos e dois Nilos, `EngineIsolationGameTests.portalPair` falhou no mesmo tick. O arquivo `antes.log` registra `stable=false shared=true syntheticLeak=true stableAfterCancel=false`. A referência que A lia antes de iniciar B foi substituída. A e B passaram a ler o mesmo objeto. Cancelar B pela ordem normal não devolveu o objeto antigo a A. O dono, o mundo, o controlador e a contagem do item marcador de A continuaram corretos.

**Por que importa.** `EngineCommands` cria a raiz via `runEngine`. O construtor de `BeatMinecraftTask` atribui uma nova `GoToStrongholdPortalTask` ao campo estático. Essa tarefa guarda as coordenadas da fortaleza e a busca que triangula sua posição. Na base estudada, a raiz consulta a atividade da busca na linha 1189 e pode devolver a referência nas linhas 1441 e 1550. Uma subtarefa que já estava em execução também pode estar retida por `Task.sub`. A prova de substituição por si só não demonstra qual caminho o personagem vai seguir.

**Limite da prova.** Para testar `openingEndPortal`, um estímulo controlado escreveu o indicador de B por reflexão e restaurou o valor em `finally`. A leitura em A mudou junto. Na linha 1058 esse indicador participa da decisão de trocar o olho do End por uma arma. Ainda falta observar essa ação em jogo normal. Não foi demonstrado teleporte errado, perda de itens ou troca de dono.

### 13.2 E4 · correção experimental e verificação

| Cenário | JAR da auditoria | JAR com os dois campos por missão |
|---|---|---|
| Só A | Passou | Passou |
| A inicia antes de B, ambos no Overworld | Falhou | Passou |
| B inicia antes de A, ambos no Overworld | Falhou | Passou |
| A no Overworld inicia antes de B no Nether | Falhou | Passou |
| B no Nether inicia antes de A no Overworld | Falhou | Passou |

A ordem de cancelamento foi sempre encerrar o segundo e conferir o primeiro. Nos quatro pares, o segundo perdeu seu comando de agachar e seu ouvinte de diagnóstico. O primeiro manteve o comando de salto e seu próprio ouvinte. Os marcadores de maçã e cenoura permaneceram nas respectivas mochilas. Isso já acontecia na base inicial. O defeito demonstrado foi o compartilhamento da busca e do indicador. Os quatro pares corrigidos registraram `stable=true shared=false syntheticLeak=false stableAfterCancel=true`.

**Para revisar.** O patch E4 do laboratório inclui as duas declarações alteradas, a classe de testes e o registro Fabric. Em `BeatMinecraftTask`, a referência da busca ficou `private final`. O indicador mutável passou a pertencer a cada objeto. A configuração carregada pelo servidor permaneceu como estava. Não há alteração de protocolo, formato de mundo ou política do dono ausente. O teste usa reflexão sobre nomes privados do fork, que devem ser atualizados se esses nomes mudarem.

**Repetição.** Partir da raiz da cópia em que existem `playerengine/` e `nilo-mod/`. Verificar primeiro `git apply --check` com o caminho do patch. Se o registro Fabric tiver mudado, incluir a classe uma vez preservando as demais. Para reproduzir a falha, usar primeiro só os dois arquivos de teste com o fork antigo. Recompilar `:fabric:remapJar` após a alteração da raiz e antes da rodada corrigida. No laboratório já preparado, usar `bash repetir.sh portal` e `bash repetir.sh completa`. Logs de referência em `matriz-antes.log`, `fork-e4.log` e `matriz-depois.log`. O diário do laboratório identifica caminhos e hashes. Conferir a integração atual antes de qualquer aplicação.

**Validação completa desta cópia.** `completa-e4.log` terminou com sucesso em 3min06s. Passaram 123 JUnit em 13 relatórios XML, sem ignorados, e 251 GameTests obrigatórios, já incluindo os cinco acima. Na prova de 30 ordens, o número de ouvintes foi de 0 a 0 e a contagem de chunks forçados de 2 a 2. A compilação anterior do fork gerou oito avisos de APIs marcadas para remoção em classes de rede e voz. Nenhum desses avisos apontou para a classe modificada. Essa validação pertence à referência da §12 acrescida do patch. Ela não cobre as mudanças posteriores do Neon.

### 13.3 A3 · qual evento mantém a região carregada

A ordem manual de teste usa uma tarefa que não termina sozinha. Dois donos distintos, cada qual com um Nilo, operam no mesmo chunk. Os itens marcadores são três diamantes e três esmeraldas. O laboratório registra o vínculo de cada dono antes de iniciar a observação. O segundo Nilo continua em serviço enquanto o primeiro perde ou mantém o controle. Para cada evento, o segundo dono fica primeiro perto e em outra execução a aproximadamente 512 blocos. A contagem de jogadores vivos, fora de espectador, a menos de 128 blocos é conferida no momento da leitura.

**Instrumentação.** Em cada caso, após 15 ticks de preparação, observar a ordem, a suspensão, o avanço de `EngineTask.age`, os ticks da entidade, a posição do dono, a mochila e a vida. Comparar a sinalização local de `hasWorkTicket()` com a tabela de tickets do servidor, filtrando pelo objeto `WorkChunks.TICKET` e UUID do Nilo. Registrar a diferença de assinaturas de `EventBus` ao começar, cancelar um e cancelar o último. Observar a perda de controle aos 5 e 170 ticks, depois conferir o estado 12 ticks após o retorno do dono.

**Como evitar dois falsos positivos.** O jogador produzido por `GameTestHelper.makeMockServerPlayerInLevel()` nessa versão devolve falso em `isSpectator()` mesmo quando o modo solicitado muda. Chamar `onDisconnect` diretamente também pula o gancho do Fabric. A versão corrigida usa `ServerPlayer` com conexão local em memória, encerra a conexão pela camada de rede e verifica se os eventos de saída e mudança de mundo de fato chegaram ao Fabric. O log `ciclo-1.log` permanece apenas para diagnóstico.

**Resultados.** Passaram os dez casos da sonda em `ciclo-2.log`. Cada linha da tabela representa duas execuções com o mesmo resultado. A planilha de medições por cenário do laboratório contém as dez leituras aos 170 ticks.

| Evento com o dono A | Ordem de A aos 170 ticks | Avanço de age | Tickets de A | Após retorno |
|---|---|---:|---:|---|
| Morte | Suspensa | 0 | 1 | Retomou após renascer com o mesmo UUID |
| Espectador | Suspensa | 0 | 1 | Retomou ao voltar à sobrevivência |
| Distância de cerca de 512 blocos no mesmo mundo | Ativa | 170 | 1 | Continuou |
| Passagem ao Nether | Encerrada | 0 | 0 | Seguiu encerrada |
| Desconexão pelo canal e retorno com o mesmo UUID | Encerrada | 0 | 0 | Seguiu encerrada |

O Nilo B avançou 170 ticks de missão, com um ticket próprio, em todos os casos. Ambos conservaram seus três itens marcadores e 20 pontos de vida. As duas entidades receberam 170 ticks mesmo durante a suspensão de A. Houve seis assinaturas por controlador. Depois que a primeira ordem terminou, permaneceram seis. Depois da última, zero. A leitura local e a do servidor concordaram. A presença do segundo dono próximo não alterou a tabela.

**Explicação pelo código.** Em `NiloEntity.tick` o ticket é renovado antes de `EngineTask.tick` verificar o controle do dono. A falta de controle suspende a ordem antes do incremento de idade. Já `NiloMod` liga os eventos de desconexão e de mudança de mundo a `NiloBonds.stopPlayerTasks`. Quando o vínculo resolve uma entidade carregada, `leaveWorld` pode encerrar a ordem manual. O código dá tratamento separado a trabalho autônomo. A3 não deve agrupar todas as ausências sob uma única regra.

**Decisão.** Manter a política atual. O teste comprova a existência do ticket e o avanço da entidade. O próprio GameTest e o outro Nilo também mantêm a região ativa. Para medir a dependência exclusiva do ticket, usar um Nilo isolado fora da área do teste, sem observadores, e um controle idêntico sem carregamento. A tarefa de espera não simula combate. Medir exposição a dano, persistência após descarregar e diferenças do modo autônomo antes de propor prazo para soltar a região.

### 13.4 Scanner · troca de mundo e encerramento

Os quatro casos em `scanner-2.log` passaram. A sonda usou Overworld e Nether reais do servidor de teste, nas mesmas coordenadas, com diamante na origem e esmeralda no destino. Uma subclasse do controlador simulou a mudança de mundo e de entidade informada ao scanner. Para testar uma consulta pendente, a sonda reteve o bloqueio usado pelo scanner na publicação até pedir a troca ou o encerramento. Para testar o outro momento, aguardou o resultado pronto antes da ação.

| Momento | Troca de mundo | Encerramento |
|---|---|---|
| Busca ainda em curso | Nenhum diamante antigo publicado | Sem nova publicação ou dados retidos nos mapas verificados |
| Resultado pronto, antes do consumo | Nenhum diamante antigo publicado | Sem nova publicação ou dados retidos nos mapas verificados |

Nas duas trocas, a consulta encontrou a esmeralda na posição correta. Depois de removê-la no servidor, a consulta deixou de devolvê-la. Ao colocar ouro e publicar o evento de teste, o scanner passou a reconhecê-lo. As assinaturas ativas voltaram ao valor inicial. A primeira montagem (`scanner-1.log`) tinha um prazo curto e não verificava se o chunk de destino recebia ticks. A repetição exigiu essa condição e conferiu o bloco do destino antes da busca.

A prova cobre essas quatro sequências. Ela não demonstra que toda leitura concorrente de chunks vivos seja segura, nem mede o custo de publicação. O evento de colocação foi injetado. A passagem física de um jogador por um portal e o efeito de uma quebra simultânea durante uma varredura continuam sem prova. Nenhum código de produção do scanner foi alterado.

### 13.5 A3 · duas regiões remotas e seis ouvintes residuais

**Resultado que exige investigação.** Em `remote-2.log`, o GameTest isolado chegou à última verificação e falhou. Havia zero ouvintes ativos no início, doze após descarregar o controle e seis depois de cancelar a missão que ainda estava carregada. Em §13.3 uma missão ativa correspondeu a seis ouvintes. A hipótese é que o controlador da entidade descarregada tenha permanecido inscrito. Esta medição não identifica os objetos retidos nem comprova um vazamento permanente. A suíte de 251 GameTests não inclui esta sonda posterior.

**Montagem.** `remotesrc/br/com/joaovt/nilo/world/EngineRemoteProbe.java` usa dois Nilos a 512 blocos da estrutura em sentidos opostos, em mundo descartável. A usa carregamento de região pelo Nilo e B usa a mesma política com `loadChunks=false`. A preparação força temporariamente ambas as regiões. A primeira tentativa com 22 ticks fixos não garantiu atividade nos dois lados. Na segunda, a sonda esperou pelo menos dez ticks ativos por missão e confirmou um ticket em A e zero em B. A havia avançado 713 ticks e B, 10. Os resultados abaixo medem apenas a diferença após matar os dois donos simulados e soltar a preparação. Aos 170 ticks, nenhum jogador estava a menos de 256 blocos dos Nilos.

| Medida após liberar a preparação | A com ticket | B sem ticket |
|---|---|---|
| Ticks de entidade aos 170 e 310 | 170 e 310 | 0 e 0 na instância original |
| Avanço de idade da missão | 0, suspensa | 0, entidade descarregada |
| Estado da região | Carregada, um ticket | Descarregada, zero tickets |
| Retorno | Retomou após renascimento do dono e liberou o ticket ao cancelar | A recarga criou outra instância com o mesmo UUID, o vínculo e os três diamantes. A ordem manual estava inativa |

Um dano genérico de teste aos 170 ticks foi aceito por A. A vida caiu de 20 para 17 e estava em 20 na leitura dos 310 ticks. Suspender a missão não concedeu imunidade. Não houve combate real. O teste não mediu a causa da recuperação de vida.

**Quando a pausa terminar.** Antes de mudar a política de tickets, repetir a sonda no laboratório com uma leitura tardia dos ouvintes e identificação das assinaturas por controlador. Conferir a ordem entre `ServerEntityEvents.ENTITY_UNLOAD`, `NiloEntity.updateBond`, `getRemovalReason()`, `clearWork`, `EngineTask.stop` e `PlayerEngineController.stop`. O objeto antigo de B ainda indicava `collecting() == true` com `UNLOADED_TO_CHUNK`. Verificar se o motivo já está disponível na hora do evento. Separar a liberação dos recursos de execução da persistência das missões autônomas. Exigir que o total de assinaturas volte à linha de base, que as assinaturas do outro Nilo sobrevivam até seu encerramento e que os itens e o vínculo persistam sem duplicação. Comando local de reprodução a partir de `work/isolamento-nilo` — `bash repetir.sh remote > remote-3.log 2>&1`. Nenhuma correção dessa falha foi aplicada.


## 14. Confirmação em cenário real

### 14.1 O que conta como evidência

- **Teste controlado** para observar uma decisão específica. Registrar quais condições foram impostas, incluindo vida, inventário, alvo, mira e obstáculos. Um teste com IA desligada não demonstra que o inimigo detectou o Nilo.
- **Encontro em terreno natural** para verificar o comportamento completo. Usar cópia descartável, terreno gerado pelo jogo, equipamento de uma missão normal e inimigos com IA ativa. Dar uma ordem normal ao Nilo. Aguardar o encontro sem forçar o alvo, o disparo, a fuga ou a cobertura. Se o inimigo for colocado manualmente, informar e classificar o encontro como preparado. Se não houver contato, registrar como inconclusivo.
- **Expedição de referência** para verificar a missão completa depois da segurança do scanner. Retomar a semente `109467310836404550` e as condições da seção 10. Registrar a velocidade e as alterações do jogador. Separar o encontro com a bruxa da morte por esqueleto.

### 14.2 Próximas observações

Aplicar primeiro o protocolo TESTES-COM-JOAO.md. Confirmar o espectador apenas na etapa de observação. Registrar em separado as intervenções de João controlando a conta dona na etapa participativa. Guardar um trecho anterior ao encontro e continuar até a retomada útil da ordem, morte ou limite de observação registrado. Distinguir um combate ainda em curso de uma fuga concluída.

| Cenário | Evidência a registrar | O que falta demonstrar |
|---|---|---|
| Arqueiro em campo aberto, floresta e caverna | Alvo escolhido pelo inimigo, visão, autoria dos disparos, trajetória dos dois, dano, blocos usados, cobertura e tempo sob ameaça | Sair da linha de tiro ou neutralizar a ameaça, evitar reexposição imediata e retomar a missão com segurança |
| Mineração perto de desníveis ou lava | Pés, suporte, alvo, motivo da recusa, ferramenta, desgaste e item recolhido | Encontrar acesso seguro ou desistir com motivo. Revalidar ao voltar de uma interrupção |
| Vários minérios atrás de uma barreira | Sequência de alvos e avanços, tempo ativo e pausado, alternativas acessíveis | Descobrir a causa da parada histórica e evitar alternância indefinida sem ganho |
| Subida no escuro | Responsável por cada colocação ou quebra, iluminação, materiais e reposição | Preservar apoios, manter iluminação e avançar sem repetir trabalho |

Para cada cenário, anotar o resultado observado, a versão e as condições iniciais. Informar tanto deslocamento a partir da origem quanto distância ao perseguidor. Repetir o mesmo caso após corrigir o código e conferir outro terreno para evitar uma solução que só funcione em uma arena.

## 15. Correções integradas e limites das provas · 25/12/2026

Base `c29d2d4`. O commit `c62cf43` reúne scanner, isolamento e descarregamento. O commit `ae8ecc3` completa o código validado com mineração, defesa e iluminação. O teste em terreno natural continua pendente. Se já houver uma rodada em `c29d2d4`, separar seus resultados e repetir os encontros na versão nova.

- **C2, C6, C3 e C4**. A escavação protege as colunas que o corpo ocupa na borda e verifica a estabilidade acima do espaço lateral. Ao recusar um minério, tentar outra frente antes de insistir em vizinhos imediatos quando houver alternativa. O resumo de rejeição agora inclui uma posição, item e motivo, priorizando ferro. Rota e execução consideram a ferramenta capaz de colher mesmo fora da barra. A prova coletou ferro e confirmou o desgaste da picareta correta no inventário. Continuam em aberto o diagnóstico da parada histórica de 880 ticks, a reposição após quebra em expedição e a decisão de permitir novos acessos abaixo dos pés.
- **B2 e iluminação**. Uma fuga de zumbi abriu a parede e levou o Nilo da arena elevada até a água. O recuo agora busca distância horizontal, evita construção e veta escavação no servidor durante a fuga. Confirmar em cavernas se a restrição impede saída útil. A iluminação evita ocupação de apoios planejados. A tarefa vencedora passa a controlar a fabricação com a receita ativa, limite de 20 como meta e reserva de carvão. Verificar modpacks, sobras, receitas alteradas e subida real. Os testes de saldo de fabricação usam área iluminada para separar o consumo de tochas por colocação.
- **E1, AU1 e AU3**. O scanner regional agora processa no servidor até quatro seções não vazias por chamada. Limita cada tipo a 40 posições antes de publicar. A busca local revalida ao se deslocar e em até quatro ticks parado. Consultas filtram blocos removidos. A exploração registra coordenadas negativas pelo bloco ocupado. Conferidos recurso raro, troca de mundo, descarte, cancelamento e borda negativa. As sondas de troca usam mundos reais com mudança simulada de contexto. Falta medir passagem física e custo com grupos.
- **E4 e descarregamento**. A busca do portal e seu indicador de abertura agora pertencem a cada missão. As cinco combinações isoladas passaram. Na sonda remota, após descarregar e cancelar, a contagem de ouvintes residuais caiu de seis para zero. A outra missão retomou e o inventário recarregado manteve os três diamantes. A política de retenção A3 permanece a mesma.

**Medição exploratória**. Em 2.400 amostras com um Nilo e motor ativo, a mediana do scanner foi 0,698 ms, p95 de 1,314 ms, p99 de 1,877 ms e máximo de 40 posições por tipo no cache regional. A série histórica usada como referência teve p95 de 39,358 ms. Os mundos e revisões diferem. Repetir com carga pareada e 0, 1, 3, 5 e 10 Nilos antes de generalizar.

**Validação**. JDK 21, Gradle offline. Usar `./gradlew :fabric:remapJar` no fork antes de `./nilo testar` em `nilo-mod`. Na rodada focada final passaram 27 casos, incluindo cinco repetições do retorno à bancada após combate. Na suíte completa passaram os 132 testes JUnit, sem pulos, e todos os 274 GameTests obrigatórios. Também passaram os 10 testes do painel com `python3 -B -m unittest equipe.test_painel equipe.test_edicao` em `nilo-mod`.

**Próximas verificações**. Primeiro, observar a detecção, o tiro, a perda de alvo e a retomada da ordem com o cliente visível. Depois, registrar na expedição longa a última ação útil antes de cada pausa, as mudanças de alvo, os itens obtidos, o desgaste e o saldo de tochas. Para a etapa de arquitetura, medir a sincronização da mochila e separar decisões de alterações de inventário antes de dividir classes. Recuperação dos itens após morte continua na 1.2.

## 16. Chat, participação e evolução do projeto · 25/12/2026

O código `1238266` sobre `99a8632` preserva o painel e acrescenta um menu de comandos com dez categorias. Consultas novas de mochila e equipamento leem o estado do servidor. A barra de ação usa inscrição temporária por dono e entidade, reavaliada a cada vinte ticks sem carregar regiões. Para observar o motor, o comando `/nilo agora` reaproveita ação, ameaça e decisão já amostradas. O usuário precisa confirmar com Enter os atalhos de missão, escavação e edição de fila.

**Validação técnica.** Reconstruído o PlayerEngine e executado `./nilo testar` em cópia de `99a8632` com o chat. Passaram 132 JUnit e 278 GameTests. O primeiro teste de autorização usou um jogador simulado que ignora a troca para espectador. A regressão corrigida cria ServerPlayer com conexão embutida e exige a troca de modo antes de verificar as recusas. Cinco casos focados passaram. Os testes cobrem a sintaxe dos links, comandos de movimento, preservação da entidade e mochila, leitura, assinatura e autorização. Não atestam a renderização dos botões ou o comportamento em terreno natural.

**Próximos passos.** Seguir TESTES-COM-JOAO.md. Verificar com João a largura do chat, o clique de consulta e de sugestão, a ação de Chamar em relevo natural e a leitura da barra. Verificar se o item vestido aparece no cliente e comparar descarte do dono com descarte de terceiro na cópia com os patches da Astra. Confirmar a captura de decisões em tempo real. A barra não exibe porcentagem para todas as missões, nem substitui o monitor completo do laboratório. Ao planejar a HUD, usar um modelo de leitura com unidade e tempo da observação. Não presumir que uma rota ativa equivale a minerar ou que deslocamento prova progresso.

**Dependências em aberto.** Não há nova entrega do Sol nesta rodada. A escolha de floresta e o reconhecimento de árvores maiores continuam pendentes. Conferir `WoodcutTask.chooseTree`, `ForestTree`, `ForestSurvey` e o saldo em `WoodOrder` antes de mexer nos limites. O novo guia de arquitetura descreve um experimento de túnel curto e critérios para expansão, reforma e compatibilidade. Não altera a ordem da 1.1, a política de A3 ou o escopo da 1.2.

### 16.1 Escudo do zero na cópia com coleta e armadura

A validação de compatibilidade usou uma segunda cópia de `99a8632` com os patches de `9dee63e` e `c33c168` seguidos pelas mudanças de código de `1238266`. O fork foi reconstruído nessa cópia. Nenhum dos dois patches de coleta e armadura faz parte do commit do chat.

**Ocorrência.** Na primeira suíte combinada passaram 132 JUnit e 290 de 291 GameTests. Em `EngineGameTests.engineCraftsShieldFromScratch`, o pedido `/nilo motor pegar shield 1` começou sem itens. O teste gera dois carvalhos e uma pequena reserva de pedra, ferro e carvão numa plataforma elevada. No limite de 4.500 ticks havia zero escudos, estado IDLE no menu e CraftInTableTask com exploração ativa. A origem reportada foi (11242153, 219, −13396127) e a posição final (11242248, 68, −13396168). O Nilo saiu da área preparada. Não há evidência suficiente para concluir em que momento, qual recurso procurava ou por que escolheu essa rota.

**Controle.** O caso passou na suíte com chat sem os dois patches e passou isoladamente na combinação com os patches, em outro mundo, sem alteração de código ou prazo. Não atribuir a causa à coleta, ao equipamento ou à seleção de árvores sem comparação controlada.

**Reprodução em suíte.** O caso voltou a falhar na segunda suíte completa em mundo novo, após passar isoladamente. Origem (−2801870, 219, −10580601), posição final (−2801855, 218, −10580585). O motor continuava em CraftInTableTask e explorando. O prazo original foi mantido. Tratar como bloqueio da combinação até explicar a divergência. Evitar repetir a suíte apenas para obter uma rodada verde.

**Investigação dirigida.** Preservar o registro antes de reiniciar. Fixar origem, mundo e ordem dos testes, comparar cada patch e capturar a ordem de obtenção de troncos, tábuas, bancada, picareta, minério, combustível e ferro fundido. No primeiro destino fora da plataforma, registrar alvo, motivo de descarte dos recursos locais, estado do scanner e transição de tarefa. Identificar se o escudo faltou por falta de insumo, desvio de navegação, exploração do ambiente externo ou erro de sincronização. Manter o mesmo limite e a prova de escudo real na mochila ou mão secundária. Fazer a prova de campo em terreno natural separadamente.

### 16.2 Outro resultado da segunda suíte combinada

Segunda execução com os mesmos arquivos e outro mundo descartável. Passaram 132 JUnit e 289 de 291 GameTests. Além do escudo, falhou `EngineDiagnosticsPhase11AGameTests.torchPlaceBreakReplaceCycleAndSeparatePickup` em (−2801915, 219, −10580255). A prova esperava pelo menos duas colocações registradas, uma quebra e uma coleta. Observou uma colocação, zero quebras e duas coletas. Isso demonstra uma divergência no histórico. Não basta para afirmar que houve perda de itens. Conferir a posição, a luz e o estado do bloco em cada etapa, saldo, origem do drop e ordenação das observações antes de alterar o comportamento. O teste passou na primeira suíte combinada e no chat sem os patches. O pacote disponibilizado contém apenas o chat sobre a integração.
