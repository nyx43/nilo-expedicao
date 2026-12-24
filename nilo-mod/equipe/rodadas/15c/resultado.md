# Revisão da integração opcional

Em 23/12/2026, gemini-pro-orchestrator-neon, esforço interno não confirmado. Parecer sobre o desenho e as evidências fornecidas, sem acesso ao projeto e sem testes próprios. Entrega em 41,1 s, saída 0, sem reenvio. O parecer aceitou o uso experimental com ressalvas. Sem nova delegação pelo modelo.

O coordenador fez quatro grupos de ajustes e verificações após a revisão.

1. A ponte confere o usuário do socket, permissões e tipo do arquivo. O Java confere o usuário da outra ponta. O tamanho da resposta é explícito. O cliente rejeita truncamento e mais de 15 bytes úteis.
2. A ponte limita a saída a 128 KiB e o prazo a 48 s. O fim da conexão cancela a execução. O Java revalida o pedido após a espera. No cliente, cancelar interrompeu a consulta e a ponte recebeu o fechamento.
3. Os testes Python passaram de dois para seis e cobrem recusa de eventos de ferramenta, chaves duplicadas, divergência, estado inválido, usuário, falta do Landlock, tamanho, cancelamento e tempo. A configuração de GameTest usa raio 16. O novo teste de diagonal inicialmente pediu 120 e foi corrigido para 15. Em cliente, o raio era 1000 e a rota tinha 120.
4. No mundo dos barris, desligar manualmente a defesa durante a decisão ESPERAR manteve FOLLOW e defesa desligada. No mundo do portal, um pedido manual de kit durante a consulta KIT_MADEIRA prevaleceu, sem duplicar a entrega. O modelo ativou a defesa no mesmo mundo.

A ponte depende da CLI autenticada e do Linux x86_64 com Landlock. A filtragem de eventos rejeita a decisão quando há tentativa de ferramenta. O limite de execução do kernel protege contra iniciar shell, sem prometer isolamento geral de leitura pela CLI. Não há chat livre e o jogo só executa ações enumeradas. A validação da sessão e da dimensão na política também foi testada por comparação de snapshots. Os ensaios completos estão em docs/VALIDACAO-15.md.
