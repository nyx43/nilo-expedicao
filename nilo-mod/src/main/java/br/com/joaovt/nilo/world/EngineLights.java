package br.com.joaovt.nilo.world;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Posiciona tochas e executa a receita da reposição autorizada. */
final class EngineLights {
    static final int RESTOCK_THRESHOLD = 20;
    static final int SMELT_COAL_RESERVE = 6;
    private static final int DARK_LEVEL = 8;
    private static final int TORCH_SPACING = 3;
    private static final int ATTEMPT_LIMIT = 512;
    private final NiloEntity nilo;
    private final Set<BlockPos> attempted = new HashSet<>();
    private BlockPos lastVisited;

    EngineLights(NiloEntity nilo) {
        this.nilo = nilo;
    }

    void tick(ServerPlayer owner, LivingEntityInventory bag, Set<BlockPos> reserved) {
        if (!nilo.engineLights || owner == null || !nilo.canControl(owner)) return;
        if (!(nilo.level() instanceof ServerLevel level) || !allowed(level, owner, nilo.blockPosition())) return;

        BlockPos now = nilo.blockPosition();
        if (now.equals(lastVisited)) return;
        BlockPos previous = lastVisited;
        lastVisited = now.immutable();

        int torchSlot = torchSlot(bag);
        if (torchSlot < 0) return;
        // Na subida a posição anterior pode receber um pilar no próximo passo.
        if (previous != null && previous.getY() >= now.getY() && !reserved.contains(previous)
                && darkSpot(level, owner, previous)
                && attempt(level, owner, bag, torchSlot, previous)) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos candidate = now.offset(dx, 0, dz);
                if (reserved.contains(candidate) || !darkSpot(level, owner, candidate)) continue;
                if (attempt(level, owner, bag, torchSlot, candidate)) return;
            }
        }
    }

    static int countTorches(LivingEntityInventory bag) {
        return countPlain(bag, Items.TORCH);
    }

    static int countPlain(LivingEntityInventory bag, Item item) {
        int count = 0;
        for (var stack : bag.main) {
            if (!stack.isEmpty() && stack.is(item) && BackpackCrafting.plain(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    static int countPlainPlanks(LivingEntityInventory bag) {
        int count = 0;
        for (var stack : bag.main) {
            if (!stack.isEmpty() && stack.is(ItemTags.PLANKS) && BackpackCrafting.plain(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    static int recipeYield(ServerLevel level, Item fuel) {
        var input = CraftingInput.of(1, 2, List.of(fuel.getDefaultInstance(), Items.STICK.getDefaultInstance()));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        if (recipe == null) return 0;
        var result = recipe.value().assemble(input, level.registryAccess());
        return result.is(Items.TORCH) && BackpackCrafting.plain(result) && result.isItemEnabled(level.enabledFeatures())
                ? result.getCount() : 0;
    }

    static boolean craftBatchFromSurplus(ServerLevel level, LivingEntityInventory bag, int coalReserve, boolean preserveCharcoal) {
        return craftBatchFromSurplus(level, bag, coalReserve, preserveCharcoal, null, "desconhecido");
    }

    static boolean craftBatchFromSurplus(ServerLevel level, LivingEntityInventory bag, int coalReserve, boolean preserveCharcoal,
                                         NiloEntity nilo, String source) {
        int coal = countPlain(bag, Items.COAL);
        if (coal <= coalReserve && (preserveCharcoal || countPlain(bag, Items.CHARCOAL) == 0)) return false;
        // Tanto a preparação dos gravetos quanto a receita final precisam caber na mochila.
        var staged = new LivingEntityInventory(bag.player);
        for (int i = 0; i < bag.main.size(); i++) staged.main.set(i, bag.main.get(i).copy());
        int torchesBefore = countTorches(bag);
        ItemStack fuel = ItemStack.EMPTY;
        if (!preserveCharcoal && countPlain(staged, Items.CHARCOAL) > 0 && recipeYield(level, Items.CHARCOAL) > 0) {
            for (var stack : staged.main) {
                if (stack.is(Items.CHARCOAL) && BackpackCrafting.plain(stack)) {
                    fuel = stack;
                    break;
                }
            }
        }
        if (fuel.isEmpty() && coal > coalReserve) {
            for (var stack : staged.main) {
                if (stack.is(Items.COAL) && BackpackCrafting.plain(stack)) {
                    fuel = stack;
                    break;
                }
            }
        }
        if (fuel.isEmpty()) return false;

        ItemStack sticks = findPlain(staged, Items.STICK);
        if (sticks.isEmpty()) {
            if (countPlainPlanks(staged) >= 6) {
                if (!craftSticksFromPlanks(level, staged)) return false;
                sticks = findPlain(staged, Items.STICK);
            }
        }
        if (sticks.isEmpty()) return false;

        var input = CraftingInput.of(1, 2, List.of(fuel.copyWithCount(1), sticks.copyWithCount(1)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        if (recipe == null) return false;
        var torches = recipe.value().assemble(input, level.registryAccess());
        if (!torches.is(Items.TORCH) || torches.isEmpty() || !BackpackCrafting.plain(torches) || !torches.isItemEnabled(level.enabledFeatures())) return false;
        String fuelId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(fuel.getItem()).toString();
        fuel.shrink(1);
        sticks.shrink(1);
        if (!storeAll(staged, torches, recipe.value().getRemainingItems(input))) return false;
        for (int i = 0; i < bag.main.size(); i++) {
            if (!ItemStack.matches(bag.main.get(i), staged.main.get(i))) bag.main.set(i, staged.main.get(i));
        }
        bag.setChanged();
        if (nilo != null) {
            int coalAfter = countPlain(bag, Items.COAL);
            int torchesAfter = countTorches(bag);
            nilo.trace.event(nilo, "inventario",
                    "acao=fabricacao item=minecraft:torch qtd=+" + torches.getCount()
                            + " combustivel=" + fuelId
                            + " origem=" + source
                            + " carvaoAntes=" + coal
                            + " carvaoDepois=" + coalAfter
                            + " tochasAntes=" + torchesBefore
                            + " tochasDepois=" + torchesAfter,
                    "-");
        }
        return true;
    }

    private static boolean craftSticksFromPlanks(ServerLevel level, LivingEntityInventory bag) {
        ItemStack first = ItemStack.EMPTY;
        ItemStack second = ItemStack.EMPTY;
        for (var stack : bag.main) {
            if (stack.isEmpty() || !stack.is(ItemTags.PLANKS) || !BackpackCrafting.plain(stack)) continue;
            if (first.isEmpty()) {
                first = stack;
                if (stack.getCount() >= 2) {
                    second = stack;
                    break;
                }
            } else {
                second = stack;
                break;
            }
        }
        if (first.isEmpty() || second.isEmpty()) return false;
        var input = CraftingInput.of(1, 2, List.of(first.copyWithCount(1), second.copyWithCount(1)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        if (recipe == null) return false;
        var result = recipe.value().assemble(input, level.registryAccess());
        if (!result.is(Items.STICK) || result.isEmpty() || !result.isItemEnabled(level.enabledFeatures())) return false;
        first.shrink(1);
        second.shrink(1);
        return storeAll(bag, result, recipe.value().getRemainingItems(input));
    }

    private static boolean storeAll(LivingEntityInventory staged, ItemStack result, List<ItemStack> remainders) {
        var output = result.copy();
        staged.insertStack(output);
        if (!output.isEmpty()) return false;
        for (var remainder : remainders) {
            if (remainder.isEmpty()) continue;
            var copy = remainder.copy();
            staged.insertStack(copy);
            if (!copy.isEmpty()) return false;
        }
        return true;
    }

    private static ItemStack findPlain(LivingEntityInventory bag, Item item) {
        for (var stack : bag.main) {
            if (!stack.isEmpty() && stack.is(item) && BackpackCrafting.plain(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean allowed(ServerLevel level, ServerPlayer owner, BlockPos origin) {
        return TreeFelling.allowed(level, owner)
                && level.isLoaded(origin) && level.getWorldBorder().isWithinBounds(origin);
    }

    private static int torchSlot(LivingEntityInventory bag) {
        for (int i = 0; i < bag.main.size(); i++) {
            ItemStack stack = bag.main.get(i);
            if (!stack.isEmpty() && stack.is(Items.TORCH) && BackpackCrafting.plain(stack)) return i;
        }
        return -1;
    }

    private boolean darkSpot(ServerLevel level, ServerPlayer owner, BlockPos candidate) {
        if (candidate == null || attempted.contains(candidate) || !level.isLoaded(candidate)
                || !level.getWorldBorder().isWithinBounds(candidate) || level.isOutsideBuildHeight(candidate)) return false;
        BlockPos support = candidate.below();
        BlockPos above = candidate.above();
        BlockState torch = Blocks.TORCH.defaultBlockState();
        BlockState here = level.getBlockState(candidate);
        BlockState below = level.getBlockState(support);
        BlockState over = level.getBlockState(above);
        if (!below.isFaceSturdy(level, support, Direction.UP) || !below.getFluidState().isEmpty()
                || !torch.canSurvive(level, candidate)
                || !here.isAir() || !here.getFluidState().isEmpty()
                || !over.isAir() || !over.getFluidState().isEmpty()) return false;
        if (nearTorch(level, candidate)) return false;
        if (level.getMaxLocalRawBrightness(candidate) >= DARK_LEVEL) return false;
        if (!level.getEntities((Entity) null, new AABB(candidate), entity -> entity.isAlive() && entity != nilo).isEmpty()) return false;
        return level.mayInteract(owner, candidate);
    }

    private static boolean nearTorch(ServerLevel level, BlockPos candidate) {
        for (int dx = -TORCH_SPACING; dx <= TORCH_SPACING; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -TORCH_SPACING; dz <= TORCH_SPACING; dz++) {
                    if (dx * dx + dy * dy + dz * dz > TORCH_SPACING * TORCH_SPACING) continue;
                    BlockPos pos = candidate.offset(dx, dy, dz);
                    if (!level.isLoaded(pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) return true;
                }
            }
        }
        return false;
    }

    private boolean attempt(ServerLevel level, ServerPlayer owner, LivingEntityInventory bag, int torchSlot,
                            BlockPos candidate) {
        if (attempted.size() >= ATTEMPT_LIMIT) attempted.clear();
        attempted.add(candidate.immutable());
        ItemStack real = bag.main.get(torchSlot);
        if (real.isEmpty() || !real.is(Items.TORCH) || !BackpackCrafting.plain(real)) return false;
        if (!level.mayInteract(owner, candidate) || !owner.mayUseItemAt(candidate, Direction.UP, real)) {
            emitTorchPlacement(level, candidate, candidate.below(), "recusada_permissao");
            return false;
        }

        BlockPos support = candidate.below();
        if (!level.mayInteract(owner, support)) {
            emitTorchPlacement(level, candidate, support, "recusada_apoio");
            return false;
        }
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(candidate), Direction.UP, support, false);
        var placement = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, real.copyWithCount(1), hit) {
            @Override
            public Direction[] getNearestLookingDirections() {
                return new Direction[]{Direction.DOWN};
            }
        };
        if (!placement.getClickedPos().equals(candidate)) {
            emitTorchPlacement(level, candidate, support, "nao_colocada");
            return false;
        }
        ((BlockItem) Items.TORCH).place(placement);
        if (!level.getBlockState(candidate).is(Blocks.TORCH)) {
            emitTorchPlacement(level, candidate, support, "nao_colocada");
            return false;
        }

        real.shrink(1);
        if (real.isEmpty()) bag.main.set(torchSlot, ItemStack.EMPTY);
        bag.setChanged();
        nilo.swing(InteractionHand.MAIN_HAND, true);
        emitTorchPlacement(level, candidate, support, "confirmada");
        return true;
    }

    private void emitTorchPlacement(ServerLevel level, BlockPos target, BlockPos support, String result) {
        String after = level.isLoaded(target)
                ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(target).getBlock()).toString()
                : "desconhecido";
        String origin = nilo.getDeltaMovement().y > 0.08 || !nilo.onGround() ? "EngineLights_subida" : "EngineLights";
        nilo.trace.event(nilo, "iluminacao",
                "acao=colocacao pos=(" + target.toShortString() + ") apoio=(" + support.toShortString() + ")"
                        + " material=minecraft:torch resultado=" + result
                        + " blocoDepois=" + after + " origem=" + origin,
                "-");
    }
}
