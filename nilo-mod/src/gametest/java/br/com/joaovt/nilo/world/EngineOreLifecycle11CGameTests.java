package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.base.TaskChain;
import com.player2.playerengine.tasks.base.TaskRunner;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Regressões da Fase 1.1C (C1 — ciclo de vida de EngineOre e EngineDig):
 * proposta derrotada/cancelada antes do início real não consome orçamento nem bloqueia o alvo,
 * revalidação antes de iniciar, retorno antecipado em EngineDig.onStart e retomada sem cobrança dupla.
 */
public final class EngineOreLifecycle11CGameTests implements FabricGameTest {

    private static final class Hold extends Task {
        @Override protected void onStart() {}
        @Override protected Task onTick() { return null; }
        @Override protected void onStop(Task next) {}
        @Override protected boolean isEqual(Task other) { return other == this; }
        @Override protected String toDebugString() { return "Hold11C"; }
    }

    private static final class Priority60Chain extends TaskChain {
        boolean active;
        int ticksRun;

        Priority60Chain(TaskRunner runner) {
            super(runner);
        }

        @Override public boolean isActive() { return active; }
        @Override public float getPriority() { return active ? 60.0F : Float.NEGATIVE_INFINITY; }
        @Override protected void onTick() { ticksRun++; }
        @Override protected void onStop() { active = false; }
        @Override public void onInterrupt(TaskChain other) {}
        @Override public String getName() { return "Competidor60Test"; }
        @Override public List<Task> getTasks() { return List.of(); }
    }

    private static NiloEntity setup(GameTestHelper t, ServerPlayer owner) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                t.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y < 5; y++) {
                    t.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
        owner.moveTo(t.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var n = NiloMod.COMPANION.create(t.getLevel());
        n.bind(owner);
        var p = t.absolutePos(new BlockPos(5, 1, 5));
        n.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
        n.setHealth(20.0F);
        n.getHungerManager().setFoodLevel(20);
        n.getHungerManager().setSaturationLevel(5.0F);
        n.defend = false;
        n.engineLights = false;
        n.engineOre = true;
        n.backpack().setItem(0, new ItemStack(Items.STONE_PICKAXE));
        n.backpack().setItem(1, new ItemStack(Items.BREAD, 8));
        t.getLevel().addFreshEntity(n);
        return n;
    }

    private static Object field(Object instance, String key) {
        try {
            Field f = instance.getClass().getDeclaredField(key);
            f.setAccessible(true);
            return f.get(instance);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Campo ausente: " + key, ex);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, Integer> failedUntil(EngineOre ore) {
        return (Map<BlockPos, Integer>) field(ore, "failedUntil");
    }

    private static int detoursLeft(EngineOre ore) {
        return (Integer) field(ore, "detoursLeft");
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_edge", timeoutTicks = 80)
    @SuppressWarnings("removal")
    public void digProtectsOverlappingFootprints(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var edge = t.absolutePos(new BlockPos(6, 0, 5));
        var dig = new EngineDig(n, owner, edge, edge, false);
        t.assertTrue(dig.check() == WorkNote.COMPLETE, "Piso livre antes da aproximação");
        n.moveTo(edge.getX() - 0.12, edge.getY() + 1, edge.getZ() + 0.5, 0, 0);
        t.assertTrue(!n.blockPosition().below().equals(edge) && dig.check() == WorkNote.OBSTACLE,
                "Pé do Nilo na borda deve proteger as duas colunas");
        n.moveTo(edge.getX() - 0.5, edge.getY() + 1, edge.getZ() + 0.5, 0, 0);
        owner.moveTo(edge.getX() + 1.12, edge.getY() + 1, edge.getZ() + 0.5, 0, 0);
        t.assertTrue(!owner.blockPosition().below().equals(edge) && dig.check() == WorkNote.OBSTACLE,
                "O dono entrou na borda após o planejamento");
        owner.moveTo(edge.getX() + 1.5, edge.getY() + 1, edge.getZ() + 0.5, 0, 0);
        t.assertTrue(dig.check() == WorkNote.COMPLETE, "Afastar os dois libera a coluna");
        t.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_offbar_tool", timeoutTicks = 300)
    @SuppressWarnings("removal")
    public void collectsIronWithOnlyCapablePickOutsideHotbar(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        n.enginePickaxeEconomy = true;
        n.backpack().setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        n.backpack().setItem(12, new ItemStack(Items.IRON_PICKAXE));
        var ore = new BlockPos(6, 1, 5);
        t.setBlock(ore, Blocks.IRON_ORE);
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            n.work(new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> new Hold()));
            var plan = new com.player2.playerengine.automaton.utils.ToolSet(n);
            var state = Blocks.IRON_ORE.defaultBlockState();
            double expected = plan.getStrVsBlock(state);
            var bag = n.getLivingInventory();
            var iron = bag.getItem(12);
            t.assertTrue(iron.is(Items.IRON_PICKAXE), "Picareta de ferro no slot 12");
            bag.setItem(12, ItemStack.EMPTY);
            double woodOnly = new com.player2.playerengine.automaton.utils.ToolSet(n).getStrVsBlock(state);
            bag.setItem(12, iron);
            t.assertTrue(expected > woodOnly, "Planejamento usa a ferramenta disponível fora da barra");
        });
        seq.thenWaitUntil(() -> t.assertTrue(t.getBlockState(ore).isAir()
                && n.backpack().countItem(Items.RAW_IRON) == 1, "Ferro coletado com a ferramenta válida"));
        seq.thenExecute(() -> {
            var bag = n.getLivingInventory();
            t.assertTrue(bag.main.stream().anyMatch(i -> i.is(Items.IRON_PICKAXE) && i.getDamageValue() == 1)
                    && bag.main.stream().anyMatch(i -> i.is(Items.WOODEN_PICKAXE) && i.getDamageValue() == 0),
                    "Somente a picareta capaz de obter o drop deve se desgastar");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_control", timeoutTicks = 260)
    @SuppressWarnings("removal")
    public void controlExposedIronOreMinedAndCollectedWithSingleDetourCharge(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var oreRel = new BlockPos(6, 1, 5);
        t.setBlock(oreRel, Blocks.IRON_ORE);

        var ref = new PlayerEngineController[1];
        var oreRef = new EngineOre[1];
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> {
                ref[0] = c;
                return new Hold();
            });
            n.work(e);
            oreRef[0] = (EngineOre) field(e, "ore");
        });
        seq.thenWaitUntil(() -> {
            boolean mined = t.getBlockState(oreRel).isAir();
            int rawIron = n.backpack().countItem(Items.RAW_IRON);
            t.assertTrue(mined && rawIron >= 1,
                    "Controle: ferro exposto minerado e coletado (mined=" + mined + " rawIron=" + rawIron + ")");
        });
        seq.thenExecute(() -> {
            int left = detoursLeft(oreRef[0]);
            t.assertTrue(left == 11, "Exatamente uma cobrança de desvio (esperado=11, atual=" + left + ")");
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(), "Alvo bem-sucedido não deve entrar em failedUntil");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_lose60", timeoutTicks = 120)
    @SuppressWarnings("removal")
    public void losingToPriority60AndCancelBeforeStartPreservesBudgetAndBlocklist(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var oreRel = new BlockPos(6, 1, 5);
        t.setBlock(oreRel, Blocks.IRON_ORE);

        var ref = new PlayerEngineController[1];
        var oreRef = new EngineOre[1];
        var compRef = new Priority60Chain[1];
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> {
                ref[0] = c;
                compRef[0] = new Priority60Chain(c.getTaskRunner());
                compRef[0].active = true;
                c.getTaskRunner().addTaskChain(compRef[0]);
                return new Hold();
            });
            n.work(e);
            oreRef[0] = (EngineOre) field(e, "ore");
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            t.assertTrue(ref[0].getTaskRunner().getCurrentTaskChain() == compRef[0],
                    "Cadeia de prioridade 60 deve vencer EngineOre (51)");
            t.assertTrue(oreRef[0].getCurrentTask() == null,
                    "EngineOre derrotado não pode instalar tarefa durante getPriority (mainTask != null)");
            t.assertTrue(detoursLeft(oreRef[0]) == 12,
                    "EngineOre derrotado não pode gastar orçamento (detoursLeft=" + detoursLeft(oreRef[0]) + ")");
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(),
                    "EngineOre derrotado não pode bloquear o alvo (failedUntil=" + failedUntil(oreRef[0]) + ")");
            n.engineOre = false;
        });
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            t.assertTrue(detoursLeft(oreRef[0]) == 12,
                    "Cancelar antes de iniciar mantém saldo=12 (atual=" + detoursLeft(oreRef[0]) + ")");
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(),
                    "Cancelar antes de iniciar não bloqueia o ferro (failedUntil=" + failedUntil(oreRef[0]) + ")");
            t.assertTrue(t.getBlockState(oreRel).is(Blocks.IRON_ORE), "Minério deve permanecer intacto");
            compRef[0].active = false;
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_replaced", timeoutTicks = 120)
    @SuppressWarnings("removal")
    public void oreReplacedBetweenProposalAndStartDoesNotChargeOrBlacklist(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var oreRel = new BlockPos(6, 1, 5);
        t.setBlock(oreRel, Blocks.IRON_ORE);

        var ref = new PlayerEngineController[1];
        var oreRef = new EngineOre[1];
        var compRef = new Priority60Chain[1];
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> {
                ref[0] = c;
                compRef[0] = new Priority60Chain(c.getTaskRunner());
                compRef[0].active = true;
                c.getTaskRunner().addTaskChain(compRef[0]);
                return new Hold();
            });
            n.work(e);
            oreRef[0] = (EngineOre) field(e, "ore");
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            // Troca o minério por pedra antes de EngineOre vencer a disputa.
            t.setBlock(oreRel, Blocks.STONE);
            compRef[0].active = false;
        });
        seq.thenIdle(6);
        seq.thenExecute(() -> {
            t.assertTrue(detoursLeft(oreRef[0]) == 12,
                    "Bloco substituído antes do início não cobra orçamento (atual=" + detoursLeft(oreRef[0]) + ")");
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(),
                    "Bloco substituído antes do início não entra em failedUntil");
            t.assertTrue(t.getBlockState(oreRel).is(Blocks.STONE),
                    "Não deve minerar pedra comum que substituiu o minério");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_early_return", timeoutTicks = 120)
    @SuppressWarnings("removal")
    public void earlyReturnInEngineDigOnStartDoesNotChargeDetour(GameTestHelper t) {
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var oreRel = new BlockPos(6, 1, 5);
        t.setBlock(oreRel, Blocks.IRON_ORE);

        var ref = new PlayerEngineController[1];
        var oreRef = new EngineOre[1];
        var compRef = new Priority60Chain[1];
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> {
                ref[0] = c;
                compRef[0] = new Priority60Chain(c.getTaskRunner());
                compRef[0].active = true;
                c.getTaskRunner().addTaskChain(compRef[0]);
                return new Hold();
            });
            n.work(e);
            oreRef[0] = (EngineOre) field(e, "ore");
        });
        seq.thenIdle(1);
        seq.thenExecute(() -> {
            // Coloca fluido adjacente ao minério antes do início para provocar retorno antecipado em EngineDig.onStart().
            t.setBlock(new BlockPos(7, 1, 5), Blocks.WATER);
            compRef[0].active = false;
        });
        seq.thenIdle(6);
        seq.thenExecute(() -> {
            t.assertTrue(detoursLeft(oreRef[0]) == 12,
                    "Retorno antecipado em EngineDig.onStart não pode cobrar tentativa (atual=" + detoursLeft(oreRef[0]) + ")");
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(),
                    "Retorno antecipado antes de iniciar não deve popular failedUntil");
            t.assertTrue(t.getBlockState(oreRel).is(Blocks.IRON_ORE), "Minério adjacente a água deve ficar intacto");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_resume", timeoutTicks = 280)
    @SuppressWarnings("removal")
    public void interruptedOreResumesSameAttemptWithoutDoubleCharging(GameTestHelper t) {
        interruptedOre(t, false);
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_11c_c1_replaced_paused", timeoutTicks = 380)
    public void replacedDuringInterruptionReleasesOldTargetAndCollectsNext(GameTestHelper t) {
        interruptedOre(t, true);
    }

    @SuppressWarnings("removal")
    private void interruptedOre(GameTestHelper t, boolean replace) {
        var nextOre = new BlockPos(5, 1, 6);
        var owner = t.makeMockServerPlayerInLevel();
        var n = setup(t, owner);
        var oreRel = new BlockPos(6, 1, 5);
        t.setBlock(oreRel, Blocks.IRON_ORE);

        var ref = new PlayerEngineController[1];
        var oreRef = new EngineOre[1];
        var compRef = new Priority60Chain[1];
        var seq = t.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            var e = new EngineTask(owner, n, n.backpack(), who -> WorkNote.COMPLETE, c -> {
                ref[0] = c;
                compRef[0] = new Priority60Chain(c.getTaskRunner());
                compRef[0].active = false;
                c.getTaskRunner().addTaskChain(compRef[0]);
                return new Hold();
            });
            n.work(e);
            oreRef[0] = (EngineOre) field(e, "ore");
        });
        seq.thenWaitUntil(() -> {
            t.assertTrue(ref[0].getTaskRunner().getCurrentTaskChain() == oreRef[0] && detoursLeft(oreRef[0]) == 11,
                    "EngineOre deve ter iniciado a tentativa real (detoursLeft=11)");
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            t.assertTrue(t.getBlockState(oreRel).is(Blocks.IRON_ORE), "Minério ainda deve estar sendo quebrado ao interromper");
            compRef[0].active = true;
        });
        seq.thenIdle(4);
        seq.thenExecute(() -> {
            t.assertTrue(ref[0].getTaskRunner().getCurrentTaskChain() == compRef[0],
                    "Competidor 60 deve ter interrompido EngineOre");
            if (replace) {
                t.setBlock(oreRel, Blocks.STONE);
                t.setBlock(nextOre, Blocks.IRON_ORE);
            }
            compRef[0].active = false;
        });
        seq.thenWaitUntil(() -> {
            boolean mined = t.getBlockState(replace ? nextOre : oreRel).isAir();
            int rawIron = n.backpack().countItem(Items.RAW_IRON);
            t.assertTrue(mined && rawIron >= 1,
                    "Retomada deve concluir quebra e coleta do ferro (mined=" + mined + " rawIron=" + rawIron + ")");
        });
        seq.thenExecute(() -> {
            if (replace) {
                t.assertTrue(t.getBlockState(oreRel).is(Blocks.STONE), "Preservar o bloco substituto");
                t.assertTrue(detoursLeft(oreRef[0]) == 10, "Cobrar só os dois desvios iniciados");
            } else {
                t.assertTrue(detoursLeft(oreRef[0]) == 11, "Retomada não pode cobrar em dobro");
            }
            t.assertTrue(failedUntil(oreRef[0]).isEmpty(), "Tentativa retomada concluída não deve entrar em failedUntil");
            command(owner, "cancelar");
        });
        seq.thenSucceed();
    }
}
