# Avaliação de agentes · entrega de kit em dois barris

Base `8a3e526`, em 23/12/2026. Cada variante recebeu o mesmo pedido e pôde editar apenas `ResourceGameTests.java`, com os mesmos arquivos auxiliares em leitura. O prazo do pedido foi de 240 s. O tempo de parede inclui a CLI. Ele mede quanto se esperou pelo patch e não inclui a validação do coordenador.

O desafio foi preparar dois depósitos autorizados com duas e uma vagas livres, respectivamente. O teste precisava comprovar a recusa sem dividir o kit, preservar o conteúdo e, após liberar duas vagas no segundo barril, repetir a ordem e conferir a entrega completa. Nenhuma proposta foi incorporada ao código principal.

## Resultados

| Variante | Tempo do agente | Código atual | Falha detectada pelo novo teste | Correções no patch |
| --- | ---: | --- | --- | ---: |
| Neon Low | 41,1 s | Passou | Sim | 0 |
| Neon Medium | 70,5 s | Passou | Sim | 0 |
| Neon High | 141,0 s | Passou | Sim | 0 |
| Neon XHigh | 240,1 s | Sem patch | Sem execução | — |
| DeepSeek V4.1 Flash Free | 49,7 s | Passou | Sim | 0 |
| Helium Medium | 30,8 s | Passou | Sim | 0 |
| Helium High | 53,7 s | Passou | Sim | 0 |
| Helium XHigh | 106,2 s | Passou | Sim | 0 |

## Verificação

Cada patch foi conferido quanto ao escopo e testado com `./nilo testar --offline --no-daemon --console=plain` em cópia descartável. Nas execuções individuais com o código atual, passaram 91 JUnit e 91 GameTests. Helium Medium e High rodaram juntos com 91 JUnit e 92 GameTests. Nessa cópia apenas os nomes dos métodos e dos lotes foram diferenciados para reconhecer o resultado de cada teste. Não houve correção do conteúdo dos patches aprovados.

Para a segunda execução, a única mudança de produção da cópia foi em `KitDelivery.unload`. Antes de devolver falha por espaço insuficiente, o código defeituoso movia as peças que cabiam nas vagas encontradas. Os testes novos que detectaram a falha apareceram nominalmente como falhos. Dois testes existentes de kit também detectaram a entrega parcial. O teste existente `crossesWaterAndChecksBiomeAndDistance` falhou adicionalmente em duas execuções com o defeito. Sua falha em cenário de exploração não contou como detecção da entrega parcial.

## Interpretação

- Helium Medium teve o menor tempo entre as propostas aceitas neste caso. Helium High conferiu também o item e a quantidade em cada vaga usada para preencher o depósito. Helium XHigh separou a espera pelo fim da tarefa da verificação do resultado, o que torna o diagnóstico de uma falha mais imediato.
- Neon Medium e High conferiram explicitamente o número de depósitos vinculados. Nesta amostra, o Neon High demorou mais que o Low, e os dois detectaram a falha. O XHigh encerrou pelo prazo sem patch. Esse prazo mede a entrega pela ferramenta neste cenário.
- DeepSeek Flash Free também aprovou sem ajustes e incluiu o resultado efetivo da tarefa na mensagem de falha.
- A janela compartilhada de cinco horas do Antigravity passou de 100% para 91% entre as leituras, com renovação da janela entre a leitura inicial e a intermediária. A janela semanal passou de 86% para 84%. Esses valores são observações agregadas e não permitem estimar consumo por agente ou afirmar que um nível custa menos. A comparação de qualidade também se restringe a este pedido. Carbon, Hydrogen e Claude ficaram como opções catalogadas sem avaliação comparável nesta rodada.
