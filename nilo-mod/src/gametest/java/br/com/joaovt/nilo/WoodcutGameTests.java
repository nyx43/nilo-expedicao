package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;

import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.ToolRecipe;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/** Cada cenário de coleta tem seu próprio lote para não enxergar as árvores dos outros testes. */
public final class WoodcutGameTests implements FabricGameTest {
    static void oak(GameTestHelper test, int x, int z) {
        tree(test, x, z, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
    }

    private static void tree(GameTestHelper test, int x, int z, Block trunk, Block foliage) {
        test.setBlock(x, 0, z, Blocks.DIRT);
        for (int y = 1; y <= 4; ++y) test.setBlock(x, y, z, trunk);
        var leaves = foliage.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx != 0 || dz != 0) test.setBlock(x + dx, 4, z + dz, leaves);
        }
        test.setBlock(x, 5, z, leaves);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_wood", timeoutTicks = 400)
    public void harvestsAndUsesRealAxe(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        oak(test, 6, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.assertTrue(nilo.collecting(), "Começar coleta");
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 8, "Receber os oito troncos");
            test.assertTrue(bag.getItem(0).getDamageValue() == 8, "Um ponto de desgaste por tronco");
            test.assertTrue(nilo.order() == Order.FOLLOW, "Voltar a seguir o dono");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_cancel", timeoutTicks = 150)
    public void pauseCancelsBeforeFelling(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.WOODEN_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(60, () -> {
            test.assertTrue(nilo.collecting(), "O corte precisa estar ativo");
            whistle(owner, true);
            test.assertFalse(nilo.collecting(), "Cancelar imediatamente");
        });
        test.runAfterDelay(110, () -> {
            test.assertTrue(nilo.order() == Order.STAY && bag.countItem(Items.OAK_LOG) == 0
                    && bag.getItem(0).getDamageValue() == 0, "Pausa sem gastar o machado");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(1, y, 5));
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_protect", timeoutTicks = 120)
    public void ignoresStructuresAndHive(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        oak(test, 6, 5);
        test.setBlock(0, 2, 5, Blocks.OAK_PLANKS);
        test.setBlock(6, 2, 4, Blocks.BEE_NEST);
        var menu = open(owner, nilo);
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Não selecionar área construída ou abelhas");
            test.assertTrue(menu.getContainer().isEmpty(), "Não gerar madeira indevida");
            test.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(1, 1, 5));
            test.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(6, 1, 5));
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_auto_kit", timeoutTicks = 700)
    public void makesKitFromEmptyBackpackInMixedForest(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        tree(test, 6, 5, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD));
        test.assertTrue(nilo.collecting() && menu.gatheringForKit() && bag.isEmpty(), "Buscar madeira para o kit");
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda buscando o kit");
            for (var tool : ToolRecipe.values()) {
                test.assertTrue(bag.countItem(Material.WOOD.item(tool)) == 1, "Falta " + tool);
            }
            test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) == 1 && bag.countItem(Items.STICK) == 3
                    && bag.countItem(Items.OAK_LOG) + bag.countItem(Items.BIRCH_LOG) == 2
                    && bag.countItem(Items.OAK_PLANKS) + bag.countItem(Items.BIRCH_PLANKS) == 3, "Saldo do kit misto");
            for (int i = 1; i <= 4; i++) {
                test.assertBlockNotPresent(Blocks.OAK_LOG, 1, i, 5);
                test.assertBlockNotPresent(Blocks.BIRCH_LOG, 6, i, 5);
            }
            test.assertTrue(nilo.order() == Order.FOLLOW && nilo.distanceTo(owner) < 3, "Voltar ao alcance da mochila");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_space", timeoutTicks = 210)
    public void fillsExistingStackWhenOtherSpeciesDoesNotFit(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        tree(test, 6, 5, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        bag.setItem(1, new ItemStack(Items.BIRCH_LOG, 60));
        for (int i = 2; i < NiloMenu.SIZE; i++) bag.setItem(i, new ItemStack(Items.STONE, 64));
        menu.clickMenuButton(owner, NiloMenu.COLLECT + 3);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(bag.countItem(Items.BIRCH_LOG) == 64 && bag.countItem(Items.OAK_LOG) == 0,
                    "Procurar uma espécie que caiba na mochila");
            test.assertBlockPresent(Blocks.OAK_LOG, 1, 1, 5);
            test.assertBlockNotPresent(Blocks.BIRCH_LOG, 6, 1, 5);
            test.assertTrue(bag.getItem(0).getDamageValue() == 4, "Desgastar só pelos itens obtidos");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_diagonal", timeoutTicks = 200)
    public void approachesDiagonalTrunkCloseEnoughToChop(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        tree(test, 6, 2, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(bag.countItem(Items.BIRCH_LOG) == 4, "Chegar ao alcance da árvore em diagonal");
            test.assertTrue(nilo.distanceTo(owner) < 3, "Trazer a madeira de volta");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_bag_changed", timeoutTicks = 220)
    public void fullBackpackDuringChopLeavesTreeIntact(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.WOODEN_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(60, () -> {
            test.assertTrue(nilo.collecting(), "Começar corte antes de lotar mochila");
            for (int i = 1; i < NiloMenu.SIZE; i++) bag.setItem(i, new ItemStack(Items.STONE, 64));
        });
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(bag.countItem(Items.STONE) == (NiloMenu.SIZE - 1) * 64 && bag.getItem(0).getDamageValue() == 0,
                    "Não cortar quando o resultado não couber");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            test.assertItemEntityNotPresent(Items.OAK_LOG);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_last_use", timeoutTicks = 300)
    public void finishesByHandAfterLastUseOfAxe(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var axe = new ItemStack(Items.DIAMOND_AXE);
        axe.setDamageValue(axe.getMaxDamage() - 1);
        bag.setItem(0, axe);
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(test.getTick() > 185 && bag.countItem(Items.OAK_LOG) == 4
                    && bag.countItem(Items.DIAMOND_AXE) == 0, "O último uso só acelera um bloco");
            test.assertItemEntityNotPresent(Items.DIAMOND_AXE);
            test.assertItemEntityNotPresent(Items.OAK_LOG);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_protection_event", timeoutTicks = 170)
    public void honorsProtectionOfTopLogBeforeBreakingAnyBlock(GameTestHelper test) {
        var owner = player(test);
        var id = owner.getUUID();
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var top = test.absolutePos(new BlockPos(1, 4, 5));
        var canceled = new AtomicInteger();
        var broken = new AtomicInteger();
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) ->
                !player.getUUID().equals(id) || !pos.equals(top));
        PlayerBlockBreakEvents.CANCELED.register((world, player, pos, state, be) -> {
            if (player.getUUID().equals(id) && pos.equals(top)) canceled.incrementAndGet();
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (player.getUUID().equals(id)) broken.incrementAndGet();
        });
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(canceled.get() == 1 && broken.get() == 0, "Respeitar a proteção do Fabric");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 0 && bag.getItem(0).getDamageValue() == 0,
                    "Sem ganho ou desgaste na área protegida");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_rules")
    public void respectsWorldRules(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var level = test.getLevel();
        for (var key : java.util.List.of(GameRules.RULE_MOBGRIEFING, GameRules.RULE_DOBLOCKDROPS)) {
            var rule = level.getGameRules().getRule(key);
            var initial = rule.get();
            try {
                rule.set(false, level.getServer());
                menu.clickMenuButton(owner, NiloMenu.COLLECT);
                test.assertTrue(!nilo.collecting() && menu.feedbackKey().equals("nilo.denied"), "Respeitar " + key);
            } finally {
                rule.set(initial, level.getServer());
            }
        }
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_owner_gone", timeoutTicks = 130)
    public void ownerLeavingAndReloadStopWork(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(60, () -> {
            test.assertTrue(nilo.collecting(), "Coleta precisa estar ativa");
            var restored = NiloMod.COMPANION.create(test.getLevel());
            restored.load(nilo.saveWithoutId(new CompoundTag()));
            test.assertTrue(!restored.collecting() && restored.order() == Order.STAY, "Reabrir o mundo em pausa");
            owner.moveTo(owner.position().add(0, 45, 0));
        });
        test.runAfterDelay(75, () -> {
            test.assertTrue(!nilo.collecting() && nilo.order() == Order.STAY && menu.getContainer().isEmpty(),
                    "Parar ao perder o dono");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_tree_changed", timeoutTicks = 220)
    public void rechecksTreeBeforeFelling(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.WOODEN_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(60, () -> test.setBlock(1, 2, 4, Blocks.BEE_NEST));
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertBlockPresent(Blocks.BEE_NEST, 1, 2, 4);
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 0 && bag.getItem(0).getDamageValue() == 0,
                    "Revalidar a copa e os blocos ao redor");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_disconnect", timeoutTicks = 350)
    public void disconnectCancelsEvenBeforeNextEntityTick(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD));
        test.runAfterDelay(80, () -> {
            test.assertTrue(nilo.collecting(), "O corte já deve ter começado");
            ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(owner.connection, owner.server);
            test.assertTrue(!nilo.collecting() && nilo.order() == Order.STAY, "Parar na saída do dono");
        });
        // Mesmo que o jogador esteja visível no tick seguinte, não retome a ordem anterior.
        test.runAfterDelay(320, () -> {
            test.assertTrue(!nilo.collecting() && menu.getContainer().isEmpty(), "Não retomar ao reconectar");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            recall(owner);
            test.assertTrue(nilo.order() == Order.FOLLOW && !nilo.collecting(), "O apito apenas chama de volta");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_goal_16", timeoutTicks = 800)
    public void collectsRequestedSixteenLogsFromFourOaks(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 1);
        oak(test, 1, 6);
        oak(test, 6, 1);
        oak(test, 6, 6);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT + 1);
        test.assertTrue(menu.goal() == 16, "Sincronizar a meta de dezesseis troncos");
        test.assertTrue(nilo.collecting(), "Começar a coleta pedida");
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Ainda coletando");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 16, "Receber os dezesseis troncos pedidos");
            test.assertTrue(bag.getItem(0).getDamageValue() == 16, "Um ponto de desgaste por tronco");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_goal_cancel_64", timeoutTicks = 150)
    public void cancelsRequestedSixtyFourLogsAtStartOfChop(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT + 3);
        test.assertTrue(menu.goal() == 64, "Sincronizar a meta de sessenta e quatro troncos");
        test.runAfterDelay(60, () -> {
            test.assertTrue(nilo.collecting(), "O corte precisa estar ativo");
            var reopened = open(owner, nilo);
            test.assertTrue(reopened.goal() == 64, "Manter a meta ao reabrir a mochila");
            reopened.clickMenuButton(owner, NiloMenu.CANCEL);
            test.assertFalse(nilo.collecting(), "Cancelar imediatamente");
            test.assertTrue(nilo.order() == Order.STAY, "Ficar parado após cancelar");
        });
        test.runAfterDelay(110, () -> {
            test.assertTrue(nilo.order() == Order.STAY, "Continuar parado após cancelar");
            test.assertTrue(bag.countItem(Items.IRON_AXE) == 1 && bag.countItem(Items.OAK_LOG) == 0
                    && bag.getItem(0).getDamageValue() == 0, "Preservar a mochila e o machado");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_goal_64_hand", timeoutTicks = 6600)
    public void collectsAnEntireStackByHand(GameTestHelper test) {
        var owner = player(test);
        // As 16 árvores ficam dentro da barreira da estrutura. Só o corte leva 3.840 ticks.
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.STONE);
        owner.moveTo(test.absolutePos(new BlockPos(6, 1, 5)), 0, 0);
        var nilo = firstCall(test, owner);
        int[] rows = {1, 4, 8, 11};
        for (int x : rows) for (int z : rows) oak(test, x, z);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        menu.clickMenuButton(owner, NiloMenu.COLLECT + 3);
        test.assertTrue(menu.goal() == 64 && nilo.collecting(), "Meta de uma pilha completa");
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Coleta ainda em curso");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 64, "Esperava 64 troncos. Total na mochila " + bag.countItem(Items.OAK_LOG));
            test.assertTrue(nilo.order() == Order.FOLLOW, "Voltar após a pilha");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_goal_partial", timeoutTicks = 450)
    public void partialAndDuplicateRequestDoNotLoseWood(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var menu = open(owner, nilo);
        test.assertFalse(menu.clickMenuButton(owner, NiloMenu.CANCEL), "Cancelamento atrasado não inicia coleta");
        test.assertFalse(menu.clickMenuButton(owner, 9), "Não aceitar uma quantidade fora da lista");
        test.assertFalse(menu.clickMenuButton(owner, NiloMenu.RESUME), "Retomada sem pedido é inválida");
        test.assertFalse(menu.clickMenuButton(owner, -1), "Rejeitar identificador negativo");
        var bag = menu.getContainer();
        bag.setItem(2, new ItemStack(Items.OAK_LOG, 31));
        menu.clickMenuButton(owner, NiloMenu.COLLECT + 2);
        test.assertTrue(menu.goal() == 1 && menu.gathered() == 0 && menu.delivered() == 31
                && menu.requested() == 32, "Descontar o estoque anterior uma única vez");
        var reopened = open(owner, nilo);
        reopened.clickMenuButton(owner, NiloMenu.COLLECT);
        test.assertTrue(reopened.goal() == 1 && reopened.feedbackKey().equals("nilo.busy"),
                "Uma repetição atrasada não pode parar o trabalho atual");
        owner.closeContainer();
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Voltar quando faltar árvore");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 35 && nilo.order() == Order.FOLLOW,
                    "Somar só uma árvore ao estoque e voltar");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_goal_overshoot", timeoutTicks = 400)
    public void finishesLastTreePastGoal(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        for (int x : new int[] {1, 6}) {
            oak(test, x, 5);
            test.setBlock(x, 5, 5, Blocks.OAK_LOG);
            test.setBlock(x, 6, 5, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        }
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Terminar as duas árvores");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 10 && bag.getItem(0).getDamageValue() == 10,
                    "Pedido de oito deve trazer dez com duas árvores de cinco");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_command_packs")
    public void woodCommandPacksAndCancel(GameTestHelper test) throws CommandSyntaxException {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var dispatcher = owner.server.getCommands().getDispatcher();
        var source = owner.createCommandSourceStack();
        test.assertTrue(dispatcher.execute("nilo madeira 10 packs", source) == 1, "Aceitar pedido de 10 packs");
        test.assertTrue(nilo.collecting(), "Começar coleta pelo comando");
        test.assertTrue(open(owner, nilo).goal() == 64, "Meta da viagem inicial deve ser 64");
        test.assertTrue(dispatcher.execute("nilo madeira 11 packs", source) == 0, "Recusar pedido de 11 packs");
        test.assertTrue(nilo.collecting() && open(owner, nilo).goal() == 64, "Não alterar a tarefa atual");
        test.assertTrue(dispatcher.execute("nilo cancelar", source) == 1, "Cancelar tarefa pelo comando");
        test.assertTrue(!nilo.collecting() && nilo.order() == Order.STAY, "Interromper e ficar parado");
        test.assertTrue(dispatcher.execute("nilo continuar", source) == 0, "Não continuar após cancelar");
        test.assertTrue(!nilo.collecting() && nilo.order() == Order.STAY, "Permanecer parado");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_pause_event", timeoutTicks = 180)
    public void interruptionInAfterEventCountsOnlyDeliveredLogs(GameTestHelper test) {
        var owner = player(test);
        var id = owner.getUUID();
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        var bag = open(owner, nilo).getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        owner.closeContainer();
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (player.getUUID().equals(id) && player instanceof ServerPlayer serverPlayer) {
                whistle(serverPlayer, true);
            }
        });
        test.assertTrue(command(owner, "madeira 65") == 1, "Pedido com várias viagens");
        test.runAfterDelay(145, () -> {
            test.assertFalse(nilo.collecting(), "Interromper no evento do primeiro tronco");
            test.assertTrue(nilo.order() == Order.STAY, "Respeitar o apito");
            test.assertBlockPresent(Blocks.OAK_LOG, 1, 3, 5);
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 1 && bag.getItem(0).getDamageValue() == 1,
                    "Apenas um tronco e um uso do machado");
            var saved = nilo.saveWithoutId(new CompoundTag());
            test.assertTrue(saved.getInt("NiloWoodGathered") == 1, "Descontar o tronco recebido antes da pausa");
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar o saldo");
            test.assertFalse(nilo.saveWithoutId(new CompoundTag()).contains("NiloWoodRequested"), "Sem saldo");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 1, "Cancelar não retira itens");
            test.succeed();
        });
    }

    public static int command(ServerPlayer owner, String command) {
        try {
            return owner.server.getCommands().getDispatcher().execute("nilo " + command, owner.createCommandSourceStack());
        } catch (CommandSyntaxException ex) {
            throw new AssertionError("Falha em /nilo " + command, ex);
        }
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_ten_stacks", timeoutTicks = 17000)
    public void tenTripsDeliverExactlyTenStacks(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.STONE);
        owner.moveTo(test.absolutePos(new BlockPos(6, 1, 5)), 0, 0);
        var nilo = firstCall(test, owner);
        var bag = open(owner, nilo).getContainer();
        bag.setItem(0, new ItemStack(Items.DIAMOND_AXE));
        owner.closeContainer();
        var seq = test.startSequence();
        for (int n = 1; n <= 10; n++) {
            final int trip = n;
            seq.thenExecute(() -> {
                // Repor o cenário de teste simula o jogador chegando a outro bosque.
                recall(owner);
                test.assertTrue(owner.getInventory().countItem(Items.OAK_LOG) == (trip - 1) * 64,
                        "Usar o apito preserva o estoque antes da viagem " + trip);
                int[] rows = {1, 4, 8, 11};
                for (int x : rows) for (int z : rows) oak(test, x, z);
                test.assertTrue(command(owner, trip == 1 ? "madeira 10 packs" : "continuar") == 1,
                        "Começar viagem " + trip);
                test.assertTrue(nilo.collecting(), "Deve estar coletando");
            }).thenWaitUntil(() -> test.assertFalse(nilo.collecting(), "Viagem " + trip + " em andamento"))
              .thenExecute(() -> {
                test.assertTrue(bag.countItem(Items.OAK_LOG) == 64,
                        "Viagem " + trip + " entregou " + bag.countItem(Items.OAK_LOG));
                test.assertTrue(bag.getItem(0).getDamageValue() == trip * 64, "Desgaste acumulado");
                var state = nilo.saveWithoutId(new CompoundTag());
                if (trip < 10) {
                    test.assertTrue(state.getInt("NiloWoodGathered") == trip * 64, "Progresso após cada viagem");
                    test.assertTrue(command(owner, "madeira 8") == 1, "Enfileirar sem substituir o saldo");
                    test.assertTrue(nilo.saveWithoutId(new CompoundTag()).getInt("NiloWoodGathered") == trip * 64,
                            "A fila não altera o progresso do pedido");
                    test.assertTrue(command(owner, "fila 1 remover") == 1, "Remover só o novo pedido");
                } else {
                    test.assertFalse(state.contains("NiloWoodRequested"), "Encerrar o pedido na última viagem");
                }
                recall(owner);
                var menu = open(owner, nilo);
                var moved = menu.quickMoveStack(owner, 1);
                test.assertTrue(moved.is(Items.OAK_LOG) && moved.getCount() == 64,
                        "Transfere a pilha completa na viagem " + trip + " item " + moved);
                owner.closeContainer();
                int delivered = owner.getInventory().countItem(Items.OAK_LOG);
                test.assertTrue(delivered == trip * 64,
                        "Viagem " + trip + " esperava " + (trip * 64) + " na mochila do jogador, recebeu " + delivered);
            }).thenIdle(3);
        }
        seq.thenExecute(() -> test.assertTrue(command(owner, "continuar") == 0,
                "Não repetir um pedido concluído")).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_resume_partial", timeoutTicks = 530)
    public void partialOrderRestoresBalanceButNeverStartsItself(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        test.assertTrue(command(owner, "madeira 65") == 1, "Pedido com mais de uma viagem");
        test.runAfterDelay(330, () -> {
            test.assertFalse(nilo.collecting(), "Terminar a viagem parcial");
            var saved = nilo.saveWithoutId(new CompoundTag());
            test.assertTrue(saved.getInt("NiloWoodGathered") == 4, "Guardou quatro troncos");
            nilo.remove(RemovalReason.UNLOADED_TO_CHUNK);
            var loaded = NiloMod.COMPANION.create(test.getLevel());
            loaded.load(saved);
            test.assertTrue(test.getLevel().addFreshEntity(loaded), "Carregar o mesmo Nilo");
            oak(test, 1, 5);
            test.runAfterDelay(25, () -> {
                test.assertFalse(loaded.collecting(), "Não retomar por conta própria");
                var pending = open(owner, loaded);
                test.assertTrue(pending.pausedRequest() && pending.delivered() == 4 && pending.requested() == 65,
                        "A mochila mostra o saldo de antes da recarga");
                test.assertTrue(pending.clickMenuButton(owner, NiloMenu.RESUME), "Continuar pela mochila");
                var menu = open(owner, loaded);
                test.assertTrue(menu.goal() == 61, "Descontar o que foi coletado antes de salvar");
                test.assertTrue(menu.getContainer().countItem(Items.OAK_LOG) == 4, "Preservar itens");
                menu.clickMenuButton(owner, NiloMenu.CANCEL);
                test.assertTrue(command(owner, "continuar") == 0, "Cancelar também o saldo pelo menu");
                test.assertFalse(loaded.saveWithoutId(new CompoundTag()).contains("NiloWoodRequested"),
                        "Limpar o saldo salvo");
                test.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_order_permissions", timeoutTicks = 180)
    public void ownerAndDistanceGuardLargeOrders(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var stranger = player(test);
        test.assertTrue(command(stranger, "madeira 64") == 0, "Estranho não pode pedir");
        var bag = open(owner, nilo).getContainer();
        for (int i = 0; i < NiloMenu.SIZE; i++) bag.setItem(i, new ItemStack(Items.STONE, 64));
        owner.closeContainer();
        oak(test, 1, 5);
        test.assertTrue(command(owner, "madeira 2 packs") == 1, "Iniciar busca");
        test.assertTrue(command(stranger, "cancelar") == 0 && nilo.collecting(), "Só o dono pode cancelar");
        test.runAfterDelay(70, () -> {
            test.assertFalse(nilo.collecting(), "Voltar com a mochila cheia");
            test.assertBlockPresent(Blocks.OAK_LOG, 1, 1, 5);
            test.assertTrue(bag.countItem(Items.STONE) == NiloMenu.SIZE * 64, "Não apagar materiais");
            owner.moveTo(test.absolutePos(new BlockPos(7, 7, 0)), 0, 0);
            test.assertTrue(command(owner, "continuar") == 1, "O dono pode retomar pelo painel remoto");
            test.assertTrue(command(owner, "cancelar") == 1, "O dono pode cancelar de longe");
            test.succeed();
        });
    }

    private static void acacia(GameTestHelper test) {
        test.setBlock(1, 0, 5, Blocks.DIRT);
        for (int y = 1; y <= 3; y++) test.setBlock(1, y, 5, Blocks.ACACIA_LOG);
        test.setBlock(2, 4, 5, Blocks.ACACIA_LOG);
        test.setBlock(3, 5, 5, Blocks.ACACIA_LOG);
        var leaf = Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (int x = 2; x <= 4; x++) for (int z = 4; z <= 6; z++)
            if (x != 3 || z != 5) test.setBlock(x, 5, z, leaf);
        test.setBlock(3, 6, 5, leaf);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_savana", timeoutTicks = 210)
    public void cutsBentAcaciaInSavanna(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        acacia(test);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(170, () -> {
            test.assertFalse(nilo.collecting(), "Terminar a viagem");
            test.assertTrue(bag.countItem(Items.ACACIA_LOG) == 5 && bag.getItem(0).getDamageValue() == 5,
                    "Coletar os cinco troncos da acácia inclinada");
            test.assertBlockPresent(Blocks.AIR, 1, 1, 5);
            test.assertBlockPresent(Blocks.AIR, 3, 5, 5);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_savana_protected", timeoutTicks = 200)
    public void protectsOffsetAcaciaCrown(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        acacia(test);
        var id = owner.getUUID();
        var top = test.absolutePos(new BlockPos(3, 5, 5));
        var denied = new AtomicInteger();
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!player.getUUID().equals(id) || !pos.equals(top)) return true;
            denied.incrementAndGet();
            return false;
        });
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(165, () -> {
            test.assertTrue(denied.get() == 1 && bag.countItem(Items.ACACIA_LOG) == 0,
                    "Consultar a proteção no galho deslocado antes do primeiro corte");
            test.assertBlockPresent(Blocks.ACACIA_LOG, 1, 1, 5);
            test.assertBlockPresent(Blocks.ACACIA_LOG, 3, 5, 5);
            test.succeed();
        });
    }

    // Mesmo padrão observado na savana natural. O galho lateral termina em y=2.
    private static void forkedAcacia(GameTestHelper test) {
        acacia(test);
        test.setBlock(1, 2, 4, Blocks.ACACIA_LOG);
        test.setBlock(1, 3, 4, Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_low_fork", timeoutTicks = 200)
    public void includesLowAcaciaFork(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        forkedAcacia(test);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(170, () -> {
            test.assertTrue(bag.countItem(Items.ACACIA_LOG) == 6, "Incluir a bifurcação baixa");
            test.assertBlockPresent(Blocks.AIR, 1, 2, 4);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_low_fork_hive", timeoutTicks = 150)
    public void skipsHiveUnderLowFork(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        forkedAcacia(test);
        test.setBlock(1, 1, 4, Blocks.BEE_NEST);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.DIAMOND_AXE));
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(120, () -> {
            test.assertFalse(nilo.collecting(), "Ignorar árvore com ninho");
            test.assertBlockPresent(Blocks.ACACIA_LOG, 1, 1, 5);
            test.assertBlockPresent(Blocks.BEE_NEST, 1, 1, 4);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_kit_supplied", timeoutTicks = 380)
    public void suppliedKitDoesNotCutAnotherTree(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD));
        test.runAfterDelay(80, () -> {
            test.assertTrue(nilo.collecting(), "Aguardando o corte da árvore");
            bag.setItem(0, new ItemStack(Items.BIRCH_LOG, 6));
        });
        test.runAfterDelay(340, () -> {
            test.assertFalse(nilo.collecting(), "Concluir com a madeira que já chegou");
            for (var tool : ToolRecipe.values()) {
                test.assertTrue(bag.countItem(Material.WOOD.item(tool)) == 1, "Fabricar " + tool);
            }
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 0, "Não cortar madeira desnecessária");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_revalidate_distance", timeoutTicks = 190)
    public void ownerLeavesDuringPermissionCheck(GameTestHelper test) {
        var owner = player(test);
        var id = owner.getUUID();
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        var checks = new AtomicInteger();
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (player.getUUID().equals(id) && checks.incrementAndGet() == 1) {
                player.moveTo(player.position().add(0, 45, 0));
            }
            return true;
        });
        menu.clickMenuButton(owner, NiloMenu.COLLECT);
        test.runAfterDelay(150, () -> {
            test.assertTrue(checks.get() > 0, "Consultar os eventos de proteção");
            test.assertTrue(!nilo.collecting() && nilo.order() == Order.STAY, "Interromper ao perder o dono");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 0 && bag.getItem(0).getDamageValue() == 0,
                    "Não cortar após o dono sair do alcance no mesmo tick");
            for (int y = 1; y <= 4; y++) test.assertBlockPresent(Blocks.OAK_LOG, 1, y, 5);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_remote", timeoutTicks = 300)
    public void keyboardGoalsQueueAndRemoteCancel(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var bag = open(owner, nilo).getContainer();
        bag.setItem(0, new ItemStack(Items.ACACIA_LOG, 12));
        var named = new ItemStack(Items.OAK_LOG, 28);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Casa"));
        bag.setItem(1, named);
        owner.closeContainer();
        oak(test, 1, 5);
        test.assertTrue(command(owner, "madeira 12") == 1 && !nilo.collecting(), "Reutilizar estoque sem cortar");
        test.assertTrue(command(owner, "madeira 30") == 1, "Pedir 30 troncos");
        test.assertTrue(command(owner, "madeira 2p+9") == 1, "Adicionar 137 à fila");
        test.assertTrue(command(owner, "madeira 10p+1") == 0, "Rejeitar 641");
        test.assertTrue(command(owner, "madeira 2 packs") == 1 && command(owner, "fila 1 descer") == 1
                && command(owner, "fila 1 editar 1p+23") == 1 && command(owner, "fila 2 pausar") == 1,
                "Mover, editar e pausar a fila");
        test.runAfterDelay(47, () -> {
            owner.moveTo(nilo.getX() + 13, nilo.getY(), nilo.getZ());
            whistle(owner, false);
            var remote = (NiloMenu) owner.containerMenu;
            test.assertTrue(remote.remote() && remote.collecting() && remote.goal() == 18 && remote.delivered() == 12
                    && remote.requested() == 30, "Apito não interrompe. Faltam 18 após descontar apenas troncos comuns");
            test.assertTrue(remote.queued(0) == 87 && remote.queued(1) == -137 && remote.queueSize() == 2, "Fila intacta");
            test.assertTrue(remote.clickMenuButton(owner, NiloMenu.PAUSE) && !nilo.collecting(), "Parar sem perder saldo");
            test.assertTrue(remote.clickMenuButton(owner, NiloMenu.RESUME) && nilo.collecting(), "Voltar ao pedido");
            test.assertTrue(command(owner, "painel") == 1, "Abrir pelo comando");
            var reopened = (NiloMenu) owner.containerMenu;
            test.assertTrue(reopened.clickMenuButton(owner, NiloMenu.CANCEL) && !nilo.collecting(), "Cancelar remoto");
            var saved = nilo.saveWithoutId(new CompoundTag());
            test.assertFalse(saved.contains("NiloWoodRequested") || saved.getBoolean("NiloResumeWood"), "Não religar");
            var loaded = NiloMod.COMPANION.create(test.getLevel());
            loaded.load(saved);
            var restored = open(owner, loaded);
            test.assertTrue(restored.queued(0) == 87 && restored.queued(1) == -137 && !restored.collecting(),
                    "Reabrir com pausas individuais e sem retomar o cancelado");
        });
        test.runAfterDelay(195, () -> {
            test.assertBlockPresent(Blocks.OAK_LOG, 1, 1, 5);
            test.assertTrue(!nilo.collecting() && bag.countItem(Items.ACACIA_LOG) == 12
                    && bag.countItem(Items.OAK_LOG) == 28, "Conservar itens e árvore após cancelar");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_queue", timeoutTicks = 480)
    public void nextOrdersSkipPausedEntriesAndRecheckStock(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        oak(test, 1, 5);
        oak(test, 6, 5);
        test.assertTrue(command(owner, "madeira 4") == 1 && command(owner, "madeira 30") == 1
                && command(owner, "fila 1 pausar") == 1 && command(owner, "madeira 8") == 1, "Agendar");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.queueSize() == 1 && menu.queued(0) == -30, "Só o pausado");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 8 && menu.lastGoal() == 8
                    && menu.lastCount() == 8, "4 iniciais mais quatro do pedido seguinte");
        });
    }
}
