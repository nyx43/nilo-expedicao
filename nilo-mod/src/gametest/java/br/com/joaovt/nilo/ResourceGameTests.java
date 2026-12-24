package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;
import static br.com.joaovt.nilo.WoodcutGameTests.*;

import java.util.List;
import br.com.joaovt.nilo.world.WorkNote;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class ResourceGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:cliff", batch = "nilo_ore_radius", timeoutTicks = 450)
    public void minesAtSixteenAndKeepsTheSearchCenteredOnDeparture(GameTestHelper test) {
        var owner = player(test);
        walkway(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        var edge = nilo.blockPosition().offset(16, 0, 0);
        var outside = edge.offset(1, 0, 2);
        var level = test.getLevel();
        level.setBlockAndUpdate(edge, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(outside, Blocks.IRON_ORE.defaultBlockState());
        command(owner, "entrega jogador");
        test.assertTrue(command(owner, "minerar ferro 2") == 1, "Pedir duas unidades de ferro");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.NO_ORE, "Esgotar a área de partida");
            test.assertTrue(level.isEmptyBlock(edge) && level.getBlockState(outside).is(Blocks.IRON_ORE),
                    "Minerar a 16 blocos e preservar o minério a 17");
            test.assertTrue(bag.countItem(Items.RAW_IRON) == 1 && bag.getItem(0).getDamageValue() == 1,
                    "Ferro bruto na mochila e um uso da picareta");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_kit_owner", timeoutTicks = 380)
    public void walksToDeliverOnlyTheRequestedTools(GameTestHelper test) {
        var owner = player(test);
        walkway(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        bag.setItem(1, new ItemStack(Items.OAK_LOG, 3));
        bag.setItem(2, new ItemStack(Items.IRON_SWORD));
        command(owner, "entrega jogador");
        test.assertTrue(command(owner, "kit ferro basico") == 1, "Iniciar o conjunto básico");
        owner.moveTo(test.absolutePos(new BlockPos(19, 1, 3)), 0, 0);
        test.runAfterDelay(10, () -> {
            test.assertTrue(nilo.distanceToSqr(owner) > 9 && owner.getInventory().countItem(Items.IRON_AXE) == 0,
                    "Nada entregue à distância");
        });
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED, "Concluir a entrega pessoal");
            test.assertTrue(nilo.distanceToSqr(owner) <= 9 && !nilo.hasWorkTicket(), "Chegar ao dono e liberar a área");
            for (var item : List.of(Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL)) {
                test.assertTrue(owner.getInventory().countItem(item) == 1 && bag.countItem(item) == 0,
                        "Entregar uma peça de cada tipo");
            }
            test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) == 1 && bag.countItem(Items.IRON_SWORD) == 1,
                    "Bancada e espada continuam na mochila");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_kit_space", timeoutTicks = 160)
    public void keepsTheKitTogetherWhenOnlyTwoSlotsAreFree(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var inventory = owner.getInventory();
        for (int i = 0; i < 34; i++) inventory.setItem(i, new ItemStack(Items.STONE, 64));
        basicKit(bag);
        command(owner, "entrega jogador");
        command(owner, "kit ferro basico");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.PLAYER_FULL, "Exigir três vagas comuns");
            for (var item : List.of(Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL)) {
                test.assertTrue(inventory.countItem(item) == 0 && bag.countItem(item) == 1, "Manter o conjunto intacto");
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_kit_depot", timeoutTicks = 200)
    public void putsAllNinePiecesIntoOneAuthorizedBarrel(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var secondary = new BlockPos(4, 1, 4);
        var primary = new BlockPos(5, 1, 3);
        for (var pos : List.of(secondary, primary)) {
            test.setBlock(pos, Blocks.BARREL);
            DeliveryGameTests.mark(owner, test.absolutePos(pos));
        }
        var small = (Container) test.getBlockEntity(primary);
        var large = (Container) test.getBlockEntity(secondary);
        for (int i = 0; i < small.getContainerSize() - 8; i++) small.setItem(i, new ItemStack(Items.STONE, 64));
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var pieces = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
                Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.IRON_SWORD, Items.IRON_HOE);
        for (int i = 0; i < pieces.size(); i++) bag.setItem(i, new ItemStack(pieces.get(i)));
        bag.getItem(pieces.indexOf(Items.IRON_AXE)).setDamageValue(7);
        bag.setItem(9, new ItemStack(Items.IRON_AXE));
        bag.setItem(10, new ItemStack(Items.OAK_LOG, 4));
        command(owner, "entrega base");
        command(owner, "kit ferro completo");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED, "Usar o segundo depósito");
            for (var piece : pieces) {
                test.assertTrue(small.countItem(piece) == 0 && large.countItem(piece) == 1, "Evitar dividir o conjunto");
            }
            test.assertTrue(bag.countItem(Items.IRON_AXE) == 1 && bag.countItem(Items.OAK_LOG) == 4
                    && bag.getItem(pieces.indexOf(Items.IRON_AXE)).getDamageValue() == 7,
                    "Preservar ferramenta duplicada e troncos");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_kit_missing", timeoutTicks = 180)
    public void stopsIfAnItemLeavesTheBagDuringDelivery(GameTestHelper test) {
        var owner = player(test);
        walkway(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        basicKit(bag);
        command(owner, "entrega jogador");
        command(owner, "kit ferro basico");
        owner.moveTo(test.absolutePos(new BlockPos(19, 1, 3)), 0, 0);
        test.runAfterDelay(10, () -> {
            test.assertTrue(nilo.collecting() && menu.activity().equals("storing"), "Em trânsito");
            bag.removeItem(0, 1);
        });
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.MISSING_LOAD, "Detectar retirada");
            for (var item : List.of(Items.IRON_PICKAXE, Items.IRON_SHOVEL)) {
                test.assertTrue(owner.getInventory().countItem(item) == 0 && bag.countItem(item) == 1,
                        "As outras peças continuam na mochila");
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_kit_mark", timeoutTicks = 150)
    public void refusesToLeaveArmorInAReplacementBarrel(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var pos = new BlockPos(4, 1, 4);
        test.setBlock(pos, Blocks.BARREL);
        DeliveryGameTests.mark(owner, test.absolutePos(pos));
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        var armor = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
        for (int i = 0; i < armor.size(); i++) bag.setItem(i, new ItemStack(armor.get(i)));
        command(owner, "entrega base");
        command(owner, "armadura ferro");
        test.setBlock(pos, Blocks.AIR);
        test.setBlock(pos, Blocks.BARREL);
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DEPOT_MISSING, "Conferir a marca no destino");
            test.assertTrue(((Container) test.getBlockEntity(pos)).isEmpty(), "O novo barril continua vazio");
            for (var item : armor) test.assertTrue(bag.countItem(item) == 1, "Conservar a armadura");
        });
    }

    private static void walkway(GameTestHelper test) {
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
    }

    private static void basicKit(Container bag) {
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        bag.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        bag.setItem(2, new ItemStack(Items.IRON_SHOVEL));
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_armor")
    public void ironArmorAndToolsReuseExistingPieces(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_HELMET));
        bag.setItem(1, new ItemStack(Items.IRON_AXE));
        bag.setItem(2, new ItemStack(Items.IRON_INGOT, 27));
        bag.setItem(3, new ItemStack(Items.ACACIA_LOG, 2));
        test.assertTrue(command(owner, "kit ferro completo") == 1, "Pedido completo");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.KIT_READY, "Concluir " + menu.note());
            for (var item : new net.minecraft.world.item.Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.IRON_AXE, Items.IRON_PICKAXE,
                    Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_SWORD, Items.CRAFTING_TABLE})
                test.assertTrue(bag.countItem(item) == 1, "Apenas uma unidade de " + item);
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 0, "Usar 19 para armadura e 8 para ferramentas");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_smelt", timeoutTicks = 2500)
    public void fuelAndRawIronAreAccountedAcrossCancellation(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.COAL));
        bag.setItem(1, new ItemStack(Items.RAW_IRON, 7));
        bag.setItem(2, new ItemStack(Items.COBBLESTONE, 8));
        bag.setItem(3, new ItemStack(Items.OAK_LOG, 2));
        command(owner, "kit ferro basico");
        test.runAfterDelay(70, () -> {
            test.assertTrue(menu.activity().equals("smelting") && bag.countItem(Items.FURNACE) == 1, "Criar a fornalha");
            test.assertTrue(command(owner, "cancelar") == 1 && !nilo.hasWorkTicket(), "Cancelar no meio da fundição");
            int heat = nilo.saveWithoutId(new CompoundTag()).getInt("NiloFuel");
            test.assertTrue(heat >= 1400 && heat < 1600 && bag.countItem(Items.COAL) == 0,
                    "Descontar o combustível aceso uma vez");
            test.assertTrue(bag.countItem(Items.RAW_IRON) == 7 && bag.countItem(Items.IRON_INGOT) == 0, "Sem lingotes grátis");
            command(owner, "kit ferro basico");
        });
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.KIT_READY && !nilo.collecting(), "Completar após retomar " + menu.note());
            test.assertTrue(bag.countItem(Items.IRON_AXE) == 1 && bag.countItem(Items.IRON_PICKAXE) == 1
                    && bag.countItem(Items.IRON_SHOVEL) == 1 && bag.countItem(Items.RAW_IRON) == 0
                    && bag.countItem(Items.IRON_SWORD) == 0, "Kit básico tem só três peças");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_mine_protected", timeoutTicks = 350)
    public void miningHonorsProtectionAndUsesCorrectPick(GameTestHelper test) {
        var owner = player(test);
        var id = owner.getUUID();
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        bag.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        test.setBlock(1, 1, 5, Blocks.DIAMOND_ORE);
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> !player.getUUID().equals(id));
        test.assertTrue(command(owner, "minerar diamante 1") == 1, "Aceitar mineração");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DENIED, "Negado");
            test.assertBlockPresent(Blocks.DIAMOND_ORE, 1, 1, 5);
            test.assertTrue(bag.countItem(Items.DIAMOND) == 0 && bag.getItem(1).getDamageValue() == 0, "Sem custo ou saque");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_plan_empty", timeoutTicks = 6200)
    public void emptyBagToBasicIronKitInWorld(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        oak(test, 1, 9);
        test.setBlock(5, 1, 4, Blocks.COAL_ORE);
        for (int i = 0; i < 11; i++) test.setBlock(7, 1, i + 1, Blocks.STONE);
        for (int i = 0; i < 7; i++) test.setBlock(5, 1, i + 5, Blocks.IRON_ORE);
        test.assertTrue(bag.isEmpty() && command(owner, "kit ferro basico") == 1, "Começar vazio");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.KIT_READY && !nilo.collecting(), "Resultado " + menu.note()
                    + " " + menu.activity() + " em " + nilo.blockPosition() + " " + bag);
            test.assertTrue(bag.countItem(Items.IRON_AXE) == 1 && bag.countItem(Items.IRON_PICKAXE) == 1
                    && bag.countItem(Items.IRON_SHOVEL) == 1 && bag.countItem(Items.FURNACE) == 1,
                    "Ferramentas, bancada e fornalha produzidas");
            test.assertTrue(bag.countItem(Items.WOODEN_PICKAXE) == 1 && bag.countItem(Items.STONE_PICKAXE) == 1,
                    "Fabricar ferramentas intermediárias");
            for (int i = 0; i < 7; ++i) test.assertBlockNotPresent(Blocks.IRON_ORE, 5, 1, 5 + i);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_plan_complete", timeoutTicks = 14800)
    public void emptyBagToArmorAndFiveToolsInWorld(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        oak(test, 1, 9);
        oak(test, 4, 10);
        for (int i = 0; i < 5; i++) test.setBlock(5, 1, i + 1, Blocks.COAL_ORE);
        for (int i = 0; i < 11; i++) test.setBlock(7, 1, i + 1, Blocks.STONE);
        for (int i = 0; i < 35; i++) test.setBlock(8 + i / 9, 1, 1 + i % 9, Blocks.IRON_ORE);
        test.assertTrue(bag.isEmpty() && command(owner, "kit ferro completo") == 1, "Começar sem itens");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.KIT_READY && !nilo.collecting(), "Resultado " + menu.note()
                    + " " + menu.activity() + " em " + nilo.blockPosition() + " " + bag);
            for (var item : new net.minecraft.world.item.Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.IRON_AXE, Items.IRON_PICKAXE,
                    Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_SWORD, Items.CRAFTING_TABLE, Items.FURNACE})
                test.assertTrue(bag.countItem(item) == 1, "Uma unidade de " + item);
            for (int i = 0; i < 35; i++) test.assertBlockNotPresent(Blocks.IRON_ORE, 8 + i / 9, 1, 1 + i % 9);
            test.assertTrue(bag.countItem(Items.IRON_INGOT) == 0 && bag.countItem(Items.RAW_IRON) == 0,
                    "Consumir 35 lingotes de ferro");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_owner_death_resume", timeoutTicks = 450)
    public void ownerDeathSuspendsMiningAndResumesAfterRealRespawn(GameTestHelper test) {
        var owner = player(test);
        var stranger = player(test);
        var ownerId = owner.getUUID();
        var ores = List.of(new BlockPos(1, 1, 3), new BlockPos(1, 1, 5));
        for (var pos : ores) test.setBlock(pos, Blocks.IRON_ORE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        owner.closeContainer();
        test.assertTrue(command(owner, "minerar ferro 2") == 1, "Pedir dois ferros");
        test.assertTrue(command(stranger, "cancelar") == 0 && nilo.collecting(), "Outro jogador não cancela");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(bag.countItem(Items.RAW_IRON) == 1,
                "Aguardar o primeiro ferro bruto"));
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem ativa no momento da morte");
            owner.kill();
            test.assertFalse(owner.isAlive(), "Dono deve morrer");
        });
        seq.thenIdle(10);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Missão preservada enquanto o dono está morto");
            test.assertTrue(menu.note() != WorkNote.PAUSED && menu.note() != WorkNote.CANCELLED,
                    "Morte do dono não pode descartar a ordem com " + menu.note());
            test.assertTrue(bag.countItem(Items.RAW_IRON) == 1, "Conservar o ferro já coletado");
            test.assertTrue(ironOres(test, ores) == 1, "Não quebrar outro minério sem dono vivo");
            test.assertTrue(command(stranger, "cancelar") == 0 && nilo.collecting(),
                    "Outro UUID continua sem controle");
            var respawned = test.getLevel().getServer().getPlayerList()
                    .respawn(owner, false, RemovalReason.KILLED);
            test.assertTrue(respawned != owner && respawned.getUUID().equals(ownerId),
                    "Respawn real cria novo objeto ServerPlayer com o mesmo UUID");
            test.assertTrue(respawned.isAlive() && respawned.level() == test.getLevel(),
                    "Dono vivo na mesma dimensão");
            respawned.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
        });
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting(), "Concluir a mesma ordem sem novo comando"));
        seq.thenExecute(() -> {
            test.assertTrue(menu.note() == WorkNote.MINED, "Resultado da ordem: " + menu.note());
            test.assertTrue(bag.countItem(Items.RAW_IRON) == 2, "Exatamente dois ferros brutos");
            test.assertTrue(ironOres(test, ores) == 0, "Os dois minérios foram minerados");
            test.assertFalse(nilo.hasWorkTicket(), "Liberar a área ao concluir");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_owner_death_cancel", timeoutTicks = 350)
    public void explicitCancelAfterRespawnPreventsResume(GameTestHelper test) {
        var owner = player(test);
        var ownerId = owner.getUUID();
        var ores = List.of(new BlockPos(1, 1, 3), new BlockPos(1, 1, 5));
        for (var pos : ores) test.setBlock(pos, Blocks.IRON_ORE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.STONE_PICKAXE));
        owner.closeContainer();
        test.assertTrue(command(owner, "minerar ferro 2") == 1, "Pedir dois ferros");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(nilo.collecting(), "Ordem ativa"));
        seq.thenExecute(() -> {
            owner.kill();
            test.assertFalse(owner.isAlive(), "Dono deve morrer");
        });
        seq.thenIdle(5);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Missão preservada enquanto o dono está morto");
            test.assertTrue(ironOres(test, ores) == 2 && bag.countItem(Items.RAW_IRON) == 0,
                    "Sem quebra física durante a suspensão");
            var respawned = test.getLevel().getServer().getPlayerList()
                    .respawn(owner, false, RemovalReason.KILLED);
            test.assertTrue(respawned != owner && respawned.getUUID().equals(ownerId)
                    && respawned.isAlive(), "Respawn real com o mesmo UUID");
            respawned.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
            test.assertTrue(command(respawned, "cancelar") == 1, "Dono pode cancelar após respawn");
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.CANCELLED,
                    "Cancelamento explícito encerra a ordem");
            test.assertFalse(nilo.hasWorkTicket(), "Liberar a área ao cancelar");
        });
        seq.thenIdle(30);
        seq.thenExecute(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.CANCELLED,
                    "Cancelamento impede retomada automática");
            test.assertTrue(ironOres(test, ores) == 2 && bag.countItem(Items.RAW_IRON) == 0,
                    "Nada é minerado após cancelar");
            test.succeed();
        });
    }

    private static int ironOres(GameTestHelper test, List<BlockPos> ores) {
        int remaining = 0;
        for (var pos : ores) {
            if (test.getLevel().getBlockState(test.absolutePos(pos)).is(Blocks.IRON_ORE)) remaining++;
        }
        return remaining;
    }
}
