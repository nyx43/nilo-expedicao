# Rodadas 03 e 03b · Entrada automática

O Helium Low entregou dois GameTests em 15,7 s. O OpenCode não conseguiu abrir o subprocesso no primeiro ambiente isolado. Após uma reprodução local sem consulta e a inclusão de /dev privado, o DeepSeek V4.1 Flash Free entregou o teste de erro de leitura em 14,1 s na rodada 03b. As duas entregas ficaram nas cópias temporárias, sem alteração da árvore principal. Foram revisadas e combinadas com a implementação do Codex.

O Codex ligou autoJoin ao evento JOIN, preservou espera, mochila e UUID e evitou que uma entrada atrasada anulasse um apito ou atravessasse a saída do jogador. Os testes de login ficam em LoginGameTests. O mock do Minecraft 1.21.1 retorna false em isSpectator mesmo depois da mudança de modo. Esse teste usa um ServerPlayer ligado a uma conexão local em memória. Passaram 14 JUnit e 38 GameTests em 22/12/2026.

No cliente e servidor Fabric de produção, o primeiro login gerou um único Nilo Ruby no mundo normal. A espera, a posição e três diamantes sobreviveram ao reinício do servidor. Em FOLLOW, o mesmo companheiro voltou de uma região descarregada a cerca de 146 blocos e, depois, do Nether. O mundo salvo voltou a ter um único vínculo com o mesmo UUID e itens.
