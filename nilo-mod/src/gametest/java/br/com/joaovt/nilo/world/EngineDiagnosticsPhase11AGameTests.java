package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;
import static br.com.joaovt.nilo.world.EngineExpeditionLoopsGameTests.assertShort;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.construction.DestroyBlockTask;
import com.player2.playerengine.tasks.construction.ProjectileProtectionWallTask;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.SmeltTarget;
import com.player2.playerengine.util.helpers.StorageHelper;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Provas de aceitação da Fase 1.1A (Nilo-1.1A-casos.md). Valida estado real antes de conferir o diagnóstico. */
public final class EngineDiagnosticsPhase11AGameTests implements FabricGameTest {

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_support_a", timeoutTicks = 120)
    public void supportBreakRefusalDistinguishedFromPendingRouteTargetA(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 2, 6);
        var supportRel = new BlockPos(6, 1, 6);
        test.setBlock(supportRel, Blocks.COBBLESTONE);
        var supportAbs = test.absolutePos(supportRel);
        // Ar embaixo do apoio, simulando o cenário (-24,41,-12) sobre (-24,40,-12) e ar em (-24,39,-12).
        test.setBlock(new BlockPos(6, 0, 6), Blocks.AIR);
        // Cerca os lados para o Nilo permanecer sobre o próprio apoio durante os ticks iniciais.
        test.setBlock(new BlockPos(5, 2, 6), Blocks.BEDROCK);
        test.setBlock(new BlockPos(7, 2, 6), Blocks.BEDROCK);
        test.setBlock(new BlockPos(6, 2, 5), Blocks.BEDROCK);
        test.setBlock(new BlockPos(6, 2, 7), Blocks.BEDROCK);
        test.setBlock(new BlockPos(5, 3, 6), Blocks.BEDROCK);
        test.setBlock(new BlockPos(7, 3, 6), Blocks.BEDROCK);
        test.setBlock(new BlockPos(6, 3, 5), Blocks.BEDROCK);
        test.setBlock(new BlockPos(6, 3, 7), Blocks.BEDROCK);
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));

        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            // Exercita o caminho real da guarda de quebra sobre o próprio apoio.
            nilo.getInteractionManager().processBlockBreakingAction(
                    supportAbs, Action.START_DESTROY_BLOCK, Direction.UP, test.getLevel().getMaxBuildHeight(), 1);
            test.assertTrue(test.getLevel().getBlockState(supportAbs).is(Blocks.COBBLESTONE),
                    "Estado real: apoio permaneceu intacto");
            var events = nilo.trace.recent(test.getLevel().getGameTime());
            boolean hasSupportRefusal = events.stream().anyMatch(e ->
                    e.contains("tipo=quebra") && e.contains("resultado=recusada")
                            && e.contains("motivo=apoio_proprio")
                            && e.contains("blocoPos=(" + supportAbs.toShortString() + ")"));
            assertShort(test, hasSupportRefusal, nilo,
                    "Diagnóstico distinguiu recusa de apoio_proprio no alvo exato");
            nilo.trace.dump(nilo, "exemplo-11a-par1A-apoio");
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar missão");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_support_b", timeoutTicks = 160)
    public void supportBreakRefusalDistinguishedFromPendingRouteTargetB(GameTestHelper test) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 4, 2, 6);
        test.setBlock(new BlockPos(4, 1, 6), Blocks.COBBLESTONE);
        test.setBlock(new BlockPos(4, 0, 6), Blocks.AIR);
        // Alvo distinto cercado por bedrock para impedir quebra/rota imediata.
        var targetRel = new BlockPos(16, 2, 6);
        var targetAbs = test.absolutePos(targetRel);
        test.setBlock(targetRel, Blocks.STONE);
        for (Direction dir : Direction.values()) {
            test.setBlock(targetRel.relative(dir), Blocks.BEDROCK);
        }
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new DestroyBlockTask(targetAbs)),
                "Iniciar DestroyBlockTask para outro alvo");

        var seq = test.startSequence();
        seq.thenIdle(15);
        seq.thenExecute(() -> {
            test.assertTrue(test.getLevel().getBlockState(targetAbs).is(Blocks.STONE),
                    "Estado real: alvo distante intacto");
            var events = nilo.trace.recent(test.getLevel().getGameTime());
            boolean namesOtherTarget = events.stream().anyMatch(e ->
                    e.contains("alvo=(" + targetAbs.toShortString() + ")")
                            && e.contains("rota=")
                            && !e.contains("motivo=apoio_proprio"));
            boolean noSupportRefusal = events.stream().noneMatch(e -> e.contains("motivo=apoio_proprio"));
            assertShort(test, namesOtherTarget && noSupportRefusal, nilo,
                    "Diagnóstico distinguiu alvo distante com rota pendente sem falso apoio_proprio");
            nilo.trace.dump(nilo, "exemplo-11a-par1B-rota");
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar missão");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_obstacle_vs_collect", timeoutTicks = 600)
    public void obstacleClearanceDistinguishedFromCollection(GameTestHelper test) {
        floor(test, 18, 13);
        var owner = player(test);
        // Parte A: túnel fechado para impedir desvio; pointed_dripstone + stone bloqueando passagem.
        var niloA = companion(test, owner, 4, 1, 5);
        for (int x = 3; x <= 12; x++) {
            test.setBlock(new BlockPos(x, 1, 4), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 2, 4), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 3, 4), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 1, 6), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 2, 6), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 3, 6), Blocks.BEDROCK);
            test.setBlock(new BlockPos(x, 3, 5), Blocks.BEDROCK);
        }
        test.setBlock(new BlockPos(3, 1, 5), Blocks.BEDROCK);
        test.setBlock(new BlockPos(3, 2, 5), Blocks.BEDROCK);
        test.setBlock(new BlockPos(12, 1, 5), Blocks.BEDROCK);
        test.setBlock(new BlockPos(12, 2, 5), Blocks.BEDROCK);
        var obstacleAbs = test.absolutePos(new BlockPos(7, 1, 5));
        test.setBlock(new BlockPos(7, 1, 5), Blocks.POINTED_DRIPSTONE);
        test.setBlock(new BlockPos(7, 2, 5), Blocks.STONE);
        niloA.backpack().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        var destAbs = test.absolutePos(new BlockPos(11, 1, 5));
        test.assertTrue(niloA.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(destAbs)),
                "Iniciar deslocamento através do obstáculo");

        // Parte B: coleta explícita de pointed_dripstone em posição separada (mesmo lote).
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(
                test.getLevel().getBlockState(obstacleAbs).isAir(),
                "Aguardando quebra física do obstáculo"));
        seq.thenExecute(() -> {
            var evA = niloA.trace.recent(test.getLevel().getGameTime());
            boolean brokeNotCollect = evA.stream().anyMatch(e ->
                    e.contains("tipo=quebra") && e.contains("blocoPos=(" + obstacleAbs.toShortString() + ")")
                            && e.contains("proposito=abertura_passagem")
                            && !e.contains("proposito=coleta"));
            assertShort(test, brokeNotCollect, niloA,
                    "Abertura de passagem foi rotulada como abertura_passagem e não coleta");
            command(owner, "cancelar");
        });
        seq.thenIdle(5);
        seq.thenExecute(() -> {
            var targetCollect = new BlockPos(5, 1, 9);
            var collectAbs = test.absolutePos(targetCollect);
            test.setBlock(targetCollect, Blocks.POINTED_DRIPSTONE);
            niloA.moveTo(test.absolutePos(new BlockPos(4, 1, 9)).getX() + 0.5,
                    test.absolutePos(new BlockPos(4, 1, 9)).getY(),
                    test.absolutePos(new BlockPos(4, 1, 9)).getZ() + 0.5, 0, 0);
            test.assertTrue(niloA.runEngine(owner, WorkNote.COMPLETE,
                    ignored -> TaskCatalogue.getItemTask(new ItemTarget(Items.POINTED_DRIPSTONE, 1))),
                    "Iniciar coleta explícita de pointed_dripstone");
            test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(collectAbs).inflate(6.0))
                    .forEach(ItemEntity::discard);
        });
        seq.thenWaitUntil(() -> test.assertTrue(
                niloA.backpack().countItem(Items.POINTED_DRIPSTONE) >= 1,
                "Coletou pointed_dripstone no estado real"));
        seq.thenExecute(() -> {
            var evB = niloA.trace.recent(test.getLevel().getGameTime());
            boolean hasCollectPurpose = evB.stream().anyMatch(e ->
                    e.contains("tipo=quebra") && e.contains("proposito=coleta")
                            && e.contains("minecraft:pointed_dripstone"));
            boolean hasPickup = evB.stream().anyMatch(e ->
                    e.contains("tipo=coleta") && e.contains("minecraft:pointed_dripstone"));
            assertShort(test, hasCollectPurpose && hasPickup, niloA,
                    "Coleta explícita registrou proposito=coleta e tipo=coleta");
            command(owner, "cancelar");
            cleanDrops(test, 18, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_defense_divergence", timeoutTicks = 400)
    public void defenseSelectionRecordsFleeRequestedWhileWallMaintained(GameTestHelper test) {
        floor(test, 22, 13);
        for (int x = 1; x <= 20; x++) {
            for (int z = 1; z <= 11; z++) {
                test.setBlock(x, 4, z, Blocks.STONE);
                if (x == 1 || x == 20 || z == 1 || z == 11) {
                    for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 9, 1, 5);
        nilo.setHealth(8.0F);
        nilo.getHungerManager().setFoodLevel(20);
        nilo.getHungerManager().setSaturationLevel(0.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 32));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));
        Skeleton skeleton = EntityType.SKELETON.create(test.getLevel());
        // Distância 9m: > 8m para não disparar retreat_low_hp antes do arco, e <= 12m para observeThreat.
        var sPos = test.absolutePos(new BlockPos(18, 1, 5));
        skeleton.moveTo(sPos.getX() + 0.5, sPos.getY(), sPos.getZ() + 0.5, 90.0F, 0.0F);
        skeleton.setNoAi(true);
        skeleton.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        skeleton.setTarget(nilo);
        skeleton.setPersistenceRequired();
        test.getLevel().addFreshEntity(skeleton);
        skeleton.startUsingItem(InteractionHand.MAIN_HAND);

        boolean[] started = {false};
        boolean[] sawWall = {false};
        boolean[] spawnedCloserHostile = {false};
        int[] wallEventIndex = {-1};
        double[] posAtSwitch = new double[3];
        long[] tickAtSwitch = {-1L};
        long startBase = test.getLevel().getGameTime();
        test.succeedWhen(() -> {
            if (!started[0]) {
                if (test.getLevel().getGameTime() - startBase < 14) {
                    test.assertTrue(false, "Aquecendo arco do esqueleto");
                }
                started[0] = true;
                nilo.setHealth(8.0F);
                nilo.getHungerManager().setFoodLevel(20);
                nilo.getHungerManager().setSaturationLevel(0.0F);
                nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));
            }
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            if (!sawWall[0]) {
                for (int i = 0; i < ev.size(); i++) {
                    String line = ev.get(i);
                    if (line.contains("tipo=defesa_selecao") && line.contains("executada=ProjectileProtectionWallTask")) {
                        sawWall[0] = true;
                        wallEventIndex[0] = i;
                        break;
                    }
                }
            }
            if (sawWall[0] && !spawnedCloserHostile[0]) {
                spawnedCloserHostile[0] = true;
                posAtSwitch[0] = nilo.getX();
                posAtSwitch[1] = nilo.getY();
                posAtSwitch[2] = nilo.getZ();
                tickAtSwitch[0] = test.getLevel().getGameTime();
                var zombie = EntityType.ZOMBIE.create(test.getLevel());
                var zPos = nilo.blockPosition().relative(Direction.EAST, 4);
                zombie.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 90.0F, 0.0F);
                zombie.setTarget(nilo);
                zombie.setPersistenceRequired();
                test.getLevel().addFreshEntity(zombie);
            }
            List<String> afterSwitch = wallEventIndex[0] >= 0 && wallEventIndex[0] + 1 <= ev.size()
                    ? ev.subList(wallEventIndex[0] + 1, ev.size()) : List.of();
            boolean maintainedByEquality = afterSwitch.stream().anyMatch(e ->
                    e.contains("tipo=defesa_selecao")
                            && e.contains("proposta=RunAwayFromHostilesTask")
                            && e.contains("instalada=ProjectileProtectionWallTask")
                            && e.contains("selecao=mantida_por_igualdade"));
            assertShort(test, !maintainedByEquality, nilo,
                    "Regressão 1.1B: fuga proposta não pode manter ProjectileProtectionWallTask por igualdade");
            boolean executedFlee = afterSwitch.stream().anyMatch(e ->
                    e.contains("tipo=defesa_selecao")
                            && e.contains("proposta=RunAwayFromHostilesTask")
                            && e.contains("instalada=RunAwayFromHostilesTask")
                            && e.contains("executada=RunAwayFromHostilesTask"));
            double moved = spawnedCloserHostile[0]
                    ? Math.hypot(nilo.getX() - posAtSwitch[0], nilo.getZ() - posAtSwitch[2]) : 0.0;
            boolean fledPhysically = moved >= 1.5;
            assertShort(test, sawWall[0] && executedFlee && fledPhysically, nilo,
                    "1.1B parede→fuga efetiva (wall=" + sawWall[0] + " flee=" + executedFlee
                            + " moved=" + String.format(java.util.Locale.ROOT, "%.2f", moved) + ")");
            nilo.trace.dump(nilo, "exemplo-11b-parede-para-fuga");
            command(owner, "cancelar");
            cleanDrops(test, 22, 13);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_defense_control", timeoutTicks = 200)
    public void defenseSelectionControlRecordsDefeatedProposalWithoutExecution(GameTestHelper test) {
        floor(test, 16, 13);
        for (int x = 1; x <= 14; x++) {
            for (int z = 1; z <= 11; z++) {
                test.setBlock(x, 4, z, Blocks.STONE);
                if (x == 1 || x == 14 || z == 1 || z == 11) {
                    for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        var zombie = EntityType.ZOMBIE.create(test.getLevel());
        var zPos = test.absolutePos(new BlockPos(9, 1, 5));
        zombie.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 90.0F, 0.0F);
        zombie.setTarget(nilo);
        zombie.setPersistenceRequired();
        test.getLevel().addFreshEntity(zombie);

        nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));
        var runner = findController(nilo).getTaskRunner();
        var competitor = new com.player2.playerengine.tasks.base.TaskChain(runner) {
            @Override public boolean isActive() { return true; }
            @Override public float getPriority() { return 200; }
            @Override public String getName() { return "Controle de seleção"; }
            @Override protected void onTick() {}
            @Override protected void onStop() {}
            @Override public void onInterrupt(com.player2.playerengine.tasks.base.TaskChain other) {}
        };
        test.succeedWhen(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean lost = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("proposta=RunAwayFromHostilesTask")
                    && e.contains("selecao=nao_selecionada")
                    && e.contains("executada=-"));
            assertShort(test, lost && runner.getCurrentTaskChain() == competitor, nilo,
                    "Controle: proposta derrotada por outra cadeia registra nao_selecionada sem execução");
            command(owner, "cancelar");
            cleanDrops(test, 16, 13);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_wall_attempts", timeoutTicks = 120)
    public void wallAttemptRecordsOffHotbarAndRefusedPlacement(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var controllerField = findController(nilo);
            var wallTask = new ProjectileProtectionWallTask(controllerField);
            wallTask.controller = controllerField;
            // Caso 1: material fora da barra rápida (slot 10).
            nilo.getLivingInventory().main.set(10, new ItemStack(Items.COBBLESTONE, 8));
            var targetA = test.absolutePos(new BlockPos(7, 2, 5));
            boolean placedOffHotbar = wallTask.place(targetA, InteractionHand.MAIN_HAND, 10);
            test.assertTrue(!placedOffHotbar && test.getLevel().getBlockState(targetA).isAir(),
                    "Estado real: material fora da barra não colocou bloco");
            // Caso 2: sem apoio (flutuando no ar).
            nilo.getLivingInventory().main.set(0, new ItemStack(Items.COBBLESTONE, 8));
            var targetB = test.absolutePos(new BlockPos(8, 3, 5));
            boolean placedNoSupport = wallTask.place(targetB, InteractionHand.MAIN_HAND, 0);
            test.assertTrue(!placedNoSupport && test.getLevel().getBlockState(targetB).isAir(),
                    "Estado real: bloco sem apoio não foi colocado");
            // Caso 3: interação recusada pelo placeGuard.
            nilo.getInteractionManager().setPlaceGuard(pos -> false);
            var targetC = test.absolutePos(new BlockPos(6, 1, 5));
            boolean placedDenied = wallTask.place(targetC, InteractionHand.MAIN_HAND, 0);
            test.assertTrue(test.getLevel().getBlockState(targetC).isAir(),
                    "Estado real: bloco recusado não existe no mundo (ret=" + placedDenied + ")");

            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean hasOffHotbar = ev.stream().anyMatch(e ->
                    e.contains("tipo=construcao") && e.contains("resultado=material_fora_barra") && e.contains("barra=nao"));
            boolean hasNoSupport = ev.stream().anyMatch(e ->
                    e.contains("tipo=construcao") && e.contains("resultado=sem_apoio"));
            boolean hasRefused = ev.stream().anyMatch(e ->
                    e.contains("tipo=construcao") && e.contains("cat=parede")
                            && e.contains("resultado=recusada")
                            && e.contains("inter=FAIL")
                            && e.contains("blocoDepois=minecraft:air"));
            assertShort(test, hasOffHotbar && hasNoSupport && hasRefused, nilo,
                    "Parede registrou material_fora_barra, sem_apoio e recusada/FAIL");
            nilo.trace.dump(nilo, "exemplo-11a-par3B-parede");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_torch_cycle", timeoutTicks = 160)
    public void torchPlaceBreakReplaceCycleAndSeparatePickup(GameTestHelper test) {
        floor(test, 13, 13);
        test.getLevel().setDayTime(15000L);
        // Sala escura para permitir colocação natural pelo EngineLights.
        for (int x = 2; x <= 10; x++) {
            for (int z = 2; z <= 10; z++) {
                test.setBlock(x, 4, z, Blocks.STONE);
                if (x == 2 || x == 10 || z == 2 || z == 10) {
                    for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.engineLights = false;
        var engineTask = new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0);
        nilo.work(engineTask);
        var torchPos = test.absolutePos(new BlockPos(5, 1, 5));
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(
                test.getLevel().getMaxLocalRawBrightness(torchPos) < 8,
                "Luz estabilizada no escuro"));
        seq.thenExecute(() -> {
            nilo.engineLights = true;
            var lights = new EngineLights(nilo);
            // Semeia lastVisited=(5,1,5) sem tocha para evitar colocação em bloco vizinho.
            nilo.getLivingInventory().main.set(0, ItemStack.EMPTY);
            nilo.moveTo(torchPos.getX() + 0.5, torchPos.getY(), torchPos.getZ() + 0.5, 0, 0);
            lights.tick(owner, nilo.getLivingInventory(), java.util.Set.of());
            nilo.getLivingInventory().main.set(0, new ItemStack(Items.TORCH, 4));
            var stepPos = test.absolutePos(new BlockPos(6, 1, 5));
            nilo.moveTo(stepPos.getX() + 0.5, stepPos.getY(), stepPos.getZ() + 0.5, 0, 0);
            var reserved = new java.util.HashSet<BlockPos>();
            for (var p : BlockPos.betweenClosed(stepPos.offset(-1, 0, -1), stepPos.offset(1, 0, 1))) {
                reserved.add(p.immutable());
            }
            new EngineLights(nilo).tick(owner, nilo.getLivingInventory(), reserved);
            test.assertTrue(test.getLevel().getBlockState(torchPos).isAir()
                    && EngineLights.countTorches(nilo.getLivingInventory()) == 4,
                    "A iluminação não deve ocupar o apoio previsto pela navegação");
            lights.tick(owner, nilo.getLivingInventory(), java.util.Set.of());
            test.assertTrue(test.getLevel().getBlockState(torchPos).is(Blocks.TORCH),
                    "Estado real: tocha colocada em (5,1,5)");
            // Quebra a mesma tocha, libera o pickup do drop real e aguarda luz cair e espaço ficar livre.
            nilo.getInteractionManager().tryBreakBlock(torchPos);
            nilo.engineLights = false;
            test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(torchPos).inflate(1.5))
                    .forEach(ItemEntity::setNoPickUpDelay);
            nilo.moveTo(torchPos.getX() + 0.5, torchPos.getY(), torchPos.getZ() + 0.5, 0, 0);
            test.assertTrue(test.getLevel().getBlockState(torchPos).isAir(),
                    "Estado real: tocha quebrada em (5,1,5)");
        });
        seq.thenWaitUntil(() -> {
            test.assertTrue(test.getLevel().getMaxLocalRawBrightness(torchPos) < 8,
                    "Escuro após quebrar tocha");
            test.assertTrue(test.getLevel().getEntities(
                    (net.minecraft.world.entity.Entity) null, new AABB(torchPos),
                    entity -> entity.isAlive() && entity != nilo).isEmpty(),
                    "Drop recolhido e posição livre em (5,1,5)");
        });
        seq.thenExecute(() -> {
            nilo.engineLights = true;
            var stepPos = test.absolutePos(new BlockPos(6, 1, 5));
            var lights2 = new EngineLights(nilo);
            var saved2 = nilo.getLivingInventory().main.get(0).copy();
            nilo.getLivingInventory().main.set(0, ItemStack.EMPTY);
            nilo.moveTo(torchPos.getX() + 0.5, torchPos.getY(), torchPos.getZ() + 0.5, 0, 0);
            lights2.tick(owner, nilo.getLivingInventory(), java.util.Set.of());
            nilo.getLivingInventory().main.set(0, saved2.isEmpty() ? new ItemStack(Items.TORCH, 4) : saved2);
            nilo.moveTo(stepPos.getX() + 0.5, stepPos.getY(), stepPos.getZ() + 0.5, 0, 0);
            lights2.tick(owner, nilo.getLivingInventory(), java.util.Set.of());
            test.assertTrue(test.getLevel().getBlockState(torchPos).is(Blocks.TORCH),
                    "Estado real: tocha recolocada em (5,1,5)");
            // Coloca também uma tocha solta em outra coordenada para recolhimento separado.
            var dropPos = test.absolutePos(new BlockPos(7, 1, 5));
            var drop = new ItemEntity(test.getLevel(), dropPos.getX() + 0.5, dropPos.getY() + 0.2, dropPos.getZ() + 0.5,
                    new ItemStack(Items.TORCH, 1));
            drop.setNoPickUpDelay();
            test.getLevel().addFreshEntity(drop);
            nilo.moveTo(dropPos.getX() + 0.5, dropPos.getY(), dropPos.getZ() + 0.5, 0, 0);
        });
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            long lightEvents = ev.stream().filter(e -> e.contains("tipo=iluminacao")
                    && e.contains("resultado=confirmada")
                    && e.contains("pos=(" + torchPos.toShortString() + ")")).count();
            long breakEvents = ev.stream().filter(e -> e.contains("tipo=quebra") && e.contains("minecraft:torch")).count();
            long pickupEvents = ev.stream().filter(e -> e.contains("tipo=coleta") && e.contains("minecraft:torch")).count();
            assertShort(test, lightEvents >= 2 && breakEvents >= 1 && pickupEvents >= 1, nilo,
                    "Ciclo tocha preservado sem fusão: luz=" + lightEvents + " quebra=" + breakEvents + " coleta=" + pickupEvents);
            command(owner, "cancelar");
            cleanDrops(test, 13, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_inventory_tool", timeoutTicks = 120)
    public void inventoryDistinguishesMissingPickaxeFromEconomyReservedIron(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        // A: só picareta de madeira perto de IRON_ORE -> oportunidade_resumo sem_ferramenta.
        test.setBlock(new BlockPos(6, 1, 5), Blocks.IRON_ORE);
        nilo.engineOre = true;
        nilo.enginePickaxeEconomy = true;
        nilo.backpack().setItem(0, new ItemStack(Items.WOODEN_PICKAXE));

        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0)));
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean noTool = ev.stream().anyMatch(e -> e.contains("tipo=oportunidade_resumo") && e.contains("sem_ferramenta=")
                    && e.contains("item=minecraft:raw_iron") && e.contains("motivo=sem_ferramenta")
                    && e.contains("exemplo=(" + test.absolutePos(new BlockPos(6, 1, 5)).toShortString() + ")"));
            assertShort(test, noTool, nilo, "Resumo de oportunidade registrou sem_ferramenta para IRON_ORE");
        });
        seq.thenExecute(() -> {
            // B: adiciona iron_pickaxe e consulta melhor ferramenta para STONE com economia ligada.
            nilo.getLivingInventory().main.set(1, new ItemStack(Items.IRON_PICKAXE));
            var ctrl = findController(nilo);
            StorageHelper.getBestToolSlot(ctrl, Blocks.STONE.defaultBlockState());
            var ev2 = nilo.trace.recent(test.getLevel().getGameTime());
            boolean econLogged = ev2.stream().anyMatch(e ->
                    e.contains("tipo=ferramenta") && e.contains("acao=economia_picareta")
                            && e.contains("melhorDisponivel=minecraft:iron_pickaxe"));
            assertShort(test, econLogged, nilo, "Economia registrou iron_pickaxe disponível mas poupada");
            // C: fabricação por excedente vs EngineTorchRestock distinguida por origem.
            nilo.getLivingInventory().main.set(2, new ItemStack(Items.COAL, 8));
            nilo.getLivingInventory().main.set(3, new ItemStack(Items.STICK, 4));
            boolean crafted = EngineLights.craftBatchFromSurplus(
                    test.getLevel(), nilo.getLivingInventory(), EngineLights.SMELT_COAL_RESERVE, false,
                    nilo, "EngineLights_excedente");
            test.assertTrue(crafted, "Fabricou lote de 4 tochas com excedente");
            var ev3 = nilo.trace.recent(test.getLevel().getGameTime());
            boolean hasOrigin = ev3.stream().anyMatch(e ->
                    e.contains("tipo=inventario") && e.contains("origem=EngineLights_excedente")
                            && e.contains("carvaoAntes=8") && e.contains("carvaoDepois=7"));
            assertShort(test, hasOrigin, nilo, "Origem EngineLights_excedente e saldos de carvão registrados");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_real_stall", timeoutTicks = 2000)
    public void productiveFurnaceWaitDistinguishedFromRealStallAndRecovery(GameTestHelper test) {
        floor(test, 16, 13);
        // Caixa completamente fechada de bedrock (piso, paredes e teto) para impedir fuga/escavação por > 1200 ticks.
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                test.setBlock(x, 0, z, Blocks.BEDROCK);
                test.setBlock(x, 3, z, Blocks.BEDROCK);
                if (x == 5 && z == 5) continue;
                test.setBlock(x, 1, z, Blocks.BEDROCK);
                test.setBlock(x, 2, z, Blocks.BEDROCK);
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var unreachable = test.absolutePos(new BlockPos(13, 1, 5));
        test.setBlock(new BlockPos(13, 1, 5), Blocks.STONE);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(unreachable)),
                "Iniciar tarefa bloqueada para stall real >1200 ticks");

        boolean[] sawStall = {false};
        long[] insertedTick = {-1L};
        boolean[] opened = {false};
        int exitMinX = test.absolutePos(new BlockPos(7, 1, 5)).getX();
        test.succeedWhen(() -> {
            long now = test.getLevel().getGameTime();
            var ev = nilo.trace.recent(now);
            if (!sawStall[0] && ev.stream().anyMatch(e -> e.contains("tipo=sem_progresso") && e.contains("criterio="))) {
                sawStall[0] = true;
            }
            assertShort(test, sawStall[0], nilo,
                    "Stall real >1200 ticks detectado com categoria/criterio: " + nilo.trace.shortSummary(now));
            if (insertedTick[0] < 0) {
                insertedTick[0] = now;
                // Fase 2 (não-falsificação): inserir item irrelevante preso na caixa NÃO pode recuperar o stall.
                nilo.getLivingInventory().insertStack(new ItemStack(Items.COBBLESTONE, 1));
            }
            boolean prematureRecovery = ev.stream().anyMatch(e -> e.contains("tipo=progresso_recuperado"));
            if (!opened[0]) {
                assertShort(test, !prematureRecovery, nilo,
                        "Item irrelevante dentro da caixa fechada não pode emitir progresso_recuperado");
                if (now >= insertedTick[0] + 45) {
                    opened[0] = true;
                    // Fase 3 (recuperação real): abre a parede leste para o Nilo caminhar rumo ao destino.
                    for (int x = 6; x <= 7; x++) {
                        test.setBlock(x, 1, 5, Blocks.AIR);
                        test.setBlock(x, 2, 5, Blocks.AIR);
                    }
                }
                assertShort(test, false, nilo, "Aguardando janela de 45 ticks após item irrelevante antes de abrir saída");
            }
            boolean recovered = ev.stream().anyMatch(e -> e.contains("tipo=progresso_recuperado"));
            boolean leftBox = nilo.blockPosition().getX() >= exitMinX;
            assertShort(test, recovered && leftBox, nilo,
                    "Recuperação real exige progresso_recuperado e saída da caixa (recovered="
                            + recovered + " leftBox=" + leftBox + ")");
            command(owner, "cancelar");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11a_furnace_wait", timeoutTicks = 900)
    public void productiveFurnaceWaitDoesNotTriggerBlockedAlert(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.setBlock(new BlockPos(6, 1, 5), Blocks.FURNACE);
        nilo.backpack().setItem(0, new ItemStack(Items.RAW_IRON, 4));
        nilo.backpack().setItem(1, new ItemStack(Items.COAL, 2));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored ->
                new SmeltInFurnaceTask(new SmeltTarget(new ItemTarget(Items.IRON_INGOT, 4), new ItemTarget(Items.RAW_IRON, 4)))),
                "Iniciar fundição produtiva de 4 ferros");
        test.succeedWhen(() -> {
            int ingots = nilo.backpack().countItem(Items.IRON_INGOT);
            assertShort(test, ingots == 4, nilo, "Fornalha fundiu 4 lingotes: " + ingots);
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean noFalseBlock = ev.stream().noneMatch(e -> e.contains("categoria=bloqueio_confirmado"));
            assertShort(test, noFalseBlock, nilo, "Espera produtiva não gerou falso bloqueio_confirmado");
            command(owner, "cancelar");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11a_lifecycle", timeoutTicks = 200)
    public void lifecycleMilestonesSurviveWindowAndListenersAreCleared(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        @SuppressWarnings("removal")
        var stranger = test.makeMockServerPlayerInLevel();
        stranger.moveTo(test.absolutePos(new BlockPos(4, 1, 5)), 0, 0);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, 3));
        nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));

        var seq = test.startSequence();
        seq.thenIdle(5);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.getInteractionManager().getDiagnosticListener() != null,
                    "Observador anexado durante tarefa ativa");
            test.assertTrue(command(owner, "motor diagnostico detalhado ligar") == 1,
                    "Ligar modo detalhado");
            test.assertTrue(nilo.trace.isDetailed(test.getLevel().getGameTime()),
                    "Modo detalhado ativo");
            test.assertTrue(command(stranger, "motor diagnostico detalhado ligar") == 0,
                    "Outro dono recusado no modo detalhado");
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar tarefa");
            test.assertTrue(nilo.getInteractionManager().getDiagnosticListener() == null,
                    "Observador removido após cancelamento");

            // Reinicia e mata para verificar dano letal único + marcos + inventarioFinal.
            nilo.work(new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 0));
        });
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            owner.setGameMode(GameType.SPECTATOR);
            nilo.hurt(nilo.damageSources().magic(), 100.0F);
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.getInteractionManager().getDiagnosticListener() == null,
                    "Observador removido após morte");
            test.assertTrue(command(owner, "motor diagnostico") == 1,
                    "Dono em espectador consulta diagnóstico pós-morte");
            test.assertTrue(command(stranger, "motor diagnostico") == 0,
                    "Outro jogador recusado no diagnóstico pós-morte");
            var death = MissionTrace.lastDeath(owner.getUUID());
            test.assertTrue(death != null && !death.milestones().isEmpty(),
                    "Marcos preservados no snapshot pós-morte");
            test.assertTrue(death.inventoryAtDeath().contains("diam=3"),
                    "Inventário pré-drop capturado na morte: " + death.inventoryAtDeath());
            long lethalCount = death.events().stream().filter(e -> e.contains("tipo=dano") && e.contains("letal=sim")).count();
            test.assertTrue(lethalCount == 1, "Dano letal registrado exatamente uma vez: " + lethalCount);
            cleanDrops(test, 13, 13);
            MissionTrace.clearDeathSnapshots();
        });
        seq.thenSucceed();
    }

    private static PlayerEngineController findController(NiloEntity nilo) {
        try {
            var taskField = NiloEntity.class.getDeclaredField("task");
            taskField.setAccessible(true);
            var engine = taskField.get(nilo);
            var ctrlField = EngineTask.class.getDeclaredField("controller");
            ctrlField.setAccessible(true);
            return (PlayerEngineController) ctrlField.get(engine);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void cleanDrops(GameTestHelper test, int width, int depth) {
        var box = new AABB(test.absolutePos(new BlockPos(0, 0, 0)))
                .minmax(new AABB(test.absolutePos(new BlockPos(width, 6, depth))))
                .inflate(4.0);
        test.getLevel().getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
    }

    private static void floor(GameTestHelper test, int width, int depth) {
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 5; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        return owner;
    }

    private static NiloEntity companion(GameTestHelper test, ServerPlayer owner, int x, int y, int z) {
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(x, y, z));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }
}
