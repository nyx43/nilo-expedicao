package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;
import br.com.joaovt.nilo.fabric.NiloMod;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.Task;

public final class EngineRestockRegressionGameTests implements FabricGameTest {
    private static final class Hold extends Task {
        protected void onStart() {}
        protected Task onTick() { return null; }
        protected void onStop(Task next) {}
        protected boolean isEqual(Task other) { return other == this; }
        protected String toDebugString() { return "Hold"; }
    }

    private static NiloEntity setup(GameTestHelper t, ServerPlayer owner) {
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) {
            t.setBlock(x, 0, z, Blocks.STONE);
            for (int y = 1; y < 5; y++) t.setBlock(x, y, z, Blocks.AIR);
        }
        owner.moveTo(t.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var n = NiloMod.COMPANION.create(t.getLevel());
        n.bind(owner);
        var p = t.absolutePos(new BlockPos(5, 1, 5));
        n.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
        t.getLevel().addFreshEntity(n);
        return n;
    }

    @GameTest(template = "nilo_tests:grove", batch = "torch_atomic")
    public void prepareSticksOnlyWhenWholeBatchFits(GameTestHelper test) {
        for (int free = 0; free <= 2; free++) {
            var bag = NiloMod.COMPANION.create(test.getLevel()).getLivingInventory();
            bag.main.set(0, new ItemStack(Items.COAL, 7));
            bag.main.set(1, new ItemStack(Items.OAK_PLANKS, 6));
            for (int i = 2; i < bag.main.size() - free; i++) bag.main.set(i, new ItemStack(Items.STONE, 64));
            var before = bag.main.stream().map(ItemStack::copy).toList();
            boolean crafted = EngineLights.craftBatchFromSurplus(test.getLevel(), bag, 6, true);
            test.assertTrue(crafted == (free == 2), "Resultado para " + free + " espaços");
            if (free < 2) {
                for (int i = 0; i < before.size(); i++)
                    test.assertTrue(ItemStack.matches(bag.main.get(i), before.get(i)), "Recusa alterou slot " + i);
            } else {
                test.assertTrue(EngineLights.countPlain(bag, Items.COAL) == 6
                        && EngineLights.countPlain(bag, Items.OAK_PLANKS) == 4
                        && EngineLights.countPlain(bag, Items.STICK) == 3
                        && EngineLights.countTorches(bag) == 4, "Receita completa preserva a reserva");
                test.assertTrue(!EngineLights.craftBatchFromSurplus(test.getLevel(), bag, 6, true),
                        "Repetição não pode gastar a reserva");
            }
        }
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "audit_veg", timeoutTicks = 90)
    @SuppressWarnings("removal")
    public void charcoalFinishesRestockWithoutMiningCoal(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        n.engineLights = true;
        n.backpack().setItem(0, new ItemStack(Items.CHARCOAL, 1));
        n.backpack().setItem(1, new ItemStack(Items.STICK, 1));
        var ref = new PlayerEngineController[1];
        var seq = t.startSequence();
        seq.thenIdle(4);
        seq.thenExecute(() -> t.assertTrue(n.runEngine(owner, WorkNote.COMPLETE, c -> { ref[0] = c; return new Hold(); }), "Iniciar reposição com carvão vegetal"));
        seq.thenIdle(6);
        seq.thenExecute(() -> {
            t.assertTrue(n.backpack().countItem(Items.CHARCOAL) == 0 && n.backpack().countItem(Items.TORCH) == 4,
                    "Um carvão vegetal e um graveto produzem quatro tochas");
            t.assertTrue(!(ref[0].getTaskRunner().getCurrentTaskChain() instanceof EngineTorchRestock),
                    "Não continuar buscando insumos após o lote");
            t.assertTrue(n.trace.recent(t.getLevel().getGameTime()).stream().anyMatch(line ->
                    line.contains("acao=fabricacao") && line.contains("origem=EngineTorchRestock")),
                    "A reposição usou o combustível disponível");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    private static Object field(Object instance, String key) {
        try {
            var f = instance.getClass().getDeclaredField(key);
            f.setAccessible(true);
            return f.get(instance);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    @GameTest(template = "nilo_tests:grove", batch = "audit_priority", timeoutTicks = 90)
    @SuppressWarnings("removal")
    public void losingToOreKeepsAllRestockAttempts(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        n.engineLights = true;
        n.engineOre = true;
        n.backpack().setItem(0, new ItemStack(Items.STONE_PICKAXE));
        n.backpack().setItem(1, new ItemStack(Items.COAL, 7));
        n.backpack().setItem(2, new ItemStack(Items.STICK, 2));
        t.setBlock(6, 1, 5, Blocks.IRON_ORE);
        var ref = new PlayerEngineController[1];
        var restock = new EngineTorchRestock[1];
        var seq = t.startSequence();
        seq.thenIdle(4);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> { ref[0] = c; return new Hold(); });
            n.work(e);
            restock[0] = (EngineTorchRestock)field(e, "torchRestock");
        });
        seq.thenIdle(1);
        seq.thenExecute(() -> {
            t.assertTrue(ref[0].getTaskRunner().getCurrentTaskChain() instanceof EngineOre,
                    "Minério deve vencer a disputa");
            t.assertTrue(restock[0].getCurrentTask() != null && field(restock[0], "attemptsLeft").equals(8),
                    "Uma proposta não executada não consome tentativa");
            n.engineLights = false;
        });
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            t.assertTrue(restock[0].getCurrentTask() == null && field(restock[0], "attemptsLeft").equals(8),
                    "Cancelar a proposta preserva as oito tentativas");
            t.assertTrue(n.trace.recent(t.getLevel().getGameTime()).stream()
                    .noneMatch(line -> line.contains("reposicao_tochas")), "Sem início ou fim fictício");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }
}
