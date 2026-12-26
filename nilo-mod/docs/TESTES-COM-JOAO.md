# Testes com João

## Antes de rodar

João quer ver os testes, intervir e alterar condições. Apresente o roteiro, revisão, estado inicial, o que medir e como intervir. Aguarde o sinal de João para o lote, inclusive para testes automatizados. Ofereça o terminal visível para JUnit, GameTest e demais suítes. Identifique as provas sem cliente. Combine uma demonstração em terreno natural para o comportamento de jogo.

## Condições para iniciar uma missão

- [ ] Use um mundo descartável e um cliente visível na área de trabalho de João. Preserve sessões abertas, mundos e perfis pessoais. Combine o uso do cliente com os demais agentes.
- [ ] Confirme a conta de João no servidor. Em teste local isolado e restrito à máquina, habilite os comandos necessários para ele controlar modo, tempo e velocidade. Use cheats no mundo de teste ou o console local com a conta de teste confirmada. Não conceda privilégios em servidores compartilhados nem ao bot por engano. Confira no cliente o resultado de `/time query daytime` e `/tick query` sem alterar a simulação.
- [ ] Confirme a versão do mod e a presença de `/nilo` no cliente e no servidor. Mostre o nome do dono, a entidade, o UUID, a dimensão e a posição. Por padrão, quem controla o Nilo é a conta de João. Com ela viva, na mesma dimensão e em criativo ou sobrevivência, verifique `/nilo status`, `/nilo painel` e o apito. Mostre onde estão Pedidos → Chamar e os comandos da missão. Não crie um segundo companheiro como substituto silencioso.
- [ ] Deixe aberto um monitor atualizado e legível junto ao jogo. Confirme que ele lê o Nilo correto e que o horário ou tick avança. Mostre objetivo, progresso real, atividade, motivo da decisão quando disponível, último evento, vida, fome e ameaça. Marque dados ausentes ou antigos. Não invente pensamentos, porcentagens ou motivos.
- [ ] Confirme o espectador no cliente e no servidor na etapa de observação, antes da ordem. Demonstre também como João volta a controlar o mesmo Nilo. Na etapa participativa, devolva a conta dona ao modo jogável combinado antes da ordem. Preserve o modo escolhido por João.
- [ ] Informe o que já funciona e aguarde o sinal para começar. Se algo faltar, tente resolver na cópia. Se continuar indisponível, explique o bloqueio e combine com João antes de iniciar em condições reduzidas. Não considere o silêncio uma autorização.

## Câmera, posse e comandos

Permissão de operador permite comandos do mundo. O mod verifica separadamente quem é o dono. Em `NiloEntity.canControl`, espectador não pode controlar o companheiro. Trocar de modo pode interromper a tarefa. Planeje a mudança entre rodadas e confirme o estado. Se o modo de observação exigir dono separado, combine antes com João, identifique as duas contas e prepare uma forma real de intervenção para a missão observada. Ter um segundo apito não transfere o vínculo. Não edite UUIDs nem desative verificações de dono.

Ofereça acesso aos comandos relevantes. No modo de teste autorizado, `/gamemode creative` e `/gamemode spectator` mudam o modo da própria conta. `/tick freeze` e `/tick unfreeze` afetam a simulação inteira. Consulte a velocidade antes de mudá-la e preserve o valor inicial. Não altere velocidade nem dificuldade por conta própria.

## Progresso e decisões

[Comandos de teste](COMANDOS-DE-TESTE.md) descreve o menu privado, a barra de ação e a consulta detalhada. Confira `/nilo monitor ligar` e `/nilo agora`. A barra compacta não mostra todos os eventos e não substitui o monitor completo. Combine eventuais limitações antes de começar.

O painel do apito, o chat e o monitor persistente são recursos diferentes. Uma tela externa de um laboratório anterior pode depender de instrumentação ausente nesta revisão. Não presuma que abre com o mod. Em missões do motor, confira com a conta dona `/nilo motor status`, `/nilo motor historico` e `/nilo motor diagnostico`. Ofereça `/nilo motor rota ligar` se João quiser a rota. Use os dados reais do servidor para o monitor, em modo de leitura e com identificação da entidade. Se não existir monitor compatível, prepare-o no ambiente de teste ou registre a falta antes da partida. Uma mensagem estática no chat não cumpre esse requisito.

## Durante e depois

Deixe João intervir, dar ordens, pausar e mudar o cenário. Ao pedido de pausa, pare a sequência e confirme se o mundo continua avançando. Registre tick, versão, semente, dono, missão, intervenção, progresso e desfecho. Diferencie a rodada natural sem interferência da participativa. Guarde as evidências de ambas. Restaure mudanças temporárias ao encerrar o teste, sem interromper uma sessão que João queira continuar. Registre o ponto de retomada e o que ainda não foi verificado.
