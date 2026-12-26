# Nilo • comandos para jogar e testar

Na conta dona, digite **`/nilo`** no chat do Minecraft. `/nilo ajuda` e `/nilo menu` abrem o mesmo índice. As mensagens são privadas. O menu vem do mod no servidor e não exige uma chave de IA, acesso à internet ou operador. O mod precisa estar instalado na versão correta dos dois lados.

- **Azul** abre uma categoria ou uma consulta. Passe o mouse para ver o comando. O diagnóstico também pode salvar o histórico no log do servidor.
- **Amarelo** coloca um exemplo no campo de texto. Edite os argumentos e pressione Enter para enviar. Fechar o chat sem enviar não dá a ordem. Confira as coordenadas de escavação antes de enviar, pois essa ação pode alterar blocos diretamente.
- Abra o chat novamente para navegar nas mensagens. Digite `/nilo ` e use Tab para completar. Mensagens antigas não se atualizam. Repita a consulta para obter dados atuais.

## Primeira rodada com João

Em cópia descartável, siga [Testes com João](TESTES-COM-JOAO.md). Combine a conta dona, a etapa de observação e a de intervenção. Confirme comandos, apito e painel. O jogador pode alterar as condições. Registre a intervenção e não a misture com a rodada sem interferência.

1. Com o Nilo carregado, use `/nilo agora`. Confira entidade, posição e distância. Em uma sessão com dois donos, identifique também o UUID no servidor.
2. Use `/nilo monitor ligar`. A barra acima dos itens mostra a atividade, saldo quando conhecido, vida e fome a cada 20 ticks. Verifique se a barra é legível na escala de interface escolhida. Outras mensagens de ação podem ocupar a mesma área. Para encerrar, use `/nilo monitor desligar`.
3. Em local com chão firme, use `/nilo esperar`, afaste-se alguns blocos e use `/nilo chamar`. Confira que a entidade e os itens são os mesmos. Use `/nilo seguir` ou `/nilo esperar` para escolher o comportamento.
4. Em terreno com árvores, abra `/nilo menu pedidos`. Clique em **Pedir madeira**, mude o número para 8 e aperte Enter. Acompanhe com `/nilo agora` e `/nilo mochila`. Pause e continue se desejar.
5. Teste uma missão do motor separadamente. Exemplo com `/nilo motor autonomo pegar raw_iron 8`. Observe `/nilo motor historico`, `/nilo agora` e `/nilo motor rota ligar`. Registre a diferença entre procurar, quebrar e obter o item. Ao terminar, use `/nilo motor rota desligar`.

## Atalhos no chat

Todas as categorias abaixo aceitam `/nilo menu <categoria>`. Na coluna da direita, acrescente `/nilo ` antes do comando.

| Categoria | Exemplos e limites |
|---|---|
| `companheiro` | `agora`, `status`, `chamar`, `seguir`, `esperar`, `painel`, `mochila 1` até `mochila 4`, `equipamento`. Consultas não movimentam itens. O painel exige proximidade para transferir. |
| `pedidos` | `madeira 32`, `madeira 2p+9`, `pausar`, `continuar`, `fila listar`, `fila 1 editar 16`, `fila 1 pausar`, `fila 2 subir`, `fila 1 descer`, `fila 1 remover`. A fila é de madeira. Confirme a posição atual antes de editar. `cancelar` pode encerrar a tarefa atual ou cancelar a prévia. |
| `minas` | `minerar ferro 12` também aceita pedra, carvao, ouro e diamante. `motor escavar x1 y1 z1 x2 y2 z2` delimita um volume de até 256 posições perto do Nilo. No exemplo com seis tils, substitua pelos dois cantos desejados. Não há editor de túneis nesta versão. |
| `kits` | `kit madeira`, `kit pedra`, `kit ferro basico`, `kit ferro completo`, `armadura ferro`, `kit diamante`. Pedidos de fabricação não vestem necessariamente as peças no Nilo. |
| `explorar` | `explorar -150 230`, `bioma minecraft:dark_forest`, `aldeia`, `motor ir 0 64 0`. O sino não confirma que há moradores. |
| `obras` | `obra caminho`, `obra luzes`, `obra horta` mostram uma prévia. Confira o local antes de `obra confirmar`. Use `colher` para a última horta. |
| `entrega` | `base`, `base esquecer`, `entrega jogador`, `entrega mochila`, `entrega base`, `motor guardar oak_log 8`. Marque depósitos com o apito. |
| `ajustes` | `defesa ligar`, `motor luzes ligar`, `motor minerio ligar`, `motor economia ligar`. Troque ligar por desligar. Use `agora` para consultar sem alternar. |
| `monitor` | `monitor` consulta a assinatura. `monitor ligar` e `monitor desligar` controlam a barra. `motor historico`, `motor status`, `motor diagnostico`, `motor diagnostico detalhado ligar`, `motor rota ligar`. |
| `motor` | `motor pegar crafting_table 1`, `motor autonomo pegar raw_iron 8`, `motor kit ferro`, `motor kit diamante`, `motor kit diamante encantar`, `motor zerar`. Os últimos objetivos são experimentais. |

## Se o comando não funcionar

- **O menu antigo apareceu.** Confira o JAR do servidor. Substitua versões antigas na cópia de teste e reinicie. O cliente sozinho não registra os comandos.
- **Não está disponível.** Use `/nilo status` para a última posição. `/nilo chamar` usa o mesmo destino seguro do painel e requer o companheiro carregado na mesma dimensão. Nunca cria nem ressuscita. Para um companheiro descarregado, use o apito em pé. Se o vínculo tiver sido perdido, o apito pode criar um novo companheiro vazio.
- **Missão ocupada.** Os três novos comandos de movimento não interrompem trabalho ativo nem uma missão autônoma suspensa. Para madeira, pause antes de chamar. Para outros trabalhos, confira o estado e as consequências antes de cancelar. Não há pausa universal.
- **Modo espectador.** As novas consultas e a barra são de leitura para o dono. Para conduzir o Nilo, use a conta dona em modo jogável. Permissão de operador não transfere o vínculo.
- **Barra sem percentual ou decisão.** Algumas tarefas não têm meta numérica. O motor pode exibir o identificador técnico da ação. `/nilo agora` mostra a última amostra do motor com tick e ameaça observada, decisão do kit quando disponível e último evento recente. Um traço significa que o dado não foi registrado ou não se aplica. A barra compacta não substitui o monitor detalhado de laboratório. Ela não mantém regiões carregadas. Religue após desconexão, troca de dimensão ou perda da entidade.
