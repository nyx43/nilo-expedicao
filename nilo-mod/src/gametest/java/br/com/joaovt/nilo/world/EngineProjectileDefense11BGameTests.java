package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;
import static br.com.joaovt.nilo.world.EngineExpeditionLoopsGameTests.assertShort;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.mixins.PersistentProjectileEntityAccessor;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.construction.ProjectileProtectionWallTask;
import com.player2.playerengine.tasks.construction.ProjectileWallPlanner;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.util.baritone.GoalRetreat;
import java.util.ArrayList;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Regressões da Fase 1.1B (defesa contra projéteis):
 * separação observar -> propor -> escolher -> validar -> executar -> confirmar -> atualizar estado,
 * abandono rápido de parede inviável, cobertura confirmada no servidor, interrupção/retomada e limpeza.
 */
public final class EngineProjectileDefense11BGameTests implements FabricGameTest {

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_valid_wall", timeoutTicks = 220)
    public void validWallConfirmedOnServerBlocksLineOfAttackAndConsumesExactBlocks(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));

        var skeleton = aimedSkeleton(test, nilo, 15, 1, 6, 90.0F);

        long[] startTick = {-1L};
        long[] confirmedTick = {-1L};
        int[] blocksAfterConfirm = {-1};
        var seq = test.startSequence();
        // Aguarda arco atingir >12 ticks antes de iniciar o motor para isolar reação direta à mira.
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            setStableLowHp(nilo);
            startTick[0] = test.getLevel().getGameTime();
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()),
                    "Iniciar missão base");
        });
        seq.thenWaitUntil(() -> {
            boolean covered = ProjectileWallPlanner.isLineOfAttackCovered(
                    test.getLevel(), nilo, skeleton.getEyePosition());
            int cobble = countCobble(nilo);
            assertShort(test, covered && cobble == 14, nilo,
                    "Aguardando cobertura confirmada no servidor (covered=" + covered + " cobble=" + cobble + ")");
            confirmedTick[0] = test.getLevel().getGameTime();
            blocksAfterConfirm[0] = cobble;
        });
        seq.thenIdle(15);
        seq.thenExecute(() -> {
            long reactionTicks = confirmedTick[0] - startTick[0];
            int cobbleAfterIdle = countCobble(nilo);
            boolean stillCovered = ProjectileWallPlanner.isLineOfAttackCovered(
                    test.getLevel(), nilo, skeleton.getEyePosition());
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            long confirmedBuilds = ev.stream()
                    .filter(e -> e.contains("tipo=construcao") && e.contains("cat=parede") && e.contains("resultado=confirmada"))
                    .count();
            assertShort(test, stillCovered && cobbleAfterIdle == 14 && blocksAfterConfirm[0] == 14
                            && confirmedBuilds == 2 && reactionTicks >= 0 && reactionTicks <= 8, nilo,
                    "Parede válida confirmada (covered=" + stillCovered + " cobble=" + cobbleAfterIdle
                            + " builds=" + confirmedBuilds + " ticks=" + reactionTicks + ")");
            skeleton.discard();
            command(owner, "cancelar");
            cleanDrops(test, 22, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_opposite_dirs", timeoutTicks = 260)
    public void validWallWorksAcrossOppositeDirectionsAndNegativeCoordinates(GameTestHelper test) {
        floor(test, 22, 19);
        var owner = player(test);
        // Arena GameTest já possui Z negativo; testa cobertura real nas direções -X (Oeste) e -Z (Norte).
        var nilo = companion(test, owner, 12, 1, 12);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));

        var skeletonWest = aimedSkeleton(test, nilo, 3, 1, 12, -90.0F);
        var centerPos = test.absolutePos(new BlockPos(12, 1, 12));

        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            nilo.moveTo(centerPos.getX() + 0.5, centerPos.getY(), centerPos.getZ() + 0.5, 90.0F, 0.0F);
            nilo.setDeltaMovement(Vec3.ZERO);
            setStableLowHp(nilo);
            test.assertTrue(
                    nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()),
                    "Iniciar tarefa para testar direção -X");
        });
        seq.thenWaitUntil(() -> {
            boolean coveredWest = ProjectileWallPlanner.isLineOfAttackCovered(
                    test.getLevel(), nilo, skeletonWest.getEyePosition());
            assertShort(test, coveredWest && countCobble(nilo) == 14, nilo,
                    "Cobertura a Oeste (-X) confirmada (covered=" + coveredWest + " cobble=" + countCobble(nilo) + ")");
        });
        seq.thenExecute(() -> {
            skeletonWest.discard();
            nilo.defend = false;
            nilo.moveTo(centerPos.getX() + 0.5, centerPos.getY(), centerPos.getZ() + 0.5, 180.0F, 0.0F);
            nilo.setDeltaMovement(Vec3.ZERO);
            aimedSkeleton(test, nilo, 12, 1, 3, 0.0F);
        });
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            nilo.moveTo(centerPos.getX() + 0.5, centerPos.getY(), centerPos.getZ() + 0.5, 180.0F, 0.0F);
            nilo.setDeltaMovement(Vec3.ZERO);
            setStableLowHp(nilo);
            nilo.defend = true;
        });
        seq.thenWaitUntil(() -> {
            var northSkeleton = test.getLevel().getEntitiesOfClass(Skeleton.class, nilo.getBoundingBox().inflate(14.0))
                    .stream().filter(Skeleton::isAlive).findFirst().orElse(null);
            boolean coveredNorth = northSkeleton != null
                    && ProjectileWallPlanner.isLineOfAttackCovered(test.getLevel(), nilo, northSkeleton.getEyePosition());
            assertShort(test, coveredNorth && countCobble(nilo) == 12, nilo,
                    "Cobertura a Norte (-Z) confirmada (covered=" + coveredNorth + " cobble=" + countCobble(nilo) + ")");
        });
        seq.thenExecute(() -> {
            test.getLevel().getEntitiesOfClass(Skeleton.class, nilo.getBoundingBox().inflate(16.0))
                    .forEach(Skeleton::discard);
            command(owner, "cancelar");
            cleanDrops(test, 22, 19);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_finished_task", timeoutTicks = 200)
    public void alreadyFinishedWallTaskIsClearedAndReplacedWithoutStall(GameTestHelper test) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 9, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        var holdGoal = test.absolutePos(new BlockPos(9, 1, 6));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(holdGoal)),
                "Iniciar tarefa base");

        double[] startPos = new double[2];
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var ctrl = findController(nilo);
            var defense = ctrl.getMobDefenseChain();
            // Instala uma ProjectileProtectionWallTask já concluída (sem ameaça de projétil ativa -> isFinished() == true).
            var finishedWall = new ProjectileProtectionWallTask(ctrl);
            finishedWall.controller = ctrl;
            test.assertTrue(finishedWall.isFinished(), "Pré-condição: tarefa de parede já concluída");
            defense.setTask(finishedWall);

            startPos[0] = nilo.getX();
            startPos[1] = nilo.getZ();
            var zombie = EntityType.ZOMBIE.create(test.getLevel());
            var zPos = test.absolutePos(new BlockPos(13, 1, 6));
            zombie.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 90.0F, 0.0F);
            zombie.setTarget(nilo);
            zombie.setPersistenceRequired();
            test.getLevel().addFreshEntity(zombie);
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean noStall = ev.stream().noneMatch(e -> e.contains("terminada_sem_substituicao=sim"));
            boolean replaced = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("proposta=RunAwayFromHostilesTask")
                    && e.contains("instalada=RunAwayFromHostilesTask")
                    && e.contains("executada=RunAwayFromHostilesTask"));
            double moved = Math.hypot(nilo.getX() - startPos[0], nilo.getZ() - startPos[1]);
            assertShort(test, noStall && replaced && moved >= 1.5, nilo,
                    "Tarefa concluída substituída sem stall (noStall=" + noStall
                            + " replaced=" + replaced + " moved=" + String.format(java.util.Locale.ROOT, "%.2f", moved) + ")");
        });
        seq.thenExecute(() -> {
            command(owner, "cancelar");
            cleanDrops(test, 20, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_threat_removed", timeoutTicks = 260)
    public void threatRemovedReleasesDefenseControlsAndResumesMission(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        nilo.setHealth(16.0F);
        nilo.defend = true;
        nilo.getLivingInventory().offHand.set(0, new ItemStack(Items.SHIELD));
        var destAbs = test.absolutePos(new BlockPos(15, 1, 6));

        var skeleton = aimedSkeleton(test, nilo, 15, 1, 6, 90.0F);
        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> test.assertTrue(
                nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(destAbs)),
                "Iniciar missão de deslocamento"));
        seq.thenWaitUntil(() -> {
            var defense = findController(nilo).getMobDefenseChain();
            assertShort(test, defense.isShielding() && nilo.isBlocking(), nilo, "Defesa ergueu escudo contra ameaça");
        });
        seq.thenExecute(() -> skeleton.discard());
        seq.thenIdle(4);
        seq.thenExecute(() -> {
            var ctrl = findController(nilo);
            var defense = ctrl.getMobDefenseChain();
            assertShort(test, !defense.isShielding() && !nilo.isBlocking()
                            && !ctrl.getExtraBaritoneSettings().isInteractionPaused()
                            && !defense.isPuttingOutFire(), nilo,
                    "Controles e pausas de defesa liberados após remoção da ameaça");
        });
        seq.thenWaitUntil(() -> assertShort(test,
                nilo.blockPosition().distManhattan(destAbs) <= 1, nilo,
                "Missão retomada e concluída após remoção da ameaça"));
        seq.thenExecute(() -> command(owner, "cancelar"));
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_arrow_in_flight", timeoutTicks = 180)
    public void inFlightArrowWithoutBowDrawBuildsCoverWhenTimeAllows(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        var holdGoal = test.absolutePos(new BlockPos(6, 1, 6));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(holdGoal)),
                "Iniciar tarefa base");

        Arrow[] launched = new Arrow[1];
        Vec3[] arrowOrigin = new Vec3[1];
        long[] launchTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            // Nenhum esqueleto puxando arco: apenas flecha real em voo a ~10m com tempo hábil (~10 ticks).
            var arrow = new Arrow(EntityType.ARROW, test.getLevel());
            var spawn = test.absolutePos(new BlockPos(16, 2, 6));
            arrowOrigin[0] = new Vec3(spawn.getX() + 0.5, spawn.getY() + 0.6, spawn.getZ() + 0.5);
            launched[0] = arrow;
            arrow.setPos(arrowOrigin[0]);
            arrow.setDeltaMovement(-0.95, 0.22, 0.0);
            test.getLevel().addFreshEntity(arrow);
            launchTick[0] = test.getLevel().getGameTime();
        });
        seq.thenWaitUntil(() -> {
            boolean covered = ProjectileWallPlanner.isLineOfAttackCovered(test.getLevel(), nilo, arrowOrigin[0]);
            int cobble = countCobble(nilo);
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean reactedToArrow = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_projectile")
                    && e.contains("proj=Arrow@")
                    && e.contains("executada=ProjectileProtectionWallTask"));
            long reactionTicks = test.getLevel().getGameTime() - launchTick[0];
            assertShort(test, covered && cobble == 14 && reactedToArrow && reactionTicks <= 8, nilo,
                    "Flecha em voo sem arco ergueu cobertura (covered=" + covered + " cobble=" + cobble
                            + " reacted=" + reactedToArrow + " ticks=" + reactionTicks + ")");
        });
        seq.thenIdle(12);
        seq.thenExecute(() -> {
            var arrow = launched[0];
            var impact = BlockPos.containing(arrow.position().add(-0.1, 0, 0));
            test.assertTrue(arrow.isAlive() && ((PersistentProjectileEntityAccessor) arrow).isInGround()
                    && test.getLevel().getBlockState(impact).is(Blocks.COBBLESTONE)
                    && impact.getY() > test.absolutePos(BlockPos.ZERO).getY()
                    && arrow.getX() > nilo.getX() && nilo.getHealth() >= 8,
                    "Flecha precisa ficar presa na cobertura antes de atingir o Nilo. Impacto=" + impact);
            arrow.discard();
            command(owner, "cancelar");
            cleanDrops(test, 22, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_dodge_hit", timeoutTicks = 100)
    public void unprotectedCompanionLeavesTheShotLineBeforeImpact(GameTestHelper test) {
        floor(test, 22, 15);
        var owner = player(test);
        owner.moveTo(test.absolutePos(new BlockPos(2, 1, 2)), 0, 0);
        var nilo = companion(test, owner, 7, 1, 5);
        var control = companion(test, owner, 7, 1, 11);
        control.setNoAi(true);
        setStableLowHp(control);
        setStableLowHp(nilo);
        nilo.defend = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Manter a missão ativa");
        var start = nilo.position();
        Arrow[] shots = new Arrow[2];
        var seq = test.startSequence();
        seq.thenIdle(4);
        seq.thenExecute(() -> {
            shots[0] = shoot(test, start.add(10, 1.25, 0), new Vec3(-0.75, 0.30, 0));
            shots[1] = shoot(test, control.position().add(10, 1.25, 0), new Vec3(-0.75, 0.30, 0));
        });
        seq.thenIdle(12);
        seq.thenExecute(() -> {
            boolean dodged = nilo.trace.recent(test.getLevel().getGameTime()).stream()
                    .anyMatch(e -> e.contains("executada=DodgeProjectilesTask"));
            test.assertTrue(dodged && shots[0].getX() > start.x && Math.abs(nilo.getZ() - start.z) > 0.6,
                    "Sair da linha antes do impacto. Esquiva=" + dodged + " deslocamento=" + nilo.position().subtract(start)
                            + " distância da flecha=" + (shots[0].getX() - start.x));
        });
        seq.thenIdle(7);
        seq.thenExecute(() -> {
            test.assertTrue(control.getHealth() < 8 && shots[1].isRemoved(), "O disparo paralelo deve atingir o controle parado");
            test.assertTrue(nilo.getHealth() >= 8 && shots[0].getX() < start.x && countCobble(nilo) == 0,
                    "Passagem da flecha sem dano ou parede. Vida=" + nilo.getHealth());
            shots[0].discard();
            control.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_vertical_miss", timeoutTicks = 80)
    public void verticalMissDoesNotBuildOrDodge(GameTestHelper test) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        setStableLowHp(nilo);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Manter a missão ativa");
        var seq = test.startSequence();
        seq.thenIdle(4);
        seq.thenExecute(() -> shoot(test, nilo.position().add(5, 5, 0), new Vec3(0, -1, 0)));
        seq.thenIdle(9);
        seq.thenExecute(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            test.assertTrue(countCobble(nilo) == 16 && ev.stream().noneMatch(e -> e.contains("proj=Arrow@")),
                    "Queda lateral não deve acionar defesa ou consumir material");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    private static Arrow shoot(GameTestHelper test, Vec3 start, Vec3 velocity) {
        var arrow = new Arrow(EntityType.ARROW, test.getLevel());
        arrow.setPos(start);
        arrow.setDeltaMovement(velocity);
        test.assertTrue(test.getLevel().addFreshEntity(arrow), "Inserir flecha real no servidor");
        return arrow;
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_late_arrow", timeoutTicks = 150)
    public void lateInFlightArrowFallsBackToDodgeWithoutBuilding(GameTestHelper test) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        var holdGoal = test.absolutePos(new BlockPos(6, 1, 6));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(holdGoal)),
                "Iniciar tarefa base");

        long[] launchTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            // Flecha muito próxima (~3.5m a 1.6 blocos/tick -> ~2.2 ticks < 3.0 para parede de 2 blocos).
            var arrow = new Arrow(EntityType.ARROW, test.getLevel());
            var spawn = test.absolutePos(new BlockPos(10, 2, 6));
            arrow.setPos(spawn.getX() + 0.0, spawn.getY() + 0.3, spawn.getZ() + 0.5);
            arrow.setDeltaMovement(-1.6, 0.05, 0.0);
            test.getLevel().addFreshEntity(arrow);
            launchTick[0] = test.getLevel().getGameTime();
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean dodgedLate = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_fallback_dodge_tardia")
                    && e.contains("proposta=DodgeProjectilesTask")
                    && e.contains("executada=DodgeProjectilesTask"));
            long reactionTicks = test.getLevel().getGameTime() - launchTick[0];
            assertShort(test, dodgedLate && countCobble(nilo) == 16 && reactionTicks <= 4, nilo,
                    "Flecha tardia acionou esquiva sem gastar blocos (dodged=" + dodgedLate
                            + " cobble=" + countCobble(nilo) + " ticks=" + reactionTicks + ")");
        });
        seq.thenExecute(() -> {
            command(owner, "cancelar");
            cleanDrops(test, 20, 13);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_horizontal_retreat")
    public void retreatUsesHorizontalSeparationAndStableThreatPositions(GameTestHelper test) {
        var threats = new ArrayList<Vec3>();
        threats.add(new Vec3(9.5, 220, 0.5));
        var goal = new GoalRetreat(new BlockPos(0, 220, 0), 30, threats);
        threats.clear();
        test.assertFalse(goal.isInGoal(0, 62, 0), "Cair não afasta o Nilo do atirador na horizontal");
        test.assertTrue(goal.heuristic(0, 62, 0) == goal.heuristic(0, 220, 0), "Não premiar a queda");
        test.assertTrue(goal.heuristic(-1, 220, 0) < goal.heuristic(0, 220, 0), "Recuar melhora a rota");
        test.assertTrue(goal.isInGoal(-4, 220, 0), "Trecho possível antes da borda");
        test.assertFalse(goal.isInGoal(4, 220, 0), "Avançar contra o atirador não conclui o trecho");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_no_support", timeoutTicks = 220)
    public void noSupportTerminatesBoundedSearchAndFallsBackToFlee(GameTestHelper test) {
        // Chão plano indestrutível atrás (x=0..8, y=0) + degrau de 1 bloco na borda (x=9, y=1) + fosso de lava à frente (x=10..15).
        // A lava em y=0 (e ar em y=1..5) garante zero apoio sólido para parede e impede o Baritone de pular no fosso rumo ao oceano abaixo.
        floor(test, 22, 13);
        for (int x = 0; x <= 9; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.BEDROCK);
            }
        }
        for (int x = 10; x <= 15; x++) {
            test.setBlock(x, 0, 0, Blocks.BEDROCK);
            test.setBlock(x, 0, 12, Blocks.BEDROCK);
            for (int z = 1; z <= 11; z++) {
                test.setBlock(x, 0, z, Blocks.LAVA);
                for (int y = 1; y <= 5; y++) {
                    test.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
        for (int z = 1; z <= 11; z++) {
            test.setBlock(9, 1, z, Blocks.COBBLESTONE);
        }
        for (int x = 17; x <= 19; x++) {
            for (int z = 5; z <= 7; z++) {
                test.setBlock(x, 1, z, Blocks.COBBLESTONE);
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 9, 2, 6);
        var startBlock = test.absolutePos(new BlockPos(9, 2, 6));
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));

        var skeleton = aimedSkeleton(test, nilo, 18, 2, 6, 90.0F);
        double[] startPos = new double[2];

        long[] startTick = {-1L};
        long[] fallbackTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            nilo.moveTo(startBlock.getX() + 0.5, startBlock.getY(), startBlock.getZ() + 0.5, -90.0F, 0.0F);
            nilo.setDeltaMovement(Vec3.ZERO);
            startPos[0] = nilo.getX();
            startPos[1] = nilo.getZ();
            setStableLowHp(nilo);
            startTick[0] = test.getLevel().getGameTime();
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()),
                    "Iniciar tarefa na borda sem apoio");
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean fallback = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_fallback_flee_sem_apoio")
                    && e.contains("executada=RunAwayFromHostilesTask"));
            if (fallback && fallbackTick[0] < 0) {
                fallbackTick[0] = test.getLevel().getGameTime();
            }
            double retreated = Math.hypot(nilo.getX() - startPos[0], nilo.getZ() - startPos[1]);
            long reaction = fallbackTick[0] >= 0 ? (fallbackTick[0] - startTick[0]) : -1L;
            assertShort(test, fallback && retreated >= 1.5 && countCobble(nilo) == 16 && reaction >= 0 && reaction <= 3, nilo,
                    "Sem apoio encerrou busca e fugiu (fallback=" + fallback + " retreated="
                            + String.format(java.util.Locale.ROOT, "%.2f", retreated) + " cobble=" + countCobble(nilo)
                            + " reaction=" + reaction + ")");
        });
        // Ao sair do raio da parede, a fuga genérica não deve levá-lo de volta ao fosso.
        seq.thenIdle(120);
        seq.thenExecute(() -> {
            double separation = Math.hypot(nilo.getX() - skeleton.getX(), nilo.getZ() - skeleton.getZ());
            assertShort(test, nilo.isAlive() && countCobble(nilo) == 16
                    && separation > ProjectileWallPlanner.MAX_SHOOTER_DISTANCE
                    && nilo.getY() >= startBlock.getY() - 2, nilo,
                    "Fuga sustentada sem queda ou gasto de material, separação=" + separation);
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_before_draw", timeoutTicks = 120)
    public void retreatBeforeBowDrawGoesAwayFromArcher(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 10, 1, 6);
        nilo.defend = true;
        setStableLowHp(nilo);
        double startX = nilo.getX();
        // Isola a janela anterior à mira sem depender do tempo aleatório da IA.
        var skeleton = aimedSkeleton(test, nilo, 19, 1, 6, 90.0F);
        skeleton.stopUsingItem();
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Iniciar missão antes da mira");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!skeleton.isUsingItem() && startX - nilo.getX() >= 1.5
                && nilo.trace.recent(test.getLevel().getGameTime()).stream()
                        .anyMatch(e -> e.contains("gatilho=run_away_annoying") && e.contains("executada=RunAwayFromHostilesTask")),
                "Fugiu na direção oposta ao esqueleto antes da mira"));
        seq.thenExecute(() -> {
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_live_archer", timeoutTicks = 400)
    public void skeletonFindsCompanionAndFiresWithoutForcedTarget(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        owner.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        var nilo = companion(test, owner, 10, 1, 6);
        nilo.defend = true;
        setStableLowHp(nilo);
        double startX = nilo.getX();
        nilo.order(br.com.joaovt.nilo.core.CompanionBrain.Order.STAY);

        // Não usar aimedSkeleton. A escolha de alvo e o disparo pertencem à IA do esqueleto.
        var skeleton = EntityType.SKELETON.create(test.getLevel());
        var pos = test.absolutePos(new BlockPos(19, 1, 6));
        skeleton.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 90.0F, 0.0F);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        test.getLevel().addFreshEntity(skeleton);
        test.assertTrue(!skeleton.isNoAi() && skeleton.getTarget() == null, "Esqueleto livre para escolher o alvo");

        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(skeleton.getTarget() == nilo && skeleton.hasLineOfSight(nilo)
                && skeleton.isUsingItem(), "Esqueleto detectou o Nilo e puxou o arco com visão livre"));
        // O Nilo pode sair de alcance antes de a IA escolhê-lo. Aqui o disparo é o que queremos observar.
        seq.thenExecute(() -> {
            setStableLowHp(nilo);
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Iniciar missão em campo aberto");
        });
        seq.thenWaitUntil(() -> test.assertTrue(skeleton.getTarget() == nilo
                && !test.getLevel().getEntitiesOfClass(Arrow.class, skeleton.getBoundingBox().inflate(16),
                        arrow -> arrow.getOwner() == skeleton && !arrow.onGround()).isEmpty(),
                "Flecha do próprio esqueleto enquanto mirava o Nilo"));
        seq.thenWaitUntil(() -> test.assertTrue(nilo.isAlive() && startX - nilo.getX() >= 1.5
                && nilo.trace.recent(test.getLevel().getGameTime()).stream()
                        .anyMatch(e -> e.contains("tipo=defesa_selecao") && e.contains("executada=RunAwayFromHostilesTask")),
                "Nilo iniciou fuga e se afastou do atirador"));
        seq.thenExecute(() -> {
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_no_blocks", timeoutTicks = 220)
    public void noBlocksFallsBackImmediatelyToFlee(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 10, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        var skeleton = aimedSkeleton(test, nilo, 19, 1, 6, 90.0F);
        double startX = nilo.getX();
        var holdGoal = test.absolutePos(new BlockPos(10, 1, 6));

        long[] startTick = {-1L};
        long[] fallbackTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            startTick[0] = test.getLevel().getGameTime();
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(holdGoal)),
                    "Iniciar tarefa sem blocos");
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean fallback = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_fallback_flee_sem_material")
                    && e.contains("executada=RunAwayFromHostilesTask"));
            if (fallback && fallbackTick[0] < 0) {
                fallbackTick[0] = test.getLevel().getGameTime();
            }
            double moved = Math.abs(nilo.getX() - startX);
            long reaction = fallbackTick[0] >= 0 ? (fallbackTick[0] - startTick[0]) : -1L;
            assertShort(test, fallback && moved >= 1.5 && reaction >= 0 && reaction <= 3, nilo,
                    "Sem material caiu em fuga imediata (fallback=" + fallback
                            + " moved=" + String.format(java.util.Locale.ROOT, "%.2f", moved)
                            + " reaction=" + reaction + ")");
        });
        seq.thenExecute(() -> {
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_off_hotbar", timeoutTicks = 220)
    public void blocksOnlyOutsideHotbarFallsBackWithoutConsuming(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 10, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        // Bloco sólido usável para parede (BRICKS) APENAS fora da barra rápida (slot 12); não é movido pelo Baritone.
        nilo.backpack().setItem(0, new ItemStack(Items.BREAD, 8));
        nilo.backpack().setItem(12, new ItemStack(Items.BRICKS, 16));
        var skeleton = aimedSkeleton(test, nilo, 19, 1, 6, 90.0F);
        double[] startPos = new double[2];
        var startBlock = test.absolutePos(new BlockPos(10, 1, 6));

        long[] startTick = {-1L};
        long[] fallbackTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            nilo.moveTo(startBlock.getX() + 0.5, startBlock.getY(), startBlock.getZ() + 0.5, -90.0F, 0.0F);
            nilo.setDeltaMovement(Vec3.ZERO);
            startPos[0] = nilo.getX();
            startPos[1] = nilo.getZ();
            setStableLowHp(nilo);
            startTick[0] = test.getLevel().getGameTime();
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()),
                    "Iniciar tarefa com material apenas fora da barra");
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean fallback = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_fallback_flee_material_fora_barra")
                    && e.contains("executada=RunAwayFromHostilesTask"));
            if (fallback && fallbackTick[0] < 0) {
                fallbackTick[0] = test.getLevel().getGameTime();
            }
            double moved = Math.hypot(nilo.getX() - startPos[0], nilo.getZ() - startPos[1]);
            int bricks = countItem(nilo, Items.BRICKS);
            long reaction = fallbackTick[0] >= 0 ? (fallbackTick[0] - startTick[0]) : -1L;
            assertShort(test, fallback && moved >= 1.5 && bricks == 16 && reaction >= 0 && reaction <= 3, nilo,
                    "Material fora da barra caiu em fuga sem consumir (fallback=" + fallback
                            + " moved=" + String.format(java.util.Locale.ROOT, "%.2f", moved)
                            + " bricks=" + bricks + " reaction=" + reaction + ")");
        });
        seq.thenExecute(() -> {
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_vetoed_wall", timeoutTicks = 240)
    public void vetoedWallAbortsInOneTickAndFallsBackPreservingMaterials(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 10, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        var skeleton = aimedSkeleton(test, nilo, 19, 1, 6, 90.0F);
        double startX = nilo.getX();
        var holdGoal = test.absolutePos(new BlockPos(10, 1, 6));

        String[] triggers = new String[2];
        long[] refusedTick = {-1L};
        long[] fallbackTick = {-1L};
        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(holdGoal)),
                    "Iniciar tarefa sob guarda de construção vetada");
            // Veta construção após EngineTask instalar a guarda padrão.
            nilo.getInteractionManager().setPlaceGuard(pos -> false);
        });
        seq.thenWaitUntil(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean sawRefused = ev.stream().anyMatch(e -> e.contains("tipo=construcao")
                    && e.contains("cat=parede")
                    && e.contains("resultado=recusada")
                    && e.contains("inter=FAIL"));
            if (sawRefused && refusedTick[0] < 0) {
                refusedTick[0] = test.getLevel().getGameTime();
                // Simula duas propostas no mesmo tick sem executar a primeira.
                var defense = findController(nilo).getMobDefenseChain();
                var pos = nilo.position();
                nilo.setPos(pos.add(0, 0, 4));
                defense.getPriority();
                triggers[0] = defense.getLastDefenseTrigger();
                nilo.setPos(pos);
                defense.getPriority();
                triggers[1] = defense.getLastDefenseTrigger();
            }
            boolean sawFallback = ev.stream().anyMatch(e -> e.contains("tipo=defesa_selecao")
                    && e.contains("gatilho=wall_fallback_flee_backoff_construcao_vetada")
                    && e.contains("executada=RunAwayFromHostilesTask"));
            if (sawFallback && fallbackTick[0] < 0) {
                fallbackTick[0] = test.getLevel().getGameTime();
            }
            double moved = Math.abs(nilo.getX() - startX);
            long reaction = refusedTick[0] >= 0 && fallbackTick[0] >= 0 ? (fallbackTick[0] - refusedTick[0]) : -1L;
            assertShort(test, sawRefused && sawFallback && moved >= 1.5 && countCobble(nilo) == 16 && reaction >= 0 && reaction <= 2, nilo,
                    "Construção vetada abortou em 1 tick e fugiu preservando blocos (refused=" + sawRefused
                            + " fallback=" + sawFallback + " moved=" + String.format(java.util.Locale.ROOT, "%.2f", moved)
                            + " cobble=" + countCobble(nilo) + " reaction=" + reaction + ")");
        });
        seq.thenExecute(() -> {
            test.assertTrue("wall_projectile".equals(triggers[0])
                            && "wall_fallback_flee_backoff_construcao_vetada".equals(triggers[1]),
                    "Só avaliar outra posição não deve apagar o veto. Fora=" + triggers[0] + " volta=" + triggers[1]);
            for (int x = 11; x <= 14; x++) {
                test.assertTrue(test.getBlockState(new BlockPos(x, 1, 6)).isAir()
                                && test.getBlockState(new BlockPos(x, 2, 6)).isAir(),
                        "Nenhum bloco colocado na área vetada em x=" + x);
            }
            skeleton.discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_interrupt_resume_cancel", timeoutTicks = 320)
    public void projectileDefenseInterruptsResumesMissionAndCancelCleansUp(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        nilo.setHealth(8.0F);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.DIAMOND, 3));
        nilo.backpack().setItem(2, new ItemStack(Items.BREAD, 8));

        var destAbs = test.absolutePos(new BlockPos(6, 1, 10));
        var skeleton = aimedSkeleton(test, nilo, 15, 1, 6, 90.0F);

        var seq = test.startSequence();
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            setStableLowHp(nilo);
            test.assertTrue(
                    nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(destAbs)),
                    "Iniciar missão interrompível");
        });
        seq.thenWaitUntil(() -> {
            boolean covered = ProjectileWallPlanner.isLineOfAttackCovered(
                    test.getLevel(), nilo, skeleton.getEyePosition());
            assertShort(test, covered && countCobble(nilo) == 14, nilo,
                    "Defesa interrompeu missão e ergueu cobertura válida");
        });
        seq.thenExecute(() -> skeleton.discard());
        seq.thenWaitUntil(() -> {
            boolean arrived = nilo.blockPosition().distManhattan(destAbs) <= 1;
            int diamonds = nilo.backpack().countItem(Items.DIAMOND);
            int cobble = nilo.backpack().countItem(Items.COBBLESTONE);
            assertShort(test, arrived && diamonds == 3 && cobble == 14, nilo,
                    "Missão retomada após defesa preservando materiais (arrived=" + arrived
                            + " diam=" + diamonds + " cobble=" + cobble + ")");
        });
        // Parte B: cancelamento durante defesa ativa (escudo erguido) valida limpeza completa.
        seq.thenExecute(() -> {
            nilo.discard();
            var nilo2 = companion(test, owner, 6, 1, 3);
            nilo2.setHealth(16.0F);
            nilo2.defend = true;
            nilo2.getLivingInventory().offHand.set(0, new ItemStack(Items.SHIELD));
            nilo2.backpack().setItem(0, new ItemStack(Items.DIAMOND, 2));
            var sk2 = aimedSkeleton(test, nilo2, 14, 1, 3, 90.0F);
            sk2.addTag("nilo_11b_cancel_sk");
            nilo2.addTag("nilo_11b_cancel_nilo");
        });
        seq.thenIdle(14);
        seq.thenExecute(() -> {
            var nilo2 = findTaggedNilo(test, "nilo_11b_cancel_nilo");
            test.assertTrue(nilo2 != null && nilo2.runEngine(owner, WorkNote.COMPLETE,
                    ignored -> new GetToBlockTask(test.absolutePos(new BlockPos(6, 1, 9)))),
                    "Iniciar segunda missão para teste de cancelamento durante defesa");
        });
        seq.thenWaitUntil(() -> {
            var nilo2 = findTaggedNilo(test, "nilo_11b_cancel_nilo");
            test.assertTrue(nilo2 != null && findController(nilo2).getMobDefenseChain().isShielding(),
                    "Defesa ativa com escudo antes do cancelamento");
        });
        seq.thenExecute(() -> {
            var nilo2 = findTaggedNilo(test, "nilo_11b_cancel_nilo");
            var ctrl2 = findController(nilo2);
            var defense2 = ctrl2.getMobDefenseChain();
            test.assertTrue(command(owner, "cancelar") >= 1, "Cancelar durante defesa ativa");
            test.assertTrue(!defense2.isShielding() && !nilo2.isBlocking(), "Escudo liberado no cancelamento");
            test.assertTrue(!ctrl2.getExtraBaritoneSettings().isInteractionPaused(),
                    "Pausa de interação liberada no cancelamento");
            test.assertTrue(defense2.getCurrentTask() == null, "Tarefa de defesa limpa no cancelamento");
            test.assertTrue(nilo2.getInteractionManager().getDiagnosticListener() == null,
                    "Observador de diagnóstico removido no cancelamento");
            test.assertTrue(nilo2.backpack().countItem(Items.DIAMOND) == 2,
                    "Materiais preservados no cancelamento");
            test.getLevel().getEntitiesOfClass(Skeleton.class, nilo2.getBoundingBox().inflate(20.0))
                    .forEach(Skeleton::discard);
            cleanDrops(test, 22, 13);
        });
        seq.thenSucceed();
    }

    private static void setStableLowHp(NiloEntity nilo) {
        nilo.setHealth(8.0F);
        nilo.getHungerManager().setFoodLevel(20);
        nilo.getHungerManager().setSaturationLevel(0.0F);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_covered_stay", timeoutTicks = 120)
    public void coveredCompanionStaysBehindWallWhileArrowIsInFlight(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        setStableLowHp(nilo);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));
        // Cobertura sólida já erguida entre Nilo (6,1..2,6) e a flecha em voo vinda de +X.
        test.setBlock(8, 1, 6, Blocks.COBBLESTONE);
        test.setBlock(8, 2, 6, Blocks.COBBLESTONE);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Manter missão ativa atrás da cobertura");

        Arrow[] launched = new Arrow[1];
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var spawn = test.absolutePos(new BlockPos(16, 2, 6));
            launched[0] = shoot(test, new Vec3(spawn.getX() + 0.5, spawn.getY() + 0.4, spawn.getZ() + 0.5),
                    new Vec3(-0.95, 0.16, 0.0));
        });
        seq.thenIdle(18);
        seq.thenExecute(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean dodged = ev.stream().anyMatch(e -> e.contains("executada=DodgeProjectilesTask")
                    || e.contains("proposta=DodgeProjectilesTask"));
            boolean builtExtra = countCobble(nilo) != 16;
            boolean arrowStopped = launched[0].isAlive() && ((PersistentProjectileEntityAccessor) launched[0]).isInGround();
            assertShort(test, !dodged && !builtExtra && arrowStopped && nilo.getHealth() >= 8.0F, nilo,
                    "Cobertura já presente não deve acionar esquiva nem gastar blocos (dodged=" + dodged
                            + " cobble=" + countCobble(nilo) + " stopped=" + arrowStopped + ")");
            launched[0].discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11b_dodge_setting_off", timeoutTicks = 120)
    public void dodgeProjectilesSettingOffDisablesWallAndDodge(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 6, 1, 6);
        setStableLowHp(nilo);
        nilo.defend = true;
        nilo.backpack().setItem(0, new ItemStack(Items.COBBLESTONE, 16));
        nilo.backpack().setItem(1, new ItemStack(Items.BREAD, 8));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> holdTask()), "Iniciar missão com esquiva desligada");

        Arrow[] launched = new Arrow[1];
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            setDodgeProjectiles(findController(nilo), false);
            var spawn = test.absolutePos(new BlockPos(16, 2, 6));
            launched[0] = shoot(test, new Vec3(spawn.getX() + 0.5, spawn.getY() + 0.25, spawn.getZ() + 0.5),
                    new Vec3(-0.75, 0.30, 0.0));
        });
        seq.thenIdle(16);
        seq.thenExecute(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean triggeredWallOrDodge = ev.stream().anyMatch(e ->
                    e.contains("proposta=ProjectileProtectionWallTask")
                            || e.contains("proposta=DodgeProjectilesTask")
                            || e.contains("executada=ProjectileProtectionWallTask")
                            || e.contains("executada=DodgeProjectilesTask"));
            assertShort(test, !triggeredWallOrDodge && countCobble(nilo) == 16, nilo,
                    "Com dodgeProjectiles desligado não deve erguer parede nem esquivar (triggered="
                            + triggeredWallOrDodge + " cobble=" + countCobble(nilo) + ")");
            launched[0].discard();
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    private static void setDodgeProjectiles(PlayerEngineController controller, boolean enabled) {
        try {
            var field = controller.getModSettings().getClass().getDeclaredField("dodgeProjectiles");
            field.setAccessible(true);
            field.setBoolean(controller.getModSettings(), enabled);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Task holdTask() {
        return new Task() {
            @Override protected void onStart() {}
            @Override protected Task onTick() { return null; }
            @Override protected void onStop(Task interruptTask) {}
            @Override protected boolean isEqual(Task other) { return other == this; }
            @Override protected String toDebugString() { return "Hold11B"; }
        };
    }

    private static NiloEntity findTaggedNilo(GameTestHelper test, String tag) {
        var box = new AABB(test.absolutePos(new BlockPos(0, 0, 0)))
                .minmax(new AABB(test.absolutePos(new BlockPos(22, 6, 13))));
        return test.getLevel().getEntitiesOfClass(NiloEntity.class, box, e -> e.getTags().contains(tag))
                .stream().findFirst().orElse(null);
    }

    private static Skeleton aimedSkeleton(GameTestHelper test, NiloEntity target, int x, int y, int z, float yaw) {
        var skeleton = EntityType.SKELETON.create(test.getLevel());
        var pos = test.absolutePos(new BlockPos(x, y, z));
        skeleton.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
        skeleton.setNoAi(true);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        skeleton.setTarget(target);
        skeleton.setPersistenceRequired();
        test.getLevel().addFreshEntity(skeleton);
        skeleton.startUsingItem(InteractionHand.MAIN_HAND);
        return skeleton;
    }

    private static int countCobble(NiloEntity nilo) {
        return countItem(nilo, Items.COBBLESTONE);
    }

    private static int countItem(NiloEntity nilo, net.minecraft.world.item.Item item) {
        int total = 0;
        for (ItemStack stack : nilo.getLivingInventory().main) {
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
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
                for (int y = 1; y <= 5; y++) {
                    test.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 6)), 0, 0);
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
