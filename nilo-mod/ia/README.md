# Controle opcional pelo Antigravity

O mod funciona sozinho. A IA é experimental e fica desligada por padrão. O primeiro modelo testado é `gemini-helium-low`. Cada consulta usa a sessão e a cota do Antigravity de quem abriu a ponte. Não há troca de conta ou repetição automática pelo mod.

## Ativar em uma instância descartável

1. Use Linux x86_64 com Landlock, Python 3.10 ou superior e a CLI `agy` autenticada. Confira `agy usage` e `agy models`. A ponte foi testada com o carregador ELF em `/lib64/ld-linux-x86-64.so.2`.
2. Com o jogo fechado, acrescente as opções abaixo a `config/nilo.properties`. Em jogo local, deixe `aiPlayer` vazio para autorizar apenas o dono do mundo. Em servidor dedicado, indique o UUID de um único jogador. Use um servidor privado com autenticação de jogadores. Quem puder assumir o UUID autorizado poderá consumir a cota da ponte.

```properties
aiEnabled=true
aiModel=gemini-helium-low
aiPlayer=
```

3. Na pasta da instância, onde fica `config`, execute `python3 -B /caminho/Nilo-Mod/ia/ponte.py --pedidos 3`. O padrão é uma consulta e o máximo por execução é dez. Se escolher outro modelo, repita o identificador de `aiModel` no argumento `--modelo`. A pasta de configuração deve pertencer ao usuário e não permitir escrita de grupo ou terceiros.
4. Abra o jogo e use `/nilo ia inicio` com o companheiro livre. Para receber as ferramentas diretamente, escolha antes `/nilo entrega jogador`. As regras normais de produção, entrega e permissões continuam valendo.
5. Use `/nilo ia cancelar` para interromper uma consulta. Uma tarefa já iniciada segue as regras de `/nilo cancelar`. Para desligar, encerre a ponte e reinicie o servidor com `aiEnabled=false`.

| Objetivo | O que pedir ao modelo |
| --- | --- |
| `inicio` | Preparar um kit básico de madeira |
| `perigo` | Ativar a defesa próxima |
| `viagem` | Acompanhar o jogador |
| `pausa` | Esperar no local |
| `aventura` | Escolher a próxima preparação conforme a picareta, defesa e acompanhamento |

O modelo escolhe uma ação por consulta. Pode decidir não agir. Não luta diretamente contra o Dragão. A defesa atual considera monstros próximos que tenham como alvo o Nilo ou o jogador. As ordens manuais continuam disponíveis sem IA.

## Dados e limites

A comunicação usa um socket Unix local em `config/nilo-ia.sock`, restrito ao usuário do processo. Na modalidade de pedidos individuais, só atravessam o socket o modelo, o objetivo predefinido e três indicadores de estado. A ponte monta a pergunta com frases fixas. Nenhum nome, UUID, coordenada, histórico de chat ou texto livre do jogador é enviado pelo mod.

A ponte inicia a CLI como o usuário atual em pasta temporária, com entrada fechada, sandbox da CLI e restrição de execução do kernel. A CLI mantém a própria autenticação, telemetria e políticas de arquivo. A restrição de execução não isola todo o sistema de arquivos. Use uma conta de sistema dedicada para separar dados privados. A ponte recusa eventos de ferramenta, respostas conflitantes, campos extras e ações fora da lista. O mod nunca encaminha uma resposta ao interpretador de comandos do Minecraft.

O servidor revalida a sessão, o vínculo, a dimensão, o estado e o tempo antes de agir. Há uma consulta por vez, limitada a 48 s para a CLI, 55 s para a ponte no mod e menos de 60 s até a decisão no servidor. A ponte encerra após cinco minutos sem conexão. A desconexão interrompe a espera, sem garantia de estorno da cota.

Se aparecer indisponibilidade, confira o diretório de trabalho, o nome do modelo nos dois lados, a sessão da CLI e o saldo. Não use um arquivo de socket deixado por outra instância. Em caso de falha do isolamento, a ponte não deve iniciar. Para testar sem consultas, use `python3 -B -m unittest ia.test_ponte` na raiz do projeto.

## Nilo em modo livre experimental

O companheiro usa a própria mochila e o próprio corpo em Sobrevivência. Ative a IA conforme a configuração anterior. Na pasta da instância rode `python3 -B /caminho/Nilo-Mod/ia/ponte.py --livre --pedidos 6` e use `/nilo ia livre`. Escolha de 2 a 10 consultas para jogar. A última serve para o diário e encerra o modo. Cada turno pode consumir uma consulta do modelo. A conexão é independente da ponte dos pedidos individuais.

- Envie uma fala privada com `/nilo falar oi Nilo, como você está?`. Apenas essa mensagem explícita, com até 180 caracteres, entra no próximo turno. Evite dados pessoais. O modelo pode responder em texto e escolher até seis ações. O chat geral não é lido.
- Use `/nilo ia desligar` para voltar a seguir ou esperar, conforme a ordem anterior. Perder a ponte ou receber uma resposta inválida também devolve o controle ao mod, após o prazo de resposta se necessário. Não há reconexão automática. Para desabilitar o recurso na configuração, defina `aiEnabled=false` e reinicie. Uma tarefa livre não continua após reinício.
- A ponte recebe vida, horário, posições relativas, amostras das superfícies visíveis em várias direções, inimigos visíveis, tipos e quantidades na mochila e resultados do plano anterior. O modelo recebe as cinco anotações recentes e os respectivos planos. As anotações do modelo ficam em `config/diario-nilo-*.txt`. São relatos, sujeitos a erro. Não publique diários com dados privados.
- O Nilo anda, olha, pula, espera, quebra blocos comuns, coloca blocos sólidos de alguns tipos, fabrica ferramentas com as receitas do mod e pode atacar inimigos próximos. Pode modificar sua construção. Use só em mundo descartável. Hoje ele ainda não dispõe de todas as interações de um jogador, como disparar um arco, negociar ou ativar o portal do End. A comunicação é por turnos de texto. A perda de vida encerra a sessão.

## Registro do modo livre

No diretório do servidor ou da instância local, filtre `Nilo IA` em `logs/latest.log`. Cada linha de ação indica a sessão, o turno, os argumentos e o resultado observado pelo mod. O registro inclui ações descartadas e o retorno ao modo normal. Os campos `fala_jogador` e `fala_nilo` indicam se houve conversa naquele turno, sem gravar o texto no registro de ações.
