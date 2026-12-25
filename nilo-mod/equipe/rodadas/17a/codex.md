# Rodada 17a — Consulta inicial da Fase 1.1A (Diagnóstico)

- **Base:** `db4ccb3` (prévia `0.5.0-alpha.1`, `main`, 24 commits à frente de `origin/main`, com `nilo-mod/CONTEXTO.md` atualizado pós-ensaio).
- **Escopo:** Fase 1.1A — instrumentação de decisões, ações e resultados no `nilo-mod` e ganchos mínimos opcionais no `playerengine`, sem alterar decisões, defesa, mineração, iluminação, temporizadores ou permissões.
- **Agente consultado:** apenas `opencode` (`opencode/deepseek-v4.1-flash-free`), modo consulta (`--agent plan`), usando `Nilo-1.1A-OpenCode.txt`.
- **Critérios:** identificar testes que diferenciam recusa de apoio vs rota pendente e divergência solicitação/seleção/ação/resultado na defesa; verificar riscos de duplicação de guarda, ordem de decisões, deduplicação destrutiva e custo no tick.
