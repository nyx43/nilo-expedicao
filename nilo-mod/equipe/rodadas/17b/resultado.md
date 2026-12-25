# Resultado da rodada 17b — OpenCode (revisão dos trechos críticos 1.1A)

- **Modelo:** `opencode/deepseek-v4.1-flash-free` (`exit 0`, **45,2 s**).
- **Entrada:** `opencode.md` (3.897 caracteres) com trechos sanitizados reais de `TaskRunner`/`SingleTaskChain`, `LivingEntityInteractionManager`, `EngineTask`/`NiloEntity` e `MissionTrace`.
- **Proposta bruta:** `equipe-local/quadro/17b/opencode/proposta.md` (não versionada).

## Triagem dos 5 apontamentos contra o código real

1. **`SingleTaskChain` / `TaskRunner`:**
   - *Falso positivo parcial:* `equals` no lugar de identidade em `setTask` é comportamento original do `PlayerEngine` (preservado por escopo da 1.1A).
   - **Corrigido:** `lastFinishedWithoutReplacement` agora compara `this.mainTask == finishedTask` após `onTaskFinish` (não marca mais verdadeiro se outra tarefa tiver sido instalada). Também revalidamos `postDiag = this.mod.getDiagnosticListener()` em `TaskRunner` após `maxChain.tick()`.
2. **`breakGuard` duplicada:** *falso positivo.* `LivingEntityInteractionManager` avalia `breakGuard.test(pos)` uma única vez por ação e reutiliza o motivo em cache; a rechecagem dentro de `EngineTask.checkEngineBreak` é a guarda TOCTOU original em torno de `breakHooks.allowed`.
3. **`NiloEntity.clearWork()`:** *falso positivo contextual.* `work(next)` cria `EngineTask` (que registra o observador) antes de chamar `clearWork()`, portanto limpar apenas quando `task != null` (e em `updateBond()` na remoção) é o comportamento correto para não apagar o observador da nova tarefa. A revalidação de `postDiag` em `TaskRunner` foi aplicada.
4. **`hurt`/`die`/`pickupEngineItems`:**
   - *Falso positivo parcial:* `NiloEntity.hurt()` já salva `prev*` localmente e restaura no `finally`.
   - **Corrigido (defensivo):** `pickupEngineItems()` agora registra `tipo=coleta` e marca `picked = true` sempre que `taken > 0`, mesmo se `insertStack` retornar `false` após consumo parcial.
5. **`MissionTrace` (`NON_DEDUP_TYPES` e truncamento antes da deduplicação):**
   - *Já mitigado quanto a marcos:* marcos estratégicos ficam em deque separado (`MAX_MILESTONES=32`), nunca expulsos por eventos de `NON_DEDUP_TYPES`.
   - **Corrigido:** `dedupKey` agora incorpora `rawDetail.length() + "#" + rawDetail.hashCode()` quando truncado, evitando fusão de eventos distintos com prefixo idêntico. Teste de regressão adicionado em `MissionTraceTest`.
