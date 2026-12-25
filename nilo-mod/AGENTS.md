# Trabalhar no Nilo

A direção aprovada e os critérios da versão jogável estão em [Rumo à 1.0](docs/RUMO-A-1.0.md). Atualize também equipe/direcao.md ao mudar prioridades para as próximas rodadas. Preserve o resumo congelado de rodadas já enviadas.

Comece por [CONTEXTO.md](CONTEXTO.md) e pelo estado de `./nilo equipe` na cópia principal. Confira o branch, o commit e as mudanças locais antes de editar. Preserve trabalho de outras pessoas. Leia [equipe/README.md](equipe/README.md) antes de coordenar editores externos. Antes de escolher um modelo ou nível, consulte [equipe/MODELOS.md](equipe/MODELOS.md#escolher-com-base-nos-resultados) e os resultados da tarefa mais parecida. Registre o motivo da escolha e, ao fechar a rodada, anote a validação e o retrabalho no resultado. Registre o ponto de retomada ao mudar de etapa, antes de uma pausa e após testar ou integrar. Não inclua senhas, tokens, conversas privadas ou logs brutos no Git.

O alvo atual é Minecraft Java 1.21.1 com Fabric e JDK 21. O JavaScript original é um projeto separado. Os testes usam ambientes temporários e mundo normal. Não toque nos mundos ou perfis pessoais. O dono quer conservar a cota. Perto de 10% na janela mais apertada, termine o passo seguro em andamento, salve o contexto e pause. Não faça trocas automáticas de conta, resgates de limite nem tentativas sem fim.

Antes de qualquer teste, apresente o roteiro e aguarde o sinal de João para o lote. Em jogo, confirme cliente visível, comandos de teste para João, controle do Nilo correto e monitor de progresso e decisões funcionando. Espectador sozinho é insuficiente. Se faltar algo, prepare o recurso ou combine a limitação com João antes de dar a ordem. Leia [Testes com João](docs/TESTES-COM-JOAO.md) antes de preparar a sessão. Esta orientação se aplica também à validação abaixo.

## Integração com o PlayerEngine

O PlayerEngine planeja, escolhe alvos e navega. A integração mantém o estado das missões, coordena os recursos e verifica o resultado das operações. O núcleo do Nilo autoriza e aplica as alterações no mundo e no inventário no servidor. Reuse os caminhos existentes de fabricação, depósito, proteção de blocos e carregamento de chunks quando atenderem à operação. Aplique o contrato ao código usado pelo Nilo, incluindo mudanças no fork `playerengine` que afetem essa integração.

### Regras de implementação

- **Inventário e simulação.** Simule com cópias independentes, inclusive de cada `ItemStack`. Confira ingredientes, capacidade e destino antes de aplicar a operação uma vez. Para uma transferência parcial permitida, retire da origem exatamente o que entrou no destino. Mantenha uma fonte de verdade para cada operação e preserve a contagem de itens em caso de recusa, mochila cheia, falha ou repetição. Use `BackpackCrafting` e `KitDelivery` como referência.
- **Permissões.** Valide o responsável, a dimensão, o alvo e as proteções aplicáveis no servidor, no momento de quebrar, colocar, abrir ou alterar um contêiner. Preserve as verificações de dono, interação, eventos de proteção e regras do mundo aplicáveis à operação. Revalide depois de percorrer uma rota, esperar ou retomar. Quando faltar um contexto de autorização válido, o motor deve recusar a alteração. Use `TreeFelling` e `HomeBase` como referência.
- **Ciclo de vida.** Cada controlador ou tarefa que registra um ouvinte, adiciona uma regra de navegação ou adquire um ticket deve liberar o recurso correspondente. A limpeza deve funcionar ao concluir, cancelar, morrer, descarregar ou trocar de dimensão e ser segura se chamada mais de uma vez. Remova as referências dos registros globais e preserve os recursos de outras ordens. Use os tickets temporários de `WorkChunks` para o carregamento de trabalho do Nilo.
- **Morte e sincronização.** Encerre a execução antes dos drops e trate a mochila e o inventário do motor como uma única operação nessa transição. Depois da morte, impeça novos ticks de trabalho e qualquer cópia do inventário antigo de volta para a mochila.
- **Pausa, retomada e progresso.** Preserve a etapa, o alvo válido e a quantidade pendente ao pausar por fome, combate ou outra interrupção recuperável. Revalide o contexto ao retomar. Se houver tentativas repetidas sem avanço mensurável, limite as repetições e mude de acesso ou alvo, ou encerre com o motivo correto. Registre trocas relevantes de etapa ou cancelamentos para diagnóstico, evitando log a cada tick.
- **Conclusão.** Declare sucesso somente após verificar o resultado no estado do servidor. Exemplos incluem a quantidade realmente transferida, o minério recolhido, a tocha colocada ou a peça efetivamente encantada. Diferencie conclusão parcial, falta de recursos e interrupção.

### Revisão e validação

- Para cada bug corrigido, inclua ou amplie um teste de regressão pelo caminho normal da operação. Verifique o resultado real e o que acontece quando a operação falha, é interrompida ou é repetida, conforme o defeito. Reuse os testes existentes quando puderem cobrir o caso.
- Para vazamentos, repita o início e o fim de várias ordens no mesmo processo e confira se ouvintes, regras, controladores e tickets voltam à contagem inicial. Um teste de contagem demonstra retenção ou limpeza. Se reportar impacto de memória, meça o heap em condições equivalentes antes e depois da série.
- Integre correções em mudanças pequenas e revisáveis. Registre a revisão testada, os comandos e o resultado. Quando alterar o PlayerEngine, reconstrua primeiro o JAR do fork usado pelo Nilo. Rode os testes de regressão e depois `./nilo testar` para validar JUnit e GameTest antes de empacotar ou iniciar outro ensaio manual.
- Respeite a configuração do ensaio indicada pelo dono. Quando o acompanhamento ao vivo ficar com o dono, consulte o log depois de encerrar a rodada.
