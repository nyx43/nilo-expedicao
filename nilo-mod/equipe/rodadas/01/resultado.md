## Rodada 01 · Revisão do Codex

As duas consultas começaram juntas. O Neon Low levou 21,7 s e o DeepSeek V4.1 Flash Free levou 36,4 s. São tarefas diferentes. Os tempos incluem a inicialização das ferramentas e não medem o custo nem a qualidade relativa dos modelos.

### Primeiro, entrada automática

O Neon propôs preservar a espera e dar prioridade ao apito. Aceito com um ajuste. Em NiloBonds, Bond só guarda UUID e localização. A ordem fica na entidade (NiloOrder). Se necessário, localizar o mesmo UUID por até 100 ticks antes de decidir. Com vínculo e sem resposta, encerrar sem criar substituto. Respeitar STAY, manter FOLLOW e deixar o apito cancelar a busca automática. Criar um novo Nilo apenas com a opção ativa e ausência confirmada de vínculo e de companheiro existente.

Testar primeira entrada, reconexão em espera, seguidor descarregado, expiração, saída durante a busca e apito simultâneo. Verificar UUID e contagem de entidades após recarregar a região.

### Depois, quantidade de madeira

O DeepSeek identificou o limite de tempo e a necessidade de contar pilhas por espécie. Rejeito a exigência de quantidade exata. WoodcutTask já termina com gathered >= GOAL. Duas árvores de 5 troncos cumprem uma meta de 8 com 10 coletados. Checar espaço para a árvore inteira antes do corte e preservar a meta do kit.

À mão, 32 troncos já consomem 96 dos 100 segundos só no corte. Duas viagens de 32 não garantem 64. Informar o total parcial e testar mochila ocupada, espécies diferentes e expiração. Dez pilhas de 64 exigem entregas intermediárias com nove espaços.

O Codex integra as mudanças compartilhadas em NiloEntity e testa cada etapa antes da próxima. Nenhuma mudança de jogabilidade nesta rodada.
