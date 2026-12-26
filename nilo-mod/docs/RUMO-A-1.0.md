# Nilo • caminho para a 1.0

A primeira versão jogável deve permitir sair com o Nilo, dar uma ordem, acompanhar o que ele faz, ajudá-lo se preciso e receber o resultado. O primeiro teste de diversão é uma viagem de sobrevivência com um amigo que consegue trabalhar por conta própria e voltar.

Após o [campo C6](C6-CAMPO.md), usar a [revisão de comportamento por modo](REVISAO-COMO-JOGADOR.md) para identificar lacunas e discutir prioridades com João. As cinco fases permanecem em vigor.

## O que entra primeiro (5 fases oficiais)

| Fase | Foco principal | O que o jogador consegue fazer | Critério para avançar |
| --- | --- | --- | --- |
| 1 · Diagnóstico, estabilidade e modpacks | Confiabilidade da base (`0.5.0-alpha.1`). | Entender a ação atual, interrupções, retomadas e mortes (`/nilo motor diagnostico`). Identificar incompatibilidades e medir custo. | GameTests e JUnit estáveis em ambiente limpo, fabricação com e sem interrupção reproduzida, histórico pós-morte recuperável, desempenho comparado e compatibilidade inicial (Fabric mínimo + Fabulously Optimized). |
| 2 · Trabalhador confiável | Pedidos, reservas, inventário e entregas. | Pedir madeira, comida, minérios e equipamento, acompanhar progresso, pausar, cancelar, retomar, aproveitar oportunidades e escolher destino. | Concluir do zero, voltar vivo e entregar a quantidade correta. Com mochila ou baú cheio, explicar a pendência e retomar sem perder itens. |
| 3 · Preparação e sobrevivência | Alimentação preventiva, equipamento e risco. | Ver o Nilo preparar comida, ferramentas, arma, proteção e luz. Trabalhar perto da fornalha e voltar a tempo. Inclui Sobrevivente experimental. | Preparação preventiva sem depender de limites mágicos (os 14 diamantes são só caso de teste). Preservar reservas e retomar após interrupções. |
| 4 · Movimentação e defesa | Travessias, água, iluminação e combate. | Nadar melhor, usar barcos, subir sem conflito de tochas e reagir a ameaças/projéteis com limitações físicas coerentes. | Comparar fuga, cobertura existente, construção e esquiva conforme tempo disponível, efeitos e área de impacto. Verificar mira, alcance, recarga e saída segura. |
| 5 · Experiência jogável e 1.0 | Integração dos modos, UX e modpacks. | Alternar entre Trabalhador e Companheiro (com futura IA assíncrona opcional), missões compostas e modpack de conteúdo mais complexo. | Validar em mundo novo, mundo salvo, cliente e servidor com modpacks, testes prolongados e empacotamento final antes de anunciar a 1.0. |

### Subfases dentro da Fase 1 (sobre `db4ccb3`, preservando as 5 fases oficiais)

A pesquisa externa e o comparativo arquitetural estão documentados em [REVISAO-ARQUITETURA-1.1.md](REVISAO-ARQUITETURA-1.1.md). O registro detalhado de pendências, auditoria isolada (`AU1–AU4`), riscos, dependências e critérios de aceite está em [PENDENCIAS-1.1.md](PENDENCIAS-1.1.md). A sequência oficial antes da Fase 2 é: `1.1A → 1.1B → 1.1B.1 → 1.1C → 1.1D → 1.1E → 1.1E.2 → 1.1F → 1.2`.

| Subfase | Objetivo | Critério verificável de conclusão | Estado |
| --- | --- | --- | --- |
| `1.1A` | Diagnóstico detalhado (original), revisão geral, correções de regressão/auditoria (`A1–A10` e críticos `C1–C4, C6`), pesquisa externa e consolidação da base | Diagnóstico diferenciando proposta derrotada/seleção/execução/resultado físico; regressões críticas aprovadas; suítes JUnit, GameTest e painel Python verdes em mundo limpo; base consolidada em commit local | **Concluída e consolidada (`b69d9ce`)** |
| `1.1B` | Defesa contra projéteis, reação efetiva, interrupção, retomada e separação `observar → propor → escolher → validar → executar → confirmar → atualizar estado` no combate | Regressões `parede → fuga`, flecha em voo, sem apoio/blocos/barra, veto, cobertura válida (+/- coords) e retomada aprovadas; falha reproduzida antes e corrigida depois | **Concluída e consolidada (`5864c80`)** |
| `1.1B.1` | Previsão de projéteis por destino, `EntityTracker` imutável, espera após veto só na execução vencedora, respeito a `alreadyCovered` e `isDodgeProjectiles=false`, centro de bloco em `GoalDodgeProjectiles` | Prova de trajetória e ordem de consulta, regressões JUnit/GameTest verdes (`124/124`, `248/248`, `10/10` Python). Causa estrutural de `B2` registrada em `PENDENCIAS-1.1.md` | **Concluída e consolidada (`6eb658b`)** |
| `1.1C` | Mineração, blocos de apoio, ferramentas, economia de picaretas, oportunidades de minério, progresso útil e orçamento de desvios (`C1–C6`, ver `PENDENCIAS-1.1.md`) | Débito/prazo/blacklist de `EngineOre` somente no início efetivo (sem consumir orçamento ao perder disputa); detecção de estagnação resistente a zigue-zague/troca neutra; regressões de apoio e economia aprovadas | **Em andamento** |
| `1.1D` | Iluminação, conflito de tochas com subida, reposição por demanda, combustível, capacidade e receitas reais | Subida sem ciclo quebra-recoloca tochas; reposição sem loop 1 carvão/4 tochas; respeito a receitas alteradas/ausentes do servidor, reserva e capacidade | Planejada |
| `1.1E` | Perfilagem com JFR ou equivalente, memória temporária, buscas (`BlockScanner`/`EntityTracker`), navegação e diagnóstico | Ensaios comparáveis com 1, 3, 5 e 10 Nilos (aquecimento, repetições, mesma carga e sementes) medindo TPS, custo/tick, p50/p95/p99, alocações e progresso útil antes de otimizar; reações urgentes mantidas a cada tick e decisões menos urgentes avaliadas por intervalo/evento | Planejada |
| `1.1E.2` | Concluir revisão arquitetural e refatorações justificadas | Extrair gradualmente diagnóstico/sincronização de `EngineTask` e necessidades/ciclo de vida de `NiloEntity`; capacidades reutilizáveis entre os 3 modos; decisões Java separáveis da execução Fabric; interfaces apenas onde houver necessidade concreta, sem reescrever o motor ou criar outro cliente | Planejada |
| `1.1F` | Expedições naturais acompanhadas, avaliação integrada, compatibilidade com modpacks e validação do pacote | Expedição natural acompanhada em espectador com evidências completas; validação integrada em Fabric mínimo, Fabulously Optimized e cenário com receitas/conteúdos alterados; pacote validado | Planejada |
| `1.2` | Morte, renascimento e recuperação de itens (**subfase de desenvolvimento após `1.1F` e antes da Fase 2; não altera a versão do mod para `1.2`**) | Registro persistente por vínculo separado de `MissionTrace`, fortalecimento rápido com teto curto, investigação da idade real de `ItemEntity`, recuperação apenas de drops reais autorizados e testes de conservação, persistência e ausência de ciclos de morte | Especificada (sem código nesta rodada) |

#### Especificação da subfase `1.2` — Morte, renascimento e recuperação de itens

- **Registro persistente independente de `MissionTrace`:** gravar por vínculo (fora da memória temporária de `MissionTrace`, que é limpa em `NiloEntity.bind()` e perdida em reinício) um registro contendo identificador único da morte, dimensão, posição, momento, causa, riscos observados, missão interrompida e itens efetivamente derrubados.
- **Unicidade ao renascer:** impedir duplicação da entidade Nilo ou do inventário ao renascer, inclusive após reconexão do dono ou recarga do servidor.
- **Fortalecimento rápido antes do retorno:** comparar risco no local, distância, tempo estimado de viagem e vida útil estimada dos drops; priorizar recursos já disponíveis ou em baú autorizado (comida, arma, escudo e blocos de apoio); impor teto curto de preparo e reavaliar o perigo ao chegar.
- **Idade real dos drops (`ItemEntity`):** investigar quando os itens no chão realmente recebem ticks — considerando modo espectador, chunks descarregados, tickets `WorkChunks`, TPS alterado e modpacks. Tratar `6.000` ticks como referência vanilla a verificar, **nunca** prometendo cinco minutos de relógio real.
- **Conservação estrita:** recuperar somente drops reais disponíveis e autorizados no mundo; **nunca** recriar ou sintetizar itens a partir do registro da morte.
- **Casos obrigatórios de projeto e teste:** mochila cheia, recuperação parcial, itens queimados (lava/fogo) ou recolhidos por terceiros, segunda morte sem sobrescrever/perder controle de forma insegura, troca de dimensão, pedido cancelado pelo dono, limite de tentativas (sem ciclo infinito de mortes), ajuda do dono durante o resgate e retomada segura da missão anterior. Validar com testes automatizados de conservação, persistência entre reinícios e ausência de ciclos de morte.

O Sobrevivente começa como modo experimental de teste. As capacidades de navegação, controle de estoque, defesa e fabricação são comuns aos três modos. Cada modo muda quem escolhe o próximo objetivo. Um pedido explícito prevalece sobre iniciativas opcionais. A segurança pode interromper a execução, preservando a intenção e o saldo.

## Decisões do jogador

**Direção de longo prazo.** Ver [Projetos e arquitetura](PROJETOS-E-ARQUITETURA.md). Casas por estilo e tamanho, minas e túneis expansíveis, reforma de vilas, farms, redstone, personalidade local e compatibilidade entre versões são objetivos graduais. Priorizar o [chat de comandos](COMANDOS-DE-TESTE.md) para experimentar as ações antes de investir na interface gráfica. Usar tarefas locais sem IA obrigatória. A sequência oficial e a recuperação de itens na 1.2 permanecem.

- Construir a pedido do jogador, por iniciativa própria em área autorizada ou para proteção emergencial, respeitando permissões e construções existentes. A base própria depende da missão. Usar prévia para obras ambíguas ou que possam modificar o patrimônio do jogador. Evitar fechar rotas de saída.
- Aproveitar instalações acessíveis de vilas, como bancadas, abrigos e fornalhas. Verificar ocupação e acesso no momento da ação. Usar ou modificar bens do jogador somente com autorização. O acesso a uma estação não concede os itens de outro usuário.
- Coletar excedentes com motivo e espaço. Reavaliar ao encontrar minérios e ao mudar o risco. Preparar ferro ou diamante conforme a oportunidade. Os 14 diamantes do ensaio são um caso de teste. Proteger itens de entrega, usar recursos próprios primeiro e registrar exceções autorizadas. Descartar apenas excedentes comuns permitidos.
- Interromper e retomar com motivo visível. Dormir quando compatível com o mundo e os demais jogadores. Criar objetivos próprios ligados à sobrevivência ou à missão. Medir conclusão e autonomia antes de velocidade.

## Pedidos, erros e correções

Primeiro, usar o painel e comandos conhecidos. A futura conversa livre deve converter o pedido em alvo, quantidade, local, destino e condições de sucesso. Consultar o catálogo de capacidades e os recursos do servidor. Perguntar apenas o detalhe que alteraria o resultado de forma relevante. Se faltar uma habilidade, explicar a limitação antes de iniciar uma obra incompleta.

Exemplo de aceite para “faz um curral com duas vacas ao lado da casa” — validar o local, prever o perímetro e a entrada, reservar a isca, fechar o portão, verificar as duas vacas vivas dentro e manter uma saída para o Nilo. Se entrar apenas uma, informar 1/2 e o impedimento. Uma correção reaproveita o que continua válido. Limitar tentativas e pedir autorização para desfazer blocos alheios. Respostas antigas da IA perdem efeito quando o jogador muda a ordem.

## Compatibilidade com modpacks

Alvo inicial em Minecraft Java 1.21.1, Fabric, Java 21. Validar o fork do PlayerEngine, Fabric API e Architectury sem JARs duplicados. Separar carregamento, conexão, execução de pedidos e persistência. Conferir receitas reais do servidor, tags, capacidade das pilhas, componentes dos itens e proteções. Uma receita ausente deve produzir uma pendência identificável. Começar com Fabulously Optimized e acrescentar um pacote de conteúdo com receitas, minérios e comidas alterados antes da 1.0. Registrar a versão e as alterações de cada ambiente.

## Depois da experiência básica

Testar os objetivos secundários em missão composta explicitamente selecionada. Abrigo utilizável com porta, iluminação, bancada, fornalha e baú. Horta com água, preparo, colheita e replantio. Curral com dois animais protegidos da caça. Acompanhar cada resultado em separado e comparar com a missão de nove peças de diamante em mundo natural. Expandir culturas, barcos, arquitetura livre, beacon e IA assíncrona conforme os resultados. A execução local continua enquanto o modelo responde.

## Coordenação

Começar em AGENTS.md e CONTEXTO.md, conferir a revisão e o estado do Git. A cópia de integração contém nilo-mod e playerengine. Em cada nova rodada, o painel inclui uma cópia de equipe/direcao.md nas instruções dos dois editores. No pedido específico registrar a revisão, o caso, o resultado esperado, os limites de edição e como reproduzir. O coordenador valida alterações entre projetos e registra testes, custo, incertezas e próximo passo.
