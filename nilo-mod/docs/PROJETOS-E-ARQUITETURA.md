# Nilo • projetos, comandos e evolução da arquitetura

Registro de direção de 25/12/2026. As ideias de longo prazo entram no planejamento sem alterar as cinco fases de RUMO-A-1.0.md. A interface gráfica definitiva fica para depois. A prioridade de interação é experimentar pelo chat local, sem depender de um serviço de IA. A versão de referência continua sendo Fabric 1.21.1, Java 21.

## O que o jogador quer poder pedir

| Frente | Pedido de referência | Como saber se funciona |
|---|---|---|
| Casas | Escolher uma planta, mudar estilo, dimensões, materiais, orientação e posição. Mais tarde, aceitar desenho do jogador e geração por regras. | A prévia coincide com a construção. Entrada acessível, interior utilizável, custo conferido e nenhum bloco fora da área alterado. |
| Túneis e minas | Marcar pontos ou selecionar área, direção, seção, inclinação, profundidade, extensão, galerias laterais, luz, suportes, trilhos e depósito. | Obra atravessável. Informar trecho concluído, distância restante e interrupção por risco, falta de recursos ou impedimento. |
| Vilas | Mapear caminhos e edifícios, acrescentar uma casa, reformar ou ampliar uma construção escolhida, com estilos coerentes. | Preservar acessos, camas, postos de trabalho, portas, baús e áreas protegidas. Um sino sozinho não identifica o perímetro da vila. |
| Farms | Construir módulos de cultivo e irrigação, colher e replantar, aumentar a capacidade por módulos adjacentes. | Depois de uma colheita, conferir produção, sementes reservadas e replantio. Ampliar sem desmontar o módulo anterior. |
| Redstone | Começar com modelos conhecidos, por exemplo uma porta ou separador. Permitir direção e repetição de módulos. | Validar ligações, orientação, estados e temporização na versão suportada. Ensaiar entradas e saídas antes de conectar à instalação do jogador. |
| Personalidade | Reconhecer o dono, lembrar acontecimentos e comunicar dificuldades ou preferências com frases variadas e curtas. | Falas correspondem ao que aconteceu e respeitam frequência e silêncio. Não alegar que detectou um perigo sem evidência. |
| Modpacks | Permitir novos materiais, receitas, ferramentas, projetos e integrações opcionais por versão. | A instalação básica funciona sem extras. Conteúdo ausente desativa a opção afetada com explicação e preserva o estado salvo. |

As opções de expansão incluem um tamanho exato, repetição de módulos ou avanço até o limite viável. Este último exige perímetro permitido, orçamento, condição de parada e reavaliação incremental. Terreno desconhecido não entra na estimativa como área livre. A expansão é uma alteração do projeto existente. Não reiniciar uma obra inteira para acrescentar uma galeria.

## Preparar agora

1. **Uma ação, vários pontos de entrada.** Hoje NiloCommands, ResourceCommands, ProjectCommands, EngineCommands e NiloMenu recebem pedidos. Manter Brigadier como entrada de texto e ChatMenu como índice navegável. O clique envia ou sugere o mesmo comando digitável. Para cada nova capacidade, separar tradução dos argumentos, autorização, execução e consulta do resultado. Reutilizar operações como CompanionArrival.call e WoodOrders. Não fazer a futura HUD executar texto arbitrário nem copiar regras para o cliente. Validar dono e mundo novamente quando a ação é executada.
2. **Consultas baratas e separadas dos efeitos.** CompanionTask oferece atividade, progresso e meta. EngineTask ainda usa zero para metas genéricas e tem telemetria própria. CompanionReport e CompanionMonitor devem consultar apenas estado observado. Para a futura HUD, introduzir aos poucos uma representação de leitura com identificador estável, fase, unidade, quantidade confirmada, meta opcional, motivo de pausa, ação, ameaça observada e tick. Evitar decidir nova tarefa, sincronizar a mochila ou varrer regiões para desenhar uma tela. Meta desconhecida fica sem porcentagem. Histórico técnico separado do texto amigável.
3. **Preservar uma única fonte de verdade.** OrderBook já separa o saldo de madeira da execução e AutonomousGather salva a meta. Não persistir objetos de navegação, controladores, mundos ou referências Java. Ao adicionar a primeira obra retomável, guardar identificador do projeto, versão do formato, vínculo, dimensão, limites, origem, orientação, parâmetros do modelo, etapa confirmada e revisões. No carregamento, migrar cópias antigas, revalidar o mundo e replanejar só o trecho restante.
4. **Concluir a validação das bases.** Conferir coleta e armadura da Astra em integração antes de depender delas. A revisão florestal do Sol ainda não começou. Manter separadas a regressão de defesa simultânea, a reposição de ferramentas, a investigação da pausa de 880 ticks e a validação de tochas em subida real. Preservar a recuperação de itens após morte para 1.2.

## Primeiro projeto que justifica a mudança

Usar um túnel reto como experimento restrito após estabilizar as operações básicas. O jogador marca origem e sentido em uma dimensão, escolhe seção e extensão, confere o volume e aprova. A primeira prova pode usar 3 × 3 × 16, total de 144 posições, sem presumir que todas precisam ser escavadas. O limite atual de EngineDig é 256 posições, com as pontas próximas do Nilo. Não remover as proteções de líquido, apoio dos pés, queda, alcance, borda, carregamento ou autorização para acomodar projetos maiores.

- **Modelo.** VillagePlans já gera passos relativos para caminho, iluminação e horta. Extrair geradores por modelo só ao introduzir dimensões variáveis. Separar geometria, paleta de materiais e regras de colocação. Um corredor longo deve produzir trechos sob demanda, sem criar uma lista de milhões de blocos.
- **Prévia.** Site já associa posição, direção, validade e modelo. Registrar a seleção vinculada ao dono, ao companheiro e à dimensão. Mostrar o que remover, o que preservar e os materiais faltantes. Invalidar a confirmação se a seleção, permissão ou construção mudar. Alterações de casas existentes devem partir de uma seleção explícita.
- **Execução.** ProjectTask e EngineDig são pontos de partida. Dividir o plano em trechos seguros. Autorizar cada ação no servidor, calcular material e proteção, executar, confirmar pelo resultado real e avançar o saldo uma vez. Se a área mudar entre a prévia e a execução, pausar com motivo. Evitar duplicar consumo ao retomar. Testar cancelamento, descarregamento, morte e reinício no meio de um trecho.
- **Expansão.** Validar o último trecho, prolongar a partir da extremidade e calcular apenas a diferença. Se restarem cinco blocos antes de uma reserva, mostrar o limite e oferecer ajustar ou parar. Manter histórico das ampliações e proteger mudanças manuais feitas depois da entrega.

## Escala, compatibilidade e autonomia

- **Trabalho por tick.** Limitar buscas, preparação de rota, prévias e ações por mundo e por companheiro. Compartilhar capacidade entre entidades. Medir tempo de CPU, p95/p99, memória, chunks, recalculações, itens e tempo por entrega em mundos equivalentes com 0, 1, 3, 5 e 10 Nilos. A leitura do mundo permanece no servidor. Dados imutáveis podem alimentar cálculos externos desde que o resultado seja revalidado.
- **Versões.** Isolar primeiro os pontos que variam de fato, como eventos de proteção, receitas, registro, inventário e persistência. Concentrar dependências de Fabric e do fork nos adaptadores necessários. Preferir tags e receitas ativas a listas rígidas, com verificação de capacidade e alternativas válidas. Adicionar uma segunda versão apenas com uma matriz de compilação, abertura, salvamento e execução de pedidos. Não prometer compatibilidade universal.
- **Autonomia local.** Para cada objetivo, decompor etapas, avaliar requisitos, executar uma ação, verificar e replanejar. Usar modelos e regras locais para tarefas comuns. Falas curtas podem derivar de eventos com memória limitada. Um interpretador opcional de linguagem natural pode propor uma ordem estruturada sujeita às mesmas permissões e prévias. Não chamar serviços externos no ciclo de ticks. Projetar circuitos arbitrários ou deduzir a intenção de uma casa de terceiros são pesquisas futuras.
- **Experiência.** Manter no apito poucas ações frequentes. Futuramente, abrir o catálogo de projetos e o editor de seleção somente sob demanda. Incluir mochila, equipamento, comportamento, diário, monitor compacto e diagnóstico expandido. Os protótipos anteriores são referências para discussão. Não há layout definitivo aprovado.

## Critério para a próxima revisão

Um novo pedido deve ser testável pelo chat, reutilizável pelo painel, interrompível com motivo e verificável por resultado. Reaproveitar duas operações reais antes de generalizar. Evitar uma reescrita global de NiloEntity, uma API pública de plugins ou um segundo sistema de inventário antes de haver necessidade demonstrada.
