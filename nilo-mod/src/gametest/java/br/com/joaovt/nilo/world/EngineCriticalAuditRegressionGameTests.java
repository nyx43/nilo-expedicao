package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.CraftInInventoryTask;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.container.SmeltInSmokerTask;
import com.player2.playerengine.util.CraftingRecipe;
import com.player2.playerengine.util.ItemTarget;
import com.player2.playerengine.util.RecipeTarget;
import com.player2.playerengine.util.SmeltTarget;
import com.player2.playerengine.util.slots.Slot;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.AABB;

/** Regressões de defeitos críticos confirmados na revisão geral da base 1.1A (C1–C6). */
@SuppressWarnings("removal")
public final class EngineCriticalAuditRegressionGameTests implements FabricGameTest {

    // C1: comer o último pão de fome 9 -> 14 (< 15) não pode gerar NPE em FoodChain.needsToEat().
    @GameTest(template = "nilo_tests:grove", batch = "audit_c1_last_bread_npe", timeoutTicks = 120)
    public void lastBreadAtHungerNineDoesNotCrashOnNextTick(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.setHealth(20.0F);
        nilo.getHungerManager().setFoodLevel(9);
        nilo.backpack().setItem(0, new ItemStack(Items.BREAD, 1));
        hold(test, owner, nilo);
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(
                nilo.getHungerManager().getFoodLevel() == 14 && nilo.backpack().countItem(Items.BREAD) == 0,
                "Nilo consumiu o único pão e ficou com fome 14"));
        seq.thenIdle(15);
        seq.thenExecute(() -> {
            test.assertTrue(nilo.isAlive() && nilo.collecting(), "Permaneceu vivo e sem NPE nos ticks seguintes");
            nilo.cancelOrder(owner);
        });
        seq.thenSucceed();
    }

    // C2: armadura de diamante equipada deve poder ser melhorada para netherita sem loop infinito.
    @GameTest(template = "nilo_tests:grove", batch = "audit_c2_smithing_equipped_armor", timeoutTicks = 180)
    public void equippedDiamondArmorUpgradesToNetheriteInSmithingTable(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        test.setBlock(new BlockPos(6, 1, 5), Blocks.SMITHING_TABLE);
        ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chest.set(DataComponents.CUSTOM_NAME, Component.literal("Peitoral do Nilo"));
        chest.setDamageValue(23);
        chest.enchant(test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.PROTECTION), 2);
        nilo.setItemSlot(EquipmentSlot.CHEST, chest.copy());
        nilo.backpack().setItem(0, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2));
        nilo.backpack().setItem(1, new ItemStack(Items.NETHERITE_INGOT, 2));

        test.assertTrue(command(owner, "motor pegar netherite_chestplate 1") == 1,
                "Inicia melhoria de armadura equipada");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE,
                "Ordem de melhoria da armadura equipada concluiu"));
        seq.thenExecute(() -> {
            ItemStack equipped = nilo.getItemBySlot(EquipmentSlot.CHEST);
            ItemStack inBag = nilo.backpack().getItems().stream()
                    .filter(s -> s.is(Items.NETHERITE_CHESTPLATE)).findFirst().orElse(ItemStack.EMPTY);
            ItemStack upgraded = equipped.is(Items.NETHERITE_CHESTPLATE) ? equipped : inBag;
            test.assertTrue(upgraded.is(Items.NETHERITE_CHESTPLATE), "Peitoral virou netherita");
            test.assertTrue(upgraded.getDamageValue() == 23 && upgraded.isEnchanted()
                            && "Peitoral do Nilo".equals(upgraded.getHoverName().getString()),
                    "Preservou dano, encantamento e nome customizado");
            test.assertTrue(nilo.backpack().countItem(Items.DIAMOND_CHESTPLATE) == 0
                            && !nilo.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE),
                    "Consumiu exatamente o peitoral de diamante");
            test.assertTrue(nilo.backpack().countItem(Items.NETHERITE_INGOT) == 1
                            && nilo.backpack().countItem(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE) == 1,
                    "Consumiu exatamente um lingote e um molde");
        });
        seq.thenSucceed();
    }

    // C3: pausas de interação em AdditionalBaritoneSettings não podem vazar entre missões na mesma entidade.
    @GameTest(template = "nilo_tests:grove", batch = "audit_c3_pause_leak", timeoutTicks = 120)
    public void interactionPauseClearedAcrossMissionCancelAndRestart(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        var ctrl1 = hold(test, owner, nilo);
        var token = new Object();
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            ctrl1.getExtraBaritoneSettings().setInteractionPaused(true);
            ctrl1.getExtraBaritoneSettings().setInteractionPaused(token, true);
            test.assertTrue(ctrl1.getExtraBaritoneSettings().isInteractionPaused(), "Pausa ativa antes do cancelamento");
            nilo.cancelOrder(owner);
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            var ctrl2 = hold(test, owner, nilo);
            test.assertTrue(!ctrl2.getExtraBaritoneSettings().isInteractionPaused(),
                    "Nova missão na mesma entidade não herda pausa vazada");
            nilo.cancelOrder(owner);
        });
        seq.thenSucceed();
    }

    // C4: item segurado em SlotHandler.cursorStack deve ser devolvido/dropado ao encerrar a missão.
    @GameTest(template = "nilo_tests:grove", batch = "audit_c4_cursor_stack", timeoutTicks = 120)
    public void cursorStackItemPreservedOnMissionCancel(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.backpack().setItem(0, new ItemStack(Items.DIAMOND, 3));
        var ctrl = hold(test, owner, nilo);
        var seq = test.startSequence();
        seq.thenIdle(3);
        seq.thenExecute(() -> {
            ctrl.getSlotHandler().clickSlot(new Slot(nilo.getLivingInventory().main, 0), 0, ClickType.PICKUP);
            test.assertTrue(ctrl.getSlotHandler().getCursorStack().is(Items.DIAMOND)
                            && ctrl.getSlotHandler().getCursorStack().getCount() == 3,
                    "Três diamantes no cursor do SlotHandler");
            nilo.cancelOrder(owner);
        });
        seq.thenIdle(2);
        seq.thenExecute(() -> {
            int inBag = nilo.backpack().countItem(Items.DIAMOND);
            int onFloor = countFloor(test, nilo, Items.DIAMOND);
            test.assertTrue(inBag + onFloor == 3,
                    "Conservou os três diamantes ao cancelar (mochila=" + inBag + ", chao=" + onFloor + ")");
            test.assertTrue(ctrl.getSlotHandler().getCursorStack().isEmpty(), "Cursor limpo após parada");
            cleanDrops(test, nilo);
        });
        seq.thenSucceed();
    }

    // C5: inserção parcial em CraftInInventoryTask não pode apagar excedente quando a mochila enche.
    @GameTest(template = "nilo_tests:grove", batch = "audit_c5_partial_craft", timeoutTicks = 150)
    public void partialCraftPreservesOverflowInsteadOfDeletingItems(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        nilo.backpack().setItem(0, new ItemStack(Items.OAK_PLANKS, 63));
        nilo.backpack().setItem(1, new ItemStack(Items.OAK_LOG, 2));
        for (int s = 2; s < nilo.backpack().getContainerSize(); s++) {
            nilo.backpack().setItem(s, new ItemStack(Items.STONE, 64));
        }
        var recipe = CraftingRecipe.newShapedRecipe("oak_planks_partial",
                new ItemTarget[]{new ItemTarget(Items.OAK_LOG, 1), ItemTarget.EMPTY, ItemTarget.EMPTY, ItemTarget.EMPTY}, 4);
        var craft = new CraftInInventoryTask(new RecipeTarget(Items.OAK_PLANKS, 64, recipe), false, false);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> craft), "Inicia fabricação com 1 vaga na pilha");
        var seq = test.startSequence();
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting(), "Fabricação parcial concluiu"));
        seq.thenExecute(() -> {
            int inBag = nilo.backpack().countItem(Items.OAK_PLANKS);
            int onFloor = countFloor(test, nilo, Items.OAK_PLANKS);
            int logs = nilo.backpack().countItem(Items.OAK_LOG);
            test.assertTrue(logs == 1, "Consumiu exatamente um tronco (restantes=" + logs + ")");
            test.assertTrue(inBag == 64 && onFloor == 3,
                    "Conservou 64 tábuas na mochila e 3 no chão (mochila=" + inBag + ", chao=" + onFloor + ")");
            cleanDrops(test, nilo);
        });
        seq.thenSucceed();
    }

    // C6: SmeltInSmokerTask respeita canAccessFurnace e conserva excedente em retirada parcial.
    @GameTest(template = "nilo_tests:grove", batch = "audit_c6_smoker", timeoutTicks = 160)
    public void smokerRespectsAccessGuardAndPreservesPartialWithdrawal(GameTestHelper test) {
        var owner = test.makeMockServerPlayerInLevel();
        var nilo = setup(test, owner);
        BlockPos smokerRel = new BlockPos(6, 1, 5);
        test.setBlock(smokerRel, Blocks.SMOKER);
        BlockPos smokerAbs = test.absolutePos(smokerRel);
        var smoker = (AbstractFurnaceBlockEntity) test.getLevel().getBlockEntity(smokerAbs);
        smoker.setItem(2, new ItemStack(Items.COOKED_BEEF, 5));
        // Trava o defumador para que HomeBase.canAccessFurnace(owner) retorne false.
        var lockTag = smoker.saveWithoutMetadata(test.getLevel().registryAccess());
        lockTag.putString("Lock", "chave_terceiro");
        smoker.loadWithComponents(lockTag, test.getLevel().registryAccess());
        test.assertTrue(!HomeBase.canAccessFurnace(test.getLevel(), owner, smokerAbs),
                "Defumador trancado deve ser negado por canAccessFurnace");

        // Parte A: defumador não autorizado deve permanecer intocado.
        var taskLocked = new SmeltInSmokerTask(new SmeltTarget(
                new ItemTarget(Items.COOKED_BEEF, 1), new ItemTarget(Items.BEEF, 1)));
        nilo.backpack().setItem(0, new ItemStack(Items.BEEF, 1));
        nilo.backpack().setItem(1, new ItemStack(Items.COAL, 1));
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> taskLocked), "Inicia SmeltInSmokerTask");
        var seq = test.startSequence();
        seq.thenIdle(15);
        seq.thenExecute(() -> {
            test.assertTrue(smoker.getItem(2).getCount() == 5 && nilo.backpack().countItem(Items.COOKED_BEEF) == 0,
                    "Defumador não autorizado não foi saqueado");
            nilo.cancelOrder(owner);

            // Parte B: destrava o defumador, traz o Nilo para perto e deixa espaço só para 1 bife.
            var unlockTag = smoker.saveWithoutMetadata(test.getLevel().registryAccess());
            unlockTag.remove("Lock");
            smoker.loadWithComponents(unlockTag, test.getLevel().registryAccess());
            test.assertTrue(HomeBase.canAccessFurnace(test.getLevel(), owner, smokerAbs),
                    "Defumador destravado agora é autorizado");
            var stand = test.absolutePos(new BlockPos(5, 1, 5));
            nilo.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0, 0);
            nilo.backpack().setItem(0, new ItemStack(Items.COOKED_BEEF, 63));
            nilo.backpack().setItem(1, new ItemStack(Items.BEEF, 1));
            nilo.backpack().setItem(2, new ItemStack(Items.COAL, 8));
            for (int s = 3; s < nilo.backpack().getContainerSize(); s++) {
                nilo.backpack().setItem(s, new ItemStack(Items.STONE, 64));
            }
            var taskPartial = new SmeltInSmokerTask(new SmeltTarget(
                    new ItemTarget(Items.COOKED_BEEF, 64), new ItemTarget(Items.BEEF, 1)));
            test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> taskPartial),
                    "Inicia retirada parcial no defumador autorizado");
        });
        seq.thenWaitUntil(() -> test.assertTrue(!nilo.collecting(), "Retirada parcial do defumador concluiu"));
        seq.thenExecute(() -> {
            int inBag = nilo.backpack().countItem(Items.COOKED_BEEF);
            int inSmoker = smoker.getItem(2).getCount();
            test.assertTrue(inBag == 64 && inSmoker == 4,
                    "Conservou 64 na mochila e 4 restantes no defumador (mochila=" + inBag + ", defumador=" + inSmoker + ")");
        });
        seq.thenSucceed();
    }

    private static PlayerEngineController hold(GameTestHelper test, ServerPlayer owner, NiloEntity nilo) {
        var ref = new PlayerEngineController[1];
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, c -> {
            ref[0] = c;
            return new Hold();
        }), "Inicia Hold");
        return ref[0];
    }

    private static NiloEntity setup(GameTestHelper test, ServerPlayer owner) {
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

    private static int countFloor(GameTestHelper test, NiloEntity nilo, net.minecraft.world.item.Item item) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, nilo.getBoundingBox().inflate(6.0)).stream()
                .filter(e -> e.isAlive() && e.getItem().is(item))
                .mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void cleanDrops(GameTestHelper test, NiloEntity nilo) {
        test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(nilo.blockPosition()).inflate(8.0))
                .forEach(ItemEntity::discard);
    }

    private static final class Hold extends Task {
        @Override protected void onStart() {}
        @Override protected Task onTick() { return null; }
        @Override protected void onStop(Task next) {}
        @Override protected boolean isEqual(Task other) { return other == this; }
        @Override protected String toDebugString() { return "Hold"; }
    }
}
