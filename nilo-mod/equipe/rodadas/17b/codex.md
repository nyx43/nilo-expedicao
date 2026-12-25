# Rodada 17b — Revisão independente do código implementado (Fase 1.1A)

Escopo: revisão estática dos trechos mais arriscados da instrumentação da Fase 1.1A (sem alterar comportamento de gameplay, sem dependência reversa `playerengine -> nilo-mod`, sem chamada duplicada de guarda).

Arquivos cobertos no pedido `opencode.md`:
- `playerengine/.../chains/SingleTaskChain.java` e `tasks/base/TaskRunner.java`
- `playerengine/.../automaton/api/entity/LivingEntityInteractionManager.java`
- `nilo-mod/.../world/EngineTask.java` (`checkEngineBreak`, `clearWork`, `stop`)
- `nilo-mod/.../world/NiloEntity.java` (`hurt`, `die`, `pickupEngineItems`)
- `nilo-mod/.../world/MissionTrace.java` (deduplicação, `MAX_LINE_CHARS=512`, `NON_DEDUP_TYPES`, `MAX_MILESTONES=32`)
- `nilo-mod/.../world/EngineDiagnosticsPhase11AGameTests.java` (trecho de verificação estado real + diagnóstico)

Objetivo: detectar qualquer regressão comportamental, duplicação de guarda, vazamento de observador, falha de ordenação em morte/coleta ou risco de buffer/deduplicação antes da validação final limpa.
