package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.firstCall;
import static br.com.joaovt.nilo.NiloGameTests.open;
import static br.com.joaovt.nilo.NiloGameTests.player;
import static br.com.joaovt.nilo.WoodcutGameTests.command;

import com.player2.playerengine.automaton.api.IBaritone;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class MiningProgressGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_stalled_vein", timeoutTicks = 650)
    public void retriesOutsideTheStalledVeinBeforeItsNeighbours(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var bag = open(owner, nilo).getContainer();
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) {
            test.setBlock(x, 0, z, Blocks.COBBLESTONE);
            for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, Blocks.AIR);
        }
        var start = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        var blocked = new BlockPos(7, 1, 5);
        var neighbour = blocked.south();
        var openOre = new BlockPos(5, 1, 2);
        test.setBlock(blocked, Blocks.IRON_ORE);
        var pos = test.absolutePos(blocked);
        nilo.addTag("nilo_test_mining_stall:" + pos.asLong());
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(command(owner, "motor autonomo pegar raw_iron 1") == 1, "Iniciar coleta de ferro");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(pos.equals(nilo.getInteractionManager().getMiningPos()),
                "Tentou abrir o veio bloqueado"));
        seq.thenExecute(() -> {
            test.setBlock(neighbour, Blocks.IRON_ORE);
            test.setBlock(openOre, Blocks.IRON_ORE);
        });
        seq.thenWaitUntil(() -> test.assertTrue(test.getBlockState(openOre).isAir()
                && test.getBlockState(blocked).is(Blocks.IRON_ORE)
                && test.getBlockState(neighbour).is(Blocks.IRON_ORE)
                && bag.countItem(Items.RAW_IRON) == 1, "Coletou o minério fora do veio recusado"));
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_stalled_ore", timeoutTicks = 850)
    public void abandonsSelectedStalledOreAndCollectsAnother(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var start = new BlockPos(5, 1, 5);
        var stalled = new BlockPos(7, 1, 5);
        var alternative = new BlockPos(5, 1, 4);
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        }
        var absoluteStart = test.absolutePos(start);
        nilo.moveTo(absoluteStart.getX() + 0.5, absoluteStart.getY(), absoluteStart.getZ() + 0.5, 0, 0);
        test.setBlock(stalled, Blocks.IRON_ORE);
        var stalledPos = test.absolutePos(stalled);
        nilo.addTag("nilo_test_mining_stall:" + stalledPos.asLong());
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));

        test.assertTrue(command(owner, "motor autonomo pegar raw_iron 1") == 1, "Iniciar coleta de ferro bruto");
        test.startSequence().thenWaitUntil(() -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(mining.isMining() && mining.getMiningPos().equals(stalledPos),
                    "O motor precisa tentar quebrar o primeiro minério");
        }).thenExecute(() -> test.setBlock(alternative, Blocks.DEEPSLATE_IRON_ORE))
          .thenExecuteAfter(60, () -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(mining.isMining() && stalledPos.equals(mining.getMiningPos())
                            && test.getBlockState(alternative).is(Blocks.DEEPSLATE_IRON_ORE),
                    "Manter a primeira tentativa apesar de surgir um minério mais perto");
        }).thenWaitUntil(() -> {
            test.assertTrue(test.getBlockState(stalled).is(Blocks.IRON_ORE), "O minério travado deve permanecer intacto");
            test.assertTrue(test.getBlockState(alternative).isAir() && bag.countItem(Items.RAW_IRON) == 1,
                    "Abandonar o alvo travado e recolher o ferro da segunda posição");
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_slow_ore", timeoutTicks = 900)
    public void keepsBreakingSlowOreWhileItMakesProgress(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var start = test.absolutePos(new BlockPos(5, 1, 5));
        var ore = new BlockPos(6, 1, 5);
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        }
        nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        test.setBlock(ore, Blocks.DEEPSLATE_IRON_ORE);
        var absoluteOre = test.absolutePos(ore);
        nilo.addTag("nilo_test_mining_slow:" + absoluteOre.asLong());
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(command(owner, "motor autonomo pegar raw_iron 1") == 1, "Iniciar coleta lenta");
        test.startSequence().thenWaitUntil(() -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(mining.isMining() && mining.getMiningPos().equals(absoluteOre),
                    "Começar a quebrar o minério lento");
        }).thenExecuteAfter(220, () -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(mining.isMining() && mining.getMiningPos().equals(absoluteOre)
                            && mining.getBlockBreakingProgress() >= 6,
                    "Manter o mesmo alvo com progresso após 220 ticks");
        }).thenWaitUntil(() -> {
            test.assertTrue(test.getBlockState(ore).isAir() && bag.countItem(Items.RAW_IRON) == 1,
                    "Terminar a quebra lenta e recolher o ferro");
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_slow_mining_route", timeoutTicks = 1400)
    public void opensSlowObstacleOnTheWayToOre(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var bag = open(owner, nilo).getContainer();
        for (int x = 2; x <= 10; x++) {
            for (int z = 4; z <= 6; z++) {
                test.setBlock(x, 0, z, Blocks.BEDROCK);
                test.setBlock(x, 3, z, Blocks.BEDROCK);
                for (int y = 1; y <= 2; y++) {
                    test.setBlock(x, y, z, z == 5 && x > 2 && x < 10 ? Blocks.AIR : Blocks.BEDROCK);
                }
            }
        }
        var start = test.absolutePos(new BlockPos(4, 1, 5));
        nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        var obstacle = new BlockPos(7, 1, 5);
        var top = obstacle.above();
        var ore = new BlockPos(9, 1, 5);
        test.setBlock(obstacle, Blocks.STONE);
        test.setBlock(top, Blocks.STONE);
        test.setBlock(ore, Blocks.IRON_ORE);
        var footBlock = test.absolutePos(obstacle);
        var headBlock = test.absolutePos(top);
        nilo.addTag("nilo_test_mining_slow:" + footBlock.asLong());
        nilo.addTag("nilo_test_mining_slow:" + headBlock.asLong());
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(command(owner, "motor autonomo pegar raw_iron 1") == 1, "Iniciar coleta atrás da parede");
        // The fixture overrides break speed without modifying Baritone's cost estimate.
        IBaritone.KEY.get(nilo).settings().movementTimeoutTicks.set(850);
        var firstObstacle = new BlockPos[1];
        test.startSequence().thenWaitUntil(() -> {
            var mining = nilo.getInteractionManager();
            var active = mining.getMiningPos();
            test.assertTrue(mining.isMining() && (footBlock.equals(active) || headBlock.equals(active)),
                    "A rota começa a quebrar a parede antes de alcançar o minério");
            firstObstacle[0] = active;
        }).thenExecuteAfter(150, () -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(mining.isMining() && firstObstacle[0].equals(mining.getMiningPos())
                            && mining.getBlockBreakingProgress() >= 4,
                    "Manter a rota enquanto a parede bloqueia o movimento mas a quebra avança. Estágio "
                            + mining.getBlockBreakingProgress() + ", alvo " + mining.getMiningPos());
        }).thenWaitUntil(() -> {
            test.assertTrue(test.getBlockState(ore).isAir() && bag.countItem(Items.RAW_IRON) == 1,
                    "Concluir a travessia da parede e recolher o minério");
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_lateral_ore", timeoutTicks = 1000)
    public void minesUnderfootOreFromLateralSupportWithoutBreakingSupport(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        }
        for (int x = 2; x <= 9; x++) {
            for (int z = 2; z <= 9; z++) {
                test.setBlock(x, 1, z, Blocks.AIR);
                test.setBlock(x, 2, z, Blocks.AIR);
            }
        }
        var firstOre = new BlockPos(5, 0, 5);
        var adjacentOre = new BlockPos(6, 0, 5);
        test.setBlock(firstOre.below(), Blocks.STONE);
        test.setBlock(firstOre, Blocks.IRON_ORE);
        test.setBlock(adjacentOre, Blocks.DEEPSLATE_IRON_ORE);
        var start = test.absolutePos(new BlockPos(5, 1, 5));
        var origin = test.absolutePos(BlockPos.ZERO);
        nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        var absoluteFirstOre = test.absolutePos(firstOre);
        var supportAtBreak = new BlockPos[1];
        nilo.addTag("nilo_test_mining_slow:" + absoluteFirstOre.asLong());
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(command(owner, "motor autonomo pegar raw_iron 1") == 1, "Iniciar coleta sobre dois minérios adjacentes");
        test.startSequence().thenWaitUntil(() -> {
            var mining = nilo.getInteractionManager();
            test.assertTrue(absoluteFirstOre.equals(mining.getActiveMiningPos()),
                    "Começar a quebrar o minério sob os pés: " + nilo.engineStatus() + ", nota=" + menu.note()
                            + ", primeiro=" + test.getBlockState(firstOre) + ", segundo=" + test.getBlockState(adjacentOre)
                            + ", ferro=" + bag.countItem(Items.RAW_IRON));
            var target = mining.getMiningPos();
            test.assertTrue(absoluteFirstOre.equals(target), "Selecionar e preservar o minério diretamente sob o bot");
            var feet = nilo.blockPosition();
            test.assertTrue(!feet.below().equals(target), "Não quebrar o próprio chão");
            test.assertTrue(feet.getY() == target.getY() + 1
                            && Math.abs(feet.getX() - target.getX()) + Math.abs(feet.getZ() - target.getZ()) == 1,
                    "Confirmar apoio lateral adjacente antes de minerar");
            supportAtBreak[0] = new BlockPos(feet.getX() - origin.getX(), feet.getY() - 1 - origin.getY(), feet.getZ() - origin.getZ());
        }).thenWaitUntil(() -> {
            test.assertTrue(test.getBlockState(firstOre).isAir() && bag.countItem(Items.RAW_IRON) == 1,
                    "Quebrar o minério selecionado a partir do apoio lateral e recolher o ferro");
            test.assertTrue(test.getBlockState(adjacentOre).is(Blocks.DEEPSLATE_IRON_ORE),
                    "Preservar o segundo minério adjacente");
            test.assertTrue(!test.getBlockState(supportAtBreak[0]).isAir(),
                    "Não cavar nem consumir o próprio apoio durante a quebra");
        }).thenSucceed();
    }
}
