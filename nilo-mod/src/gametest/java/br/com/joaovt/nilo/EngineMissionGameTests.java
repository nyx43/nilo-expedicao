package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;
import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.world.NiloEntity;
import br.com.joaovt.nilo.world.WorkNote;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

public final class EngineMissionGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "nilo_iron_refuel", timeoutTicks = 12000)
    public void refuelsPartiallySmeltedIronInsteadOfMiningAgain(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        bag.setItem(1, new ItemStack(Items.COAL, 3));
        bag.setItem(2, new ItemStack(Items.STONE_PICKAXE));
        var furnacePos = new BlockPos(6, 1, 5);
        test.setBlock(furnacePos, Blocks.FURNACE);
        var furnace = (FurnaceBlockEntity) test.getLevel().getBlockEntity(test.absolutePos(furnacePos));
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 27));
        test.assertTrue(command(owner, "motor pegar iron_ingot 35") == 1, "Iniciar fundição");
        test.runAfterDelay(20, () -> drop(test, 10, 1, 11, new ItemStack(Items.COAL)));
        test.succeedWhen(() -> {
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 35,
                    "Concluir 35 lingotes contando o forno: " + bag.countItem(Items.IRON_INGOT)
                            + ", entrada=" + furnace.getItem(0) + ", combustível=" + furnace.getItem(1)
                            + ", status=" + nilo.engineStatus() + ", nota=" + menu.note());
            test.assertTrue(furnace.getItem(0).isEmpty(), "Consumir só os 27 ferros já carregados");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_furnace_ledge", timeoutTicks = 650)
    public void placesFurnaceOnLedgeAboveItsFeet(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 6, 1, 6);
        for (int x = 2; x <= 10; x++) {
            for (int z = 2; z <= 10; z++) {
                if (x != 6 || z != 6) test.setBlock(x, 1, z, Blocks.STONE);
            }
        }
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.FURNACE));
        bag.setItem(1, new ItemStack(Items.RAW_IRON));
        bag.setItem(2, new ItemStack(Items.COAL));
        test.assertTrue(command(owner, "motor pegar iron_ingot 1") == 1, "Iniciar fundição na depressão");
        test.succeedWhen(() -> {
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 1,
                    "Colocar no degrau e fundir o ferro: " + nilo.engineStatus());
            test.assertTrue(bag.countItem(Items.FURNACE) == 0, "Fornalha saiu da mochila");
            test.assertTrue(BlockPos.betweenClosedStream(2, 2, 2, 10, 2, 10)
                    .anyMatch(pos -> test.getBlockState(pos).is(Blocks.FURNACE)),
                    "Fornalha colocada sobre o degrau");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_iron_kit", timeoutTicks = 1400)
    public void craftsAllNineIronKitPieces(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 35));
        bag.setItem(1, new ItemStack(Items.STICK, 16));
        test.setBlock(6, 1, 5, Blocks.CRAFTING_TABLE);
        test.assertTrue(command(owner, "motor kit ferro") == 1, "Iniciar fabricação das nove peças");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.KIT_READY, "Confirmar kit completo: " + menu.note()
                    + ", status=" + nilo.engineStatus());
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 0, "Usar os 35 lingotes nas peças");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_excavation", timeoutTicks = 400)
    public void excavationClearsSelectedRegionOnly(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        var first = new BlockPos(7, 1, 5);
        var end = new BlockPos(7, 2, 5);
        var outside = new BlockPos(7, 1, 6);
        test.setBlock(first, Blocks.STONE);
        test.setBlock(end, Blocks.STONE);
        test.setBlock(outside, Blocks.STONE);
        var a = test.absolutePos(first);
        var b = test.absolutePos(end);
        test.assertTrue(command(owner, "motor escavar " + coordinates(b) + " " + coordinates(a)) == 1,
                "Escavar a região entre os cantos invertidos");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Escavação concluída: " + menu.note());
            test.assertBlockPresent(Blocks.AIR, first);
            test.assertBlockPresent(Blocks.AIR, end);
            test.assertBlockPresent(Blocks.STONE, outside);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_excavation_protection", timeoutTicks = 1400)
    public void protectedBlockStaysAndReportsPartial(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        var safe = new BlockPos(7, 1, 5);
        var chest = new BlockPos(7, 1, 6);
        test.setBlock(safe, Blocks.STONE);
        test.setBlock(chest, Blocks.CHEST);
        test.assertTrue(command(owner, "motor escavar " + coordinates(test.absolutePos(safe))
                + " " + coordinates(test.absolutePos(chest))) == 1, "Iniciar escavação com bloco protegido");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.PARTIAL_DIG, "Relatar que restou bloco: " + menu.note());
            test.assertBlockPresent(Blocks.AIR, safe);
            test.assertBlockPresent(Blocks.CHEST, chest);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_ore_detour", timeoutTicks = 600)
    public void collectsExposedOreAndFinishesWalk(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.IRON_PICKAXE));
        var ore = new BlockPos(6, 1, 5);
        test.setBlock(ore, Blocks.IRON_ORE);
        test.assertTrue(command(owner, "motor minerio ligar") == 1, "Ativar coleta oportunista");
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coordinates(target)) == 1, "Iniciar rota");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Retomar e concluir a rota: " + menu.note());
            test.assertTrue(menu.getContainer().countItem(Items.RAW_IRON) == 1, "Recolher o ferro exposto");
            test.assertBlockPresent(Blocks.AIR, ore);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_mission_hunger", timeoutTicks = 600)
    public void seeksFoodAndResumesTheMission(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = firstCall(test, owner);
        place(test, nilo, 5, 1, 5);
        var menu = open(owner, nilo);
        nilo.getHungerManager().setFoodLevel(10);
        nilo.getHungerManager().setSaturationLevel(0);
        drop(test, 5, 1, 10, new ItemStack(Items.BREAD, 2));
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        test.assertTrue(command(owner, "motor ir " + coordinates(target)) == 1, "Iniciar tarefa com fome");
        test.succeedWhen(() -> {
            test.assertTrue(nilo.getHungerManager().getFoodLevel() > 10,
                    "Buscar e comer antes de morrer de fome: " + nilo.engineStatus()
                            + ", pão=" + menu.getContainer().countItem(Items.BREAD) + ", nota=" + menu.note());
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Concluir após comer: " + menu.note());
        });
    }

    private static void floor(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 4; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
    }

    private static void place(GameTestHelper test, NiloEntity nilo, int x, int y, int z) {
        var pos = test.absolutePos(new BlockPos(x, y, z));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
    }

    private static void drop(GameTestHelper test, int x, int y, int z, ItemStack stack) {
        var pos = test.absolutePos(new BlockPos(x, y, z));
        var entity = new ItemEntity(test.getLevel(), pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, stack);
        entity.setDeltaMovement(0, 0, 0);
        test.getLevel().addFreshEntity(entity);
    }

    private static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
