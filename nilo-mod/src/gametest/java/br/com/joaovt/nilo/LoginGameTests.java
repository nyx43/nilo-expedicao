package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.firstCall;
import static br.com.joaovt.nilo.NiloGameTests.player;
import static br.com.joaovt.nilo.NiloGameTests.whistle;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloBonds;
import br.com.joaovt.nilo.world.NiloMenu;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class LoginGameTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void autoJoinSpawnsOnceAndPreservesStayOnRejoin(GameTestHelper test) {
        var owner = player(test);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(2, () -> {
            var nilo = test.findOneEntity(NiloMod.COMPANION);
            test.assertTrue(nilo.order() == Order.FOLLOW, "Primeiro login deve seguir");
            whistle(owner, true);
            test.assertTrue(nilo.order() == Order.STAY, "Pausa antes da reentrada");
            NiloBonds.onJoin(owner, NiloMod.COMPANION);
            test.runAfterDelay(2, () -> {
                var rejoined = test.findOneEntity(NiloMod.COMPANION);
                test.assertTrue(rejoined == nilo && rejoined.order() == Order.STAY,
                        "Reentrada deve preservar o mesmo Nilo em STAY");
                test.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void whistleBeforeJoinTickCompletesPrevails(GameTestHelper test) {
        var owner = player(test);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        whistle(owner, false);
        var nilo = test.findOneEntity(NiloMod.COMPANION);
        whistle(owner, true);
        test.assertTrue(nilo.order() == Order.STAY, "Apito agachado antes do fim do tick");
        test.runAfterDelay(3, () -> {
            var same = test.findOneEntity(NiloMod.COMPANION);
            test.assertTrue(same == nilo && same.order() == Order.STAY,
                    "Ordem do apito deve prevalecer nos ticks seguintes");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void disconnectBeforeFirstTickCancelsLogin(GameTestHelper test) {
        var owner = player(test);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(owner.connection, owner.server);
        test.runAfterDelay(4, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Não criar para a conexão encerrada");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void spectatorCannotAutoJoin(GameTestHelper test) {
        // O jogador de makeMockServerPlayerInLevel sempre retorna false em isSpectator().
        var level = test.getLevel();
        var server = level.getServer();
        var profile = new GameProfile(java.util.UUID.randomUUID(), "nilo-spectator");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var owner = new ServerPlayer(server, level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        for (int x = 0; x < 8; ++x) for (int z = 0; z < 8; ++z) test.setBlock(x, 0, z, Blocks.STONE);
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
        owner.setGameMode(GameType.SPECTATOR);
        test.assertTrue(owner.isSpectator(), "Testar com um espectador verdadeiro");
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(4, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Espectador não chama o Nilo");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void unsafeLoginCanBeRetriedByHand(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 8; ++x) for (int z = 0; z < 8; ++z) test.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(3, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Não nascer no magma");
            test.setBlock(3, 0, 5, Blocks.STONE);
            test.assertTrue(firstCall(test, owner).order() == Order.FOLLOW, "O apito ainda deve funcionar");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void returnsSameFollowerWithBackpackAfterLoading(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, InteractionHand.MAIN_HAND);
        ((NiloMenu) owner.containerMenu).getContainer().setItem(4, new ItemStack(Items.DIAMOND, 3));
        owner.closeContainer();
        var saved = nilo.saveWithoutId(new CompoundTag());
        nilo.remove(RemovalReason.UNLOADED_TO_CHUNK);
        owner.moveTo(test.absolutePos(new BlockPos(0, 1, 0)), 0, 0);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(5, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Aguardar o UUID antigo");
            var restored = NiloMod.COMPANION.create(test.getLevel());
            restored.load(saved);
            test.assertTrue(test.getLevel().addFreshEntity(restored), "Recarregar o original");
        });
        test.runAfterDelay(8, () -> {
            var same = test.findOneEntity(NiloMod.COMPANION);
            test.assertTrue(same.getUUID().equals(nilo.getUUID()) && same.distanceToSqr(owner) <= 16,
                    "Trazer o mesmo companheiro de volta");
            same.interact(owner, InteractionHand.MAIN_HAND);
            var stack = ((NiloMenu) owner.containerMenu).getContainer().getItem(4);
            test.assertTrue(stack.is(Items.DIAMOND) && stack.getCount() == 3, "Preservar a mochila");
            owner.closeContainer();
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 145)
    public void missingCompanionNeverSpawnsReplacement(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.remove(RemovalReason.UNLOADED_TO_CHUNK);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(110, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Expiração sem criar outra entidade");
            whistle(owner, false);
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Manter o vínculo mesmo após o prazo");
            NiloBonds.stopPlayerTasks(owner);
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void leaveWhileSearchingDoesNotTeleportLater(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var saved = nilo.saveWithoutId(new CompoundTag());
        nilo.remove(RemovalReason.UNLOADED_TO_CHUNK);
        owner.moveTo(test.absolutePos(new BlockPos(0, 1, 0)), 0, 0);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(3, () -> {
            NiloBonds.stopPlayerTasks(owner);
            var restored = NiloMod.COMPANION.create(test.getLevel());
            restored.load(saved);
            test.assertTrue(test.getLevel().addFreshEntity(restored), "Recarregar após a saída");
        });
        test.runAfterDelay(6, () -> {
            var same = test.findOneEntity(NiloMod.COMPANION);
            test.assertTrue(same.distanceToSqr(owner) > 16, "Busca cancelada não pode teletransportar");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 75)
    public void autoJoinRetriesWhenSafeGroundAppears(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) test.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(6, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Nada de nascer em magma");
            test.setBlock(3, 0, 5, Blocks.STONE);
        });
        test.runAfterDelay(48, () -> {
            var nilo = test.findOneEntity(NiloMod.COMPANION);
            test.assertTrue(nilo.order() == Order.FOLLOW, "Recuperar a entrada sem exigir apito");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 680)
    public void automaticRetriesHaveADeadline(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) {
            if (x != 3 || z != 3) test.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
        }
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(615, () -> test.setBlock(3, 0, 5, Blocks.STONE));
        test.runAfterDelay(650, () -> {
            test.assertTrue(owner.isAlive(), "Dono presente durante todo o prazo");
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Prazo encerrado sem nova tentativa");
            test.assertTrue(firstCall(test, owner).order() == Order.FOLLOW, "O apito funciona após o prazo");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 75)
    public void disconnectWhileWaitingForFloorCancelsRetries(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) test.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
        NiloBonds.onJoin(owner, NiloMod.COMPANION);
        test.runAfterDelay(6, () -> {
            NiloBonds.stopPlayerTasks(owner);
            test.setBlock(3, 0, 5, Blocks.STONE);
        });
        test.runAfterDelay(48, () -> {
            test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Saída cancela a nova tentativa");
            test.succeed();
        });
    }
}
