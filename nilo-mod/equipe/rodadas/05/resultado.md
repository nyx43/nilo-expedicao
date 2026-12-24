# Rodada 05 · Pedidos de madeira

Antigravity com Helium Low e OpenCode com DeepSeek V4.1 Flash Free começaram em paralelo às 23h51 UTC de 22/12/2026. O Helium escreveu o teste do comando e cancelamento em 16,3 s. O DeepSeek escreveu os casos de saldo de WoodOrder em 17,8 s. O Codex conferiu os dois patches, ajustou o teste de excesso para partir de 63 troncos e cortar mais sete e corrigiu o auxiliar de testes do apito que sobrescrevia um espaço da barra rápida.

O Codex implementou os comandos privados, os atalhos da mochila, o controle de dono e distância, a persistência do saldo e a retomada manual. Passaram 19 testes JUnit e 47 GameTests. O teste das dez pilhas repõe árvores entre viagens e confere 640 troncos transferidos para o inventário, 640 pontos de desgaste e nenhum pedido restante. O teste de recarga confere que o Nilo aguarda uma nova ordem e desconta a entrega anterior.

No cliente de produção em Sobrevivência sem cheats, o pedido de dez pilhas rendeu 42 troncos na primeira área de floresta. O servidor integrado preservou um único vínculo, a mochila e o saldo ao reabrir. Clicar em um atalho preencheu o chat e só Enter enviou a ordem. Uma sessão de tela virtual foi interrompida. Após reabrir, Cancelar limpou o pedido e preservou o estoque e o machado. O comando de continuar foi recusado em seguida. Em outro mundo, no servidor dedicado com a configuração antiga, o login não criou entidade. O apito trouxe exatamente um Nilo com a aparência Ruby. A tela de pedidos funcionou nesse servidor.

As entregas foram integradas com ajustes. Não reaplicar os patches. [Relatório completo](../../../docs/TESTES.md).

## Verificação adicional em floresta natural

Em 11 viagens, o Nilo cortou 117 árvores e entregou 643 troncos, sendo 446 de carvalho, 160 de bétula e 37 de pinheiro. A última árvore inteira rendeu três troncos a mais que os 640 pedidos. A sétima viagem terminou em 406. Uma interrupção do ambiente encerrou a sessão de teste após salvar. O mesmo pedido continuou no servidor reiniciado. A comparação dos blocos antes e depois conferiu cada espécie com o inventário do jogador e o desgaste do machado. O Nilo manteve o mesmo UUID e um único vínculo. O saldo sumiu ao terminar. O jogo recusou outra tentativa de continuar. O laboratório usou tempo acelerado e posicionou o jogador em cada área. O Nilo escolheu as árvores. A transferência e a confirmação das viagens passaram pelo cliente de produção.
