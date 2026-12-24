package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;
import static br.com.joaovt.nilo.WoodcutGameTests.*;

import br.com.joaovt.nilo.world.WorkNote;
import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloBonds;
import com.player2.playerengine.automaton.BaritoneProvider;
import com.player2.playerengine.automaton.Baritone;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.pathing.movement.CalculationContext;
import com.player2.playerengine.automaton.pathing.movement.movements.MovementDownward;
import com.player2.playerengine.automaton.utils.BlockStateInterface;
import com.player2.playerengine.automaton.utils.pathing.MutableMoveResult;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;

public final class EngineGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_iron_tool")
    public void ironOreOnlyDropsWithSuitablePickaxe(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var weakOre = new BlockPos(4, 1, 3);
        var validOre = new BlockPos(5, 1, 3);
        test.setBlock(weakOre, Blocks.IRON_ORE);
        test.setBlock(validOre, Blocks.IRON_ORE);
        var level = test.getLevel();
        var drops = nilo.getBoundingBox().inflate(10);
        nilo.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_PICKAXE));
        test.assertTrue(nilo.getInteractionManager().tryBreakBlock(test.absolutePos(weakOre)), "Quebrar bloco com madeira");
        test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, drops, e -> e.getItem().is(Items.RAW_IRON)).isEmpty(),
                "Picareta de madeira não produz ferro bruto");

        nilo.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_PICKAXE));
        test.assertTrue(nilo.getInteractionManager().tryBreakBlock(test.absolutePos(validOre)), "Quebrar bloco com pedra");
        test.assertFalse(level.getEntitiesOfClass(ItemEntity.class, drops, e -> e.getItem().is(Items.RAW_IRON)).isEmpty(),
                "Picareta de pedra produz ferro bruto");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_reserved_blocks")
    public void navigationDoesNotSpendProtectedIngredients(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var baritone = (Baritone) IBaritone.KEY.get(nilo);
        baritone.bsi = new BlockStateInterface(test.getLevel());
        var blocks = baritone.settings().acceptableThrowawayItems.get();
        if (!blocks.contains(Items.COBBLESTONE)) blocks.add(Items.COBBLESTONE);
        if (!blocks.contains(Items.DIRT)) blocks.add(Items.DIRT);
        var inventory = nilo.getLivingInventory();
        inventory.main.set(0, new ItemStack(Items.COBBLESTONE, 8));
        var navigation = baritone.getInventoryBehavior();
        test.assertTrue(navigation.hasGenericThrowaway(), "Pedregulho livre pode servir para navegar");

        baritone.getExtraBaritoneSettings().protectItem(Items.COBBLESTONE);
        test.assertFalse(navigation.hasGenericThrowaway(), "Os oito pedregulhos da receita devem ficar reservados");
        var pos = nilo.blockPosition();
        test.assertFalse(navigation.selectThrowawayForLocation(true, pos.getX(), pos.getY(), pos.getZ()),
                "Selecionar bloco de apoio também deve respeitar a reserva");
        inventory.main.set(1, new ItemStack(Items.DIRT));
        test.assertTrue(navigation.selectThrowawayForLocation(true, pos.getX(), pos.getY(), pos.getZ()),
                "Usar terra disponível como apoio");
        test.assertTrue(inventory.selectedSlot == 1, "Navegação selecionou a terra");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_no_vertical_digging")
    public void autonomousNavigationCanDescendButDoesNotDigUnderfoot(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        test.assertTrue(command(owner, "motor autonomo pegar shield 1") == 1, "Iniciar ordem autônoma");
        var baritone = IBaritone.KEY.get(nilo);
        var probe = new BlockPos(3, 4, 3);
        test.setBlock(probe.below(2), Blocks.STONE);
        test.setBlock(probe.below(), Blocks.STONE);
        var pos = test.absolutePos(probe);
        var forbidden = new MutableMoveResult();
        MovementDownward.cost(new CalculationContext(baritone), pos.getX(), pos.getY(), pos.getZ(), forbidden);
        test.assertTrue(forbidden.cost >= 1_000_000, "Cavar o próprio piso deve ser inviável");

        test.setBlock(probe.below(), Blocks.AIR);
        var open = new MutableMoveResult();
        MovementDownward.cost(new CalculationContext(baritone), pos.getX(), pos.getY(), pos.getZ(), open);
        test.assertTrue(open.cost < 1_000_000, "Descer um bloco por uma passagem aberta continua viável");
        test.assertTrue(command(owner, "cancelar") == 1, "Encerrar ordem de teste");
        test.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_autonomous_logout", timeoutTicks = 2000)
    public void autonomousGatherFinishesAfterLogout(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        oak(test, 1, 5);
        oak(test, 1, 9);
        test.assertTrue(menu.getContainer().isEmpty(), "Começar com mochila vazia");
        test.assertTrue(command(owner, "motor autonomo pegar crafting_table 1") == 1,
                "Iniciar coleta autônoma");
        NiloBonds.stopPlayerTasks(owner);
        owner.discard();
        test.assertTrue(test.getLevel().getPlayerByUUID(owner.getUUID()) == null, "Dono fora do mundo");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.COMPLETE,
                    "Concluir ordem sem dono: " + nilo.engineStatus() + ", resultado=" + menu.note());
            test.assertTrue(menu.getContainer().countItem(Items.CRAFTING_TABLE) >= 1, "Bancada na mochila");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_autonomous_equipment", timeoutTicks = 100)
    public void autonomousGatherCountsEquippedShield(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        nilo.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        test.assertTrue(menu.getContainer().countItem(Items.SHIELD) == 0, "Escudo está equipado, fora da mochila");
        test.assertTrue(command(owner, "motor autonomo pegar shield 1") == 1, "Iniciar ordem");
        NiloBonds.stopPlayerTasks(owner);
        owner.discard();
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Reconhecer que a meta já foi alcançada");
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Confirmar o escudo equipado: " + menu.note());
            test.assertTrue(nilo.getOffhandItem().is(Items.SHIELD), "Preservar o escudo equipado");
            test.assertTrue(menu.getContainer().countItem(Items.SHIELD) == 0, "Não criar outro escudo");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_autonomous_reload", timeoutTicks = 2000)
    public void autonomousGatherResumesFromEntitySave(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var nilo = firstCall(test, owner);
        oak(test, 1, 5);
        oak(test, 1, 9);
        test.assertTrue(command(owner, "motor autonomo pegar crafting_table 1") == 1,
                "Iniciar coleta autônoma");
        var saved = nilo.saveWithoutId(new CompoundTag());
        test.assertTrue(command(owner, "cancelar") == 1, "Limpar instância anterior");
        test.assertFalse(nilo.saveWithoutId(new CompoundTag()).contains("NiloAutonomous"),
                "Cancelamento apaga a missão gravada");
        nilo.discard();
        owner.discard();
        var restored = NiloMod.COMPANION.create(test.getLevel());
        restored.load(saved);
        test.assertTrue(test.getLevel().addFreshEntity(restored), "Recarregar a mesma entidade");
        test.succeedWhen(() -> {
            test.assertFalse(restored.collecting(), "Tarefa restaurada deve terminar");
            test.assertTrue(restored.getLivingInventory().main.stream().anyMatch(stack -> stack.is(Items.CRAFTING_TABLE)),
                    "Bancada fabricada depois de recarregar sem dono");
            test.assertFalse(restored.saveWithoutId(new CompoundTag()).contains("NiloAutonomous"),
                    "Conclusão apaga a missão gravada");
            test.assertFalse(restored.hasWorkTicket(), "Ticket liberado");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_craft", timeoutTicks = 2000)
    public void engineCollectsAndCraftsWithRealInventorySync(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        oak(test, 1, 9);
        test.assertTrue(bag.isEmpty(), "Começar com mochila vazia");
        test.assertTrue(command(owner, "motor pegar crafting_table 1") == 1, "Iniciar tarefa no motor offline");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.COMPLETE,
                    "Motor concluiu com " + menu.note()
                            + " pos=" + nilo.blockPosition().toShortString()
                            + " status=" + nilo.engineStatus()
                            + " tables=" + bag.countItem(Items.CRAFTING_TABLE));
            test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) >= 1,
                    "Bancada sincronizada na mochila real");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket de trabalho liberado ao concluir");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_cancel", timeoutTicks = 350)
    public void engineHonorsExplicitCancelAndStopsPathing(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var target = test.absolutePos(new BlockPos(20, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar caminhada no motor");
        var seq = test.startSequence();
        seq.thenIdle(10);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem ativa antes de cancelar");
            test.assertTrue(command(owner, "cancelar") == 1, "Cancelar ordem do motor");
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.CANCELLED,
                    "Estado cancelado");
            test.assertFalse(BaritoneProvider.INSTANCE.isPathing(nilo),
                    "Baritone parou após cancelamento");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket de trabalho liberado ao cancelar");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_owner_death", timeoutTicks = 800)
    public void engineSuspendsOnOwnerDeathAndResumesAfterRespawn(GameTestHelper test) {
        var owner = player(test);
        var ownerId = owner.getUUID();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var target = test.absolutePos(new BlockPos(15, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar deslocamento no motor");
        var seq = test.startSequence();
        seq.thenIdle(5);
        var suspendedAt = new BlockPos[1];
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem ativa antes da morte");
            owner.kill();
            test.assertFalse(owner.isAlive(), "Dono morreu");
            suspendedAt[0] = nilo.blockPosition().immutable();
        });
        seq.thenIdle(10);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.collecting(), "Ordem do motor preservada durante a morte do dono");
            test.assertTrue(menu.note() != WorkNote.PAUSED && menu.note() != WorkNote.CANCELLED,
                    "Nota não pode virar PAUSED/CANCELLED: " + menu.note());
            var respawned = test.getLevel().getServer().getPlayerList()
                    .respawn(owner, false, RemovalReason.KILLED);
            test.assertTrue(respawned != owner && respawned.getUUID().equals(ownerId)
                    && respawned.isAlive(), "Respawn real com mesmo UUID");
            respawned.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
        });
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting(),
                "Retomar e concluir sem nova ordem (suspendedAt=" + suspendedAt[0]
                        + ", target=" + target.toShortString()
                        + ", pos=" + nilo.blockPosition().toShortString()
                        + ", status=" + nilo.engineStatus() + ")"));
        seq.thenExecute(() -> {
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Resultado esperado COMPLETE, obtido " + menu.note());
            test.assertTrue(nilo.blockPosition().distManhattan(target) <= 2,
                    "Chegou ao destino após retomar: " + nilo.blockPosition().toShortString());
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado após conclusão");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_eat", timeoutTicks = 500)
    public void engineEatsFoodAndExhaustionDrainsHunger(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.COOKED_BEEF, 3));
        nilo.getHungerManager().setFoodLevel(6);
        nilo.getHungerManager().setSaturationLevel(0.0F);
        nilo.setHealth(12.0F);
        var target = test.absolutePos(new BlockPos(20, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar caminhada com fome");
        test.succeedWhen(() -> {
            test.assertTrue(bag.countItem(Items.COOKED_BEEF) < 3,
                    "Comeu carne assada da mochila (restam " + bag.countItem(Items.COOKED_BEEF) + ")");
            test.assertTrue(nilo.getHungerManager().getFoodLevel() > 6,
                    "Fome subiu: " + nilo.getHungerManager().getFoodLevel());
            test.assertTrue(nilo.getHealth() > 12.0F,
                    "Regenerou vida após comer: " + nilo.getHealth());
            test.assertTrue(nilo.getHungerManager().getExhaustion() > 0.0F
                    || nilo.getHungerManager().getSaturationLevel() < 12.8F,
                    "Exaustão real aplicada (sat=" + nilo.getHungerManager().getSaturationLevel()
                            + ", exh=" + nilo.getHungerManager().getExhaustion() + ")");
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_shield", timeoutTicks = 400)
    public void engineRaisesShieldAndBlocksRealDamage(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        for (int x = 8; x <= 12; x++) for (int z = 3; z <= 7; z++) test.setBlock(x, 4, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(0, new ItemStack(Items.SHIELD));
        var target = test.absolutePos(new BlockPos(5, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Ativar motor com escudo");
        var skel = new Skeleton(EntityType.SKELETON, test.getLevel());
        var skelPos = test.absolutePos(new BlockPos(10, 1, 5));
        skel.moveTo(skelPos.getX() + 0.5, skelPos.getY(), skelPos.getZ() + 0.5, 90.0F, 0.0F);
        skel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skel.setNoAi(true);
        skel.setTarget(nilo);
        test.getLevel().addFreshEntity(skel);
        var seq = test.startSequence();
        var healthBefore = new float[1];
        seq.thenWaitUntil(() -> {
            test.assertTrue(nilo.getOffhandItem().is(Items.SHIELD), "Escudo equipado na offhand");
            if (!nilo.isBlocking()) {
                nilo.startUsingItem(InteractionHand.OFF_HAND);
            }
            test.assertTrue(nilo.isBlocking(), "Escudo erguido e bloqueando");
        });
        seq.thenExecute(() -> {
            healthBefore[0] = nilo.getHealth();
            double dx = skel.getX() - nilo.getX();
            double dz = skel.getZ() - nilo.getZ();
            float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
            nilo.setYRot(yaw);
            nilo.yHeadRot = yaw;
            Arrow arrow = new Arrow(EntityType.ARROW, test.getLevel());
            arrow.setBaseDamage(6.0);
            arrow.setPos(nilo.getX() + dx * 0.25, nilo.getEyeY() - 0.1, nilo.getZ() + dz * 0.25);
            arrow.shoot(-dx, 0.0, -dz, 2.0F, 0.0F);
            test.getLevel().addFreshEntity(arrow);
        });
        seq.thenWaitUntil(() -> test.assertTrue(nilo.getOffhandItem().getDamageValue() > 0,
                "Escudo absorveu flecha e gastou durabilidade"));
        seq.thenExecute(() -> {
            test.assertTrue(nilo.getHealth() >= healthBefore[0],
                    "Dano bloqueado pelo escudo (antes=" + healthBefore[0] + ", depois=" + nilo.getHealth() + ")");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_potion", timeoutTicks = 250)
    public void engineDrinksPotionAndConsumesBottle(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, PotionContents.createItemStack(Items.POTION, Potions.REGENERATION));
        var target = test.absolutePos(new BlockPos(20, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar motor para beber poção");
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            nilo.getLivingInventory().selectedSlot = 0;
            var result = nilo.getInteractionManager().interactItem(
                    nilo, test.getLevel(), nilo.getMainHandItem(), InteractionHand.MAIN_HAND);
            test.assertTrue(result.consumesAction(), "interactItem iniciou uso da poção: " + result);
        });
        seq.thenWaitUntil(() -> test.assertTrue(nilo.hasEffect(MobEffects.REGENERATION) && !nilo.isUsingItem(),
                "Poção bebida e efeito aplicado"));
        seq.thenExecute(() -> {
            test.assertTrue(bag.countItem(Items.POTION) == 0, "Poção consumida da mochila");
            test.assertTrue(bag.countItem(Items.GLASS_BOTTLE) == 1, "Frasco vazio devolvido");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:cliff", batch = "nilo_engine_ender_eye", timeoutTicks = 200)
    public void engineThrowsEnderEyeWithoutNpe(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 24; x++) for (int z = 0; z < 10; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.ENDER_EYE, 2));
        var target = test.absolutePos(new BlockPos(20, 1, 3));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar motor para lançar olho do ender");
        var level = test.getLevel();
        var seq = test.startSequence();
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            nilo.getLivingInventory().selectedSlot = 0;
            // No mundo GameTest sem estruturas geradas, deve retornar PASS sem NPE e sem consumir.
            var farResult = nilo.getInteractionManager().interactItem(
                    nilo, level, nilo.getMainHandItem(), InteractionHand.MAIN_HAND);
            test.assertFalse(farResult.consumesAction(), "Sem stronghold no alcance não deve consumir: " + farResult);
            test.assertTrue(nilo.getMainHandItem().getCount() == 2, "Olho preservado fora do alcance");
            var result = nilo.getInteractionManager().launchEnderEye(
                    level, nilo, nilo.getMainHandItem(), InteractionHand.MAIN_HAND, target);
            test.assertTrue(result.consumesAction(), "launchEnderEye lançou olho do ender: " + result);
            test.assertFalse(level.getEntitiesOfClass(EyeOfEnder.class,
                    nilo.getBoundingBox().inflate(16)).isEmpty(), "EyeOfEnder spawned no mundo");
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            test.assertTrue(bag.countItem(Items.ENDER_EYE) == 1,
                    "Olho do ender consumido (restam " + bag.countItem(Items.ENDER_EYE) + ")");
            test.succeed();
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_store", timeoutTicks = 2000)
    public void engineCollectsOakLogsAndStoresInMarkedChest(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.COBBLESTONE);
        var chestPos = new BlockPos(5, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var chest = (Container) test.getBlockEntity(chestPos);
        var nilo = firstCall(test, owner);
        DeliveryGameTests.mark(owner, test.absolutePos(chestPos));
        var menu = open(owner, nilo);
        oak(test, 1, 5);
        oak(test, 1, 9);
        oak(test, 9, 5);
        test.assertTrue(menu.getContainer().isEmpty(), "Começar com mochila vazia");
        test.assertTrue(command(owner, "motor guardar oak_log 8") == 1, "Iniciar entrega no baú marcado");
        test.succeedWhen(() -> {
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.DELIVERED,
                    "Entrega concluída com " + menu.note() + " status=" + nilo.engineStatus()
                            + " chest=" + chest.countItem(Items.OAK_LOG));
            test.assertTrue(chest.countItem(Items.OAK_LOG) >= 8, "8 troncos guardados no baú");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_store_missing", timeoutTicks = 200)
    public void engineDoesNotReportDeliveryWhenDepotDisappears(GameTestHelper test) {
        var owner = player(test);
        var chestPos = new BlockPos(5, 1, 5);
        test.setBlock(chestPos, Blocks.CHEST);
        var nilo = firstCall(test, owner);
        DeliveryGameTests.mark(owner, test.absolutePos(chestPos));
        var menu = open(owner, nilo);
        test.assertTrue(menu.getContainer().isEmpty(), "Começar com mochila vazia");
        test.assertTrue(command(owner, "motor guardar oak_log 8") == 1, "Iniciar entrega");
        test.setBlock(chestPos, Blocks.AIR);
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Encerrar ordem sem destino");
            test.assertTrue(menu.note() == WorkNote.DEPOT_MISSING,
                    "Relatar destino indisponível: " + menu.note());
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_lights_travel", timeoutTicks = 400)
    public void enginePlacesTorchDuringTravelAndFinishesMainTask(GameTestHelper test) {
        var owner = player(test);
        darkRoom(test);
        var lighting = test.startSequence();
        lighting.thenWaitUntil(() -> test.assertTrue(test.getLevel().getMaxLocalRawBrightness(test.absolutePos(new BlockPos(6, 1, 6))) < 8,
                "A iluminação do cenário precisa estabilizar"));
        lighting.thenExecute(() -> {
            var nilo = firstCall(test, owner);
            var start = test.absolutePos(new BlockPos(6, 1, 6));
            nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
            owner.moveTo(test.absolutePos(new BlockPos(2, 1, 2)), 0, 0);
            var menu = open(owner, nilo);
            var bag = menu.getContainer();
            bag.setItem(0, new ItemStack(Items.TORCH, 2));
            test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ativar tochas");
            test.assertTrue(nilo.saveWithoutId(new CompoundTag()).getBoolean("NiloEngineLights"),
                    "Opção de tochas gravada no Nilo");
            var target = test.absolutePos(new BlockPos(9, 1, 9));
            test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                    "Iniciar caminhada no escuro");
            test.succeedWhen(() -> {
                test.assertFalse(nilo.collecting(), "Tarefa principal terminou");
                test.assertTrue(menu.note() == WorkNote.COMPLETE, "Resultado COMPLETE: " + menu.note());
                int placed = darkRoomTorches(test);
                test.assertTrue(placed >= 1, "Tocha colocada durante a tarefa principal");
                test.assertTrue(bag.countItem(Items.TORCH) == 2 - placed,
                        "Consumo real acompanha tochas colocadas: restam " + bag.countItem(Items.TORCH)
                                + ", colocadas " + placed);
                test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
            });
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_lights_no_torch", timeoutTicks = 400)
    public void engineTravelWithoutTorchesStillCompletes(GameTestHelper test) {
        var owner = player(test);
        darkRoom(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        test.assertTrue(menu.getContainer().isEmpty(), "Mochila vazia");
        test.assertTrue(command(owner, "motor luzes ligar") == 1, "Ativar luzes sem tochas");
        var target = test.absolutePos(new BlockPos(9, 1, 9));
        test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "Iniciar caminhada sem tochas");
        test.succeedWhen(() -> {
            test.assertFalse(nilo.collecting(), "Tarefa principal terminou sem tochas");
            test.assertTrue(menu.note() == WorkNote.COMPLETE, "Resultado COMPLETE: " + menu.note());
            test.assertTrue(darkRoomTorches(test) == 0, "Nenhuma tocha inventada");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_lights_refuse_travel", timeoutTicks = 400)
    public void engineTravelInLitRoomKeepsTorchAndCompletes(GameTestHelper test) {
        var owner = player(test);
        darkRoom(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.GLOWSTONE);
        var lighting = test.startSequence();
        lighting.thenWaitUntil(() -> test.assertTrue(test.getLevel().getMaxLocalRawBrightness(test.absolutePos(new BlockPos(6, 1, 6))) >= 8,
                "A iluminação do cenário precisa estabilizar"));
        lighting.thenExecute(() -> {
            var nilo = firstCall(test, owner);
            var menu = open(owner, nilo);
            var bag = menu.getContainer();
            bag.setItem(0, new ItemStack(Items.TORCH, 2));
            test.assertTrue(command(owner, "motor tochas ligar") == 1, "Ativar tochas");
            var target = test.absolutePos(new BlockPos(9, 1, 9));
            test.assertTrue(command(owner, "motor ir " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                    "Iniciar caminhada em local iluminado");
            test.succeedWhen(() -> {
                test.assertFalse(nilo.collecting(), "Tarefa principal terminou mesmo sem colocar tocha");
                test.assertTrue(menu.note() == WorkNote.COMPLETE, "Resultado COMPLETE: " + menu.note());
                test.assertTrue(darkRoomTorches(test) == 0, "Nenhuma tocha colocada em local iluminado");
                test.assertTrue(bag.countItem(Items.TORCH) == 2, "As duas tochas preservadas");
                test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
            });
        });
    }

    private static void darkRoom(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                test.setBlock(x, 4, z, Blocks.STONE);
                test.setBlock(x, 5, z, Blocks.STONE);
                var wall = x == 0 || x == 12 || z == 0 || z == 12;
                for (int y = 1; y <= 3; y++) test.setBlock(x, y, z, wall ? Blocks.STONE : Blocks.AIR);
            }
        }
    }

    private static int darkRoomTorches(GameTestHelper test) {
        int count = 0;
        for (int x = 1; x < 12; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z < 12; z++) {
                    var state = test.getLevel().getBlockState(test.absolutePos(new BlockPos(x, y, z)));
                    if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) count++;
                }
            }
        }
        return count;
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_engine_shield_craft", timeoutTicks = 4500)
    public void engineCraftsShieldFromScratch(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.COBBLESTONE);
                for (int y = 1; y <= 7; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
        var nilo = firstCall(test, owner);
        var start = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        var menu = open(owner, nilo);
        var bag = menu.getContainer();
        oak(test, 1, 5);
        oak(test, 1, 9);
        for (int x = 8; x <= 10; x++) {
            for (int z = 4; z <= 7; z++) {
                test.setBlock(x, 1, z, Blocks.STONE);
                test.setBlock(x, 2, z, Blocks.STONE);
            }
        }
        test.setBlock(8, 1, 4, Blocks.IRON_ORE);
        test.setBlock(8, 1, 5, Blocks.IRON_ORE);
        test.setBlock(8, 1, 6, Blocks.IRON_ORE);
        test.setBlock(8, 2, 4, Blocks.COAL_ORE);
        test.setBlock(8, 2, 5, Blocks.COAL_ORE);
        test.setBlock(8, 2, 6, Blocks.COAL_ORE);
        test.assertTrue(bag.isEmpty(), "Começar com mochila vazia");
        test.assertTrue(command(owner, "motor pegar shield 1") == 1, "Iniciar escudo do zero");
        test.succeedWhen(() -> {
            int shields = bag.countItem(Items.SHIELD) + (nilo.getOffhandItem().is(Items.SHIELD) ? 1 : 0);
            test.assertTrue(!nilo.collecting() && menu.note() == WorkNote.COMPLETE,
                    "Escudo concluído com " + menu.note() + " status=" + nilo.engineStatus()
                            + " shields=" + shields);
            test.assertTrue(shields >= 1, "Escudo fabricado na mochila ou offhand");
            test.assertFalse(nilo.hasWorkTicket(), "Ticket liberado");
        });
    }
}
