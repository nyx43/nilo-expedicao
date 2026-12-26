package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.automaton.Baritone;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.eventbus.EventBus;
import com.player2.playerengine.eventbus.Subscription;
import com.player2.playerengine.eventbus.events.PlayerDamageEvent;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.container.StoreInContainerTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import com.player2.playerengine.util.ItemTarget;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;

/** Testes de regressão para integridade de inventário, conservação em baús e morte durante tarefas. */
public final class EngineIntegrityGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "nilo_chat_links")
    public void chatLinksResolve(GameTestHelper test) {
        var owner = player(test);
        var dispatcher = owner.server.getCommands().getDispatcher();
        test.assertTrue(dispatcher.getRoot().getChild("nilo").getCommand() != null, "Menu na raiz");
        test.assertTrue(command(owner, "menu") == 1, "Abrir sem vínculo");
        for (var page : ChatMenu.PAGES) {
            test.assertTrue(command(owner, "menu " + page.id()) == 1, "Abrir " + page.id());
            for (var link : page.links()) {
                var event = link.component().getStyle().getClickEvent();
                test.assertTrue(event != null && event.getValue().equals("/nilo " + link.command()), "Destino do link");
                test.assertTrue(event.getAction() == (link.direct() ? net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND
                        : net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND), "Modo correto de clique");
                var parsed = dispatcher.parse(event.getValue().substring(1), owner.createCommandSourceStack());
                test.assertTrue(!parsed.getReader().canRead() && parsed.getContext().getCommand() != null,
                        "Comando registrado e completo " + link.command());
                if (link.direct()) {
                    test.assertTrue(link.command().startsWith("menu ") || java.util.Set.of("status", "agora", "painel",
                            "mochila", "equipamento", "fila listar", "base", "aldeia", "motor historico",
                            "motor status", "motor diagnostico").contains(link.command()), "Clique de consulta");
                }
            }
        }
        test.assertTrue(command(owner, "chamar") == 0 && NiloBonds.lastEntityId(owner) == null,
                "Chamar não cria outro companheiro");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chat_orders")
    public void chatCompanionOrders(GameTestHelper test) {
        var owner = player(test);
        var n = companion(test, owner);
        var id = n.getUUID();
        n.backpack().setItem(2, new ItemStack(Items.DIAMOND, 3));
        test.assertTrue(command(owner, "esperar") == 1 && command(owner, "esperar") == 1
                && n.order() == br.com.joaovt.nilo.core.CompanionBrain.Order.STAY, "Espera idempotente");
        test.assertTrue(command(owner, "seguir") == 1 && command(owner, "seguir") == 1
                && n.order() == br.com.joaovt.nilo.core.CompanionBrain.Order.FOLLOW, "Seguir idempotente");
        n.moveTo(owner.getX() + 10, owner.getY(), owner.getZ());
        test.assertTrue(command(owner, "chamar") == 1 && n.distanceTo(owner) < 5
                && id.equals(NiloBonds.lastEntityId(owner)) && n.backpack().countItem(Items.DIAMOND) == 3,
                "Chamar traz a entidade original e conserva a mochila");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chat_monitor")
    public void chatMonitorAndInventory(GameTestHelper test) {
        var owner = player(test);
        var n = companion(test, owner);
        n.backpack().setItem(35, new ItemStack(Items.POTATO, 2));
        n.orders.queue.add(28);
        var monitor = NiloBonds.of(owner.server).monitor;
        for (String cmd : List.of("agora", "equipamento", "mochila", "mochila 4", "fila listar",
                "monitor ligar", "monitor ligar", "monitor")) {
            test.assertTrue(command(owner, cmd) == 1, cmd);
        }
        test.assertTrue(monitor.enabled(owner.getUUID()) && n.backpack().countItem(Items.POTATO) == 2
                && n.orders.queue.get(0).value() == 28 && !n.collecting(), "Somente leitura");
        test.assertTrue(command(owner, "monitor desligar") == 1 && !monitor.enabled(owner.getUUID()), "Parar");
        command(owner, "monitor ligar");
        NiloBonds.stopPlayerTasks(owner);
        test.assertTrue(!monitor.enabled(owner.getUUID()), "Limpar assinatura ao sair");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_chat_guard")
    public void chatControlGuards(GameTestHelper test) {
        // makeMockServerPlayerInLevel ignora a troca de modo em isSpectator().
        var level = test.getLevel();
        var server = level.getServer();
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "nilo-chat");
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var owner = new ServerPlayer(server, level, profile, cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, owner, cookie);
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var n = companion(test, owner);
        var stranger = player(test);
        test.assertTrue(command(stranger, "esperar") == 0 && command(stranger, "mochila") == 0, "Sem acesso alheio");
        owner.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        test.assertTrue(owner.isSpectator(), "O dono entrou de fato em espectador");
        test.assertTrue(command(owner, "agora") == 1 && command(owner, "esperar") == 0
                && command(owner, "chamar") == 0, "Espectador apenas consulta");
        owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        test.assertTrue(n.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask()), "Iniciar trabalho");
        test.assertTrue(command(owner, "agora") == 1 && n.engineObservation() != null, "Consulta sem interromper o motor");
        test.assertTrue(command(owner, "esperar") == 0 && command(owner, "seguir") == 0
                && command(owner, "chamar") == 0 && n.collecting(), "Não interromper trabalho em curso");
        command(owner, "cancelar");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_iron_tool")
    public void ironOreOnlyDropsWithSuitablePickaxe(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner);
        var weakOre = new BlockPos(4, 1, 3);
        var validOre = new BlockPos(5, 1, 3);
        test.setBlock(weakOre, Blocks.IRON_ORE);
        test.setBlock(validOre, Blocks.IRON_ORE);
        var level = test.getLevel();
        var drops = nilo.getBoundingBox().inflate(10);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                mod -> new IdleLifecycleTask()),
                "Iniciar ordem com permissão para testar a ferramenta");
        nilo.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_PICKAXE));
        test.assertTrue(nilo.getInteractionManager().tryBreakBlock(test.absolutePos(weakOre)), "Quebrar bloco com madeira");
        test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, drops, e -> e.getItem().is(Items.RAW_IRON)).isEmpty(),
                "Picareta de madeira não produz ferro bruto");

        nilo.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(nilo.getInteractionManager().tryBreakBlock(test.absolutePos(validOre)), "Quebrar bloco com pedra");
        test.assertFalse(level.getEntitiesOfClass(ItemEntity.class, drops, e -> e.getItem().is(Items.RAW_IRON)).isEmpty(),
                "Picareta de pedra produz ferro bruto");
        nilo.cancelOrder(owner);
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_integrity_partial_chest", timeoutTicks = 200)
    public void storeIntoPartialChestConservesExactItemCount(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var chestPos = new BlockPos(6, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var absChest = test.absolutePos(chestPos);
        var chest = (Container) test.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        nilo.home.toggle(owner, absChest);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 10));

        test.assertTrue(nilo.runEngine(owner, actor -> {
            var target = nilo.home.verified(actor, absChest);
            if (target == null) return WorkNote.DEPOT_MISSING;
            return target.countItem(Items.DIAMOND) >= 12 ? WorkNote.DELIVERED : WorkNote.INTERRUPTED;
        }, mod -> new StoreInContainerTask(absChest, false, new ItemTarget(Items.DIAMOND, 12))),
                "Iniciar guarda com pilha parcial");

        test.succeedWhen(() -> {
            int inChest = chest.countItem(Items.DIAMOND);
            int inBag = bag.countItem(Items.DIAMOND);
            int dropped = test.getLevel().getEntitiesOfClass(ItemEntity.class,
                    nilo.getBoundingBox().inflate(8), e -> e.getItem().is(Items.DIAMOND))
                    .stream().mapToInt(e -> e.getItem().getCount()).sum();
            test.assertTrue(!nilo.collecting(), "Tarefa encerrada: " + nilo.engineStatus());
            test.assertTrue(inChest == 12 && inBag == 3 && dropped == 0,
                    "Conservação exata: baú=" + inChest + " mochila=" + inBag + " drops=" + dropped);
            test.assertTrue(nilo.orders.note == WorkNote.DELIVERED, "Nota DELIVERED: " + nilo.orders.note);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_menu_cancel")
    public void menuTransfersSurviveSameTickCancellation(GameTestHelper test) {
        checkMenuTransfers(test, false);
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_menu_death")
    public void menuTransfersSurviveSameTickDeath(GameTestHelper test) {
        checkMenuTransfers(test, true);
    }

    private static void checkMenuTransfers(GameTestHelper test, boolean death) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 5));
        owner.getInventory().setItem(9, new ItemStack(Items.EMERALD, 7));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask()), "Iniciar ordem");
        test.startSequence().thenIdle(3).thenExecute(() -> {
            test.assertTrue(nilo.openControls(owner), "Abrir mochila durante a ordem");
            var menu = (NiloMenu) owner.containerMenu;
            test.assertTrue(menu.quickMoveStack(owner, 0).getCount() == 5, "Retirar diamantes");
            test.assertTrue(menu.quickMoveStack(owner, NiloMenu.SIZE).getCount() == 7, "Depositar esmeraldas");
            if (death) nilo.kill();
            else nilo.cancelOrder(owner);
            test.assertFalse(nilo.collecting(), "Encerrar a ordem no mesmo tick");
        }).thenIdle(3).thenExecute(() -> {
            test.assertTrue(owner.getInventory().countItem(Items.DIAMOND) == 5
                            && owner.getInventory().countItem(Items.EMERALD) == 0, "Transferência no jogador");
            test.assertTrue(bag.countItem(Items.DIAMOND) == 0 && bag.countItem(Items.EMERALD) == (death ? 0 : 7),
                    "Mochila respeita as duas alterações do menu");
            var inventory = nilo.getLivingInventory();
            test.assertTrue(inventory.main.stream().noneMatch(s -> s.is(Items.DIAMOND))
                            && inventory.main.stream().filter(s -> s.is(Items.EMERALD))
                                    .mapToInt(ItemStack::getCount).sum() == (death ? 0 : 7),
                    "O motor não restaura a cópia anterior ao menu");
            test.assertTrue(dropped(test, nilo, Items.DIAMOND) == 0
                            && dropped(test, nilo, Items.EMERALD) == (death ? 7 : 0),
                    "Somente a pilha depositada deve cair na morte");
        }).thenSucceed();
    }

    private static int dropped(GameTestHelper test, NiloEntity nilo, net.minecraft.world.item.Item item) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class,
                nilo.getBoundingBox().inflate(8), e -> e.getItem().is(item))
                .stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_store_existing_stock", timeoutTicks = 160)
    public void storeCommandCountsExistingStockAndCanRepeat(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var pos = new BlockPos(6, 1, 5);
        test.setBlock(pos, Blocks.CHEST);
        var chest = (Container) test.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        nilo.home.toggle(owner, test.absolutePos(pos));
        nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, 9));
        var seq = test.startSequence();
        for (int attempt = 0; attempt < 2; attempt++) {
            seq.thenExecute(() -> test.assertTrue(command(owner, "motor guardar diamond 12") == 1, "Solicitar 12"))
                    .thenWaitUntil(() -> {
                        test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.DELIVERED,
                                "Entregar o saldo sem encomendar mais diamantes " + nilo.engineStatus());
                        test.assertTrue(chest.countItem(Items.DIAMOND) == 12 && nilo.backpack().countItem(Items.DIAMOND) == 2
                                        && owner.getInventory().countItem(Items.DIAMOND) == 0 && dropped(test, nilo, Items.DIAMOND) == 0,
                                "Conservar os 14 diamantes ao repetir a ordem");
                    });
        }
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_store_recheck_stock", timeoutTicks = 120)
    public void storeCommandRejectsRevokedAccessEvenWhenStockMeetsGoal(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var pos = new BlockPos(6, 1, 5);
        test.setBlock(pos, Blocks.CHEST);
        var chest = (Container) test.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        nilo.home.toggle(owner, test.absolutePos(pos));
        nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, 2));
        test.assertTrue(command(owner, "motor guardar diamond 5") == 1, "Iniciar com acesso");
        owner.getAbilities().mayBuild = false;
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.DENIED,
                    "Recusar antes de consultar o estoque " + nilo.orders.note);
            test.assertTrue(chest.countItem(Items.DIAMOND) == 5 && nilo.backpack().countItem(Items.DIAMOND) == 2
                            && owner.getInventory().countItem(Items.DIAMOND) == 0 && dropped(test, nilo, Items.DIAMOND) == 0,
                    "Recusa preserva todos os itens");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_integrity_full_chest", timeoutTicks = 200)
    public void storeIntoFullChestDoesNotMutateOrDuplicate(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var chestPos = new BlockPos(6, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var absChest = test.absolutePos(chestPos);
        var chest = (Container) test.getBlockEntity(chestPos);
        for (int i = 0; i < chest.getContainerSize(); i++) {
            chest.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        // Baú parcialmente lotado com 2 espaços em uma pilha de diamantes.
        chest.setItem(0, new ItemStack(Items.DIAMOND, 62));
        nilo.home.toggle(owner, absChest);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 10));

        test.assertTrue(nilo.runEngine(owner, actor -> {
            var target = nilo.home.verified(actor, absChest);
            if (target == null) return WorkNote.DEPOT_MISSING;
            return target.countItem(Items.DIAMOND) >= 72 ? WorkNote.DELIVERED : WorkNote.DEPOT_FULL;
        }, mod -> new StoreInContainerTask(absChest, false, new ItemTarget(Items.DIAMOND, 72))),
                "Iniciar guarda com destino quase cheio");

        test.succeedWhen(() -> {
            int inChest = chest.countItem(Items.DIAMOND);
            int inBag = bag.countItem(Items.DIAMOND);
            int stoneInChest = chest.countItem(Items.COBBLESTONE);
            test.assertTrue(!nilo.collecting(), "Encerrar ao lotar o destino: " + nilo.engineStatus());
            test.assertTrue(inChest == 64 && inBag == 8 && stoneInChest == 26 * 64,
                    "Transferir apenas o espaço real: baú=" + inChest + " mochila=" + inBag + " pedra=" + stoneInChest);
            test.assertTrue(nilo.orders.note == WorkNote.DEPOT_FULL, "Nota DEPOT_FULL: " + nilo.orders.note);
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_integrity_totally_full_chest", timeoutTicks = 200)
    public void storeIntoCompletelyFullChestMovesNothing(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var chestPos = new BlockPos(6, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var absChest = test.absolutePos(chestPos);
        var chest = (Container) test.getBlockEntity(chestPos);
        for (int i = 0; i < chest.getContainerSize(); i++) {
            chest.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        nilo.home.toggle(owner, absChest);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 6));

        test.assertTrue(nilo.runEngine(owner, actor -> WorkNote.DEPOT_FULL,
                mod -> new StoreInContainerTask(absChest, false, new ItemTarget(Items.DIAMOND, 6))),
                "Iniciar guarda com baú totalmente cheio");

        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting(), "Encerrar sem loop quando baú cheio");
            test.assertTrue(chest.countItem(Items.DIAMOND) == 0 && bag.countItem(Items.DIAMOND) == 6,
                    "Nada movido nem duplicado: baú=" + chest.countItem(Items.DIAMOND)
                            + " mochila=" + bag.countItem(Items.DIAMOND));
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_integrity_death_engine", timeoutTicks = 200)
    public void deathDuringEngineTaskDropsOnceAndStopsTicking(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        bag.setItem(0, new ItemStack(Items.DIAMOND, 5));
        bag.setItem(1, new ItemStack(Items.IRON_INGOT, 7));
        nilo.getLivingInventory().armor.set(2, new ItemStack(Items.IRON_CHESTPLATE));
        test.setBlock(8, 1, 5, Blocks.IRON_ORE);
        var xpOrb = new ExperienceOrb(test.getLevel(), nilo.getX(), nilo.getY(), nilo.getZ(), 25);
        test.getLevel().addFreshEntity(xpOrb);
        test.assertTrue(nilo.runAutonomous(owner, new AutonomousGather(Items.RAW_IRON, 1)),
                "Iniciar tarefa autônoma no motor");

        var seq = test.startSequence();
        seq.thenIdle(5);
        var deathPos = new BlockPos[1];
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem ativa antes da morte");
            test.assertTrue(nilo.experienceLevel() >= 1, "XP absorvido antes da morte");
            deathPos[0] = nilo.blockPosition().immutable();
            nilo.kill();
            test.assertFalse(nilo.collecting(), "Tarefa encerrada imediatamente na morte");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado imediatamente na morte");
            test.assertTrue(bag.isEmpty(), "Mochila limpa na morte");
            test.assertTrue(nilo.getLivingInventory().main.stream().allMatch(ItemStack::isEmpty),
                    "Inventário do motor limpo na morte");
        });
        seq.thenIdle(25);
        seq.thenExecute(() -> {
            test.assertTrue(bag.isEmpty(), "Mochila não pode ser repopulada após a morte");
            test.assertTrue(nilo.getLivingInventory().main.stream().allMatch(ItemStack::isEmpty),
                    "Inventário do motor continua vazio");
            test.assertBlockPresent(Blocks.IRON_ORE, new BlockPos(8, 1, 5));
            var area = nilo.getBoundingBox().inflate(8);
            int diamonds = test.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                    e -> e.getItem().is(Items.DIAMOND)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            int irons = test.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                    e -> e.getItem().is(Items.IRON_INGOT)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            int chests = test.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                    e -> e.getItem().is(Items.IRON_CHESTPLATE)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            int orbs = test.getLevel().getEntitiesOfClass(ExperienceOrb.class, area,
                    ExperienceOrb::isAlive).stream().mapToInt(ExperienceOrb::getValue).sum();
            test.assertTrue(diamonds == 5 && irons == 7 && chests == 1,
                    "Drops exatos sem duplicação: diamantes=" + diamonds + " ferros=" + irons + " peitorais=" + chests);
            test.assertTrue(orbs >= 25, "XP dropado na morte: " + orbs);
            test.assertFalse(nilo.hasWorkTicket(), "Sem ticket após a morte");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_break_denied", timeoutTicks = 120)
    public void engineRefusesBreakingProtectedBlockViaNormalCommand(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var orePos = new BlockPos(6, 1, 5);
        var absOre = test.absolutePos(orePos);
        test.setBlock(orePos, Blocks.IRON_ORE);
        nilo.backpack().setItem(0, new ItemStack(Items.STONE_PICKAXE));
        owner.getAbilities().mayBuild = false;

        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                ignored -> TaskCatalogue.getItemTask(Items.RAW_IRON, 1)), "Iniciar coleta sem permissão");
        var seq = test.startSequence();
        seq.thenIdle(30);
        seq.thenExecute(() -> {
            test.assertBlockPresent(Blocks.IRON_ORE, orePos);
            test.assertFalse(nilo.getInteractionManager().tryBreakBlock(absOre),
                    "tryBreakBlock recusado sem permissão de construir");
            test.assertBlockPresent(Blocks.IRON_ORE, orePos);
            test.assertTrue(nilo.backpack().countItem(Items.RAW_IRON) == 0, "Sem ferro bruto extraído");
            // Restaura mayBuild mas bloqueia via PlayerBlockBreakEvents.BEFORE (mesmo caminho dos claims Fabric).
            owner.getAbilities().mayBuild = true;
            PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !pos.equals(absOre));
            test.assertFalse(nilo.getInteractionManager().tryBreakBlock(absOre),
                    "tryBreakBlock recusado por PlayerBlockBreakEvents.BEFORE");
            test.assertBlockPresent(Blocks.IRON_ORE, orePos);
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_place_denied", timeoutTicks = 120)
    public void engineRefusesPlacingWhenPermissionDenied(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        nilo.backpack().setItem(0, new ItemStack(Items.CRAFTING_TABLE));
        owner.getAbilities().mayBuild = false;
        var target = new BlockPos(6, 1, 5);
        var absTarget = test.absolutePos(target);
        var absSupport = absTarget.below();

        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                mod -> PlaceBlockNearbyTask.workstation(mod, Blocks.CRAFTING_TABLE)),
                "Iniciar colocação sem permissão");
        var seq = test.startSequence();
        seq.thenIdle(15);
        seq.thenExecute(() -> {
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(absTarget), Direction.UP, absSupport, false);
            var result = nilo.getInteractionManager().interactBlock(
                    nilo, test.getLevel(), nilo.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            test.assertFalse(result.consumesAction(), "interactBlock deve recusar sem permissão: " + result);
            test.assertTrue(BlockPos.betweenClosedStream(1, 1, 1, 11, 3, 11)
                    .noneMatch(pos -> test.getBlockState(pos).is(Blocks.CRAFTING_TABLE)),
                    "Nenhuma bancada colocada sem permissão");
            test.assertTrue(nilo.backpack().countItem(Items.CRAFTING_TABLE) == 1,
                    "Bancada permanece intacta na mochila");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_furnace_locked", timeoutTicks = 140)
    public void engineRefusesLockedFurnaceAccess(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var furnacePos = new BlockPos(6, 1, 5);
        var absFurnace = test.absolutePos(furnacePos);
        test.setBlock(furnacePos, Blocks.FURNACE);
        var furnace = (FurnaceBlockEntity) test.getLevel().getBlockEntity(absFurnace);
        var tag = furnace.saveWithoutMetadata(test.getLevel().registryAccess());
        tag.putString("Lock", "ChaveSecreta");
        furnace.loadWithComponents(tag, test.getLevel().registryAccess());
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 4));
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 3));
        furnace.setChanged();

        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                ignored -> TaskCatalogue.getItemTask(Items.IRON_INGOT, 1)),
                "Iniciar pedido perto de fornalha trancada");
        var seq = test.startSequence();
        seq.thenIdle(25);
        seq.thenExecute(() -> {
            test.assertTrue(furnace.getItem(2).getCount() == 3 && furnace.getItem(2).is(Items.IRON_INGOT),
                    "Saída da fornalha trancada preservada: " + furnace.getItem(2));
            test.assertTrue(furnace.getItem(0).getCount() == 4 && furnace.getItem(0).is(Items.RAW_IRON),
                    "Entrada da fornalha trancada preservada: " + furnace.getItem(0));
            test.assertTrue(nilo.backpack().countItem(Items.IRON_INGOT) == 0,
                    "Nenhum lingote furtado da fornalha trancada");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_depot_revoked", timeoutTicks = 160)
    public void engineRefusesStoringWhenDepotPermissionRevoked(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var chestPos = new BlockPos(6, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var absChest = test.absolutePos(chestPos);
        var chest = (Container) test.getBlockEntity(chestPos);
        nilo.home.toggle(owner, absChest);
        nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, 4));
        owner.getAbilities().mayBuild = false;

        StoreInContainerTask[] ref = new StoreInContainerTask[1];
        test.assertTrue(nilo.runEngine(owner, actor -> {
            if (ref[0] != null && ref[0].isAccessDenied()) return WorkNote.DENIED;
            return nilo.home.verified(actor, absChest) == null ? WorkNote.DENIED : WorkNote.DELIVERED;
        }, mod -> ref[0] = new StoreInContainerTask(absChest, false, new ItemTarget(Items.DIAMOND, 4))),
                "Iniciar entrega com permissão revogada");

        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting(), "Encerrar ao detectar acesso negado");
            test.assertTrue(nilo.orders.note == WorkNote.DENIED, "Nota DENIED: " + nilo.orders.note);
            test.assertTrue(chest.countItem(Items.DIAMOND) == 0 && nilo.backpack().countItem(Items.DIAMOND) == 4,
                    "Baú e mochila intactos após recusa: baú=" + chest.countItem(Items.DIAMOND)
                            + " mochila=" + nilo.backpack().countItem(Items.DIAMOND));
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_lifecycle_repeat", timeoutTicks = 900)
    public void repeatedOrdersReleaseListenersRulesAndChunksCleanly(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var baritone = (Baritone) IBaritone.KEY.get(nilo);
        var extra = baritone.getExtraBaritoneSettings();
        var level = test.getLevel();
        var target = test.absolutePos(new BlockPos(10, 1, 5));
        int[] state = {0, 0, 0, 0, 0, 0, 0}; // step, subTick, baseListeners, baseBreak, basePlace, baseThrow, baseApi
        int[] baseChunks = {0};
        long[] baseHeap = {0};
        final int totalOrders = 30;
        var seq = test.startSequence();

        // Warm-up de 1 ordem para estabilizar caches estáticos.
        seq.thenExecute(() -> test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE,
                mod -> new IdleLifecycleTask()), "Warm-up"));
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            nilo.cancelOrder(owner);
            state[2] = countEventBusSubscribers();
            state[3] = extra.getBreakAvoiders().size();
            state[4] = extra.getPlaceAvoiders().size();
            state[5] = baritone.settings().acceptableThrowawayItems.get().size();
            state[6] = PlayerEngineController.staticAPIServices.size();
            baseChunks[0] = level.getForcedChunks().size();
            baseHeap[0] = usedHeapAfterGc();
        });

        for (int i = 0; i < totalOrders; i++) {
            final int idx = i;
            seq.thenExecute(() -> {
                if (idx % 3 == 0) {
                    nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new GetToBlockTask(target));
                } else {
                    nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask());
                }
            });
            // A cada 10 ordens roda 22 ticks para atravessar o ciclo de 20 ticks do ChunkLoadingTracker.
            seq.thenIdle(idx % 10 == 0 ? 22 : 2);
            seq.thenExecute(() -> {
                if (idx % 3 == 2) {
                    nilo.cancelOrder(owner);
                } else {
                    nilo.cancelOrder(owner);
                }
            });
        }

        seq.thenIdle(5);
        seq.thenExecute(() -> {
            int afterListeners = countEventBusSubscribers();
            int afterBreak = extra.getBreakAvoiders().size();
            int afterPlace = extra.getPlaceAvoiders().size();
            int afterThrow = baritone.settings().acceptableThrowawayItems.get().size();
            int afterApi = PlayerEngineController.staticAPIServices.size();
            int afterChunks = level.getForcedChunks().size();
            long afterHeap = usedHeapAfterGc();
            long deltaHeap = afterHeap - baseHeap[0];
            System.out.println("NILO_LIFECYCLE_BENCH orders=" + totalOrders
                    + " listeners=" + state[2] + "->" + afterListeners
                    + " breakAvoiders=" + state[3] + "->" + afterBreak
                    + " placeAvoiders=" + state[4] + "->" + afterPlace
                    + " throwaways=" + state[5] + "->" + afterThrow
                    + " apiServices=" + state[6] + "->" + afterApi
                    + " forcedChunks=" + baseChunks[0] + "->" + afterChunks
                    + " heapBytes=" + baseHeap[0] + "->" + afterHeap
                    + " deltaBytes=" + deltaHeap);
            test.assertFalse(nilo.hasWorkTicket(), "WorkTicket liberado após " + totalOrders + " ordens");
            test.assertTrue(afterListeners == state[2],
                    "Ouvintes retidos no EventBus: antes=" + state[2] + " depois=" + afterListeners);
            test.assertTrue(afterBreak == state[3],
                    "breakAvoiders retidos: antes=" + state[3] + " depois=" + afterBreak);
            test.assertTrue(afterPlace == state[4],
                    "placeAvoiders retidos: antes=" + state[4] + " depois=" + afterPlace);
            test.assertTrue(afterThrow == state[5],
                    "acceptableThrowawayItems cresceu: antes=" + state[5] + " depois=" + afterThrow);
            test.assertTrue(afterApi == state[6],
                    "staticAPIServices retidos: antes=" + state[6] + " depois=" + afterApi);
            test.assertTrue(afterChunks == baseChunks[0],
                    "Chunks forçados vazados: antes=" + baseChunks[0] + " depois=" + afterChunks);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_owner_no_retaliation", timeoutTicks = 120)
    public void ownerHitDoesNotTriggerRetaliation(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        nilo.setHealth(10.0F);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask()),
                "Iniciar ordem para testar não retaliação ao dono");
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            EventBus.publish(new PlayerDamageEvent(nilo, test.getLevel().damageSources().playerAttack(owner), 1.0F));
            EventBus.publish(new PlayerDamageEvent(nilo, test.getLevel().damageSources().playerAttack(owner), 1.0F));
        });
        seq.thenIdle(20);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem principal continua após golpe acidental do dono");
            String status = String.valueOf(nilo.engineStatus());
            test.assertFalse(status.contains("KillPlayerTask") || status.contains("Killing player"),
                    "Nilo não pode retaliar contra o próprio dono: " + status);
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_scan_bounded", timeoutTicks = 900)
    public void scannerPublishesBoundedIndependentResults(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var rare = new BlockPos(15, 1, 5);
        for (int x = 9; x <= 16; x++) for (int z = 1; z <= 10; z++) {
            test.setBlock(x, 1, z, Blocks.DIAMOND_BLOCK);
        }
        test.setBlock(rare, Blocks.EMERALD_BLOCK);
        var target = test.absolutePos(rare);
        PlayerEngineController[] ref = new PlayerEngineController[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> {
            ref[0] = c;
            return new IdleLifecycleTask();
        }), "Iniciar busca de região");
        var seq = test.startSequence();
        var results = new java.util.ArrayList<java.util.Map<?, ?>>();
        seq.thenWaitUntil(() -> {
            var scanner = ref[0].getBlockScanner();
            var map = regionalSnapshot(scanner);
            if (map.containsKey(Blocks.EMERALD_BLOCK)
                    && (results.isEmpty() || results.getLast() != map)) results.add(map);
            test.assertTrue(results.size() >= 2, "Aguardar publicação prioritária e final");
        });
        seq.thenExecute(() -> {
            for (var map : results) {
                test.assertTrue(map.values().stream().allMatch(v -> ((java.util.Set<?>) v).size() <= 40),
                        "Nenhum tipo pode exceder 40 posições na publicação");
                test.assertTrue(((java.util.Set<?>) map.get(Blocks.DIAMOND_BLOCK)).size() == 40,
                        "Preservar os 40 candidatos comuns");
            }
            var scanner = ref[0].getBlockScanner();
            test.assertTrue(scanner.getKnownLocations(Blocks.EMERALD_BLOCK).contains(target),
                    "Descobrir bloco raro além do raio local");
            test.setBlock(rare, Blocks.AIR);
            test.assertFalse(scanner.getKnownLocations(Blocks.EMERALD_BLOCK).contains(target), "Consulta obsoleta");
            scanner.reset();
            test.assertTrue(regionalSnapshot(scanner).isEmpty() && !scanner.anyFound(Blocks.DIAMOND_BLOCK),
                    "Limpar busca e resultados da geração anterior");
            test.assertTrue(results.getFirst().containsKey(Blocks.EMERALD_BLOCK), "A cópia anterior é independente");
            nilo.cancelOrder(owner);
            scanner.tick();
            test.assertTrue(regionalSnapshot(scanner).isEmpty(), "Controlador encerrado não publica");
        });
        seq.thenSucceed();
    }

    static java.util.Map<?, ?> regionalSnapshot(Object scanner) {
        try {
            var f = scanner.getClass().getDeclaredField("cachedScannedBlocks");
            f.setAccessible(true);
            return (java.util.Map<?, ?>) f.get(scanner);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_unload_order", timeoutTicks = 90)
    public void unloadBeforeRemovalReasonReleasesOnlyThisMission(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        int baseline = countEventBusSubscribers();
        var seq = test.startSequence();
        for (int i = 0; i < 3; i++) {
            seq.thenExecute(() -> test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> new IdleLifecycleTask()),
                    "Abrir missão antes de descarregar"));
            seq.thenIdle(4);
            seq.thenExecute(() -> {
                test.assertTrue(nilo.getRemovalReason() == null && countEventBusSubscribers() > baseline, "Controle ativo");
                nilo.onServerUnload(test.getLevel());
                nilo.onServerUnload(test.getLevel());
                test.assertTrue(!nilo.collecting() && countEventBusSubscribers() == baseline,
                        "Encerramento idempotente sem ouvintes residuais");
            });
        }
        seq.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_scanner_query", timeoutTicks = 120)
    public void scannerUsesRequestedOriginAndIgnoresRemovedBlocks(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var nearNilo = new BlockPos(4, 1, 5);
        var nearQuery = new BlockPos(11, 1, 5);
        test.setBlock(nearNilo, Blocks.LAPIS_BLOCK);
        test.setBlock(nearQuery, Blocks.LAPIS_BLOCK);
        var origin = Vec3.atCenterOf(test.absolutePos(nearQuery));
        PlayerEngineController[] controller = new PlayerEngineController[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> {
            controller[0] = mod;
            return new IdleLifecycleTask();
        }), "Iniciar leitura do scanner do motor");
        test.runAfterDelay(3, () -> {
            var scanner = controller[0].getBlockScanner();
            scanner.addBlock(Blocks.LAPIS_BLOCK, test.absolutePos(nearNilo));
            scanner.addBlock(Blocks.LAPIS_BLOCK, test.absolutePos(nearQuery));
            test.assertTrue(scanner.anyFoundWithinDistance(origin, 1.0, Blocks.LAPIS_BLOCK),
                    "Buscar dentro do raio a partir da posição informada");
            test.assertTrue(scanner.distanceToClosest(origin, Blocks.LAPIS_BLOCK) == 0.0,
                    "Medir a distância até o bloco junto à origem");
            test.setBlock(nearQuery, Blocks.AIR);
            test.assertFalse(scanner.getKnownLocationsIncludeUnreachable(Blocks.LAPIS_BLOCK)
                    .contains(test.absolutePos(nearQuery)), "Descartar bloco removido mesmo com registro em cache");
            test.assertFalse(scanner.anyFoundWithinDistance(origin, 1.0, Blocks.LAPIS_BLOCK),
                    "Refazer a consulta após a remoção");
            nilo.cancelOrder(owner);
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_equipment_slots", timeoutTicks = 120)
    public void equipmentSlotsPreserveBootsAndClearOffhandOnlyWithSpace(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        nilo.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        nilo.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.LEATHER_HORSE_ARMOR));
        test.assertTrue(nilo.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS),
                "O slot corporal não sobrescreve as botas");
        test.assertTrue(nilo.getItemBySlot(EquipmentSlot.BODY).is(Items.LEATHER_HORSE_ARMOR),
                "O slot corporal mantém a armadura separada");
        nilo.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        var bag = nilo.backpack();
        for (int i = 0; i < bag.getContainerSize(); i++) bag.setItem(i, new ItemStack(Items.COBBLESTONE));
        PlayerEngineController[] controller = new PlayerEngineController[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> {
            controller[0] = mod;
            return new IdleLifecycleTask();
        }), "Iniciar motor e sincronizar mochila");
        var slots = controller[0].getSlotHandler();
        var inventory = controller[0].getInventory();
        slots.forceEquipItemToOffhand(Items.AIR);
        test.assertTrue(nilo.getOffhandItem().is(Items.SHIELD),
                "Mochila cheia preserva escudo na mão secundária");
        inventory.setItem(12, ItemStack.EMPTY);
        slots.forceEquipItemToOffhand(Items.AIR);
        slots.forceEquipItemToOffhand(Items.AIR);
        test.assertTrue(nilo.getOffhandItem().isEmpty() && inventory.getItem(12).is(Items.SHIELD),
                "Guardar o escudo em uma vaga livre exatamente uma vez");
        nilo.cancelOrder(owner);
        test.assertTrue(bag.countItem(Items.SHIELD) == 1, "Sincronizar um escudo para a mochila");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_break_context", timeoutTicks = 120)
    public void engineBreakRechecksProtectionAndRefusesWithoutAnOrder(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var ore = new BlockPos(6, 1, 5);
        var absOre = test.absolutePos(ore);
        test.setBlock(ore, Blocks.IRON_ORE);
        var interaction = nilo.getInteractionManager();
        test.assertFalse(interaction.tryBreakBlock(absOre), "Sem ordem ainda não há autorização");
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask()),
                "Iniciar ordem com dono autorizado");

        var level = test.getLevel();
        var blockDrops = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previousDropsRule = blockDrops.get();
        try {
            blockDrops.set(false, level.getServer());
            test.assertFalse(interaction.tryBreakBlock(absOre), "Recusar quebra sem drops pela regra do mundo");
            test.assertBlockPresent(Blocks.IRON_ORE, ore);
        } finally {
            blockDrops.set(previousDropsRule, level.getServer());
        }

        var ownerId = owner.getUUID();
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> {
            if (player.getUUID().equals(ownerId) && pos.equals(absOre)) player.getAbilities().mayBuild = false;
            return true;
        });
        test.assertFalse(interaction.tryBreakBlock(absOre),
                "Revalidar permissão se um callback mudar as condições durante a quebra");
        test.assertBlockPresent(Blocks.IRON_ORE, ore);

        owner.getAbilities().mayBuild = true;
        nilo.cancelOrder(owner);
        test.assertFalse(interaction.tryBreakBlock(absOre), "Cancelar remove a autorização do motor");
        test.assertBlockPresent(Blocks.IRON_ORE, ore);
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_spawn_cap", timeoutTicks = 120)
    public void ambientSpawnerFillsOnlyTheRemainingMonsterSlot(GameTestHelper test) {
        floor(test);
        var nilo = companion(test, player(test));
        var level = test.getLevel();
        var origin = nilo.blockPosition();
        var area = new AABB(origin).inflate(96);
        var before = level.getEntities(nilo, area, entity -> entity instanceof Enemy && entity.isAlive());
        IntFunction<Mob> candidate = attempt -> {
            var zombie = EntityType.ZOMBIE.create(level);
            zombie.setNoAi(true);
            zombie.moveTo(nilo.getX() + 4, nilo.getY(), nilo.getZ());
            return zombie;
        };
        try {
            for (int i = before.size(); i < 27; i++) {
                test.assertTrue(level.addFreshEntity(candidate.apply(i)), "Completar população até 27 monstros");
            }
            int spawned = NiloAmbientSpawns.spawnNear(level, origin, 3, candidate);
            var after = level.getEntities(nilo, area, entity -> entity instanceof Enemy && entity.isAlive());
            test.assertTrue(spawned == 1 && after.size() == 28,
                    "Uma vaga restante deve produzir exatamente um monstro: " + spawned + ", total=" + after.size());
            test.assertTrue(NiloAmbientSpawns.spawnNear(level, origin, 3, candidate) == 0,
                    "Sem vaga, nenhuma nova tentativa pode inserir monstros");
        } finally {
            level.getEntities(nilo, area, entity -> entity instanceof Enemy && !before.contains(entity))
                    .forEach(net.minecraft.world.entity.Entity::discard);
        }
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_perm_clicked_block", timeoutTicks = 120)
    public void engineItemUseRefusesProtectedClickedBlockEvenWithOpenAdjacentBlock(GameTestHelper test) {
        floor(test);
        var owner = player(test);
        var nilo = companion(test, owner);
        var dirt = new BlockPos(6, 1, 5);
        var absDirt = test.absolutePos(dirt);
        test.setBlock(dirt, Blocks.GRASS_BLOCK);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, mod -> new IdleLifecycleTask()),
                "Iniciar ordem com dono autorizado");
        nilo.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SHOVEL));
        var interaction = nilo.getInteractionManager();
        var normalGuard = interaction.getPlaceGuard();
        interaction.setPlaceGuard(pos -> !pos.equals(absDirt) && normalGuard.test(pos));
        var hit = new BlockHitResult(Vec3.atCenterOf(absDirt).add(0, 0.5, 0), Direction.UP, absDirt, false);
        test.assertFalse(interaction.interactBlock(nilo, test.getLevel(),
                        nilo.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction(),
                "Uso da pá deve respeitar proteção no bloco clicado");
        test.assertBlockPresent(Blocks.GRASS_BLOCK, dirt);
        test.assertTrue(nilo.getMainHandItem().getDamageValue() == 0, "Pá não é gasta na tentativa recusada");

        interaction.setPlaceGuard(normalGuard);
        test.assertTrue(interaction.interactBlock(nilo, test.getLevel(),
                        nilo.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction(),
                "Uso autorizado chega à ação de fazer caminho de terra");
        test.assertBlockPresent(Blocks.DIRT_PATH, dirt);
        nilo.cancelOrder(owner);
        test.succeed();
    }

    private static int countEventBusSubscribers() {
        try {
            Field topicsField = EventBus.class.getDeclaredField("topics");
            topicsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Class<?>, List<Subscription<?>>> topics = (Map<Class<?>, List<Subscription<?>>>) topicsField.get(null);
            int total = 0;
            for (var list : topics.values()) {
                for (var sub : list) {
                    if (sub != null) total++;
                }
            }
            return total;
        } catch (ReflectiveOperationException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static long usedHeapAfterGc() {
        Runtime rt = Runtime.getRuntime();
        for (int i = 0; i < 3; i++) {
            System.gc();
            try {
                Thread.sleep(25);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        return rt.totalMemory() - rt.freeMemory();
    }

    private static final class IdleLifecycleTask extends Task {
        @Override protected void onStart() {}
        @Override protected Task onTick() { return null; }
        @Override protected void onStop(Task other) {}
        @Override protected boolean isEqual(Task other) { return other instanceof IdleLifecycleTask; }
        @Override protected String toDebugString() { return "idle_lifecycle"; }
    }

    private static void floor(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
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

    private static NiloEntity companion(GameTestHelper test, ServerPlayer owner) {
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }
}
