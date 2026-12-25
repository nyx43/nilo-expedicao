# Equipe do Nilo · Fabric 1.21.1

**Integração atual.** Execute o painel em nilo-mod. Leia [a direção](../docs/RUMO-A-1.0.md). Ao criar uma rodada, o painel copia direcao.md para a pasta dela e inclui esse texto tanto em consultas quanto em edições. O limite do resumo é 1.200 caracteres, além dos 4.000 do pedido de cada editor. Rodadas antigas sem resumo conservam o pedido original. O painel de edição opera em src/ do mod. O coordenador trata mudanças no fork e valida a integração.

O Codex coordena, integra e valida o mod. O OpenCode e o Antigravity podem consultar ou editar em paralelo. Comece por `CONTEXTO.md`, `git status -sb` e `./nilo equipe` na raiz da cópia principal. Em 23/12/2026 as rodadas 01 a 12, incluindo os complementos 03b e 12b, estão encerradas. Leia o resultado de cada rodada em `equipe/rodadas/<id>/resultado.md`. Confira os identificadores já usados com `./nilo equipe` antes de abrir uma rodada.

Use o [guia de modelos e avaliação](MODELOS.md) para escolher o agente e registrar o resultado. A integração de IA dentro do Minecraft começa com Helium Low como candidato configurável. A escolha de quem desenvolve segue o quadro da equipe.

## Antes de usar a cota

Use Linux com Python 3.10+, Git, Bubblewrap e as duas CLIs autenticadas. Confira o limite mais apertado do Codex e a disponibilidade no provedor. `agy usage` consulta o Antigravity. `agy models` e `opencode models` mostram os identificadores. O painel não mede créditos, não troca de modelo e não inicia novas rodadas sozinho. Perto de 10% termine o passo seguro atual, atualize o contexto e pare. Se não houver leitura de uma cota, registre isso sem estimar uma porcentagem.

O painel preserva o estado de cada pedido em `equipe-local/quadro/<id>/<agente>/estado.json`. O mesmo pedido não é reenviado, mesmo após uma falha. A presença de uma decisão local ou de um resultado versionado preenchido também impede envios naquela rodada, inclusive em um clone novo com o resultado. A decisão local não acompanha o Git. Deixe `resultado.md` para o encerramento. Em caso de interrupção, leia o contexto e os dados locais antes de repetir qualquer trabalho. Se só uma ferramenta falhou, use outro identificador como 06b e selecione só essa ferramenta.

## Abrir uma rodada

1. Escolha um identificador inédito no lugar de 06. Rode `./nilo equipe nova 06` e confira `equipe/rodadas/06/modelos.json`. O padrão do desenvolvimento usa Neon Low e a rota gratuita do DeepSeek. Cada consulta tem prazo próprio de 120 segundos, configurável na rodada. O tempo de parede inclui a inicialização das ferramentas.
2. Escreva objetivo, restrições e critérios em `codex.md`. Preencha `opencode.md` e `antigravity.md` com tarefas independentes de até 4.000 caracteres. Envie só o necessário. Não compartilhe dados pessoais, credenciais, mundos de jogo ou registros privados. Mantenha o plano e o contrato comuns no Git antes da edição.
3. Para consultar sem editar, execute `./nilo equipe rodar 06`. Para editar, prepare `arquivos.json` como na rodada 05 e use `./nilo equipe editar 06`. Os dois comandos aceitam o nome de uma ferramenta no fim. Ela recebe apenas a sua tarefa. Cada solicitação de consulta pede até 220 palavras.
4. Acompanhe pelo comando `./nilo equipe status 06`. Um editor pode terminar antes ou falhar. A entrega do outro continua disponível. Registre o andamento em `CONTEXTO.md` e no quadro. Preservar a evidência de uma falha facilita uma retomada por outro coordenador.

## Edição e revisão

Use main com src limpo. Cada editor recebe cópias dos arquivos Java ou JSON especificados nos campos `editar` e `ler` do mesmo commit. Os arquivos precisam existir e ter responsáveis distintos para edição. A ferramenta recebe o conteúdo e pode usar a rede e a autenticação local. As pastas temporárias e o Bubblewrap ocultam o projeto principal e separam os editores. Esse mecanismo não isola a máquina inteira. O painel rejeita novos arquivos, exclusões, links e mudanças fora da lista.

1. Examine cada `proposta.md` e `codigo.patch` do quadro. Confira o diff combinado com `./nilo equipe revisar 06`. Revise requisitos, riscos, chamadas externas, falhas de permissão e testes. Passe apenas a ferramenta desejada no fim para validar uma entrega parcial.
2. Após revisão, `./nilo equipe testar 06` executa JUnit e GameTest em um clone temporário com os patches aplicados. Um clone Git não é uma barreira de segurança. O resultado aprovado inclui a base e os hashes em `testes-ambos.json`. Se o contrato exigir implementação simultânea do Codex, valide a combinação em uma cópia de integração e documente o teste.
3. Confira a base e os hashes antes de aplicar. A integração e o commit são manuais. Revise o diff final, rode `./nilo testar` e `./nilo compilar` e confirme o resultado com os JARs de produção em mundo normal separado. Registre ajustes, evidências e o próximo passo em `CONTEXTO.md`.
4. Finalize com `equipe/rodadas/06/resultado.md` no Git e `equipe-local/quadro/06/decisao.md` no computador. O resultado deve bastar para outro agente retomar sem o histórico da conversa. Evite incluir logs brutos.

As cópias Git criadas por `./nilo equipe preparar` continuam disponíveis para uso manual. O painel de edição usa cópias mínimas temporárias. Para simular as duas CLIs sem consultas externas, rode `python3 -B -m unittest equipe.test_painel equipe.test_edicao`. Com `NILO_TESTAR_JOGO=1`, a simulação também executa a suíte do mod.
