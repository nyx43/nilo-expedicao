package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.tasks.base.Task;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Testes focados do modo de tochas: colocação real, recusas e continuidade da tarefa. */
public final class EngineLightsGameTests implements FabricGameTest {
    private static final BlockPos NILO_SPOT = new BlockPos(6, 1, 6);
    private static final BlockPos FIRST_CANDIDATE = new BlockPos(5, 1, 5);

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_success", timeoutTicks = 80)
    public void placesTorchFromRealInventoryAndConsumesOnce(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.IRON_PICKAXE));
        bag.setItem(20, new ItemStack(Items.TORCH, 2));
        nilo.engineLights = true;
        var lighting = test.startSequence();
        lighting.thenWaitUntil(() -> test.assertTrue(test.getLevel().getMaxLocalRawBrightness(test.absolutePos(FIRST_CANDIDATE)) < 8,
                "A iluminação do cenário precisa estabilizar"));
        lighting.thenExecute(() -> {
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()),
                    "Iniciar tarefa principal");
            var seq = test.startSequence();
            seq.thenWaitUntil(() -> {
                test.assertTrue(torches(test) == 1, "Tocha colocada no cenário escuro");
                test.assertTrue(ItemStack.isSameItemSameComponents(bag.getItem(0), new ItemStack(Items.IRON_PICKAXE)),
                        "Ferramenta na vaga selecionada preservada");
                test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 1,
                        "Consumir exatamente uma tocha real: " + bag.getItem(20));
                test.assertTrue(nilo.getLivingInventory().selectedSlot == 0,
                        "Restaurar a vaga selecionada do motor");
                test.assertTrue(nilo.collecting(), "Tarefa principal não pode ser interrompida");
                test.assertTrue(torches(test) == 1, "Uma única tocha colocada");
            });
            seq.thenIdle(3);
            seq.thenExecute(() -> {
                test.assertTrue(bag.getItem(20).getCount() == 1 && torches(test) == 1,
                        "Novo tick no mesmo ponto não duplica tocha");
                nilo.cancelOrder(owner);
                test.succeed();
            });
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_lit", timeoutTicks = 80)
    public void refusesLitSpotAndKeepsTask(GameTestHelper test) {
        darkRoom(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.GLOWSTONE);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH, 2));
        nilo.engineLights = true;
        var lighting = test.startSequence();
        lighting.thenWaitUntil(() -> test.assertTrue(test.getLevel().getMaxLocalRawBrightness(test.absolutePos(FIRST_CANDIDATE)) >= 8,
                "A iluminação do cenário precisa estabilizar"));
        lighting.thenExecute(() -> {
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
            var seq = test.startSequence();
            seq.thenIdle(2);
            seq.thenExecute(() -> {
                test.assertTrue(torches(test) == 0, "Não colocar em local já iluminado");
                test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 2,
                        "Recusa não consome tocha");
                test.assertTrue(nilo.collecting(), "Tarefa principal continua");
                nilo.cancelOrder(owner);
                test.succeed();
            });
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_water", timeoutTicks = 80)
    public void refusesWaterAndKeepsTask(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        for (int x = 5; x <= 7; x++) for (int z = 5; z <= 7; z++) {
            if (x != 6 || z != 6) test.setBlock(x, 1, z, Blocks.WATER);
        }
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH, 2));
        nilo.engineLights = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(torches(test) == 0, "Não colocar tocha na água");
            test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 2,
                    "Recusa na água não consome tocha");
            test.assertTrue(nilo.collecting(), "Tarefa principal continua");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_support", timeoutTicks = 80)
    public void refusesMissingSupport(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        for (int x = 5; x <= 7; x++) for (int z = 5; z <= 7; z++) {
            if (x != 6 || z != 6) test.setBlock(x, 0, z, Blocks.AIR);
        }
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH));
        nilo.engineLights = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(torches(test) == 0, "Não colocar sem apoio válido");
            test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 1,
                    "Recusa por apoio não consome tocha");
            test.assertTrue(nilo.collecting(), "Tarefa principal continua");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_space", timeoutTicks = 80)
    public void refusesMissingSpaceAbove(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        for (int x = 5; x <= 7; x++) for (int z = 5; z <= 7; z++) {
            if (x != 6 || z != 6) test.setBlock(x, 2, z, Blocks.STONE);
        }
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH));
        nilo.engineLights = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(torches(test) == 0, "Não colocar sem espaço acima");
            test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 1,
                    "Recusa por espaço não consome tocha");
            test.assertTrue(nilo.collecting(), "Tarefa principal continua");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_protected", timeoutTicks = 80)
    public void refusesWhenOwnerCannotBuild(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH));
        nilo.engineLights = true;
        owner.getAbilities().mayBuild = false;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(torches(test) == 0, "Proteção impede colocação");
            test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 1,
                    "Recusa por proteção não consome tocha");
            test.assertTrue(nilo.collecting(), "Tarefa principal continua");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_spacing", timeoutTicks = 80)
    public void avoidsDuplicateAndNearbyTorch(GameTestHelper test) {
        darkRoom(test);
        test.setBlock(FIRST_CANDIDATE, Blocks.TORCH);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(20, new ItemStack(Items.TORCH, 2));
        nilo.engineLights = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(torches(test) == 1, "Não duplicar tocha existente nem colar outra ao lado");
            test.assertTrue(bag.getItem(20).is(Items.TORCH) && bag.getItem(20).getCount() == 2,
                    "Recusa por proximidade não consome tocha");
            test.assertTrue(nilo.collecting(), "Tarefa principal continua");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lights_task_no_torch", timeoutTicks = 80)
    public void keepsMainTaskRunningWithoutTorches(GameTestHelper test) {
        darkRoom(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        nilo.engineLights = true;
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar tarefa");
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Sem tochas a tarefa principal continua");
            test.assertTrue(torches(test) == 0, "Sem tochas não inventa tocha");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    private static void darkRoom(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                test.setBlock(x, 4, z, Blocks.STONE);
                test.setBlock(x, 5, z, Blocks.STONE);
                var wall = x == 0 || x == 12 || z == 0 || z == 12;
                for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, wall ? Blocks.STONE : Blocks.AIR);
            }
        }
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        ServerPlayer owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(2, 1, 2)), 0, 0);
        return owner;
    }

    private static NiloEntity companion(GameTestHelper test, ServerPlayer owner) {
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(NILO_SPOT);
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }

    private static int torches(GameTestHelper test) {
        int count = 0;
        for (int x = 1; x < 12; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z < 12; z++) {
                    var pos = test.absolutePos(new BlockPos(x, y, z));
                    var state = test.getLevel().getBlockState(pos);
                    if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) count++;
                }
            }
        }
        return count;
    }

    private static final class IdleTask extends Task {
        @Override protected void onStart() {}

        @Override protected Task onTick() { return null; }

        @Override protected void onStop(Task interruptTask) {}

        @Override protected boolean isEqual(Task other) { return other instanceof IdleTask; }

        @Override protected String toDebugString() { return "idle"; }
    }
}
