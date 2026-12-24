package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;
import static br.com.joaovt.nilo.WoodcutGameTests.*;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.fabric.DepotMarker;
import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloBonds;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.WorkNote;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class DeliveryGameTests implements FabricGameTest {
    private static final BlockPos FIRST = new BlockPos(4, 1, 4);
    private static final BlockPos SECOND = new BlockPos(5, 1, 3);

    static void mark(ServerPlayer owner, BlockPos absolute) {
        var hand = InteractionHand.MAIN_HAND;
        owner.setItemInHand(hand, new ItemStack(NiloMod.WHISTLE));
        owner.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        NiloMod.WHISTLE.useOn(new UseOnContext(owner, hand, hit));
        owner.setShiftKeyDown(false);
        owner.setItemInHand(hand, ItemStack.EMPTY);
    }

    private static Container storage(GameTestHelper test, BlockPos pos, ServerPlayer owner, int free) {
        test.setBlock(pos, Blocks.BARREL);
        mark(owner, test.absolutePos(pos));
        var bag = (Container) test.getBlockEntity(pos);
        for (int i = 0; i < bag.getContainerSize() - 1; ++i) bag.setItem(i, new ItemStack(Items.STONE, 64));
        bag.setItem(bag.getContainerSize() - 1, new ItemStack(Items.OAK_LOG, 64 - free));
        return bag;
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_deposit")
    public void storeInOrderAndNeverOpenAnotherPlayersChest(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var backup = storage(test, FIRST, owner, 30);
        var primary = storage(test, SECOND, owner, 3);
        var other = player(test);
        whistle(other, false);
        mark(other, test.absolutePos(FIRST));
        test.assertTrue(owner.getUUID().equals(DepotMarker.owner(test.getBlockEntity(FIRST))), "Marca preservada");
        var menu = open(owner, nilo);
        test.assertTrue(menu.depots() == 2, "Dois depósitos vinculados");
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.OAK_LOG, 14));
        test.assertTrue(command(owner, "madeira 10") == 1, "Pedido com estoque existente");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED, "Entrega concluída");
            test.assertTrue(primary.countItem(Items.OAK_LOG) == 64 && backup.countItem(Items.OAK_LOG) == 41,
                    "Primeiro o baú marcado por último, depois o reserva");
            test.assertTrue(bag.countItem(Items.OAK_LOG) == 4 && !nilo.hasWorkTicket(), "Limitar e liberar região");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_deposit_full", timeoutTicks = 240)
    public void fullStoragePreservesBalanceAcrossReload(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var full = storage(test, FIRST, owner, 3);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.OAK_LOG, 12));
        command(owner, "madeira 12");
        test.startSequence().thenWaitUntil(() -> test.assertTrue(!nilo.collecting()
                && menu.note() == WorkNote.DEPOT_FULL, "Pausa sem duplicar"))
            .thenExecute(() -> {
                test.assertTrue(full.countItem(Items.OAK_LOG) == 64 && menu.stored() == 3
                        && menu.getContainer().countItem(Items.OAK_LOG) == 9, "Saldo parcial");
                var state = nilo.saveWithoutId(new CompoundTag());
                test.assertTrue(state.getInt("NiloStored") == 3 && state.getBoolean("NiloUnloading"), "Salvar descarga");
                owner.closeContainer();
                nilo.load(state);
                full.setItem(0, ItemStack.EMPTY);
                test.assertTrue(command(owner, "continuar") == 1, "Retomar a entrega");
            }).thenWaitUntil(() -> test.assertTrue(!nilo.collecting(), "Fim"))
            .thenExecute(() -> {
                test.assertTrue(full.countItem(Items.OAK_LOG) == 73 && open(owner, nilo).getContainer().isEmpty(),
                        "61 originais mais doze, sem creditar os três duas vezes");
                test.assertFalse(nilo.hasWorkTicket(), "Liberar os chunks");
            }).thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_untrusted")
    public void replacementDoesNotInheritPermission(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        test.setBlock(FIRST, Blocks.CHEST);
        mark(owner, test.absolutePos(FIRST));
        var menu = open(owner, nilo);
        test.assertTrue(menu.depots() == 1, "Marcar o baú pelo apito");
        test.setBlock(FIRST, Blocks.AIR);
        test.setBlock(FIRST, Blocks.CHEST);
        var thirdParty = (Container) test.getBlockEntity(FIRST);
        menu.getContainer().setItem(0, new ItemStack(Items.BIRCH_LOG, 6));
        command(owner, "madeira 6");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DEPOT_MISSING, "Pausar");
            test.assertTrue(thirdParty.isEmpty() && menu.getContainer().countItem(Items.BIRCH_LOG) == 6,
                    "Nada aparece no substituto");
            test.assertTrue(menu.clickMenuButton(owner, NiloMenu.CANCEL), "Cancelar entrega bloqueada");
            test.assertFalse(nilo.hasWorkTicket(), "Liberar ao cancelar");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "nilo_personal", timeoutTicks = 420)
    public void walksToOwnerDeliveringExactGoalAndKeepingSurplus(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_AXE));
        oak(test, 1, 5);
        test.assertTrue(command(owner, "entrega jogador") == 1 && menu.destination().equals("player"), "Destino");
        test.assertTrue(command(owner, "madeira 3") == 1, "Pedir três");
        owner.moveTo(test.absolutePos(new BlockPos(7, 1, 0)), 0, 0);
        test.runAfterDelay(5, () -> test.assertTrue(nilo.hasWorkTicket(), "Ativar ticket durante o trabalho"));
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED, "Terminar entrega pessoal");
            test.assertTrue(owner.getInventory().countItem(Items.OAK_LOG) == 3 && bag.countItem(Items.OAK_LOG) == 1,
                    "Entrega exata apesar de cortar a árvore inteira");
            test.assertTrue(nilo.distanceToSqr(owner) < 16 && !nilo.hasWorkTicket(), "Entrega perto do dono");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_automatic_640", timeoutTicks = 19000)
    public void tenAutomaticTripsFromOneOrder(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.STONE);
        owner.moveTo(test.absolutePos(new BlockPos(6, 1, 5)), 0, 0);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.DIAMOND_AXE));
        var pos = new BlockPos(6, 1, 4);
        test.setBlock(pos, Blocks.BARREL);
        mark(owner, test.absolutePos(pos));
        var depot = (Container) test.getBlockEntity(pos);
        var standing = owner.position();
        Runnable grow = () -> {
            int[] rows = {1, 4, 8, 11};
            for (int x : rows) for (int z : rows) oak(test, x, z);
        };
        grow.run();
        test.assertTrue(command(owner, "madeira 10 packs") == 1, "Um único pedido");
        var seq = test.startSequence();
        for (int n = 1; n <= 10; n++) {
            final int trip = n;
            seq.thenWaitUntil(() -> test.assertTrue(depot.countItem(Items.OAK_LOG) == trip * 64,
                    "Viagem " + trip + ", guardados " + depot.countItem(Items.OAK_LOG) + ", motivo " + menu.note()))
                .thenExecute(() -> {
                    test.assertTrue(bag.countItem(Items.OAK_LOG) == 0, "Descarregar só uma vez");
                    test.assertTrue(bag.getItem(0).getDamageValue() == trip * 64, "Desgaste confere com as quebras");
                    test.assertTrue(standing.distanceToSqr(owner.position()) < 1, "O jogador não guia a busca");
                    if (trip < 10) grow.run();
                });
        }
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED,
                "Finalizar sem pedir continuação"))
            .thenExecute(() -> {
                test.assertFalse(nilo.hasWorkTicket() || nilo.saveWithoutId(new CompoundTag()).contains("NiloWoodRequested"),
                        "Nenhum ticket ou pedido pendente");
                test.assertTrue(command(owner, "continuar") == 0, "Pedido encerrado");
            }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_cliff", skyAccess = true, timeoutTicks = 680)
    public void exploresAroundCliffAndComesBackWithoutRecall(GameTestHelper test) {
        var owner = player(test);
        // O acesso ao platô fica de lado. Mirar só o destino leva ao pé da parede.
        cliff(test);
        for (int x = 23; x < 27; x++) test.setBlock(x, 1, 8, Blocks.STONE);
        // Uma saliência no alto deixa a passagem livre ao lado da crista.
        for (int x = 19; x < 23; x++) for (int z = 9; z < 19; z++) {
            test.setBlock(x, 3, z, Blocks.STONE);
            test.setBlock(x, 4, z, Blocks.STONE);
        }
        exploreAndReturn(test, owner, new BlockPos(3, 3, 21));
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_sealed", skyAccess = true, timeoutTicks = 540)
    public void givesUpAgainstASealedCliff(GameTestHelper test) {
        var owner = player(test);
        cliff(test);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        NiloBonds.tick(owner.server);
        var nilo = test.findOneEntity(NiloMod.COMPANION);
        var menu = open(owner, nilo);
        var destination = test.absolutePos(new BlockPos(3, 3, 21));
        test.assertTrue(command(owner, "explorar " + destination.getX() + " " + destination.getZ()) == 1,
                "Iniciar a exploração sem acesso");
        test.succeedWhen(() -> {
            test.assertTrue(menu.note() == WorkNote.NO_PATH && !nilo.collecting() && !nilo.hasWorkTicket(),
                    "Parar e liberar a região sem passagem. " + menu.note() + " " + nilo.blockPosition());
            test.assertTrue(nilo.getY() < destination.getY(), "Sem atalho acima da parede");
        });
    }

    private static void cliff(GameTestHelper test) {
        for (int x = 0; x < 27; x++) for (int z = 0; z < 23; z++) {
            test.setBlock(x, 0, z, Blocks.STONE);
            if (z >= 9) {
                test.setBlock(x, 1, z, Blocks.STONE);
                test.setBlock(x, 2, z, Blocks.STONE);
            }
        }
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_bank", skyAccess = true, timeoutTicks = 680)
    public void swimsToAnExitAlongTheBankOnReturn(GameTestHelper test) {
        var owner = player(test);
        // O barranco tem três blocos de altura, com uma descida em degraus à direita.
        for (int x = 0; x < 27; x++) for (int z = 0; z < 23; z++) {
            test.setBlock(x, 0, z, Blocks.STONE);
            if (z >= 14) {
                test.setBlock(x, 1, z, Blocks.WATER);
                test.setBlock(x, 2, z, Blocks.WATER);
            } else {
                int height = x >= 19 ? Math.min(5, 15 - z) : 5;
                for (int y = 1; y <= height; y++) test.setBlock(x, y, z, Blocks.STONE);
            }
        }
        owner.moveTo(test.absolutePos(new BlockPos(12, 6, 1)), 0, 0);
        exploreAndReturn(test, owner, new BlockPos(12, 3, 19));
    }

    @GameTest(template = "nilo_tests:bank", batch = "nilo_long_bank", skyAccess = true, timeoutTicks = 860)
    public void resumesWalkingAfterALongSwimAlongTheBank(GameTestHelper test) {
        var owner = player(test);
        // A escada fica a 18 blocos da entrada. Após nadar, ainda é preciso
        // caminhar atrás da crista antes de voltar a se aproximar do dono.
        for (int x = 0; x < 45; x++) for (int z = 0; z < 23; z++) {
            test.setBlock(x, 0, z, Blocks.STONE);
            if (z >= 16) {
                test.setBlock(x, 1, z, Blocks.WATER);
                test.setBlock(x, 2, z, Blocks.WATER);
            } else {
                int height = x >= 37 ? Math.min(5, 18 - z) : 5;
                if (x == 36 && z >= 3) height = 7;
                for (int y = 1; y <= height; y++) test.setBlock(x, y, z, Blocks.STONE);
            }
        }
        owner.moveTo(test.absolutePos(new BlockPos(19, 6, 1)), 0, 0);
        var water = new BlockPos(19, 3, 19);
        exploreAndReturn(test, owner, water, water);
    }

    private static void exploreAndReturn(GameTestHelper test, ServerPlayer owner, BlockPos target) {
        exploreAndReturn(test, owner, target, null);
    }

    private static void exploreAndReturn(GameTestHelper test, ServerPlayer owner, BlockPos target, BlockPos start) {
        var origin = owner.position();
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        NiloBonds.tick(owner.server);
        var nilo = test.findOneEntity(NiloMod.COMPANION);
        var menu = open(owner, nilo);
        var destination = test.absolutePos(target);
        // Posicionar o cenário antes da ordem. A partir dela, conferir o deslocamento a cada tick.
        if (start != null) nilo.moveTo(test.absolutePos(start), 0, 0);
        test.assertTrue(command(owner, "explorar " + destination.getX() + " " + destination.getZ()) == 1,
                "Iniciar a exploração");
        int expected = (int) Math.round(Math.hypot(destination.getX() - nilo.getBlockX(),
                destination.getZ() - nilo.getBlockZ()));
        test.assertTrue(menu.goal() == expected && menu.gathered() == 0, "Total horizontal do pedido");
        Vec3[] previous = {nilo.position()};
        test.onEachTick(() -> {
            test.assertTrue(previous[0].distanceToSqr(nilo.position()) < 4, "Percorrer a rota sem teleporte");
            previous[0] = nilo.position();
        });
        test.startSequence().thenWaitUntil(() -> test.assertFalse(nilo.collecting(), "Terminar a ida"))
            .thenExecute(() -> {
                test.assertTrue(menu.note() == WorkNote.FOUND && nilo.blockPosition().distSqr(destination) <= 9,
                        "Exploração terminou com " + menu.note() + " em " + nilo.blockPosition());
                test.assertTrue(menu.activity().equals("returning") && !menu.collecting(), "Retorno sem bloquear pedidos");
                test.assertTrue(nilo.hasWorkTicket(), "Manter a região na transição para a volta");
            })
            .thenWaitUntil(() -> test.assertTrue(nilo.distanceToSqr(owner) <= 9, "Voltar ao dono sem apito"))
            .thenExecute(() -> {
                test.assertTrue(nilo.order() == Order.FOLLOW && menu.note() == WorkNote.FOUND,
                        "Manter a descoberta ao reencontrar o dono");
                test.assertFalse(nilo.hasWorkTicket(), "Liberar a região no retorno");
                test.assertTrue(menu.activity().equals("following"), "Seguindo após o reencontro");
                test.assertTrue(origin.distanceToSqr(owner.position()) < 1, "O dono ficou parado");
            }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_progress")
    public void showsHorizontalProgressAndKeepsBiomeRadius(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var start = nilo.blockPosition();
        test.assertTrue(command(owner, "explorar " + (start.getX() + 9) + " " + (start.getZ() + 12)) == 1,
                "Destino diagonal de 15 blocos");
        test.assertTrue(menu.goal() == 15 && menu.gathered() == 0, "A meta não é o raio de 16");
        nilo.moveTo(start.offset(3, 4, 4), 0, 0);
        test.assertTrue(menu.gathered() == 5 && menu.goal() == 15, "Ignorar desnível");
        nilo.moveTo(start.offset(-3, 0, -4), 0, 0);
        test.assertTrue(menu.gathered() == 0, "Desvio para trás não conta como avanço");
        test.assertTrue(command(owner, "cancelar") == 1, "Cancelar a rota");
        test.assertTrue(command(owner, "bioma minecraft:plains") == 1 && menu.goal() == 16,
                "Sem destino definido, manter o raio de busca");
        test.assertTrue(command(owner, "cancelar") == 1, "Cancelar a busca");
        test.assertTrue(command(owner, "ia inicio") == 0 && !nilo.collecting(), "IA desligada por padrão");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_explore", timeoutTicks = 360)
    public void crossesWaterAndChecksBiomeAndDistance(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) {
            if (x >= 5 && x <= 8) {
                test.setBlock(x, 0, z, Blocks.WATER);
                test.setBlock(x, -1, z, Blocks.WATER);
                test.setBlock(x, -2, z, Blocks.STONE);
            } else {
                test.setBlock(x, 0, z, Blocks.STONE);
                test.setBlock(x, -1, z, Blocks.STONE);
            }
        }
        var destination = test.absolutePos(new BlockPos(11, 1, 5));
        test.assertTrue(command(owner, "explorar " + (destination.getX() + 1001) + " " + destination.getZ()) == 0,
                "Não exceder o limite configurado");
        test.assertTrue(command(owner, "bioma nilo:inexistente") == 0, "Não iniciar por identificador inválido");
        test.assertTrue(command(owner, "explorar " + destination.getX() + " " + destination.getZ()) == 1,
                "Escolher outro lado da água");
        test.startSequence().thenWaitUntil(() -> test.assertTrue(menu.note() == WorkNote.FOUND && !nilo.collecting(),
                "Cruzar água " + menu.note() + " em " + nilo.blockPosition() + ", meta " + destination + ", altura "
                        + test.getLevel().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, destination)))
                .thenExecute(() -> {
                    test.assertTrue(nilo.blockPosition().distSqr(destination) < 14, "Chegar à outra margem");
                    var biome = test.getLevel().getBiome(nilo.blockPosition()).unwrapKey().orElseThrow().location();
                    test.assertTrue(command(owner, "bioma " + biome) == 1, "Procurar o bioma local");
                })
                .thenWaitUntil(() -> test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.FOUND,
                        "Encontrar o bioma e liberar o trabalho"))
                .thenSucceed();
    }
}
