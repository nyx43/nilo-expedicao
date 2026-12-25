package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;
import static br.com.joaovt.nilo.world.EngineExpeditionLoopsGameTests.assertShort;

import java.util.List;

import br.com.joaovt.nilo.fabric.NiloMod;

import com.player2.playerengine.chains.WorldSurvivalChain;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.SmeltTarget;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * Regressões GameTest da Fase 1.1C (C5 — progresso útil em paralelo):
 * caminho em U não gera falso stall e fornalha sem combustível não mascara stall como espera_legitima.
 */
public final class EngineUsefulProgress11CGameTests implements FabricGameTest {

    private static void floor(GameTestHelper test, int width, int depth) {
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y <= 4; y++) {
                    test.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(1, 1, 6)), 0, 0);
        return owner;
    }

    private static NiloEntity companion(GameTestHelper test, ServerPlayer owner, int x, int y, int z) {
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(x, y, z));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        nilo.defend = false;
        nilo.engineLights = false;
        nilo.engineOre = false;
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11c_c5_u_path", timeoutTicks = 400)
    public void uShapedPathDetourCompletesWithoutFalseStall(GameTestHelper test) {
        floor(test, 20, 15);
        // Parede de bedrock em U forçando o Nilo a recuar e contornar antes de chegar ao destino (14,1,7).
        for (int z = 3; z <= 11; z++) {
            test.setBlock(10, 1, z, Blocks.BEDROCK);
            test.setBlock(10, 2, z, Blocks.BEDROCK);
        }
        for (int x = 6; x <= 10; x++) {
            test.setBlock(x, 1, 3, Blocks.BEDROCK);
            test.setBlock(x, 2, 3, Blocks.BEDROCK);
            test.setBlock(x, 1, 11, Blocks.BEDROCK);
            test.setBlock(x, 2, 11, Blocks.BEDROCK);
        }
        var owner = player(test);
        var nilo = companion(test, owner, 8, 1, 7);
        var dest = test.absolutePos(new BlockPos(14, 1, 7));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new GetToBlockTask(dest)),
                "Iniciar deslocamento em caminho em U");
        test.succeedWhen(() -> {
            boolean arrived = nilo.blockPosition().distManhattan(dest) <= 1;
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean noFalseStall = ev.stream().noneMatch(e -> e.contains("tipo=sem_progresso"));
            assertShort(test, arrived && noFalseStall, nilo,
                    "Caminho em U concluído sem falso stall (arrived=" + arrived + " noFalseStall=" + noFalseStall + ")");
            command(owner, "cancelar");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_11c_c5_unfueled_furnace", timeoutTicks = 1500)
    public void unfueledFurnaceWaitIsNotClassifiedAsLegitimateWait(GameTestHelper test) {
        floor(test, 13, 13);
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                test.setBlock(x, 0, z, Blocks.BEDROCK);
                test.setBlock(x, 3, z, Blocks.BEDROCK);
                if ((x == 5 && z == 5) || (x == 6 && z == 5)) continue;
                test.setBlock(x, 1, z, Blocks.BEDROCK);
                test.setBlock(x, 2, z, Blocks.BEDROCK);
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.setBlock(new BlockPos(6, 1, 5), Blocks.FURNACE);
        if (test.getLevel().getBlockEntity(test.absolutePos(new BlockPos(6, 1, 5))) instanceof AbstractFurnaceBlockEntity furnace) {
            // Apenas entrada, SEM combustível e NÃO acesa.
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 4));
            furnace.setItem(1, ItemStack.EMPTY);
        }
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored ->
                        new SmeltInFurnaceTask(new SmeltTarget(new ItemTarget(Items.IRON_INGOT, 4), new ItemTarget(Items.RAW_IRON, 4)))),
                "Iniciar fundição presa sem combustível");
        test.succeedWhen(() -> {
            var ev = nilo.trace.recent(test.getLevel().getGameTime());
            boolean sawStall = ev.stream().anyMatch(e -> e.contains("tipo=sem_progresso") && e.contains("indicador=progresso_util"));
            boolean notLegitimate = ev.stream().noneMatch(e -> e.contains("tipo=sem_progresso") && e.contains("categoria=espera_legitima"));
            assertShort(test, sawStall && notLegitimate, nilo,
                    "Fornalha sem combustível não mascara stall como espera_legitima (stall="
                            + sawStall + " notLegit=" + notLegitimate + ")");
            command(owner, "cancelar");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_stock_targets")
    public void onlyTargetTotalsCountAcrossSlots(GameTestHelper test) {
        List<Task> tasks = List.of(new SmeltInFurnaceTask(
                new SmeltTarget(new ItemTarget(Items.IRON_INGOT, 4), new ItemTarget(Items.RAW_IRON, 4))));
        var original = EngineTask.targetStock(tasks, List.of(
                new ItemStack(Items.COBBLESTONE, 3), new ItemStack(Items.IRON_INGOT, 2)));
        var split = EngineTask.targetStock(tasks, List.of(
                new ItemStack(Items.IRON_INGOT), new ItemStack(Items.DIRT), new ItemStack(Items.IRON_INGOT)));
        test.assertTrue(!original.isEmpty() && split.equals(original), "Posição, divisão ou item alheio contou como progresso");
        var gained = EngineTask.targetStock(tasks, List.of(new ItemStack(Items.IRON_INGOT, 3)));
        test.assertTrue(!original.equals(gained), "Ganho real do produto não foi observado");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_interruptions")
    public void mandatoryChainsPauseProgressByType(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner, 3, 1, 3);
        try {
            var task = new EngineTask(owner, nilo, nilo.backpack(), ignored -> WorkNote.COMPLETE, c -> {
                for (var chain : List.of(c.getMobDefenseChain(), c.getFoodChain(), c.getMLGBucketChain(),
                        new WorldSurvivalChain(c.getTaskRunner()))) {
                    test.assertTrue(EngineTask.mandatoryInterruption(chain), chain.getName());
                }
                test.assertTrue(!EngineTask.mandatoryInterruption(c.getUserTaskChain()), "Missão comum pausada");
                return new GetToBlockTask(nilo.blockPosition());
            });
            task.stop();
        } finally {
            nilo.discard();
        }
        test.succeed();
    }
}
