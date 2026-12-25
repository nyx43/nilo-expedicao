package br.com.joaovt.nilo.world;

import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.base.Task;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

public final class EngineSmithingGameTests implements FabricGameTest {
    private static final BlockPos TABLE = new BlockPos(6, 1, 5);
    private static final String DENY_TAG = "nilo_test_deny_smithing";
    private static final String WATCH_TAG = "nilo_test_watch_smithing";
    private static final String ATTEMPT_TAG = "nilo_test_smithing_attempt";
    private static final ResourceLocation VANILLA_RECIPE = ResourceLocation.withDefaultNamespace("netherite_pickaxe_smithing");

    static {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player.getTags().contains(WATCH_TAG) && level.getBlockState(hit.getBlockPos()).is(Blocks.SMITHING_TABLE)) {
                player.addTag(ATTEMPT_TAG);
                if (player.getTags().contains(DENY_TAG)) return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_smithing_vanilla", timeoutTicks = 150)
    public void smithingMatchesVanillaWithAFullBackpack(GameTestHelper test) {
        var scenario = setup(test);
        for (int slot = 3; slot < scenario.nilo.backpack().getContainerSize(); slot++) {
            scenario.nilo.backpack().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        ItemStack expected = vanillaOutput(test, scenario);
        test.assertTrue(expected.is(Items.NETHERITE_PICKAXE) && expected.getDamageValue() == 37 && expected.isEnchanted(),
                "O controle vanilla precisa melhorar a ferramenta danificada e encantada.");
        startOrder(test, scenario);
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> assertResult(test, scenario, expected));
        sequence.thenExecute(() -> test.assertTrue(
                scenario.nilo.backpack().countItem(Items.COBBLESTONE) == 33 * 64,
                "A ferraria não deve deslocar os outros itens de uma mochila cheia."));
        sequence.thenWaitUntil(() -> test.assertTrue(!scenario.nilo.collecting()
                && scenario.nilo.orders.note == WorkNote.COMPLETE, "A primeira ordem deve terminar como concluída."));
        sequence.thenExecute(() -> test.assertTrue(command(scenario.owner, "motor pegar netherite_pickaxe 1") == 1,
                "A repetição da ordem deve iniciar depois de a primeira terminar."));
        sequence.thenWaitUntil(() -> test.assertTrue(!scenario.nilo.collecting()
                && scenario.nilo.orders.note == WorkNote.COMPLETE, "A ordem repetida deve terminar como concluída."));
        sequence.thenExecute(() -> assertResult(test, scenario, expected));
        sequence.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_smithing_veto", timeoutTicks = 160)
    public void smithingVetoPreservesIngredientsAndParentProtection(GameTestHelper test) {
        var scenario = setup(test);
        ItemStack expected = vanillaOutput(test, scenario);
        scenario.owner.addTag(WATCH_TAG);
        scenario.owner.addTag(DENY_TAG);
        var parent = new SmithingParent();
        test.assertTrue(scenario.nilo.runEngine(scenario.owner, WorkNote.COMPLETE, controller -> parent),
                "A tarefa composta deve iniciar.");
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> test.assertTrue(scenario.owner.getTags().contains(ATTEMPT_TAG),
                "O callback de proteção precisa receber a tentativa real."));
        sequence.thenExecute(() -> {
            assertOriginal(test, scenario);
            test.assertTrue(parent.controller.getBehaviour().isProtected(Items.SMITHING_TABLE),
                    "A primeira tentativa deve proteger a mesa na camada da tarefa filha.");
            parent.paused = true;
        });
        sequence.thenIdle(5);
        sequence.thenExecute(() -> {
            test.assertTrue(parent.controller.getBehaviour().isProtected(Items.EMERALD),
                    "Ao interromper a filha, a camada de proteção da tarefa pai deve permanecer.");
            test.assertTrue(!parent.controller.getBehaviour().isProtected(Items.SMITHING_TABLE),
                    "Ao interromper a filha, a mesa deixa de ser protegida por ela.");
            assertOriginal(test, scenario);
            scenario.owner.removeTag(DENY_TAG);
            parent.paused = false;
        });
        sequence.thenWaitUntil(() -> assertResult(test, scenario, expected));
        sequence.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_smithing_capacity", timeoutTicks = 150)
    public void smithingResumesWhenTheResultHasSpace(GameTestHelper test) {
        var scenario = setup(test);
        var bag = scenario.nilo.backpack();
        var offHand = scenario.nilo.getLivingInventory().offHand;
        offHand.set(0, scenario.original.copy());
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            if (slot != 1 && slot != 2) bag.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        ItemStack expected = vanillaOutput(test, scenario);
        scenario.owner.addTag(WATCH_TAG);
        startOrder(test, scenario);
        var sequence = test.startSequence();
        sequence.thenWaitUntil(() -> test.assertTrue(scenario.owner.getTags().contains(ATTEMPT_TAG),
                "A ordem com mochila cheia precisa tentar usar a mesa."));
        sequence.thenIdle(8);
        sequence.thenExecute(() -> {
            test.assertTrue(ItemStack.matches(scenario.original, offHand.getFirst())
                    && bag.countItem(Items.NETHERITE_PICKAXE) == 0
                    && bag.countItem(Items.NETHERITE_INGOT) == 3
                    && bag.countItem(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE) == 3,
                    "Sem espaço para a saída, a ferraria não deve consumir nenhum insumo.");
            bag.setItem(0, ItemStack.EMPTY);
        });
        sequence.thenWaitUntil(() -> assertResult(test, scenario, expected));
        sequence.thenExecute(() -> test.assertTrue(offHand.getFirst().isEmpty(), "A base da mão secundária deve ser consumida."));
        sequence.thenSucceed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_smithing_recipe_override", timeoutTicks = 170)
    public void smithingUsesTheCurrentRecipeAndWaitsWhenItIsMissing(GameTestHelper test) {
        var scenario = setup(test);
        var recipes = test.getLevel().getRecipeManager();
        var original = List.copyOf(recipes.getOrderedRecipes());
        test.assertTrue(recipes.byKey(VANILLA_RECIPE).isPresent(), "A receita vanilla precisa estar ativa no início.");
        var withoutUpgrade = new ArrayList<>(original);
        withoutUpgrade.removeIf(recipe -> recipe.id().equals(VANILLA_RECIPE));

        ItemStack changedOutput = new ItemStack(Items.NETHERITE_PICKAXE);
        changedOutput.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Receita ativa do servidor"))));
        var changed = new RecipeHolder<>(VANILLA_RECIPE, new SmithingTransformRecipe(
                Ingredient.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), Ingredient.of(Items.DIAMOND_PICKAXE),
                Ingredient.of(Items.NETHERITE_INGOT), changedOutput));
        var withChangedRecipe = new ArrayList<RecipeHolder<?>>(withoutUpgrade);
        withChangedRecipe.add(changed);

        // A janela de alteração fica neste lote. A restauração acontece antes das asserções.
        scenario.owner.addTag(WATCH_TAG);
        startOrder(test, scenario);
        recipes.replaceRecipes(withoutUpgrade);
        boolean[] attemptedWithNoRecipe = {false};
        ItemStack[] missingResult = {ItemStack.EMPTY};
        int[] remaining = new int[2];
        test.runAfterDelay(20, () -> {
            attemptedWithNoRecipe[0] = scenario.owner.getTags().contains(ATTEMPT_TAG);
            missingResult[0] = scenario.nilo.backpack().getItem(0).copy();
            remaining[0] = scenario.nilo.backpack().countItem(Items.NETHERITE_INGOT);
            remaining[1] = scenario.nilo.backpack().countItem(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
            recipes.replaceRecipes(withChangedRecipe);
        });
        ItemStack[] expected = {ItemStack.EMPTY};
        test.runAfterDelay(21, () -> expected[0] = vanillaOutput(test, scenario));
        var sequence = test.startSequence();
        sequence.thenIdle(65);
        sequence.thenExecute(() -> {
            recipes.replaceRecipes(original);
            test.assertTrue(attemptedWithNoRecipe[0], "A ordem precisa alcançar a mesa enquanto a receita está ausente.");
            test.assertTrue(ItemStack.matches(scenario.original, missingResult[0])
                    && remaining[0] == 3 && remaining[1] == 3,
                    "A receita ausente precisa preservar a entrada e os materiais.");
            test.assertTrue(expected[0].has(DataComponents.LORE), "O controle vanilla deve enxergar a receita alterada.");
            assertResult(test, scenario, expected[0]);
        });
        sequence.thenSucceed();
    }

    private static void startOrder(GameTestHelper test, Scenario scenario) {
        test.assertTrue(command(scenario.owner, "motor pegar netherite_pickaxe 1") == 1, "A ordem de ferraria deve iniciar.");
    }

    private static ItemStack vanillaOutput(GameTestHelper test, Scenario scenario) {
        var menu = new SmithingMenu(0, scenario.owner.getInventory(),
                ContainerLevelAccess.create(test.getLevel(), test.absolutePos(TABLE)));
        menu.getSlot(0).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 3));
        menu.getSlot(1).set(scenario.original.copy());
        menu.getSlot(2).set(new ItemStack(Items.NETHERITE_INGOT, 3));
        return menu.getSlot(3).getItem().copy();
    }

    private static void assertResult(GameTestHelper test, Scenario scenario, ItemStack expected) {
        var bag = scenario.nilo.backpack();
        var result = bag.getItems().stream().filter(stack -> stack.is(Items.NETHERITE_PICKAXE))
                .findFirst().orElse(ItemStack.EMPTY);
        test.assertTrue(ItemStack.matches(expected, result) && bag.countItem(Items.NETHERITE_PICKAXE) == 1,
                "A mochila deve receber exatamente a saída da mesa vanilla.");
        test.assertTrue(bag.countItem(Items.DIAMOND_PICKAXE) == 0
                && bag.countItem(Items.NETHERITE_INGOT) == 2
                && bag.countItem(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE) == 2,
                "A melhoria deve consumir uma base, um molde e uma barra exatamente uma vez.");
    }

    private static void assertOriginal(GameTestHelper test, Scenario scenario) {
        var bag = scenario.nilo.backpack();
        test.assertTrue(ItemStack.matches(scenario.original, bag.getItem(0))
                && bag.countItem(Items.NETHERITE_PICKAXE) == 0
                && bag.countItem(Items.NETHERITE_INGOT) == 3
                && bag.countItem(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE) == 3,
                "A ferraria recusada deve preservar a ferramenta, o molde e a barra.");
    }

    @SuppressWarnings("removal")
    private static Scenario setup(GameTestHelper test) {
        for (int x = 0; x < 13; x++) {
            for (int z = 0; z < 13; z++) {
                test.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y < 5; y++) test.setBlock(x, y, z, Blocks.AIR);
            }
        }
        test.setBlock(TABLE, Blocks.SMITHING_TABLE);
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 5)), 0, 0);
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Joao"));
        tool.setDamageValue(37);
        tool.enchant(test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.EFFICIENCY), 3);
        nilo.backpack().setItem(0, tool.copy());
        nilo.backpack().setItem(1, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 3));
        nilo.backpack().setItem(2, new ItemStack(Items.NETHERITE_INGOT, 3));
        return new Scenario(owner, nilo, tool);
    }

    private record Scenario(ServerPlayer owner, NiloEntity nilo, ItemStack original) {}

    private static final class SmithingParent extends Task {
        private final Task child = TaskCatalogue.getItemTask(Items.NETHERITE_PICKAXE, 1);
        private boolean paused;

        @Override
        protected void onStart() {
            this.controller.getBehaviour().push();
            this.controller.getBehaviour().addProtectedItems(Items.EMERALD);
        }

        @Override
        protected Task onTick() {
            return this.paused ? null : this.child;
        }

        @Override
        protected void onStop(Task interruptTask) {
            this.controller.getBehaviour().pop();
        }

        @Override
        protected boolean isEqual(Task other) {
            return other == this;
        }

        @Override
        protected String toDebugString() {
            return "Missão composta de ferraria";
        }
    }
}
