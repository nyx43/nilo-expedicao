package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.chains.WorldSurvivalChain;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.utils.ToolSet;
import com.player2.playerengine.tasks.container.CraftInTableTask;
import com.player2.playerengine.tasks.container.SmeltInFurnaceTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.util.EnchantmentUtils;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.SmeltTarget;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

/** Testes de regressão para loops de fornalha, bancada, encantamento, diamantes, tochas e economia de picaretas. */
public final class EngineExpeditionLoopsGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:cliff", batch = "nilo_loop_furnace_iron", timeoutTicks = 1200)
    public void leavesFurnaceToMineIronAndReturnsToFinishSmelting(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var furnacePos = new BlockPos(4, 1, 5);
        test.setBlock(furnacePos, Blocks.FURNACE);
        var ironPos = new BlockPos(16, 1, 5);
        test.setBlock(ironPos, Blocks.IRON_ORE);
        test.setBlock(ironPos.offset(0, 1, 0), Blocks.IRON_ORE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        bag.setItem(1, new ItemStack(Items.COAL, 2));

        var smeltRef = new SmeltInFurnaceTask[1];
        boolean[] interruptedOnce = {false};
        boolean[] leftRange = {false};
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod ->
                smeltRef[0] = new SmeltInFurnaceTask(
                        new SmeltTarget(new ItemTarget(Items.IRON_INGOT, 2), new ItemTarget(Items.RAW_IRON, 2)))),
                "Iniciar fundição com minério fora do raio da fornalha");

        var absFurnace = test.absolutePos(furnacePos);
        test.succeedWhen(() -> {
            if (nilo.blockPosition().distSqr(absFurnace) > 25) {
                leftRange[0] = true;
                if (!interruptedOnce[0] && smeltRef[0] != null) {
                    interruptedOnce[0] = true;
                    // Simula interrupção recuperável de cadeia prioritária (ex.: comida/combate/minério).
                    smeltRef[0].interrupt(null);
                }
            }
            test.assertTrue(leftRange[0], "Sair do alcance da fornalha para coletar ferro");
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 2,
                    "Coletar o ferro e voltar para concluir a fundição: lingotes=" + bag.countItem(Items.IRON_INGOT)
                            + " status=" + nilo.engineStatus());
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_loop_local_table", timeoutTicks = 900)
    public void craftInTableUsesNewlyPlacedLocalTableInsteadOfDistantOne(GameTestHelper test) {
        floor(test, 24, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var distantTable = new BlockPos(21, 1, 5);
        test.setBlock(distantTable, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.OAK_PLANKS, 4));
        bag.setItem(1, new ItemStack(Items.COBBLESTONE, 3));
        bag.setItem(2, new ItemStack(Items.STICK, 2));

        var startPos = test.absolutePos(new BlockPos(5, 1, 5));
        int[] maxXDist = {0};
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                mod -> TaskCatalogue.getItemTask(Items.STONE_PICKAXE, 1)),
                "Fabricar picareta de pedra com bancada distante");

        test.succeedWhen(() -> {
            int dx = Math.abs(nilo.blockPosition().getX() - startPos.getX());
            if (dx > maxXDist[0]) maxXDist[0] = dx;
            test.assertTrue(bag.countItem(Items.STONE_PICKAXE) == 1,
                    "Picareta fabricada: " + nilo.engineStatus());
            int localTables = 0;
            for (int x = 1; x <= 11; x++) {
                for (int z = 1; z <= 11; z++) {
                    if (test.getBlockState(new BlockPos(x, 1, z)).is(Blocks.CRAFTING_TABLE)) localTables++;
                }
            }
            test.assertTrue(localTables == 1, "Colocou exatamente uma bancada local (sem loop): " + localTables);
            test.assertTrue(maxXDist[0] <= 10, "Não caminhou até a bancada distante: maxDx=" + maxXDist[0]);
            test.assertBlockPresent(Blocks.CRAFTING_TABLE, distantTable);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_loop_enchant_remote", timeoutTicks = 2400)
    public void enchantDiamondKitLeavesTableToReplenishLapisAndXpThenEnchantsAllNine(GameTestHelper test) {
        floor(test, 22, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var tablePos = new BlockPos(6, 1, 5);
        test.setBlock(tablePos, Blocks.ENCHANTING_TABLE);
        // Coloca estantes para forçar ofertas que exigem mais que o nível 3 / 1 lápis inicial.
        test.setBlock(8, 1, 5, Blocks.BOOKSHELF);
        test.setBlock(8, 1, 4, Blocks.BOOKSHELF);
        test.setBlock(8, 1, 6, Blocks.BOOKSHELF);
        // Recursos fora do raio de 3 blocos da mesa de encantamento: carvão à frente, lápis ao lado e orbe em ar livre atrás.
        for (int y = 1; y <= 2; y++) {
            for (int z = 3; z <= 7; z++) test.setBlock(15, y, z, Blocks.COAL_ORE);
        }
        for (int z = 3; z <= 7; z++) test.setBlock(16, 1, z, Blocks.LAPIS_ORE);
        var bag = nilo.backpack();
        int idx = 0;
        for (var piece : EnchantDiamondKit.PIECES) bag.setItem(idx++, new ItemStack(piece));
        bag.setItem(idx, new ItemStack(Items.STONE_PICKAXE));
        // XP inicial baixo (< nível 3) e 0 lápis forçam sair da mesa e minerar carvão e lápis reais antes de retornar.
        test.getLevel().addFreshEntity(new ExperienceOrb(test.getLevel(),
                nilo.getX(), nilo.getY(), nilo.getZ(), 15));
        var remoteOrbPos = test.absolutePos(new BlockPos(18, 1, 5));
        test.getLevel().addFreshEntity(new ExperienceOrb(test.getLevel(),
                remoteOrbPos.getX() + 0.5, remoteOrbPos.getY() + 0.5, remoteOrbPos.getZ() + 0.5, 280));
        var absTable = test.absolutePos(tablePos);
        boolean[] leftTable = {false};
        int[] peakXp = {15};

        test.assertTrue(nilo.runAutonomous(owner, AutonomousGather.enchantedKit(nilo)),
                "Iniciar encantamento precisando sair da mesa");
        test.succeedWhen(() -> {
            if (nilo.blockPosition().distSqr(absTable) >= 25) leftTable[0] = true;
            int currentXp = nilo.saveWithoutId(new CompoundTag()).getInt("NiloExperience");
            if (currentXp > peakXp[0]) peakXp[0] = currentXp;
            test.assertTrue(leftTable[0],
                    "Sair de perto da mesa para repor recursos: pos=" + nilo.blockPosition().toShortString()
                            + " completed=" + EnchantDiamondKit.completed(nilo)
                            + " note=" + nilo.orders.note
                            + " status=" + nilo.engineStatus());
            test.assertTrue(BlockPos.betweenClosedStream(16, 1, 3, 16, 1, 7)
                    .anyMatch(p -> test.getBlockState(p).isAir()),
                    "Minerou minério de lápis real: pos=" + nilo.blockPosition().toShortString()
                            + " lapis=" + bag.countItem(Items.LAPIS_LAZULI)
                            + " xp=" + currentXp + " status=" + nilo.engineStatus());
            test.assertTrue(BlockPos.betweenClosedStream(15, 1, 3, 15, 2, 7)
                    .anyMatch(p -> test.getBlockState(p).isAir()), "Minerou minério de carvão real");
            test.assertTrue(EnchantDiamondKit.completed(nilo) == 9,
                    "Concluir 9/9 encantadas após repor recursos fora da mesa: completed="
                            + EnchantDiamondKit.completed(nilo)
                            + " note=" + nilo.orders.note
                            + " lapis=" + bag.countItem(Items.LAPIS_LAZULI)
                            + " xp=" + currentXp
                            + " peakXp=" + peakXp[0]
                            + " status=" + nilo.engineStatus());
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Status COMPLETE: " + nilo.orders.note);
            test.assertTrue(nilo.blockPosition().distSqr(absTable) <= 9, "Voltou à mesa para encantar");
            // O veio ultrapassa os 13 blocos da estrutura. O próximo lote pode
            // preferir este carvão ao seu próprio veio menor, mesmo após a limpeza do GameTest.
            for (BlockPos pos : BlockPos.betweenClosed(15, 1, 3, 16, 2, 7)) {
                var state = test.getBlockState(pos);
                if (state.is(Blocks.COAL_ORE) || state.is(Blocks.LAPIS_ORE)) test.setBlock(pos, Blocks.AIR);
            }
            test.assertTrue(peakXp[0] > 15 && currentXp < peakXp[0],
                    "XP real ganho e consumido: peak=" + peakXp[0] + " final=" + currentXp);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_diamond_plan_37", timeoutTicks = 900)
    public void diamondPlanTotals37AndMinesWholeVeinAcrossKitStages(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.assertTrue(EnchantDiamondKit.remainingDiamondsNeeded(nilo, false) == 37,
                "Plano do zero deve somar 35 (kit) + 2 (mesa) = 37, obtido "
                        + EnchantDiamondKit.remainingDiamondsNeeded(nilo, false));
        test.assertTrue(EnchantDiamondKit.remainingDiamondsNeeded(nilo, true) == 35,
                "Com mesa pronta deve exigir 35");

        // Veio contínuo de 4 diamantes; já temos a mesa e quase todo o kit (faltam picareta=3 e pá=1 => 4).
        test.setBlock(4, 1, 5, Blocks.ENCHANTING_TABLE);
        var bag = nilo.backpack();
        int i = 0;
        for (var piece : EnchantDiamondKit.PIECES) {
            if (piece != Items.DIAMOND_PICKAXE && piece != Items.DIAMOND_SHOVEL) {
                bag.setItem(i++, new ItemStack(piece));
            }
        }
        bag.setItem(i++, new ItemStack(Items.IRON_PICKAXE));
        bag.setItem(i++, new ItemStack(Items.STICK, 8));
        bag.setItem(i++, new ItemStack(Items.OAK_PLANKS, 4));
        for (int z = 4; z <= 7; z++) test.setBlock(8, 1, z, Blocks.DIAMOND_ORE);
        test.assertTrue(EnchantDiamondKit.remainingDiamondsNeeded(nilo, true) == 4,
                "Faltam 4 diamantes entre picareta (3) e pá (1)");

        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new EnchantDiamondKit(nilo)),
                "Iniciar etapa de mineração contínua do veio");
        test.succeedWhen(() -> {
            long mined = BlockPos.betweenClosedStream(8, 1, 4, 8, 1, 7)
                    .filter(pos -> test.getBlockState(pos).isAir()).count();
            int got = bag.countItem(Items.DIAMOND)
                    + (bag.countItem(Items.DIAMOND_PICKAXE) * 3)
                    + bag.countItem(Items.DIAMOND_SHOVEL);
            test.assertTrue(mined == 4 && got >= 4,
                    "Coletou os 4 blocos do mesmo veio atravessando etapas: minerados=" + mined + " diamantes/itens=" + got);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_ore_limits", timeoutTicks = 400)
    public void engineOreRespectsLimitsAndHandsControlBack(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.IRON_PICKAXE));
        // Reserva de RAW_IRON em EngineOre é 12; já atingiu o teto.
        bag.setItem(1, new ItemStack(Items.RAW_IRON, 12));
        var orePos = new BlockPos(6, 1, 5);
        test.setBlock(orePos, Blocks.IRON_ORE);
        test.assertTrue(command(owner, "motor minerio ligar") == 1, "Ativar coleta oportunista");
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coords(target)) == 1, "Iniciar rota com limite já atingido");

        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Concluiu rota sem desviar além do limite: " + nilo.orders.note);
            test.assertBlockPresent(Blocks.IRON_ORE, orePos);
            test.assertTrue(bag.countItem(Items.RAW_IRON) == 12, "Estoque respeitado em 12");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_torches_empty_bag", timeoutTicks = 2400)
    public void torchesRestockFromEmptyBackpackAndLightDarkStretch(GameTestHelper test) {
        darkTunnel(test);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        // Árvore e carvão próximos fora da parte fechada do corredor.
        oak(test, 2, 3);
        test.setBlock(2, 1, 7, Blocks.COAL_ORE);
        test.setBlock(2, 2, 7, Blocks.COAL_ORE);
        test.assertTrue(nilo.backpack().isEmpty(), "Começar com mochila totalmente vazia");
        test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ativar modo tochas");
        var target = test.absolutePos(new BlockPos(16, 1, 5));
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> test.assertTrue(
                test.getLevel().getMaxLocalRawBrightness(test.absolutePos(new BlockPos(14, 1, 5))) < 8,
                "A luz do trecho precisa estabilizar"));
        sequence.thenExecute(() -> test.assertTrue(command(owner, "motor ir " + coords(target)) == 1,
                "Iniciar travessia do trecho escuro"));

        sequence.thenWaitUntil(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Retomar e concluir tarefa principal: " + nilo.orders.note + " status=" + nilo.engineStatus());
        }).thenExecute(() -> {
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
                    "Tocha fabricada e colocada no trecho escuro: " + placed
                            + ", reserva=" + nilo.backpack().countItem(Items.TORCH)
                            + ", carvão=" + nilo.backpack().countItem(Items.COAL)
                            + ", " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_torches_preserve_fuel", timeoutTicks = 200)
    public void torchesPreserveSmeltFuelWhenBelowThreshold(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.COAL, 4));
        bag.setItem(1, new ItemStack(Items.STICK, 4));
        test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ativar modo tochas");
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new GetToBlockTask(test.absolutePos(new BlockPos(9, 1, 5)))),
                "Iniciar caminhada com combustível reservado para fundição");

        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE, "Rota concluída");
            test.assertTrue(bag.countItem(Items.COAL) == 4,
                    "Reserva de carvão para fundição preservada: " + bag.countItem(Items.COAL));
            test.assertTrue(bag.countItem(Items.TORCH) == 0,
                    "Nenhuma tocha fabricada gastando reserva de fundição: " + bag.countItem(Items.TORCH));
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_pickaxe_economy_modes", timeoutTicks = 120)
    public void pickaxeEconomyOnSavesIronAndOffUsesBestEnchantedTool(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var enchantments = test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var enchantedIron = new ItemStack(Items.IRON_PICKAXE);
        enchantedIron.enchant(enchantments.getHolderOrThrow(Enchantments.EFFICIENCY), 3);
        enchantedIron.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), 2);
        test.assertTrue(EnchantmentUtils.getEnchantmentLevel(enchantedIron, Enchantments.FORTUNE) == 2,
                "EnchantmentUtils deve ler Fortune corretamente");
        test.assertTrue(EnchantmentUtils.getEnchantmentLevel(enchantedIron, Enchantments.EFFICIENCY) == 3,
                "EnchantmentUtils deve ler Efficiency corretamente");

        var inv = nilo.getLivingInventory();
        inv.main.set(0, new ItemStack(Items.STONE_PICKAXE));
        inv.main.set(1, new ItemStack(Items.IRON_PICKAXE));
        inv.main.set(2, enchantedIron);
        inv.main.set(3, new ItemStack(Items.WOODEN_PICKAXE));
        var extra = ((com.player2.playerengine.automaton.Baritone) IBaritone.KEY.get(nilo)).getExtraBaritoneSettings();
        var tools = new ToolSet(nilo);

        // Economia ligada: prefere pedra sobre madeira e guarda ferro/encantada para minérios que exigem ferro.
        extra.setPickaxeEconomy(true);
        test.assertTrue(tools.getBestSlotInInventory(Blocks.STONE, false, false) == 0,
                "Economia ligada usa pedra em pedra (não madeira nem ferro)");
        test.assertTrue(tools.getBestSlotInInventory(Blocks.COAL_ORE, false, false) == 0,
                "Economia ligada usa pedra em carvão (não madeira nem ferro)");
        test.assertTrue(tools.getBestSlotInInventory(Blocks.IRON_ORE, false, false) == 0,
                "Economia ligada usa pedra em minério de ferro");
        test.assertTrue(tools.getBestSlotInInventory(Blocks.DIAMOND_ORE, false, false) == 2,
                "Economia ligada usa ferro encantada no minério de diamante");

        // Economia desligada: usa melhor ferramenta encantada em todos.
        extra.setPickaxeEconomy(false);
        test.assertTrue(tools.getBestSlotInInventory(Blocks.STONE, false, false) == 2,
                "Economia desligada usa ferramenta encantada mais rápida");
        test.assertTrue(tools.getBestSlotInInventory(Blocks.IRON_ORE, false, false) == 2,
                "Economia desligada usa ferramenta com Fortuna em minério de ferro");

        test.assertTrue(command(owner, "motor economia desligar") == 1, "Comando economia desligar");
        test.assertFalse(nilo.saveWithoutId(new CompoundTag()).getBoolean("NiloEnginePickaxeEconomy"),
                "Economia desligada persistida em NBT");
        test.assertTrue(command(owner, "motor economia ligar") == 1, "Comando economia ligar");
        test.assertTrue(nilo.saveWithoutId(new CompoundTag()).getBoolean("NiloEnginePickaxeEconomy"),
                "Economia ligada persistida em NBT");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_pickaxe_spares_economy_on", timeoutTicks = 600)
    public void sparePickaxeWorksWithoutDistantTableEconomyOn(GameTestHelper test) {
        verifySparePickaxe(test, true);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_pickaxe_spares_economy_off", timeoutTicks = 600)
    public void sparePickaxeWorksWithoutDistantTableEconomyOff(GameTestHelper test) {
        verifySparePickaxe(test, false);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_unreachable_vein", timeoutTicks = 900)
    public void abandonsUnreachableMultiBlockVeinAndMinesReachableOre(GameTestHelper test) {
        floor(test, 18, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.backpack().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        // Veio maior de 5 diamantes selado por bedrock (mais próximo e maior, porém inalcançável).
        for (int x = 8; x <= 10; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 3; z <= 7; z++) {
                    test.setBlock(x, y, z, Blocks.BEDROCK);
                }
            }
        }
        test.setBlock(9, 1, 4, Blocks.DIAMOND_ORE);
        test.setBlock(9, 1, 5, Blocks.DIAMOND_ORE);
        test.setBlock(9, 1, 6, Blocks.DIAMOND_ORE);
        test.setBlock(9, 2, 4, Blocks.DIAMOND_ORE);
        test.setBlock(9, 2, 5, Blocks.DIAMOND_ORE);
        // Minério de diamante acessível mais distante.
        var reachable = new BlockPos(15, 1, 5);
        test.setBlock(reachable, Blocks.DIAMOND_ORE);

        test.assertTrue(nilo.runAutonomous(owner, new AutonomousGather(Items.DIAMOND, 1)),
                "Iniciar coleta de diamante com veio selado próximo e bloco acessível distante");
        test.succeedWhen(() -> {
            test.assertTrue(nilo.backpack().countItem(Items.DIAMOND) >= 1,
                    "Abandonar veio inalcançável e minerar o bloco acessível: " + nilo.engineStatus());
            test.assertBlockPresent(Blocks.AIR, reachable);
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Concluir coleta: " + nilo.orders.note);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_ore_below_feet", timeoutTicks = 400)
    public void engineOreSkipsBelowFeetOreAndCompletesWalk(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.backpack().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        var belowOre = new BlockPos(6, 0, 5);
        test.setBlock(belowOre, Blocks.IRON_ORE);
        test.assertTrue(command(owner, "motor minerio ligar") == 1, "Ativar coleta oportunista");
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coords(target)) == 1, "Iniciar caminhada sobre minério no chão");

        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Concluir rota sem loop de EngineDig em dy=-1: " + nilo.orders.note + " status=" + nilo.engineStatus());
            test.assertBlockPresent(Blocks.IRON_ORE, belowOre);
            test.assertTrue(nilo.backpack().countItem(Items.RAW_IRON) == 0, "Não tentar quebrar minério abaixo dos pés");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_cook_and_stock_food", timeoutTicks = 900)
    public void cooksRawMeatAndKeepsFoodReserveInsteadOfEatingRaw(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.setBlock(6, 1, 5, Blocks.FURNACE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.BEEF, 3));
        bag.setItem(1, new ItemStack(Items.COAL, 4));
        nilo.getHungerManager().setFoodLevel(12);
        nilo.getHungerManager().setSaturationLevel(0.0F);
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coords(target)) == 1, "Iniciar tarefa com carne crua na mochila");

        test.succeedWhen(() -> {
            int cooked = bag.countItem(Items.COOKED_BEEF);
            int raw = bag.countItem(Items.BEEF);
            int food = nilo.getHungerManager().getFoodLevel();
            test.assertTrue(raw == 0 && cooked >= 1 && food > 12,
                    "Cozinhou toda a carne, comeu assada e guardou reserva: raw=" + raw
                            + " cooked=" + cooked + " food=" + food + " status=" + nilo.engineStatus());
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                    "Retomou e concluiu a rota após cozinhar: " + nilo.orders.note);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_food_interrupt", timeoutTicks = 1400)
    public void withdrawsCookedFoodAfterSurvivalInterruptsLoadedFurnace(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        var pos = new BlockPos(6, 1, 5);
        test.setBlock(pos, Blocks.FURNACE);
        var furnace = (net.minecraft.world.Container) test.getBlockEntity(pos);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.BEEF, 3));
        bag.setItem(1, new ItemStack(Items.COAL, 2));
        nilo.getHungerManager().setFoodLevel(12);
        nilo.getHungerManager().setSaturationLevel(0.0F);
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        var engine = new PlayerEngineController[1];
        var fire = new BlockPos[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, controller -> {
            engine[0] = controller;
            return new GetToBlockTask(target);
        }), "Iniciar missão");

        test.startSequence().thenWaitUntil(() -> {
            test.assertTrue(furnace.getItem(0).is(Items.BEEF) && furnace.getItem(0).getCount() == 3
                    && bag.countItem(Items.BEEF) == 0, "Esperar carregar o lote inteiro na fornalha");
        }).thenExecute(() -> {
            fire[0] = nilo.blockPosition();
            test.getLevel().setBlockAndUpdate(fire[0], Blocks.FIRE.defaultBlockState());
            nilo.setRemainingFireTicks(40);
        }).thenWaitUntil(() -> {
            test.assertTrue(engine[0].getTaskRunner().getCurrentTaskChain() instanceof WorldSurvivalChain,
                    "A emergência deve interromper a cozinha: " + nilo.engineStatus());
        }).thenExecute(() -> {
            test.getLevel().setBlockAndUpdate(fire[0], Blocks.AIR.defaultBlockState());
            nilo.clearFire();
        }).thenWaitUntil(() -> {
            test.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).isEmpty()
                            && bag.countItem(Items.BEEF) == 0 && bag.countItem(Items.COOKED_BEEF) >= 1,
                    "Retirar a carne cozida do lote interrompido: " + nilo.engineStatus());
            test.assertTrue(nilo.getHungerManager().getFoodLevel() > 12,
                    "Comeu da carne assada");
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_hay_food", timeoutTicks = 900)
    public void makesBreadFromHayWhenHungryAndResumes(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.setBlock(6, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.HAY_BLOCK, 1));
        nilo.getHungerManager().setFoodLevel(12);
        nilo.getHungerManager().setSaturationLevel(0.0F);
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coords(target)) == 1, "Iniciar missão com feno");
        test.succeedWhen(() -> {
            test.assertTrue(bag.countItem(Items.HAY_BLOCK) == 0 && nilo.getHungerManager().getFoodLevel() > 12,
                    "Transformou o feno em pão e comeu: " + nilo.engineStatus());
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE, "Retomou a rota");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_progressive_diamond_gear", timeoutTicks = 700)
    public void craftsDiamondPickaxeAndChestplateProgressivelyBefore37(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.setBlock(6, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        // 11 diamantes (< 37 totais), sem nenhum minério de diamante por perto: deve fabricar picareta (3) e peitoral (8).
        bag.setItem(0, new ItemStack(Items.DIAMOND, 11));
        bag.setItem(1, new ItemStack(Items.STICK, 4));

        test.assertTrue(nilo.runAutonomous(owner, AutonomousGather.enchantedKit(nilo)),
                "Iniciar kit de diamante com 11 diamantes disponíveis");
        test.succeedWhen(() -> {
            boolean hasPick = bag.countItem(Items.DIAMOND_PICKAXE) >= 1
                    || nilo.getLivingInventory().main.stream().anyMatch(s -> s.is(Items.DIAMOND_PICKAXE));
            boolean equippedChest = nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE));
            test.assertTrue(hasPick && equippedChest && nilo.getArmorValue() >= 8,
                    "Fabricou picareta e equipou peitoral de diamante progressivamente: pick=" + hasPick
                            + " chest=" + equippedChest + " armor=" + nilo.getArmorValue()
                            + " status=" + nilo.engineStatus());
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_trace_control", timeoutTicks = 600)
    public void returnsToDistantTableWithFourteenDiamonds(GameTestHelper test) {
        verifyDistantChestplate(test, false);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_trace_pause", timeoutTicks = 600)
    public void tracesDamageAndResumesDistantChestplate(GameTestHelper test) {
        verifyDistantChestplate(test, true);
    }

    private void verifyDistantChestplate(GameTestHelper test, boolean interrupt) {
        floor(test, 20, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 3, 1, 5);
        test.setBlock(14, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        bag.setItem(1, new ItemStack(Items.DIAMOND, 14));
        bag.setItem(2, new ItemStack(Items.BIRCH_PLANKS));
        var engine = new EngineTask(nilo, bag, AutonomousGather.enchantedKit(nilo), 0);
        nilo.work(engine);
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(nilo.trace.recent(test.getLevel().getGameTime()).stream()
                .anyMatch(line -> line.contains("diamond_chestplate")), "Registro da decisão de fabricar peitoral"));
        if (interrupt) {
            seq.thenExecute(() -> {
                nilo.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80));
                nilo.hurt(nilo.damageSources().magic(), 2);
                nilo.pauseForNeedFood(engine);
                test.assertTrue(nilo.hasPausedAutonomous(), "Missão preservada");
            });
        }
        seq.thenWaitUntil(() -> {
            test.assertTrue(nilo.getLivingInventory().armor.stream().anyMatch(s -> s.is(Items.DIAMOND_CHESTPLATE)),
                    "Aguardar peitoral na bancada distante " + nilo.engineStatus());
            test.assertTrue(bag.countItem(Items.DIAMOND) == 6, "Descontar exatamente oito diamantes");
            var history = nilo.trace.recent(test.getLevel().getGameTime());
            if (interrupt) {
                assertShort(test, history.stream().anyMatch(e -> e.contains("dano=magic") && e.contains("slowness")),
                        nilo, "Dano e lentidão registrados: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
                assertShort(test, history.stream().anyMatch(e -> e.contains("retomada")),
                        nilo, "Mesma missão retomada: " + nilo.trace.shortSummary(test.getLevel().getGameTime()));
            }
            test.assertTrue(command(owner, "motor diagnostico") == 1, "Diagnóstico pelo comando do dono");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_trace_limit", timeoutTicks = 40)
    public void limitsAndExpiresDiagnosticHistory(GameTestHelper test) {
        var nilo = companion(test, player(test), 5, 1, 5);
        long now = test.getLevel().getGameTime();
        for (int i = 0; i < 110; i++) nilo.trace.event(nilo, "evento-" + i);
        var history = nilo.trace.recent(now);
        test.assertTrue(history.size() == 96 && history.getFirst().contains("evento-14 "), "Descartar os mais antigos");
        test.assertTrue(nilo.trace.recent(now + 1200).isEmpty(), "Expirar amostras antigas");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_need_food_resume", timeoutTicks = 240)
    public void resumesAutonomousMissionAfterNeedFoodWhenCowsAppear(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.getHungerManager().setFoodLevel(4);
        nilo.setHealth(5.0F);
        var engine = new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 42);
        nilo.work(engine);
        nilo.pauseForNeedFood(engine);
        test.assertTrue(!nilo.collecting() && nilo.hasPausedAutonomous() && nilo.orders.note == WorkNote.NEED_FOOD,
                "Pausado em NEED_FOOD mantendo missão autônoma");

        var seq = test.startSequence();
        seq.thenIdle(10);
        seq.thenExecute(() -> {
            test.assertTrue(!nilo.collecting() && nilo.hasPausedAutonomous(),
                    "Permanece pausado enquanto não há comida nem animais");
            var cowPos = test.absolutePos(new BlockPos(8, 1, 5));
            Cow cow = EntityType.COW.create(test.getLevel());
            cow.moveTo(cowPos.getX() + 0.5, cowPos.getY(), cowPos.getZ() + 0.5, 0.0F, 0.0F);
            test.getLevel().addFreshEntity(cow);
        });
        seq.thenWaitUntil(() -> {
            test.assertTrue(nilo.collecting() && !nilo.hasPausedAutonomous(),
                    "Retomou missão autônoma automaticamente ao surgirem vacas: note=" + nilo.orders.note);
            assertShort(test, nilo.engineHistory().stream().anyMatch(h -> h.contains("retomando")),
                    nilo, "Histórico registrou retomada (size=" + nilo.engineHistory().size() + ")");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_hostile_targets_nilo", timeoutTicks = 160)
    public void hostileZombieTargetsNiloAutomatically(GameTestHelper test) {
        floor(test, 13, 13);
        // Teto opaco para impedir o zumbi de queimar ao sol durante o teste.
        for (int x = 2; x <= 11; x++) {
            for (int z = 2; z <= 8; z++) {
                test.setBlock(x, 4, z, Blocks.STONE);
            }
        }
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        Zombie zombie = EntityType.ZOMBIE.create(test.getLevel());
        var zPos = test.absolutePos(new BlockPos(9, 1, 5));
        zombie.moveTo(zPos.getX() + 0.5, zPos.getY(), zPos.getZ() + 0.5, 90.0F, 0.0F);
        test.getLevel().addFreshEntity(zombie);

        test.succeedWhen(() -> {
            test.assertTrue(zombie.getTarget() == nilo,
                    "Zumbi hostil natural deve mirar o Nilo automaticamente: target=" + zombie.getTarget());
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_telemetry_history_route", timeoutTicks = 120)
    public void telemetryCommandsReportHistoryNextStepsAndToggleRoute(GameTestHelper test) {
        floor(test, 13, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        test.assertTrue(nilo.runAutonomous(owner, AutonomousGather.enchantedKit(nilo)),
                "Iniciar kit de diamante para testar telemetria");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.engineHistory().isEmpty(), "Histórico populado");
            test.assertTrue(!nilo.engineNextSteps().isEmpty(), "Próximos passos populados");
            test.assertTrue(nilo.engineRouteSummary() != null && !nilo.engineRouteSummary().isEmpty(), "Resumo da rota disponível");
            test.assertTrue(command(owner, "motor historico") == 1, "Comando /nilo motor historico");
            test.assertTrue(command(owner, "motor rota ligar") == 1, "Comando /nilo motor rota ligar");
            test.assertTrue(command(owner, "motor rota desligar") == 1, "Comando /nilo motor rota desligar");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_underfoot_coal_walled", timeoutTicks = 700)
    public void minesUnderfootCoalInsideWalledTunnelWithoutStalling(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 5; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
        // Bloco de pedra murado com um nicho 1x1x2 sobre um piso de carvão (e tocha no pé).
        for (int x = 2; x <= 9; x++) {
            for (int z = 2; z <= 9; z++) {
                test.setBlock(x, 1, z, Blocks.STONE);
                for (int y = 2; y <= 4; y++) test.setBlock(x, y, z, Blocks.STONE);
            }
        }
        test.setBlock(5, 1, 5, Blocks.COAL_ORE);
        test.setBlock(6, 1, 5, Blocks.COAL_ORE);
        test.setBlock(5, 1, 6, Blocks.COAL_ORE);
        test.setBlock(6, 1, 6, Blocks.COAL_ORE);
        test.setBlock(5, 2, 5, Blocks.TORCH);
        test.setBlock(5, 3, 5, Blocks.AIR);

        var owner = player(test);
        var nilo = companion(test, owner, 5, 2, 5);
        nilo.enginePickaxeEconomy = true;
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        bag.setItem(1, new ItemStack(Items.STONE_PICKAXE));
        bag.setItem(2, new ItemStack(Items.IRON_PICKAXE));

        test.assertTrue(command(owner, "motor autonomo pegar coal 3") == 1,
                "Iniciar coleta autônoma de carvão sob os pés em túnel murado");
        var first = test.absolutePos(new BlockPos(5, 1, 5));
        boolean[] checked = {false};
        test.succeedWhen(() -> {
            if (!checked[0] && test.getBlockState(new BlockPos(5, 1, 5)).isAir()) {
                var box = nilo.getBoundingBox();
                var support = nilo.blockPosition().below();
                test.assertTrue(nilo.onGround() && support.distManhattan(first) == 1
                                && test.getLevel().getBlockState(support).isFaceSturdy(test.getLevel(), support, net.minecraft.core.Direction.UP)
                                && (box.maxX <= first.getX() || box.minX >= first.getX() + 1
                                    || box.maxZ <= first.getZ() || box.minZ >= first.getZ() + 1),
                        "Quebrou o carvão já sobre apoio lateral");
                checked[0] = true;
            }
            test.assertTrue(checked[0], "Extrair o carvão inicial");
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE
                            && bag.countItem(Items.COAL) >= 3,
                    "Coletou 3 carvões abaixo dos pés sem travar: coal=" + bag.countItem(Items.COAL)
                            + " note=" + nilo.orders.note + " pos=" + nilo.blockPosition().toShortString()
                            + " status=" + nilo.engineStatus());
            int woodDamage = nilo.getLivingInventory().main.stream()
                    .filter(s -> s.is(Items.WOODEN_PICKAXE)).mapToInt(ItemStack::getDamageValue).sum();
            int ironDamage = nilo.getLivingInventory().main.stream()
                    .filter(s -> s.is(Items.IRON_PICKAXE)).mapToInt(ItemStack::getDamageValue).sum();
            int stoneDamage = nilo.getLivingInventory().main.stream()
                    .filter(s -> s.is(Items.STONE_PICKAXE)).mapToInt(ItemStack::getDamageValue).sum();
            test.assertTrue(stoneDamage > 0 && woodDamage == 0 && ironDamage == 0,
                    "Economia usou picareta de pedra (não madeira nem ferro): stone=" + stoneDamage
                            + " wood=" + woodDamage + " iron=" + ironDamage);
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_deep_staircase_diamond", timeoutTicks = 1200)
    public void descendsThroughSolidStoneToDeepDiamondOreWithDiggingDownDisabled(GameTestHelper test) {
        for (int x = 0; x < 14; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 14; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
        // Maciço sólido de rocha, carvão e ardosia com diamante diretamente abaixo do Nilo (dy = -8).
        for (int x = 1; x <= 12; x++) {
            for (int z = 1; z <= 11; z++) {
                for (int y = 1; y <= 9; y++) {
                    var block = y <= 3 ? Blocks.DEEPSLATE : (y == 8 ? Blocks.COAL_ORE : Blocks.STONE);
                    test.setBlock(x, y, z, block);
                }
            }
        }
        test.setBlock(6, 2, 5, Blocks.DEEPSLATE_DIAMOND_ORE);
        test.setBlock(7, 2, 5, Blocks.DEEPSLATE_DIAMOND_ORE);

        var owner = player(test);
        var nilo = companion(test, owner, 6, 10, 5);
        nilo.enginePickaxeEconomy = true;
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        bag.setItem(1, new ItemStack(Items.STONE_PICKAXE));
        bag.setItem(2, new ItemStack(Items.STONE_PICKAXE));
        bag.setItem(3, new ItemStack(Items.IRON_PICKAXE));

        test.assertTrue(command(owner, "motor autonomo pegar diamond 1") == 1,
                "Iniciar descida em escada até diamante profundo com allowDiggingDown=false");
        int[] steps = {0};
        var last = new BlockPos[]{nilo.blockPosition()};
        test.succeedWhen(() -> {
            var feet = nilo.blockPosition();
            if (nilo.onGround() && feet.getY() < last[0].getY()) {
                if (last[0].getY() - feet.getY() == 1 && last[0].distManhattan(feet) > 1) steps[0]++;
                last[0] = feet;
            }
            test.assertTrue(steps[0] >= 4, "Descer em degraus laterais reais " + steps[0]);
            test.assertTrue(test.getBlockState(new BlockPos(6, 2, 5)).isAir()
                    || test.getBlockState(new BlockPos(7, 2, 5)).isAir(), "Extrair do veio profundo");
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE
                            && bag.countItem(Items.DIAMOND) >= 1,
                    "Desceu em escada através de rocha sólida e coletou diamante profundo: diamonds="
                            + bag.countItem(Items.DIAMOND) + " note=" + nilo.orders.note
                            + " pos=" + nilo.blockPosition().toShortString() + " status=" + nilo.engineStatus());
        });
    }

    private static void verifySparePickaxe(GameTestHelper test, boolean economy) {
        floor(test, 24, 13);
        var owner = player(test);
        var nilo = companion(test, owner, 5, 1, 5);
        nilo.enginePickaxeEconomy = economy;
        test.setBlock(21, 1, 5, Blocks.CRAFTING_TABLE);
        var bag = nilo.backpack();
        var worn = new ItemStack(Items.STONE_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 2);
        bag.setItem(0, worn);
        bag.setItem(1, new ItemStack(Items.COBBLESTONE, 6));
        bag.setItem(2, new ItemStack(Items.STICK, 4));
        bag.setItem(3, new ItemStack(Items.OAK_PLANKS, 4));
        for (int x = 8; x <= 10; x++) test.setBlock(x, 1, 5, Blocks.IRON_ORE);

        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                ignored -> TaskCatalogue.getItemTask(Items.RAW_IRON, 6)),
                "Iniciar coleta longa com picareta gasta (economia=" + economy + ")");
        test.succeedWhen(() -> {
            test.assertTrue(bag.countItem(Items.STONE_PICKAXE) >= 2,
                    "Fabricar reserva sem bancada distante (economia=" + economy + "): " + nilo.engineStatus());
        });
    }

    private static void floor(GameTestHelper test, int width, int depth) {
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 5; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
    }

    private static void oak(GameTestHelper test, int x, int z) {
        for (int y = 1; y <= 4; y++) test.setBlock(x, y, z, Blocks.OAK_LOG);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) test.setBlock(x + dx, 4, z + dz, Blocks.OAK_LEAVES);
            }
        }
    }

    private static void darkTunnel(GameTestHelper test) {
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

    private static String coords(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    static void assertShort(GameTestHelper test, boolean condition, NiloEntity nilo, String message) {
        if (!condition && nilo != null) {
            nilo.trace.dump(nilo, "falha-teste");
        }
        test.assertTrue(condition, MissionTrace.truncate(message, 300));
    }
}
