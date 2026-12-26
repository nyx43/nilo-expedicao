# Nilo C6 — análise das duas rodadas de campo

Base `64a0460` com observador temporário, sem o patch C4. Minecraft Java 1.21.1, dificuldade normal, semente `109467310836404550`. Leitura dos arquivos arquivados em `work/c6/rodadas/01-participativa-gYYL0r` e `02-final`. Os ticks abaixo são do mundo. Os mundos partiram de uma cópia inicial e têm relógios sobrepostos. Use rodada, UUID e tick juntos. A duração em segundos supõe 20 TPS e exclui o tempo congelado.

## O que muda no diagnóstico

A segunda rodada reproduziu um mecanismo capaz de causar uma pausa superior aos 880 ticks históricos. A sequência envolve a busca de madeira enquanto o objetivo maior é montar o kit. O terreno histórico já tinha sido modificado. Na geração nova, a posição original estava em pedra sólida e a largada ocorreu em (-32, 39, -26). A causa daquela ocorrência antiga permanece aberta.

A morte pela aranha ocorreu depois do cancelamento. Há, portanto, dois episódios fatais em Seguir na segunda rodada. O registro de morte conserva o último contador de missão mesmo quando o motor já encerrou. A atividade no instante do dano precisa ser confirmada no observador.

## Rodada 2 — por que parou

A entidade 5 começou o kit em 2553 com picareta de madeira nova, 6 pedregulhos, 22 tochas, 1 carvão e 32 vagas. O primeiro tronco apareceu em 2588. Entre 2588 e 5141 inclusive ocorreram os seguintes fatos.

- 2.554 amostras de `DestroyBlockTask` na cadeia de trabalho. Em 2.542 delas o caminho estava em cálculo e sem destino publicado. Nas 12 restantes o destino era (-28, 39, -28). Nenhuma amostra de quebra ativa. Nenhum evento de quebra ou coleta.
- As 128 amostras do observador nessa janela tinham a lista de mobs mirando no Nilo vazia. A cadeia de defesa só reassumiu em 5142.
- 20 descartes por `Mining stalled at`, todos após 120 ticks sem progresso. São 12 blocos distintos em quatro colunas de bétula e carvalho, Y de 70 a 76. Oito descartes repetiram posições. A primeira posição, (-29, 70, -13), foi rejeitada em 2709 e novamente em 4062.
- 67 eventos visíveis de início de cálculo. Dos 66 intervalos entre eles, 61 duraram de 39 a 41 ticks. Isso é compatível com o limite padrão de 2.000 ms de `failureTimeoutMS` a 20 TPS. O diagnóstico expõe o último evento do tick. Não dá para afirmar quantos cálculos falharam, foram cancelados ou produziram um segmento descartado. A duração não mede uso de CPU.

| Mesmo XYZ exato | Amostras | Segundos a 20 TPS |
| --- | ---: | ---: |
| 2597–3688 | 1092 | 54,60 |
| 3706–3999 | 294 | 14,70 |
| 4006–4077 | 72 | 3,60 |
| 4097–5143 | 1047 | 52,35 |

A primeira janela incluiu nove rejeições. A última incluiu oito e terminou com dois ticks de defesa. Houve pequenos deslocamentos entre elas. Os 2.554 ticks descrevem o período sem quebra, não uma única imobilidade contínua. A lentidão gráfica relatada depois, com consulta do servidor a 4,2 ms/tick, é um incidente separado.

### Onde o tempo se perde

1. `EnchantDiamondKit` solicita diamantes por `TaskCatalogue`. `MineAndCollectTask` delega requisitos insuficientes a `SatisfyMiningRequirementTask`. A busca por troncos é comprovada. A receita intermediária exata não foi gravada. Com picareta de madeira e sem gravetos, preparar ferramentas melhores é uma explicação plausível.
2. Em `MineAndCollectTask.MineOrCollectTask`, `rejectTarget` põe a coordenada em espera por 1.200 ticks de servidor. Cada novo alvo reinicia o verificador local. `MiningProgressChecker` limpa as posições visitadas e a melhor quebra. A mesma posição dos pés volta a contar como nova. Exemplo em 2709, a primeira bétula é rejeitada, o alvo sobe um bloco e o contador de posições vai a zero. Em 2710, sem mudança de XYZ, a posição conta novamente e o último avanço passa de 2589 a 2710.
3. Os troncos acima e ao lado recebem novas tentativas. Quando a fila demora o suficiente, o primeiro alvo volta a ficar elegível. O impasse do kit em 3772 é um aviso e não muda a estratégia. Uma quebra lenta com avanço real é outro caso, já demonstrado pela obsidiana no laboratório do Sol.
4. `DestroyBlockTask` publica uma mensagem de quebra enquanto o construtor tenta chegar ao alvo. `EngineTask.findLogicalTarget` pode devolver o último alvo armazenado quando não encontra um atual. Por isso a mensagem de “quebrando” e a coordenada isolada não comprovam que há uma picareta atuando naquele bloco. Registrar separadamente objetivo, requisito, alvo atual, destino navegável e interação física.

## Defesa e desfechos

| Sessão | Evidência |
| --- | --- |
| Rodada 1, entidade 409, kit | 2552–3821. Defesa em 1.156 de 1.270 ticks, sendo 1.118 de fuga, 31 de esquiva e 6 de parede. Oito danos de flecha, o último letal. Entre 2782 e 3009 o XYZ ficou idêntico. Houve duas recusas de escavação de granito na fuga em (-53, 39, -38), em 2777 e 2907. Seis blocos de parede confirmados entre 3496 e 3512. A correlação com o obstáculo merece investigação, sem atribuir a morte automaticamente a ele. |
| Rodada 1, entidade 964, outra ordem | 7142–8156. Com picareta e machado de diamante, armadura de ferro e comida, completou a missão de coleta. Foram 22 quebras concluídas. Diamante quebrado em 8144, recolhido em 8155 e missão concluída em 8156. A mochila confirmou um diamante em 8159. Mudaram missão, equipamento e local. Não isola o efeito de uma ferramenta. |
| Rodada 2, entidade 5 | O kit ficou ativo até 6778, com 4.226 ticks ativos e zero diamantes. O cliente confirmou cancelamento às 23:36:33. Em 6796 o servidor indicava STAY, CANCELLED e motor ausente. Depois de Chamar, de 6876 a 7216 as amostras indicavam FOLLOW, motor ausente e vida de 9,67 até 1,67. Morte por aranha em 7230, 452 ticks após o encerramento. |
| Rodada 2, entidade 908 | Novo vínculo. As 23 amostras de 7536 a 7976 estão em FOLLOW sem motor. Vida 20, depois 19, 12,32 e 4,54. Zumbi, três creepers e aranha mirando nele em 7816. Morte por creeper às 23:37:34. O relógio indicou vida zero em 8006. |

### Por que Seguir merece correção separada

Em `NiloEntity`, fora da missão, Seguir tenta `Defense.act` quando o dono está disponível e a defesa ligada. Ao receber falso, continua a lógica de acompanhamento. `Defense` escolhe combate corpo a corpo. Abaixo de 6 de vida, recusa o combate. Na varredura, exige que o inimigo esteja a até 8 blocos tanto do Nilo quanto do dono. Um creeper nessa área ou mais de três ameaças elegíveis anulam a seleção. Não há decisão de fuga ou esquiva nesse caminho. A seleção de defesa do PlayerEngine opera nas missões.

O cliente confirmou defesa ligada para a entidade 5 antes do cancelamento. A entidade 908 tem outro vínculo. O padrão do código é ligado, mas falta o valor efetivo de cada amostra. A lista de mira do observador alcança 24 blocos em cada eixo. Não demonstra proximidade de 8 blocos, visão, ataques executados ou a regra exata que recusou um alvo. Há prova da lacuna estrutural, não de cada decisão interna.

## Prioridade proposta e critérios de aceite

1. **Seguir e sobrevivência.** Compartilhar a avaliação de perigo entre os modos. Separar recusar combate de ficar sem reação. Dar precedência a afastamento seguro diante de explosão ou vida crítica. Fazer somente um controlador comandar o movimento por tick. Preservar vínculo, defesa desligada e retorno ao dono quando o risco passar. Registrar modo, defesa habilitada, motivo, distância ao dono e ao hostil, linha de visão, pavio, ação tentada e resultado. Comparar Seguir e missão no mesmo terreno com zumbi isolado, creeper, vida abaixo de 6 e grupo. Exigir reação ou motivo explícito de impossibilidade.
2. **C6 e acesso repetido.** Manter um orçamento de tentativas por acesso sem progresso, além do limite por bloco. Começar com blocos contíguos da mesma coluna e comparar alternativas de aproximação. Após falhas consecutivas sem mudança útil, procurar outra saída ou sinalizar bloqueio. Reavaliar se surgir ferramenta, rota ou abertura real. Evitar bloquear a floresta inteira, penalizar uma quebra que avança ou contar combate como fracasso. Comparar com a mesma cópia inicial, medindo tempo parado, cálculos por acesso, primeira quebra, coleta e retomada após abertura manual.
3. **Fuga e diagnóstico.** Conferir se o planejador propõe avanço que exige uma escavação proibida. Replanejar após recusa repetida e testar parede com saída lateral e beira de queda. Registrar o resultado de cada cálculo com identificador, motivo e duração. Corrigir os textos de aproximação e diferenciar morte em missão de morte posterior.

## Rastreabilidade

Fontes principais em cada rodada — `c6.tsv` (na primeira, dentro de `servidor/`), `servidor-console.log` e `cliente-launch.log`. Para a entidade 908, ver também `02-final/seguir-servidor.tsv`. O [CSV anexo](C6-rejeicoes.csv) contém todas as rejeições da rodada 2. As contagens de tentativa usam o intervalo desde a seleção até antes do tick de rejeição, pois a próxima seleção pode ocorrer no próprio tick de rejeição. Os números representam amostras do jogo já realizado. Nenhuma nova execução foi feita nesta revisão.
