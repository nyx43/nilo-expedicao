package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Simula toda a sequência numa cópia antes de alterar a mochila. */
final class BackpackCrafting {
    private static final Predicate<ItemStack> LOG = stack -> stack.is(ItemTags.LOGS);
    private static final Predicate<ItemStack> PLANK = stack -> stack.is(ItemTags.PLANKS);
    private static final Predicate<ItemStack> STICK = stack -> stack.is(Items.STICK);
    private static final Predicate<ItemStack> TABLE = stack -> stack.is(Items.CRAFTING_TABLE);
    private static final Predicate<ItemStack> COBBLESTONE = stack -> stack.is(Items.COBBLESTONE);
    private static final Predicate<ItemStack> FURNACE = stack -> stack.is(Items.FURNACE);
    private static final Predicate<ItemStack> IRON_INGOT = stack -> stack.is(Items.IRON_INGOT);

    private final SimpleContainer bag;
    private final Level level;
    private final SimpleContainer staging;
    private ActionResult failure;

    private BackpackCrafting(Level level, SimpleContainer bag) {
        this.level = level;
        this.bag = bag;
        // Os produtos intermediários não ocupam espaços definitivos.
        this.staging = new SimpleContainer(bag.getContainerSize() + ToolRecipe.values().length + 4);
        for (int i = 0; i < bag.getContainerSize(); i++) staging.setItem(i, bag.getItem(i).copy());
    }

    enum BasicRecipe { PLANKS, STICKS, TABLE }

    static ActionResult craft(Level level, SimpleContainer bag, BasicRecipe action) {
        var plan = new BackpackCrafting(level, bag);
        switch (action) {
            case PLANKS -> plan.convert(1, 1, LOG, PLANK, ActionResult.LOG);
            case STICKS -> plan.convert(1, 2, PLANK, STICK, ActionResult.PLANKS);
            case TABLE -> plan.convert(2, 2, PLANK, TABLE, ActionResult.PLANKS);
        }
        return plan.commit();
    }

    static ActionResult craftTools(Level level, SimpleContainer bag, ToolPlan request) {
        if (request.tools().isEmpty()) return ActionResult.COMPLETE;
        if (request.missingMaterial(bag) > 0) return ActionResult.MATERIAL;
        var plan = new BackpackCrafting(level, bag);
        for (var tool : request.tools()) {
            plan.makeTool(request.material(), tool);
            if (plan.failure != null) return plan.failure;
        }
        return plan.commit();
    }

    static ActionResult furnace(Level level, SimpleContainer bag) {
        if (bag.hasAnyMatching(FURNACE.and(BackpackCrafting::plain))) return ActionResult.COMPLETE;
        var plan = new BackpackCrafting(level, bag);
        if (plan.count(COBBLESTONE) < 8) return ActionResult.MATERIAL;
        plan.makeTable();
        if (plan.failure != null) return plan.failure;
        plan.makeFurnace();
        if (plan.failure != null) return plan.failure;
        return plan.commit();
    }

    static ActionResult ironArmor(Level level, SimpleContainer bag) {
        var missing = missingArmor(bag);
        if (missing.isEmpty()) return ActionResult.COMPLETE;
        if (missingArmorIngots(bag) > 0) return ActionResult.MATERIAL;
        var plan = new BackpackCrafting(level, bag);
        plan.makeTable();
        if (plan.failure != null) return plan.failure;
        for (var armor : missing) {
            plan.makeArmor(armor);
            if (plan.failure != null) return plan.failure;
        }
        return plan.commit();
    }

    static int missingArmorIngots(SimpleContainer bag) {
        int units = 0;
        for (var armor : missingArmor(bag)) units += armor.count('I');
        for (var stack : bag.getItems()) {
            if (plain(stack) && IRON_INGOT.test(stack)) units -= stack.getCount();
        }
        return Math.max(0, units);
    }

    private static List<IronArmor> missingArmor(SimpleContainer bag) {
        var missing = new ArrayList<IronArmor>();
        for (var armor : IronArmor.values()) {
            if (!bag.hasAnyMatching(stack -> stack.is(armor.item))) missing.add(armor);
        }
        return missing;
    }

    static ActionResult woodenKit(Level level, SimpleContainer bag) {
        var request = ToolPlan.kit(bag, Material.WOOD);
        var result = craftTools(level, bag, request);
        if (result != ActionResult.WOOD) return result;

        // Mesmo se todos os ingredientes forem gastos, a bancada e as peças
        // novas precisam caber junto com a carga que o kit não pode consumir.
        int slots = request.tools().size();
        boolean table = false;
        for (var stack : bag.getItems()) {
            if (stack.isEmpty()) continue;
            if (plain(stack)) {
                if (TABLE.test(stack)) table = true;
                if (LOG.test(stack) || PLANK.test(stack) || STICK.test(stack)) continue;
            }
            slots++;
        }
        if (!table) slots++;
        return slots > bag.getContainerSize() ? ActionResult.FULL : ActionResult.WOOD;
    }

    private void ensurePlanks(int quantity) {
        while (failure == null && count(PLANK) < quantity) {
            int before = count(PLANK);
            convert(1, 1, LOG, PLANK, ActionResult.WOOD);
            if (failure == null && count(PLANK) <= before) failure = ActionResult.NO_RECIPE;
        }
    }

    private void makeTable() {
        if (failure != null || count(TABLE) > 0) return;
        ensurePlanks(4);
        convert(2, 2, PLANK, TABLE, ActionResult.WOOD);
    }

    private void makeFurnace() {
        if (failure != null) return;
        var grid = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++) {
            if (i == 4) {
                grid.add(ItemStack.EMPTY);
                continue;
            }
            var part = take(COBBLESTONE);
            if (part.isEmpty()) {
                failure = ActionResult.MATERIAL;
                return;
            }
            grid.add(part);
        }
        assemble(3, grid, FURNACE);
    }

    private void makeArmor(IronArmor armor) {
        if (failure != null) return;
        var grid = new ArrayList<ItemStack>();
        for (char c : armor.pattern.toCharArray()) {
            var part = switch (c) {
                case 'I' -> take(IRON_INGOT);
                default -> ItemStack.EMPTY;
            };
            if (c != ' ' && part.isEmpty()) {
                failure = ActionResult.MATERIAL;
                return;
            }
            grid.add(part);
        }
        assemble(armor.width, grid, stack -> stack.is(armor.item));
    }

    private void makeTool(Material material, ToolRecipe tool) {
        makeTable();
        // Um pacote de dados pode produzir só um graveto por conversão.
        int sticks = tool.count('S');
        while (failure == null && count(STICK) < sticks) {
            int before = count(STICK);
            ensurePlanks(2);
            convert(1, 2, PLANK, STICK, ActionResult.WOOD);
            if (failure == null && count(STICK) <= before) failure = ActionResult.NO_RECIPE;
        }
        if (material == Material.WOOD) ensurePlanks(tool.count('M'));
        if (failure != null) return;
        var grid = new ArrayList<ItemStack>();
        for (char c : tool.pattern.toCharArray()) {
            var part = switch (c) {
                case 'M' -> take(material.ingredient);
                case 'S' -> take(STICK);
                default -> ItemStack.EMPTY;
            };
            if (c != ' ' && part.isEmpty()) {
                failure = ActionResult.NO_RECIPE;
                return;
            }
            grid.add(part);
        }
        assemble(tool.width, grid, stack -> stack.is(material.item(tool)));
    }

    private int count(Predicate<ItemStack> accepts) {
        int count = 0;
        for (var stack : staging.getItems()) {
            if (plain(stack) && accepts.test(stack)) count += stack.getCount();
        }
        return count;
    }

    static boolean plain(ItemStack stack) {
        return !stack.isEmpty() && stack.getComponentsPatch().isEmpty();
    }

    private ItemStack take(Predicate<ItemStack> accepts) {
        for (var stack : staging.getItems()) {
            if (plain(stack) && accepts.test(stack)) return stack.split(1);
        }
        return ItemStack.EMPTY;
    }

    private void convert(int width, int height, Predicate<ItemStack> input,
                         Predicate<ItemStack> expected, ActionResult missing) {
        if (failure != null) return;
        var grid = new ArrayList<ItemStack>();
        for (int i = 0; i < width * height; i++) {
            var ingredient = take(input);
            if (ingredient.isEmpty()) {
                failure = missing;
                return;
            }
            grid.add(ingredient);
        }
        assemble(width, grid, expected);
    }

    private void assemble(int width, List<ItemStack> grid, Predicate<ItemStack> expected) {
        var input = CraftingInput.of(width, grid.size() / width, grid);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (recipe.isEmpty()) {
            failure = ActionResult.NO_RECIPE;
            return;
        }
        var operation = recipe.get().value();
        ItemStack output = operation.assemble(input, level.registryAccess());
        if (output.isEmpty() || !expected.test(output) || !output.isItemEnabled(level.enabledFeatures())) {
            failure = ActionResult.NO_RECIPE;
            return;
        }
        if (!staging.addItem(output.copy()).isEmpty()) failure = ActionResult.FULL;
        for (var rest : operation.getRemainingItems(input)) {
            if (!rest.isEmpty() && !staging.addItem(rest.copy()).isEmpty()) failure = ActionResult.FULL;
        }
    }

    private ActionResult commit() {
        if (failure != null) return failure;
        var next = new SimpleContainer(bag.getContainerSize());
        for (int i = 0; i < next.getContainerSize(); i++) next.setItem(i, staging.getItem(i));
        for (int i = next.getContainerSize(); i < staging.getContainerSize(); i++) {
            if (!next.addItem(staging.getItem(i)).isEmpty()) return ActionResult.FULL;
        }
        for (int i = 0; i < next.getContainerSize(); i++) bag.setItem(i, next.getItem(i));
        return ActionResult.DONE;
    }
}
