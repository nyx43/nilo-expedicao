package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.tasks.container.LootContainerTask;
import com.player2.playerengine.tasks.container.PickupFromContainerTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.tasks.speedrun.beatgame.BeatMinecraftTask;
import com.player2.playerengine.util.ItemTarget;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class EngineChestRegressionGameTests implements FabricGameTest {
    private static final BlockPos CHEST = new BlockPos(7, 1, 5);

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void directLootLeavesUnregisteredChestUntouched(GameTestHelper test) {
        var scene = setup(test, false);
        var loot = new LootContainerTask(scene.chest().getBlockPos(), List.of(Items.APPLE));
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE, controller -> loot),
                "Inicia a tarefa de saque no motor");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Saque recusado termina"));
        seq.thenExecute(() -> assertApples(test, scene, 5, 0));
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void authorizedLootPreservesCountAndComponentsOnRepeat(GameTestHelper test) {
        var scene = setup(test, true);
        ItemStack namedTool = new ItemStack(Items.IRON_PICKAXE);
        namedTool.set(DataComponents.CUSTOM_NAME, Component.literal("Picareta da expedição"));
        namedTool.setDamageValue(17);
        scene.chest().setItem(1, namedTool.copy());
        var seq = test.startSequence();
        seq.thenExecute(() -> startToolLoot(test, scene));
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Primeiro saque terminou"));
        seq.thenExecute(() -> {
            assertApples(test, scene, 0, 5);
            test.assertTrue(scene.chest().getItem(1).isEmpty(), "Picareta saiu do baú");
            startToolLoot(test, scene);
        });
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Segundo saque terminou"));
        seq.thenExecute(() -> {
            assertApples(test, scene, 0, 5);
            var bag = scene.nilo().backpack();
            test.assertTrue(bag.countItem(Items.IRON_PICKAXE) == 1, "Existe uma única picareta na mochila");
            test.assertTrue(bag.hasAnyMatching(stack -> ItemStack.matches(stack, namedTool)),
                    "Picareta mantém nome e desgaste");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void lootWithRoomForOneLeavesFourInChest(GameTestHelper test) {
        var scene = setup(test, true);
        var bag = scene.nilo().backpack();
        bag.setItem(0, new ItemStack(Items.APPLE, 63));
        for (int slot = 1; slot < bag.getContainerSize(); slot++) {
            bag.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        var seq = test.startSequence();
        seq.thenExecute(() -> startToolLoot(test, scene));
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Saque parcial terminou"));
        seq.thenExecute(() -> {
            assertApples(test, scene, 4, 64);
            startToolLoot(test, scene);
        });
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Saque com mochila cheia terminou"));
        seq.thenExecute(() -> {
            assertApples(test, scene, 4, 64);
            test.assertTrue(bag.countItem(Items.COBBLESTONE) == (bag.getContainerSize() - 1) * 64,
                    "Todos os blocos da mochila continuam presentes");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void lootRechecksAccessBeforeWriting(GameTestHelper test) {
        var scene = setup(test, true);
        BlockPos pos = scene.chest().getBlockPos();
        var loot = new LootContainerTask(pos, List.of(Items.APPLE), stack -> {
            scene.nilo().home.toggle(scene.owner(), pos);
            test.assertTrue(scene.nilo().home.verified(scene.owner(), pos) == null, "Depósito descadastrado");
            return true;
        });
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE, controller -> loot),
                "Inicia o saque com autorização");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Saque interrompido após revogação"));
        seq.thenExecute(() -> {
            test.assertTrue(scene.nilo().home.verified(scene.owner(), pos) == null,
                    "Autorização foi revogada durante a seleção");
            assertApples(test, scene, 5, 0);
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void lootRejectsReplacedSourceSlot(GameTestHelper test) {
        var scene = setup(test, true);
        var loot = new LootContainerTask(scene.chest().getBlockPos(), List.of(Items.APPLE), stack -> {
            scene.chest().setItem(0, new ItemStack(Items.DIAMOND, 2));
            return true;
        });
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE, controller -> loot),
                "Iniciar saque");
        test.succeedWhen(() -> {
            test.assertTrue(!scene.nilo().collecting(), "Aguardar o fim do saque");
            test.assertTrue(ItemStack.matches(scene.chest().getItem(0), new ItemStack(Items.DIAMOND, 2)),
                    "Preservar a substituição no baú");
            test.assertTrue(scene.nilo().backpack().countItem(Items.APPLE) == 0, "Não copiar maçãs antigas");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void resourcePickupRespectsRegisteredDepot(GameTestHelper test) {
        var scene = setup(test, false);
        BlockPos pos = scene.chest().getBlockPos();
        var seq = test.startSequence();
        seq.thenExecute(() -> startPickup(test, scene));
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Retirada sem acesso termina"));
        seq.thenExecute(() -> {
            assertApples(test, scene, 5, 0);
            scene.nilo().home.toggle(scene.owner(), pos);
            test.assertTrue(scene.nilo().home.verified(scene.owner(), pos) == scene.chest(), "Depósito autorizado");
            startPickup(test, scene);
        });
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Retirada autorizada termina"));
        seq.thenExecute(() -> assertApples(test, scene, 0, 5));
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 160)
    public void beatCommandSurvivesAnUnregisteredChestNearby(GameTestHelper test) {
        var scene = setup(test, false);
        scene.chest().setItem(1, new ItemStack(Items.IRON_INGOT, 4));
        test.assertTrue(command(scene.owner(), "motor zerar") == 1, "Comando aceito");
        var seq = test.startSequence();
        seq.thenIdle(90);
        seq.thenExecute(() -> {
            test.assertTrue(scene.nilo().collecting(), "A missão continua em execução");
            assertApples(test, scene, 5, 0);
            test.assertTrue(scene.chest().countItem(Items.IRON_INGOT) == 4
                    && scene.nilo().backpack().countItem(Items.IRON_INGOT) == 0,
                    "O ferro continua no baú");
            test.assertTrue(command(scene.owner(), "cancelar") == 1, "Cancela a missão pelo comando");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chest_regression", timeoutTicks = 120)
    public void unstartedNavigationHasNoCompletionToQuery(GameTestHelper test) {
        var scene = setup(test, false);
        BlockPos pos = scene.chest().getBlockPos();
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE, controller -> {
            var proposal = new GetToBlockTask(pos);
            test.assertTrue(!BeatMinecraftTask.isTaskRunning(controller, proposal),
                    "Nenhuma consulta de conclusão antes do primeiro tick");
            return new LootContainerTask(pos, List.of(Items.APPLE));
        }), "Inicia o controlador da missão");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!scene.nilo().collecting(), "Tarefa de controle terminou"));
        seq.thenSucceed();
    }

    private static void startToolLoot(GameTestHelper test, Scene scene) {
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE,
                controller -> new LootContainerTask(scene.chest().getBlockPos(), List.of(Items.APPLE, Items.IRON_PICKAXE))),
                "Inicia saque no depósito");
    }

    private static void startPickup(GameTestHelper test, Scene scene) {
        test.assertTrue(scene.nilo().runEngine(scene.owner(), WorkNote.COMPLETE,
                controller -> new PickupFromContainerTask(scene.chest().getBlockPos(), new ItemTarget(Items.APPLE, 5))),
                "Inicia retirada de cinco maçãs");
    }

    private static void assertApples(GameTestHelper test, Scene scene, int chest, int backpack) {
        test.assertTrue(scene.chest().countItem(Items.APPLE) == chest, "Contagem de maçãs no baú");
        test.assertTrue(scene.nilo().backpack().countItem(Items.APPLE) == backpack, "Contagem de maçãs na mochila");
    }

    @SuppressWarnings("removal")
    private static Scene setup(GameTestHelper test, boolean authorize) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y < 5; y++) {
                    test.setBlock(x, y, z, Blocks.AIR);
                }
            }
        }
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);

        test.setBlock(CHEST, Blocks.CHEST);
        BlockPos chestPos = test.absolutePos(CHEST);
        var chest = (ChestBlockEntity)test.getLevel().getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.APPLE, 5));
        if (authorize) {
            nilo.home.toggle(owner, chestPos);
        }
        test.assertTrue((nilo.home.verified(owner, chestPos) == chest) == authorize, "Estado inicial da autorização");
        return new Scene(owner, nilo, chest);
    }

    private record Scene(ServerPlayer owner, NiloEntity nilo, ChestBlockEntity chest) {
    }
}
