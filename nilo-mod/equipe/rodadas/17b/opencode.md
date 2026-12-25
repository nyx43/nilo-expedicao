Revise os trechos da Fase 1.1A (diagnóstico passivo). Aponte riscos concretos: (1) regressão, (2) guarda duplicada, (3) vazamento de observador, (4) erro em morte/coleta, (5) fusão/estouro de buffer. Sem redesign/1.1B.

1. TaskRunner + SingleTaskChain (playerengine):
```java
var diag = mod.getDiagnosticListener();
for (TaskChain c : chains) {
  if (diag != null && c instanceof SingleTaskChain s) s.resetDiagnosticTick();
  if (c.isActive()) { float p = c.getPriority(); if (p > maxP) { maxP = p; maxC = c; } }
}
...
maxC.tick();
if (diag != null && maxC instanceof SingleTaskChain s)
  diag.onTaskSelection(maxC.getName(), maxP, s.getLastSelectionOutcome(),
    s.getLastProposedTask(), installed, executed, s.didFinishWithoutReplacement(), trigger, proj);
// SingleTaskChain.onTick():
if (!mainTask.isFinished() && !mainTask.stopped()) mainTask.tick(this);
else { onTaskFinish(mod); if (mainTask != null) lastFinishedWithoutReplacement = true; }
// setTask(t):
lastProposedTask = t == null ? "null" : t.getClass().getSimpleName();
if (mainTask == null || !mainTask.equals(t)) {
  lastSelectionOutcome = t == null ? "limpa" : "instalada"; ...
} else lastSelectionOutcome = mainTask.getClass() == t.getClass() ? "mantida_mesma_classe" : "mantida_por_igualdade";
```

2. LivingEntityInteractionManager (playerengine):
```java
if (!breakGuard.test(pos)) { emitBreak(pos,"recusada","guarda",0,false,null); return false; }
boolean bl = world.removeBlock(pos, false);
if (bl) { block.destroy(...); if (breakPostHook != null) breakPostHook.accept(pos, blockState); }
ItemStack cur = livingEntity.getMainHandItem(); ItemStack copy = cur.copy();
boolean canHarvest = canHarvest(blockState, copy);
cur.getItem().mineBlock(cur, world, blockState, pos, livingEntity);
String brokenTool = (diag!=null && !copy.isEmpty() && copy.isDamageableItem() && livingEntity.getMainHandItem().isEmpty()) ? id(copy) : null;
if (bl && canHarvest && ruleDrops) Block.dropResources(...);
if (bl && diag!=null) diag.onBlockBreak(pos, id(blockState), "concluida", "-", id(copy), 1f, canHarvest, brokenTool);
// interactBlock: trackBuild = diag!=null && !suppressBuildDiagnostic && stack.getItem() instanceof BlockItem;
// usa o resultado único de placeGuard.test(...), registra antes/depois e InteractionResult.
```

3. EngineTask + NiloEntity (nilo-mod):
```java
// canEngineBreak(pos): return checkEngineBreak(pos) == null;
// checkEngineBreak(pos): checa permissao, mod/drops, ar, blockEntity, indestrutivel, apoio, breakHooks, recheck -> recordBreakDeny(pos, reason)
// NiloEntity.clearWork(): if (task != null) { task.stop(); task = null; engineInteraction.setDiagnosticListener(null); }
// EngineTask.stop() finally: interaction.setDiagnosticListener(null); controller.setDiagnosticListener(null);
```

4. NiloEntity.hurt / die / pickupEngineItems:
```java
// hurt(): salva prev* locais, seta pendingHurtSource/Before/Amount/Logged=false,
// chama super.hurt(); se hit && track && !pendingHurtLogged -> trace.damage(...,lethal=isDeadOrDying()), pendingHurtLogged=true; finally restaura prev*.
// die(): se pendingHurtSource==source && !pendingHurtLogged && task instanceof EngineTask -> trace.damage(...,true), pendingHurtLogged=true;
// captura inventoryFinal = MissionTrace.inventorySummary(this, task instanceof EngineTask) antes de stopWork()/super.die().
// pickupEngineItems(): pickedItem = stack.getItem(); count = stack.getCount();
// if (engineInventory.insertStack(stack)) { taken = count - stack.getCount(); if (taken > 0) log(pickedItem, taken, after); }
```

5. MissionTrace: `MAX_EVENTS=96`, `MAX_MILESTONES=32`, `MAX_LINE_CHARS=512`, `WINDOW=1200`. `NON_DEDUP_TYPES`: quebra, construcao, iluminacao, coleta, dano, morte, alvo_rejeitado, defesa_selecao, inventario, marco, inicio, retomada, resultado, interrupcao, retomada_cadeia, troca, progresso_recuperado.
Liste (severidade, local, risco, sugestão).
