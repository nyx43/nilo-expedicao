# Resultado da rodada 17a — OpenCode (revisão conceitual pré-implementação 1.1A)

- **Modelo:** `opencode/deepseek-v4.1-flash-free` (`exit 0`, **12,1 s**).
- **Entrada:** cópia exata de `Nilo-1.1A-OpenCode.txt` (`opencode.md`, 1.227 caracteres).
- **Proposta bruta:** `equipe-local/quadro/17a/opencode/proposta.md` (não versionada).
- **Limite declarado:** o painel não expôs o código local; a revisão foi conceitual.

## Aproveitamento real na Fase 1.1A

1. **Ambiguidade de `DestroyBlockTask` (apoio próprio vs. rota pendente):** aceito. Implementado no par de GameTests `supportBreakRefusalDistinguishedFromPendingRouteTargetA` e `supportBreakRefusalDistinguishedFromPendingRouteTargetB`, com contraprova no mundo real e prova negativa descartável (`apoio_proprio` → `recusado_generico`).
2. **Prioridade não identifica ação (`ProjectileProtectionWallTask`):** aceito. `TaskRunner` e `SingleTaskChain` emitem `defesa_selecao` distinguindo `proposta`, `instalada`, `executada` e `selecao` (`instalada`, `mantida_mesma_classe`, `mantida_por_igualdade`, `terminada_sem_substituicao`), validado em `defenseSelectionRecordsFleeRequestedWhileWallMaintained`.
3. **Instrumentação passiva:** aceito. `LivingEntityInteractionManager` e `EngineTask` reutilizam o resultado único de guarda sem chamada duplicada; `NON_DEDUP_TYPES` impede fusão de eventos físicos; `benchmark-1.1A.md` mede `db4ccb3` vs. `1.1A` normal vs. `1.1A` detalhado a 20 TPS.
