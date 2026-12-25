# Nilo • caminho para a 1.0

A primeira versão jogável deve permitir sair com o Nilo, dar uma ordem, acompanhar o que ele faz, ajudá-lo se preciso e receber o resultado. O primeiro teste de diversão é uma viagem de sobrevivência com um amigo que consegue trabalhar por conta própria e voltar.

## O que entra primeiro (5 fases oficiais)

| Fase | Foco principal | O que o jogador consegue fazer | Critério para avançar |
| --- | --- | --- | --- |
| 1 · Diagnóstico, estabilidade e modpacks | Confiabilidade da base (`0.5.0-alpha.1`). | Entender a ação atual, interrupções, retomadas e mortes (`/nilo motor diagnostico`). Identificar incompatibilidades e medir custo. | GameTests e JUnit estáveis em ambiente limpo, fabricação com e sem interrupção reproduzida, histórico pós-morte recuperável, desempenho comparado e compatibilidade inicial (Fabric mínimo + Fabulously Optimized). |
| 2 · Trabalhador confiável | Pedidos, reservas, inventário e entregas. | Pedir madeira, comida, minérios e equipamento, acompanhar progresso, pausar, cancelar, retomar, aproveitar oportunidades e escolher destino. | Concluir do zero, voltar vivo e entregar a quantidade correta. Com mochila ou baú cheio, explicar a pendência e retomar sem perder itens. |
| 3 · Preparação e sobrevivência | Alimentação preventiva, equipamento e risco. | Ver o Nilo preparar comida, ferramentas, arma, proteção e luz. Trabalhar perto da fornalha e voltar a tempo. Inclui Sobrevivente experimental. | Preparação preventiva sem depender de limites mágicos (os 14 diamantes são só caso de teste). Preservar reservas e retomar após interrupções. |
| 4 · Movimentação e defesa | Travessias, água, iluminação e combate. | Nadar melhor, usar barcos, subir sem conflito de tochas e reagir a ameaças/projéteis com limitações físicas coerentes. | Comparar fuga, cobertura existente, construção e esquiva conforme tempo disponível, efeitos e área de impacto. Verificar mira, alcance, recarga e saída segura. |
| 5 · Experiência jogável e 1.0 | Integração dos modos, UX e modpacks. | Alternar entre Trabalhador e Companheiro (com futura IA assíncrona opcional), missões compostas e modpack de conteúdo mais complexo. | Validar em mundo novo, mundo salvo, cliente e servidor com modpacks, testes prolongados e empacotamento final antes de anunciar a 1.0. |

O Sobrevivente começa como modo experimental de teste. As capacidades de navegação, controle de estoque, defesa e fabricação são comuns aos três modos. Cada modo muda quem escolhe o próximo objetivo. Um pedido explícito prevalece sobre iniciativas opcionais. A segurança pode interromper a execução, preservando a intenção e o saldo.

## Decisões do jogador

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
