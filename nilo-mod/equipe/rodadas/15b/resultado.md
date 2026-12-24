# Regressão de IA

Em 23/12/2026 sobre 8a3e526, gemini-helium-high, raciocínio High. Em 14g conferiu cada vaga. Escolhido para isolar condições de rejeição. Entrega em 46,9 s, saída 0. Dez novos testes em CompanionBrainTest.java, sem correções. O agente não executou a suíte. O coordenador aplicou os dois patches intactos na mesma base e executou test --tests '*CompanionBrainTest' em cópia descartável. Passaram 18 de 18 e depois 103 JUnit e 90 GameTests na integração inicial, com build aprovado.

| Mudança isolada em decide | Teste que falhou com SEGUIR em vez de NADA |
| --- | --- |
| Aplicar trim à resposta | rejectsMalformedNonExactAndDecoratedReplies |
| Aceitar 60000 ms no limite | rejectsElapsedMillisOutsideValidRange |
| Ignorar a diferença entre snapshots | rejectsAnySingleFieldMismatchBetweenSnapshots |
| Ignorar disponibilidade | rejectsUnavailableSnapshotsEvenWhenEqual |

Cada mutante falhou apenas no teste indicado. A produção original foi restaurada entre as execuções. A recusa de ferramentas e o transporte são cobertos separadamente pelo coordenador.
