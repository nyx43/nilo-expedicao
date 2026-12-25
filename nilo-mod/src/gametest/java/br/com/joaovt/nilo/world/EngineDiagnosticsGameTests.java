package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;
import static br.com.joaovt.nilo.world.EngineExpeditionLoopsGameTests.assertShort;

import br.com.joaovt.nilo.fabric.NiloMod;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Reprodução dos cenários da Fase 1 (interrupções naturais, morte, falta de recurso, mochila cheia, noite e stall). */
public final class EngineDiagnosticsGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_combat_interrupt", timeoutTicks = 900)
    public void chestplateInterruptedByZombieCombatThenResumes(GameTestHelper test) {
        floor(test, 20, 13);
        // Sala coberta com paredes e piso indestrutível para manter o zumbi à sombra e evitar queda da arena suspensa em Y=220 durante a fuga.
        for (int x = 1; x <= 18; x++) {
            for (int z = 1; z <= 11; z++) {
                test.setBlock(x, 0, z, Blocks.BEDROCK);
                test.setBlock(x, 4, z, Blocks.STONE);
                if (x == 1 || x == 18 || z == 1 || z == 11) {
                    for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 3, 1, 5);
        nilo.defend = true;
        test.setBlock(14, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        bag.setItem(1, new ItemStack(Items.DIAMOND, 14));
        bag.setItem(2, new ItemStack(Items.BIRCH_PLANKS));
        var zombie = EntityType.ZOMBIE.create(test.getLevel());
        var zPos = test.absolutePos(new BlockPos(7, 1, 5));
        zombie.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 90.0F, 0.0F);
        zombie.setPersistenceRequired();
        test.getLevel().addFreshEntity(zombie);

        nilo.work(new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0));
        boolean[] sawThreat = {false};
        test.succeedWhen(() -> {
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            if (history.stream().anyMatch(e -> e.contains("tipo=interrupcao") && e.contains("Mob Defense"))) {
                sawThreat[0] = true;
            }
            assertShort(test, sawThreat[0], nilo,
                    "Interrupção por Mob Defense registrada: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            assertShort(test, history.stream().anyMatch(e -> e.contains("tipo=retomada_cadeia") && e.contains("Mob Defense")),
                    nilo, "Retomada após Mob Defense registrada: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            assertShort(test, nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)),
                    nilo, "Peitoral fabricado e equipado após ameaça: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            test.assertTrue(nilo.getY() >= zPos.getY() - 1,
                    "A fuga deve preservar o acesso à bancada sem cair da plataforma");
            int spent = (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)) ? 8 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_HELMET)) ? 5 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_LEGGINGS)) ? 7 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_BOOTS)) ? 4 : 0);
            int remaining = bag.countItem(Items.DIAMOND);
            assertShort(test, remaining + spent == 14, nilo,
                    "Conservação de diamantes: restaram=" + remaining + " gastos=" + spent);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_food_interrupt", timeoutTicks = 1200)
    public void chestplateInterruptedByNaturalFoodNeedThenResumes(GameTestHelper test) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 3, 1, 5);
        test.setBlock(5, 1, 5, Blocks.FURNACE);
        test.setBlock(14, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        bag.setItem(1, new ItemStack(Items.DIAMOND, 14));
        bag.setItem(2, new ItemStack(Items.BIRCH_PLANKS));
        bag.setItem(3, new ItemStack(Items.BEEF, 3));
        bag.setItem(4, new ItemStack(Items.COAL, 4));
        nilo.getHungerManager().setFoodLevel(10);
        nilo.getHungerManager().setSaturationLevel(0.0F);

        nilo.work(new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0));
        boolean[] sawFoodInterrupt = {false};
        test.succeedWhen(() -> {
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            if (history.stream().anyMatch(e -> e.toLowerCase(java.util.Locale.ROOT).contains("food chain"))) {
                sawFoodInterrupt[0] = true;
            }
            assertShort(test, sawFoodInterrupt[0], nilo,
                    "FoodChain interrompeu naturalmente a fabricação: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            assertShort(test, nilo.getHungerManager().getFoodLevel() > 10, nilo,
                    "Alimentou-se antes de concluir: fome=" + nilo.getHungerManager().getFoodLevel());
            assertShort(test, nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)),
                    nilo, "Peitoral fabricado e equipado após comer: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            int spent = (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)) ? 8 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_HELMET)) ? 5 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_LEGGINGS)) ? 7 : 0)
                    + (nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_BOOTS)) ? 4 : 0);
            int remaining = bag.countItem(Items.DIAMOND);
            assertShort(test, remaining + spent == 14, nilo,
                    "Conservação de diamantes: restaram=" + remaining + " gastos=" + spent);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_death_recovery", timeoutTicks = 200)
    public void deathSnapshotRecoveredBySpectatorOwnerAndDeniedToOthers(GameTestHelper test) {
        MissionTrace.clearDeathSnapshots();
        floor(test, 13, 13);
        var owner = player(test);
        @SuppressWarnings("removal")
        var stranger = test.makeMockServerPlayerInLevel();
        stranger.moveTo(test.absolutePos(new BlockPos(4, 1, 5)), 0, 0);
        var nilo = companion(test, owner, 5, 1, 5);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        bag.setItem(1, new ItemStack(Items.DIAMOND, 14));
        bag.setItem(2, new ItemStack(Items.BIRCH_PLANKS));
        nilo.work(new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0));

        var seq = test.startSequence();
        seq.thenIdle(5);
        seq.thenExecute(() -> {
            owner.setGameMode(GameType.SPECTATOR);
            nilo.hurt(nilo.damageSources().magic(), 100.0F);
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(!nilo.isAlive() && !nilo.collecting(), "Missão encerrada ao morrer");
            test.assertTrue(bag.countItem(Items.DIAMOND) == 0, "Mochila esvaziada ao dropar");
            int droppedDiamonds = test.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(nilo.blockPosition()).inflate(4.0),
                            e -> e.getItem().is(Items.DIAMOND))
                    .stream().mapToInt(e -> e.getItem().getCount()).sum();
            test.assertTrue(droppedDiamonds == 14, "Sem duplicação ou perda nos drops: " + droppedDiamonds);
            var snapshot = MissionTrace.lastDeath(owner.getUUID());
            test.assertTrue(snapshot != null && snapshot.cause().contains("magic"),
                    "Snapshot pós-morte salvo com causa magic");
            test.assertTrue(snapshot.events().stream().anyMatch(e -> e.contains("tipo=morte")),
                    "Snapshot contém evento de morte");
            test.assertTrue(command(owner, "motor diagnostico") == 1,
                    "Dono em modo espectador recupera diagnóstico pós-morte");
            test.assertTrue(command(stranger, "motor diagnostico") == 0,
                    "Terceiro jogador não acessa diagnóstico pós-morte");
            // Limpa os itens dropados para não interferir em arenas vizinhas (ex.: GetToEntityTask em testes de tochas).
            test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(nilo.blockPosition()).inflate(6.0))
                    .forEach(ItemEntity::discard);
            MissionTrace.clearDeathSnapshots();
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_diag_missing_resource", timeoutTicks = 120)
    public void missingResourceIsTracedWithoutFabricating(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 2));
        nilo.work(new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0));
        test.succeedWhen(() -> {
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            assertShort(test, history.stream().anyMatch(e -> e.contains("faltam=2/")),
                    nilo, "Falta de recurso registrada: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            test.assertTrue(bag.countItem(Items.DIAMOND) == 2 && bag.countItem(Items.DIAMOND_PICKAXE) == 0,
                    "Não fabricou peça sem diamantes suficientes");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_full_bag", timeoutTicks = 400)
    public void fullBackpackPreventsLossAndTracesZeroEmptySlots(GameTestHelper test) {
        floor(test, 18, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 4, 1, 5);
        test.setBlock(12, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        bag.setItem(1, new ItemStack(Items.DIAMOND, 14));
        for (int i = 2; i < bag.getContainerSize(); i++) {
            bag.setItem(i, new ItemStack(Items.COBBLESTONE, 1));
        }
        nilo.work(new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0));
        var seq = test.startSequence();
        seq.thenIdle(10);
        seq.thenExecute(() -> {
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            assertShort(test, history.stream().anyMatch(e -> e.contains("livres=0")),
                    nilo, "Mochila cheia registrada com livres=0: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            int cobble = bag.countItem(Items.COBBLESTONE);
            int diamonds = bag.countItem(Items.DIAMOND);
            int chestCost = nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)) ? 8 : 0;
            test.assertTrue(cobble == 34, "Pedregulhos preservados: " + cobble);
            test.assertTrue(diamonds + chestCost == 14, "Diamantes conservados: " + diamonds + "+" + chestCost);
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar missão com mochila cheia");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_climb_lights", timeoutTicks = 600)
    public void lightsDuringClimbDoesNotBlockMovement(GameTestHelper test) {
        floor(test, 16, 13);
        // Rampa de 4 degraus coberta (escuro) para observar interação entre subida e tochas.
        for (int step = 0; step < 4; step++) {
            int x = 6 + step;
            for (int y = 1; y <= step + 1; y++) {
                for (int z = 4; z <= 6; z++) {
                    test.setBlock(x, y, z, Blocks.STONE);
                }
            }
            for (int z = 3; z <= 7; z++) {
                test.setBlock(x, step + 5, z, Blocks.STONE);
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 4, 1, 5);
        nilo.backpack().setItem(0, new ItemStack(Items.TORCH, 8));
        test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ligar tochas");
        var top = test.absolutePos(new BlockPos(9, 5, 5));
        test.assertTrue(command(owner, "motor ir " + top.getX() + " " + top.getY() + " " + top.getZ()) == 1,
                "Subir escada escura com tochas ligadas");
        test.succeedWhen(() -> {
            assertShort(test, !nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    nilo, "Chegou ao topo com tochas ligadas: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            test.assertTrue(nilo.blockPosition().distManhattan(top) <= 3, "Posição final no topo");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_diag_torches_night", timeoutTicks = 2400)
    public void torchesRestockFromEmptyBackpackAtNight(GameTestHelper test) {
        test.getLevel().setDayTime(15000L);
        floor(test, 20, 13);
        for (int x = 6; x <= 18; x++) {
            for (int z = 3; z <= 7; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                test.setBlock(x, 4, z, Blocks.STONE);
                test.setBlock(x, 5, z, Blocks.STONE);
                boolean wall = z == 3 || z == 7 || x == 18;
                for (int y = 1; y <= 3; y++) {
                    test.setBlock(x, y, z, wall ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        for (int y = 1; y <= 4; y++) test.setBlock(2, y, 3, Blocks.OAK_LOG);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) test.setBlock(2 + dx, 4, 3 + dz, Blocks.OAK_LEAVES);
            }
        }
        test.setBlock(2, 1, 7, Blocks.COAL_ORE);
        test.setBlock(2, 2, 7, Blocks.COAL_ORE);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ativar tochas à noite");
        var target = test.absolutePos(new BlockPos(16, 1, 5));
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(
                test.getLevel().getMaxLocalRawBrightness(test.absolutePos(new BlockPos(14, 1, 5))) < 8,
                "Luz do trecho estabilizada à noite"));
        seq.thenExecute(() -> test.assertTrue(
                command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar travessia noturna"));
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                "Concluiu travessia noturna: " + nilo.orders.note));
        seq.thenExecute(() -> {
            int placed = 0;
            for (int x = 6; x <= 17; x++) {
                for (int y = 1; y <= 3; y++) {
                    for (int z = 4; z <= 6; z++) {
                        var state = test.getLevel().getBlockState(test.absolutePos(new BlockPos(x, y, z)));
                        if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) placed++;
                    }
                }
            }
            assertShort(test, placed >= 1, nilo,
                    "Tocha colocada no trecho escuro à noite: placed=" + placed
                            + ", reserva=" + nilo.backpack().countItem(Items.TORCH)
                            + ", " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_diag_stall", timeoutTicks = 120)
    public void detectsKitStallAfter1200ActiveTicks(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var kit = new EnchantDiamondKit(nilo);
        nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> kit);
        var seq = test.startSequence();
        seq.thenIdle(5);
        seq.thenExecute(() -> {
            kit.observeProgress(1);
            kit.observeProgress(1202);
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            assertShort(test, history.stream().anyMatch(e -> e.contains("tipo=sem_progresso")),
                    nilo, "Detectou stall do kit após 1200 ticks: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            test.assertTrue(command(owner, "cancelar") == 1, "Encerrar missão");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_diag_no_recipe", timeoutTicks = 120)
    public void missingRecipeEndsCleanlyWithNoRecipeAndTracesReason(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> null), "Iniciar tarefa sem receita");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.NO_RECIPE,
                    "Encerrou com NO_RECIPE sem loop: note=" + nilo.orders.note);
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            assertShort(test, history.stream().anyMatch(e -> e.contains("resultado=NO_RECIPE")),
                    nilo, "Registrou resultado=NO_RECIPE no trace");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_diag_retention", timeoutTicks = 200)
    public void repeatedOrderCyclesReleaseWorkChunksAndKeepTraceBounded(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var seq = test.startSequence();
        for (int i = 0; i < 5; i++) {
            seq.thenExecute(() -> test.assertTrue(
                    nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new EnchantDiamondKit(nilo)),
                    "Iniciar ciclo"));
            seq.thenIdle(3);
            seq.thenExecute(() -> test.assertTrue(command(owner, "cancelar") == 1, "Cancelar ciclo"));
            seq.thenIdle(1);
        }
        seq.thenExecute(() -> {
            test.assertTrue(!nilo.collecting(), "Nenhuma tarefa ativa após 5 ciclos");
            test.assertTrue(!nilo.hasWorkTicket(), "Ticket de WorkChunks liberado após cancelamentos");
            test.assertTrue(nilo.trace.sequence() == 5, "Sequência de missões incrementada: " + nilo.trace.sequence());
            test.assertTrue(nilo.trace.recent(test.getLevel().getGameTime()).size() <= MissionTrace.MAX_EVENTS,
                    "Histórico limitado após 5 ciclos");
        });
        seq.thenSucceed();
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
