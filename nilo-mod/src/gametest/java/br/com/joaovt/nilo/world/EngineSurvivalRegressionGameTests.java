package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.base.Task;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

@SuppressWarnings("removal")
public final class EngineSurvivalRegressionGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "reg_last_bread", timeoutTicks = 180)
    public void lastBreadFeedsPausedMission(GameTestHelper test) {
        pausedMissionEats(test, 12, new ItemStack(Items.BREAD), 10);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_full_health_bread", timeoutTicks = 180)
    public void lastBreadResumesAtFullHealth(GameTestHelper test) {
        pausedMissionEats(test, 20, new ItemStack(Items.BREAD), 10);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_paused_carrot", timeoutTicks = 180)
    public void carrotResumesWhenInjured(GameTestHelper test) {
        pausedMissionEats(test, 12, new ItemStack(Items.CARROT), 8);
    }

    private void pausedMissionEats(GameTestHelper test, float health, ItemStack food, int expectedHunger) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.getHungerManager().setFoodLevel(5);
        nilo.setHealth(health);
        var task = new EngineTask(nilo, nilo.backpack(), AutonomousGather.enchantedKit(nilo), 42);
        nilo.work(task);
        nilo.pauseForNeedFood(task);
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> test.assertTrue(nilo.tickCount % 40 == 3 && nilo.hasPausedAutonomous(),
                "Pausa inicial da missão"));
        // Entrega após a consulta de retomada e antes da tentativa de cura do companheiro.
        sequence.thenExecute(() -> nilo.backpack().setItem(0, food));
        sequence.thenIdle(90);
        sequence.thenExecute(() -> {
            test.assertTrue(nilo.collecting() && !nilo.hasPausedAutonomous(), "A missão retomou");
            test.assertTrue(nilo.getHungerManager().getFoodLevel() == expectedHunger, "Nutrição confirmada uma vez");
            test.assertTrue(nilo.backpack().countItem(food.getItem()) == 0, "Consumiu o único alimento");
            test.assertTrue(nilo.getHealth() == health, "Aplicou apenas a refeição do motor");
            nilo.cancelOrder(owner);
        });
        sequence.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_companion", timeoutTicks = 70)
    public void companionStillHealsWithBread(GameTestHelper test) {
        var nilo = setup(test, test.makeMockServerPlayerInLevel());
        nilo.setHealth(12);
        nilo.backpack().setItem(0, new ItemStack(Items.BREAD, 2));
        test.startSequence().thenIdle(25).thenExecute(() -> {
            test.assertTrue(nilo.getHealth() == 16 && nilo.backpack().countItem(Items.BREAD) == 1,
                    "A refeição do companheiro livre ainda cura");
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_pickup_owner_dies", timeoutTicks = 130)
    public void menuTransferThenOwnerDies(GameTestHelper test) {
        menuTransferThenCollect(test, true, 0);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_pickup_owner_lives", timeoutTicks = 130)
    public void menuTransferWithOwnerAlive(GameTestHelper test) {
        menuTransferThenCollect(test, false, 0);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_pickup_partial", timeoutTicks = 130)
    public void partialPickupThenResume(GameTestHelper test) {
        menuTransferThenCollect(test, true, 63);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_pickup_full", timeoutTicks = 130)
    public void fullBackpackLeavesDropOnGround(GameTestHelper test) {
        menuTransferThenCollect(test, true, 64);
    }

    private void menuTransferThenCollect(GameTestHelper test, boolean killOwner, int existingDiamonds) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        if (existingDiamonds > 0) {
            nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, existingDiamonds));
            for (int slot = 1; slot < 35; slot++) nilo.backpack().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        var task = new EngineTask(owner, nilo, nilo.backpack(), actor -> WorkNote.COMPLETE, controller -> new Hold());
        nilo.work(task);
        var sequence = test.startSequence();
        sequence.thenIdle(5);
        sequence.thenExecute(() -> {
            owner.getInventory().setItem(9, new ItemStack(Items.OAK_LOG, 2));
            test.assertTrue(nilo.openControls(owner), "Abriu o menu");
            var menu = (NiloMenu) owner.containerMenu;
            test.assertTrue(menu.quickMoveStack(owner, NiloMenu.SIZE).getCount() == 2, "Moveu dois troncos pelo menu");
            owner.closeContainer();
            if (killOwner) owner.kill();
            var drop = new ItemEntity(test.getLevel(), nilo.getX(), nilo.getY(), nilo.getZ(), new ItemStack(Items.DIAMOND, 3));
            drop.setNoPickUpDelay();
            test.getLevel().addFreshEntity(drop);
        });
        var resumed = new ServerPlayer[]{owner};
        int expectedBag = Math.min(64, existingDiamonds + 3);
        sequence.thenIdle(4);
        sequence.thenExecute(() -> {
            test.assertTrue(task.suspended() == killOwner, "Suspensão de acordo com o estado do dono");
            assertPickupBalance(test, nilo, owner, expectedBag, existingDiamonds + 3);
            if (killOwner) {
                resumed[0] = test.getLevel().getServer().getPlayerList().respawn(owner, false, Entity.RemovalReason.KILLED);
                resumed[0].moveTo(test.absolutePos(new BlockPos(1, 1, 1)), 0, 0);
            }
        });
        sequence.thenIdle(8);
        sequence.thenExecute(() -> {
            test.assertTrue(!task.suspended(), "Retomou após recuperar o controle");
            assertPickupBalance(test, nilo, resumed[0], expectedBag, existingDiamonds + 3);
            nilo.cancelOrder(resumed[0]);
            test.assertTrue(!nilo.hasWorkTicket() && !nilo.collecting(), "Cancelamento liberou a tarefa e o ticket");
            assertPickupBalance(test, nilo, resumed[0], expectedBag, existingDiamonds + 3);
        });
        sequence.thenSucceed();
    }

    private void assertPickupBalance(GameTestHelper test, NiloEntity nilo, ServerPlayer owner, int expectedBag, int total) {
        int floor = test.getLevel().getEntitiesOfClass(ItemEntity.class, nilo.getBoundingBox().inflate(6)).stream()
                .filter(drop -> drop.getItem().is(Items.DIAMOND)).mapToInt(drop -> drop.getItem().getCount()).sum();
        int backpack = nilo.backpack().countItem(Items.DIAMOND);
        int mirror = EngineLights.countPlain(nilo.getLivingInventory(), Items.DIAMOND);
        test.assertTrue(floor + owner.getInventory().countItem(Items.DIAMOND) + backpack == total, "Conservou os diamantes");
        test.assertTrue(backpack == expectedBag && mirror == expectedBag && floor == total - expectedBag,
                "Coletou somente o que coube e sincronizou a mochila");
        test.assertTrue(nilo.backpack().countItem(Items.OAK_LOG) == 2, "Preservou a edição do menu");
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_shield_off", timeoutTicks = 180)
    public void defenseOffReleasesOwnedShieldPause(GameTestHelper test) {
        shieldThenEat(test, true);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_shield_control", timeoutTicks = 180)
    public void defenseStillLowersShieldWithoutThreat(GameTestHelper test) {
        shieldThenEat(test, false);
    }

    private void shieldThenEat(GameTestHelper test, boolean toggle) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.getLivingInventory().offHand.set(0, new ItemStack(Items.SHIELD));
        nilo.backpack().setItem(0, new ItemStack(Items.BREAD, 3));
        var controller = hold(test, owner, nilo);
        var skeleton = new Skeleton(EntityType.SKELETON, test.getLevel());
        skeleton.moveTo(nilo.getX() + 6, nilo.getY(), nilo.getZ(), 90, 0);
        skeleton.setNoAi(true);
        skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        skeleton.setTarget(nilo);
        test.getLevel().addFreshEntity(skeleton);
        skeleton.startUsingItem(InteractionHand.MAIN_HAND);

        var defense = controller.getMobDefenseChain();
        var settings = controller.getExtraBaritoneSettings();
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> test.assertTrue(defense.isShielding() && nilo.isBlocking(), "Escudo erguido pelo motor"));
        sequence.thenExecute(() -> {
            test.assertTrue(settings.isInteractionPaused(), "Escudo pausa interações");
            if (toggle) {
                settings.setInteractionPaused(true);
                test.assertTrue(command(owner, "defesa desligar") == 1, "Desligou defesa");
                test.assertTrue(!defense.isShielding() && !nilo.isUsingItem(), "Liberou o escudo imediatamente");
                test.assertTrue(settings.isInteractionPaused(), "Preservou a pausa de outra interação");
                settings.setInteractionPaused(false);
                test.assertTrue(!settings.isInteractionPaused(), "Removeu a pausa do escudo");
            }
            skeleton.discard();
            nilo.getHungerManager().setFoodLevel(5);
        });
        sequence.thenWaitUntil(() -> test.assertTrue(nilo.isUsingItem() && nilo.getUseItem().is(Items.BREAD), "Iniciou refeição"));
        sequence.thenExecute(() -> {
            if (toggle) {
                test.assertTrue(command(owner, "defesa desligar") == 1, "Repetiu o comando");
                test.assertTrue(nilo.isUsingItem() && settings.isInteractionPaused(), "Preservou a refeição em andamento");
                test.assertTrue(command(owner, "defesa ligar") == 1, "Reativou a defesa");
            }
        });
        sequence.thenIdle(40);
        sequence.thenExecute(() -> {
            test.assertTrue(!defense.isShielding() && !nilo.isBlocking(), "Manteve o escudo baixado");
            test.assertTrue(nilo.getHungerManager().getFoodLevel() > 5 && nilo.backpack().countItem(Items.BREAD) < 3,
                    "Comeu e recebeu nutrição");
            nilo.cancelOrder(owner);
        });
        sequence.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_puffer_only", timeoutTicks = 105)
    public void hungryNiloLeavesOnlyPufferfishUntouched(GameTestHelper test) {
        fishCase(test, false);
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_puffer_mix", timeoutTicks = 105)
    public void hungryNiloChoosesBreadOverPufferfish(GameTestHelper test) {
        fishCase(test, true);
    }

    private void fishCase(GameTestHelper test, boolean withBread) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.backpack().setItem(0, new ItemStack(Items.PUFFERFISH));
        nilo.backpack().setItem(1, new ItemStack(Items.POISONOUS_POTATO));
        if (withBread) nilo.backpack().setItem(2, new ItemStack(Items.BREAD, 3));
        nilo.getHungerManager().setFoodLevel(5);
        hold(test, owner, nilo);
        test.startSequence().thenIdle(48).thenExecute(() -> {
            test.assertTrue(nilo.backpack().countItem(Items.PUFFERFISH) == 1
                    && nilo.backpack().countItem(Items.POISONOUS_POTATO) == 1 && !nilo.hasEffect(MobEffects.POISON),
                    "Preservou os alimentos nocivos");
            test.assertTrue(nilo.getHungerManager().getFoodLevel() == (withBread ? 10 : 5)
                    && nilo.backpack().countItem(Items.BREAD) == (withBread ? 2 : 0),
                    "Nutrição confirma a escolha da comida segura");
            nilo.cancelOrder(owner);
        }).thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "reg_food_components", timeoutTicks = 105)
    public void poisonOnOtherwiseEdibleStackIsRespected(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        var poisonousBread = new ItemStack(Items.BREAD);
        var pufferfish = new ItemStack(Items.PUFFERFISH);
        poisonousBread.set(DataComponents.FOOD, pufferfish.get(DataComponents.FOOD));
        nilo.backpack().setItem(0, poisonousBread);
        nilo.backpack().setItem(12, new ItemStack(Items.BREAD));
        nilo.getHungerManager().setFoodLevel(5);
        hold(test, owner, nilo);
        test.startSequence().thenIdle(48).thenExecute(() -> {
            var remaining = nilo.backpack().getItems().stream().filter(stack -> stack.is(Items.BREAD)).toList();
            test.assertTrue(remaining.size() == 1 && ItemStack.matches(remaining.getFirst(), poisonousBread),
                    "Escolheu a pilha com componentes seguros");
            test.assertTrue(nilo.getHungerManager().getFoodLevel() == 10 && !nilo.hasEffect(MobEffects.POISON),
                    "A refeição deu somente a nutrição do pão");
            nilo.cancelOrder(owner);
        }).thenSucceed();
    }

    private PlayerEngineController hold(GameTestHelper test, ServerPlayer owner, NiloEntity nilo) {
        var controller = new PlayerEngineController[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, engine -> {
            controller[0] = engine;
            return new Hold();
        }), "Iniciou missão de teste");
        return controller[0];
    }

    private NiloEntity setup(GameTestHelper test, ServerPlayer owner) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y < 5; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }

    private static final class Hold extends Task {
        @Override protected void onStart() {}
        @Override protected Task onTick() { return null; }
        @Override protected void onStop(Task next) {}
        @Override protected boolean isEqual(Task other) { return other == this; }
        @Override protected String toDebugString() { return "Hold"; }
    }
}
