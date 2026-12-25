# Modelos e avaliação da equipe

## IA dentro do Minecraft

Helium Low é o primeiro candidato a experimentar no controle do Nilo dentro do jogo. O modelo deve ser configurável. A integração precisa confirmar como acessá-lo e avaliar latência, consumo, comandos válidos, tarefas concluídas e recuperação de falhas num mundo descartável. A presença do modelo em `agy models` confirma a opção na CLI. A disponibilidade para a integração do jogo ainda precisa ser verificada.

## Escolha de agentes para desenvolver

Consulte `agy models`, `agy usage` e `opencode models` antes de abrir uma rodada. Em `equipe/rodadas/<id>/modelos.json`, use o identificador exato do modelo. O painel envia esse identificador para `--model`. Quando o nível vem no identificador, selecione a variante diretamente.

| Família | Variantes listadas no Antigravity | Como avaliar no projeto |
| --- | --- | --- |
| Neon | `gemini-4-neon-{low,medium,high,xhigh}` | Low é a referência inicial para edição com critérios claros. Compare Medium, High e XHigh em casos com múltiplas condições e só mantenha o custo adicional se reduzir retrabalho ou encontrar falhas novas. |
| Carbon | `gemini-4-carbon-{low,medium,high}` | Experimente como segunda opinião em um caso já medido com Neon, com a mesma base e critérios. |
| Hydrogen | `gemini-4-hydrogen-{low,medium,high,xhigh}` | Avalie em tarefas verificáveis antes de atribuir mudanças amplas. |
| Claude Sonnet 5.5 e Opus 5.5 | `claude-sonnet-5-5-{low,medium,high}` e `claude-opus-5-5-{low,medium,high}` | Compare primeiro em uma tarefa com oráculo local e registre também a janela de cota correspondente. |
| Orchestrator Neon e Carbon | `gemini-pro-orchestrator-neon` e `gemini-pro-orchestrator` | Coordenação ou revisão de uma frente grande. Registre quais etapas foram delegadas somente quando houver confirmação. O Neon recusou `--effort high` na rodada 12. Seu esforço efetivo fica como não confirmado. |
| Helium | `gemini-helium-{low,medium,high,xhigh}` | Medium, High e XHigh são candidatos para desenvolvimento e testes quando velocidade e cota importam. A expectativa de que sejam mais rápidos e econômicos que Neon precisa ser confrontada com entrega, tempo e retrabalho na mesma tarefa. Helium Low é o primeiro candidato para o controle do Nilo em jogo. |

O OpenCode usa `opencode/deepseek-v4.1-flash-free` na rota econômica do painel. A CLI do OpenCode documenta a sintaxe `provider/model#variant`. O painel deste projeto aceita o identificador gratuito sem sufixo. Registre o esforço desse caminho como padrão da ferramenta. Os usos da tabela são hipóteses para orientar comparações. Consulte os resultados antes de afirmar que uma variante é melhor.

## Escolher com base nos resultados

- Para um GameTest parecido com o de entrega de kit, comece com **Helium Medium** quando a prioridade for tempo. Foi o mais rápido em 30,8 s. **Neon Low** (41,1 s) e **DeepSeek V4.1 Flash Free** (49,7 s) são alternativas já testadas. Os três passaram no código atual e detectaram a falha controlada sem correções. [Comparativo da rodada 14](rodadas/14a/resultado.md)
- Para uma tarefa que exija conferir o conteúdo por vaga, considere **Helium High**. Ele conferiu item e quantidade em cada vaga usada para preencher os depósitos e entregou em 53,7 s. Se a prioridade for identificar em que etapa a tarefa falhou, **Helium XHigh** (106,2 s) separou a espera pelo fim da tarefa da asserção do resultado. [Comparativo da rodada 14](rodadas/14a/resultado.md)
- Aumente o nível quando houver um ganho a verificar, como uma condição importante omitida ou correções recorrentes no nível atual. Nesse cenário, Neon Medium e High também detectaram a falha, em 70,5 s e 141,0 s. Neon XHigh encerrou pelo prazo sem patch. Use um caso novo e equivalente para comparar quando o tipo de tarefa mudar. [Comparativo da rodada 14](rodadas/14a/resultado.md)
- Para execução dentro do Minecraft, experimente **Helium Low** primeiro e meça em jogo. O comparativo da rodada 14 avaliou agentes de desenvolvimento. O consumo por modelo continua sem medição, pois as sessões compartilharam a mesma cota.

## Como medir

1. Dê o mesmo pedido, commit, arquivos permitidos e prazo a cada variante em rodadas independentes. Use o mesmo critério de aceite. Valide sem misturar as propostas.
2. Registre data, modelo e nível efetivos, escopo, tempo de parede, saída da ferramenta, compilação, resultado dos testes e erros ou correções do coordenador. Se houver uma falha de execução, diferencie inicialização da ferramenta, tempo esgotado e erro do patch. Cota compartilhada entre sessões não permite atribuir consumo individual.
3. Para testes de regressão, execute a entrega intacta com a versão correta e com uma falha controlada em cópia descartável. Conte como aprovado quando passar com a versão correta e falhar pelo motivo esperado com a versão defeituosa. Registre também se o teste deixou de verificar algum critério, mesmo quando o Gradle passa.
4. Compare o retrabalho em termos concretos, como zero edições, ajuste de cenário, correção de compilação ou reescrita. Preserve o resultado original. Quando medir minutos de revisão, separe-os do tempo do agente. Repita em outra tarefa antes de generalizar. Evite publicar logs brutos.

## Registro

- [Rodadas 02 a 10](rodadas/) registram contribuições diferentes de Helium Low e DeepSeek Flash Free. Como as tarefas eram diferentes, os tempos mostram entregas observadas e não ordenam os modelos.
- [Rodadas 11 e 12b](rodadas/12b/resultado.md) mostram duas experiências com Orchestrator Neon. A primeira terminou com código 143 sem patch. Em 12b a revisão completou em 80,1 s e apontou ressalvas que exigiram conferência local.
- [Avaliação de entrega de kit](rodadas/14a/resultado.md) compara Neon Low, Medium, High e XHigh, Helium Medium, High e XHigh, e DeepSeek Flash Free com o mesmo pedido de GameTest.
- **Fase 1 (`0.5.0-alpha.1`, 24/12/2026):** duas consultas somente leitura via `opencode run --agent plan --model opencode/deepseek-v4.1-flash-free` (sem edição externa).
  - Consulta 1 (diagnóstico, ciclo de vida, inventário e permissões — 2m21s, saída 0): encontrou truncamento tardio em `MissionTrace.Event`, `nearestThreat()` chamado todo tick, snapshot pós-morte exibido com Nilo apenas descarregado, falta de `clearContent()` em `dropEquipment()` e contagem imprecisa em `take()`. Todos verificados localmente e corrigidos; hipóteses de `hasAdjacentDiamondOre`, `find` e `WorkChunks` em suspensão registradas para fases seguintes.
  - Consulta 2 (auditoria de compatibilidade com modpacks — 1m15s, saída 0): confirmou ausência de loops infinitos em `BackpackCrafting`, listou suposições vanilla (receitas/formas fixas, `plain()` exigindo patch vazio, `SimpleContainer` com limite 64, tags `COAL_ORES`/`LOGS`, encantamento direto vanilla e custo de `hasNearbyInputs`). Resultados registrados para orientar a Fase 2 e validações futuras.
- **Fase 1.1A (25/12/2026, sobre `db4ccb3`):** duas revisões independentes pelo painel (`./nilo equipe rodar`) com `opencode/deepseek-v4.1-flash-free` (sem edição externa):
  - [Rodada 17a](rodadas/17a/resultado.md) (`exit 0`, **12,1 s**, revisão conceitual pré-implementação): orientou os pares de prova `apoio_proprio` vs. `rota pendente`, o rastreio `proposta/instalada/executada` em `Mob Defense` e a verificação de instrumentação passiva.
  - [Rodada 17b](rodadas/17b/resultado.md) (`exit 0`, **45,2 s**, revisão dos trechos críticos reais): 5 apontamentos triados localmente — gerou 4 correções pontuais válidas (`SingleTaskChain.lastFinishedWithoutReplacement`, `postDiag` em `TaskRunner`, `taken > 0` em `NiloEntity.pickupEngineItems` e chave de deduplicação pré-truncamento em `MissionTrace`). Os demais eram falsos positivos contextuais (`clearWork` após criação da nova tarefa, guarda já avaliada uma única vez e `pendingHurt*` já restaurado no `finally`).
