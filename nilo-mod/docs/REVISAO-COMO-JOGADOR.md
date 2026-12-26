# Nilo • O que significa agir como um jogador?

Proposta de revisão geral após o C6. Este é um roteiro para discutir o comportamento desejado e medir lacunas. Não muda o cronograma da 1.0, não aprova automaticamente novas funcionalidades e não atribui ao Neon o projeto inteiro.

**Pergunta de referência.** Se João disser “consiga dois diamantes e volte”, o Nilo consegue perceber o que falta, usar o que já tem, reagir a riscos, mudar de plano, trazer o resultado e explicar um impedimento real? Se João cancelar no meio da viagem, ele continua sabendo se defender, comer e acompanhar o dono?

## 1. Decisões que atravessam todas as tarefas

Para cada capacidade da tabela, registrar em uma linha de auditoria o modo, o que o Nilo percebeu, a decisão esperada, a ação executada, o efeito no servidor, a recuperação se falhar e a evidência. Distinguir **comprovado**, **parcial**, **falha reproduzida**, **sem evidência** e **proposta futura**. Um caso aprovado em missão não comprova Seguir. Verificar cada combinação aplicável e justificar as demais.

| Situação | Comportamento a discutir | Prova mínima de campo |
|---|---|---|
| Esperar | Conservar o ponto, receber itens ao alcance, alimentar-se e reagir ao perigo conforme as opções | Jogar comida, aproximar uma ameaça, verificar se volta ao ponto após a emergência |
| Seguir | Respeitar distância, esperar passagem, recuperar contato e evitar arrastar inimigos até o dono | Porta, bifurcação, desnível, dono em movimento e ameaça longe do dono |
| Trabalhar | Respeitar objetivo, quantidade, prazo de tentativa, áreas e recursos reservados | Interromper a tarefa com combate e conferir o saldo antes de retomar |
| Pausado ou bloqueado | Conservar etapa e motivo. Aceitar ajuda e retomar apenas quando a condição mudar | Entregar a ferramenta que falta ou abrir passagem, observar se evita reiniciar do zero |
| Cancelado | Encerrar ações e navegação do trabalho. Manter itens e voltar ao comportamento combinado | Cancelar durante quebra, fabricação e fuga. Observar se há ação residual ou perda de defesa |
| Dono fora, espectador ou em outra dimensão | Distinguir autonomia autorizada de perda de permissão. Evitar duplicar vínculos | Reconectar, mudar de modo e conferir UUID, autorização e tarefa |
| Morto, descarregado ou recarregado | Finalizar ações com segurança e preservar o estado cabível uma única vez | Conferir drops, mochila, solicitações de chunks e ouvintes. Recuperar pertences fica na 1.2 |

## 2. Capacidades observáveis

| Área | Perguntas para verificar no código e no mundo | Critério de resultado |
|---|---|---|
| Percepção | O que viu, ouviu, recebeu do dono ou lembra? Perdeu visão? A área continua carregada? | Nenhuma informação antiga apresentada como atual. Definir limites de percepção para minérios ocultos |
| Prioridades | Há risco imediato? Existe tempo para terminar a ação? Quem controla pés, mãos e olhar agora? | Uma decisão coerente por recurso. Emergências interrompem sem duas rotas concorrentes |
| Dano e defesa | Identifica quem mira nele ou no dono, flecha em voo, pavio, alcance, cobertura e saídas? | Medir deslocamento, ataque, bloqueio, dano e retorno. Se nenhuma ação for viável, registrar por quê |
| Terreno perigoso | Evita lava, fogo, afogamento, quedas, cascalho, sufocamento e escavação do próprio apoio? | Verificar piso, espaço para o corpo e saída antes de avançar. Replanejar quando mudarem |
| Movimento | Abre e fecha portas quando apropriado? Passa por escadas, água, correntes, desníveis e espaços estreitos? | Atravessar e voltar sem prender o dono, afogar-se ou destruir estruturas protegidas |
| Construir para passar | Tem blocos permitidos? Há apoio, alcance e caminho de volta? Compensa ponte, escada, túnel ou contorno? | Debitar só blocos colocados e registrar a recusa segura sem recursos. Comparar com e sem blocos |
| Fome e saúde | Prevê consumo da ida e volta? Escolhe entre comer, cozinhar, conseguir comida e recuar? | Medir fome, saturação, alimento gasto, cura e retomada. Comida distante não vale como refeição |
| Coleta | É oferta, drop da tarefa, material necessário, melhoria ou item de terceiro? Há atraso, destino, espaço e rota segura? | Equipamento melhor ou recurso necessário entra uma vez. Não perseguir lixo, itens protegidos ou inacessíveis |
| Mochila | Agrupa pilhas compatíveis, respeita componentes, reservas e espaço para saídas? | Contabilizar chão, mochila, equipamento, bancada e baú antes e depois, inclusive transferência parcial |
| Equipamento | Avalia proteção, função, desgaste, eficiência, encantamentos e maldições? Preserva itens escolhidos pelo dono? | Aceitar melhoria sem perder a peça anterior. Verificar o slot real após salvar e reconectar |
| Ferramentas | Conhece o nível exigido, desgaste restante, reparo, reposição e uso econômico? | Reservar a ferramenta capaz para o bloco que a exige. Interromper antes de destruir minério sem obter o drop |
| Planejamento | Decompõe o pedido em requisitos, consulta estoque, detecta dependências circulares e busca alternativas? | Mostrar objetivo principal e etapa atual. Recalcular só o que mudou quando recebe ajuda |
| Fabricação | Usa receita disponível, bancada, fornalha, combustível, subprodutos e capacidade de saída? | Revalidar entradas e saídas no servidor. Interromper e retomar sem pagar duas vezes |
| Madeira | Compara acesso, custo e rendimento de árvores isoladas, densas, altas, curvas e 2×2? Distingue casas de árvores? | Medir madeira entregue por tempo, troncos deixados, dano colateral, retorno e política de replantio |
| Mineração | Escolhe entrada, frente, iluminação, sustentação e rota de saída? Reconhece alvos que dependem do mesmo acesso? | Contar primeira quebra, primeira coleta, impasses e entrega. Quebra avançando não deve ser tratada como travamento |
| Logística | Sabe voltar, escolher destino autorizado, reservar material e lidar com baú cheio ou removido? | Quantidade recebida no destino confirmada. Informar sobra ou falta e não declarar entrega prematura |
| Convívio | Respeita dono, outros jogadores, construções, animais, aldeões, plantações e propriedades? | Dois jogadores e dois Nilos disputando um item sem apropriação indevida nem duplicação |
| Comunicação | Distingue planejar, calcular, caminhar, quebrar, coletar, equipar e entregar? | Chat, apito e monitor concordam com o servidor. Mostrar impedimento e ajuda útil sem repetir mensagens |
| Personalidade | Reconhece ajuda, perigo e sucesso com linguagem breve e variada? | Falas ligadas a eventos reais, com intervalo e opção de silenciar. Funcionamento local sem API obrigatória |
| Persistência | Sobrevive a reconexão, reinício, troca de dimensão e mudança de versão dos dados? | Mesmo vínculo, estado consistente, sem duplicação de entidades, rotas, tarefas ou itens |
| Desempenho | Quantas buscas, recálculos, entidades, chunks e eventos por Nilo? Como escala com vários? | Comparar 1, 4 e 8 em condições iguais. Medir tempo por tick, picos, memória, CPU e FPS do cliente separadamente |
| Compatibilidade | Usa receitas, tags, capacidades e proteções efetivamente disponíveis? O que ocorre se um mod faltar? | Começar em Fabric 1.21.1 limpo, comparar com modpack definido e documentar limitações por versão |

## 3. Decisões de produto que ainda cabem ao João

- **Autonomia em Esperar.** Proposta inicial de aceitar ofertas ao alcance e permitir afastamento temporário para sobreviver, retornando ao ponto seguro. Definir a exceção quando a defesa estiver desligada.
- **Equipamento.** Recolher uma melhoria e vesti-la são decisões separadas. Proposta de preencher vaga livre e manter a peça escolhida pelo dono até ele habilitar troca automática. Nunca descartar uma peça para abrir espaço sem autorização.
- **Exploração.** Definir quanto pode conhecer sobre blocos ocultos, até onde pode se afastar e quais materiais pode gastar para escapar. Separar assistência explícita pelo apito de navegação normal.
- **Itens e propriedade.** Diferenciar recursos do trabalho, ofertas intencionais, itens naturais, descartes de terceiros e inventário perdido por morte. Definir como tratar origem incerta em modpacks.
- **Fidelidade ao jogador.** Decidir como lidar com noite, descanso, cama, experiência, encantamento, poções, escudo, arco, barcos e portais. Priorizar o ciclo de sobrevivência antes de habilidades avançadas.

## 4. Ordem de revisão sugerida

1. **Fechar a revisão do Neon.** Comparar a entrega real com a base C6. Registrar o que mudou, o que passou, o que falhou e quais combinações ficaram sem prova.
2. **Uma viagem completa.** Observar uma missão simples do zero até a entrega. Repetir dando uma ferramenta, fechando uma passagem e cancelando no caminho. Variar uma condição por rodada.
3. **Sobrevivência fora da missão.** Repetir a mesma ameaça em Seguir, Esperar e em missão. Incluir o caso sem saída e o caso em que blocos permitem uma ponte. Registrar se o Nilo sobreviveria por ação própria.
4. **Economia e persistência.** Checar coleta, reservas, fabricação, troca e entrega sob interrupções. Fechar e reabrir o mundo entre etapas.
5. **Escala e conteúdo futuro.** Aplicar as mesmas regras a casas, túneis, minas expansíveis, reformas de vila, fazendas e redstone. Exigir seleção de área, prévia, custo, etapas verificáveis, retomada e proteção do que já existe. Uma farm deve produzir e um circuito deve cumprir a função pedida.

Antes de qualquer teste, combinar com João conforme o protocolo. Esta lista orienta a revisão, sem autorizar partidas. Planejar a partir das falhas observadas e reaproveitar serviços existentes. Não criar um segundo inventário ou um segundo controlador de navegação para cada atividade.
