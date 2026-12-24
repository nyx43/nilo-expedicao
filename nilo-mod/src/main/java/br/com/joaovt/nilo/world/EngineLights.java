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

/** Coloca tochas e repõe lotes de 4 abaixo de 20 preservando combustível de fundição. */
final class EngineLights {
    static final int RESTOCK_THRESHOLD = 20;
    static final int BATCH_SIZE = 4;
    static final int SMELT_COAL_RESERVE = 6;
    private static final int DARK_LEVEL = 8;
    private static final int TORCH_SPACING = 3;
    private static final int ATTEMPT_LIMIT = 512;
    private final NiloEntity nilo;
    private final Set<BlockPos> attempted = new HashSet<>();
    private BlockPos lastVisited;
    private int nextCraft;

    EngineLights(NiloEntity nilo) {
        this.nilo = nilo;
    }

    void tick(ServerPlayer owner, LivingEntityInventory bag, boolean smelting) {
        if (!nilo.engineLights || owner == null || !nilo.canControl(owner)) return;
        if (!(nilo.level() instanceof ServerLevel level) || !allowed(level, owner, nilo.blockPosition())) return;

        int torchCount = countTorches(bag);
        if (torchCount < RESTOCK_THRESHOLD && nilo.tickCount >= nextCraft) {
            nextCraft = nilo.tickCount + 100;
            craftBatchFromSurplus(level, bag, SMELT_COAL_RESERVE, smelting);
        }

        BlockPos now = nilo.blockPosition();
        if (now.equals(lastVisited)) return;
        BlockPos previous = lastVisited;
        lastVisited = now.immutable();

        int torchSlot = torchSlot(bag);
        if (torchSlot < 0) return;
        if (previous != null && !previous.equals(now) && darkSpot(level, owner, previous)
                && attempt(level, owner, bag, torchSlot, previous)) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos candidate = now.offset(dx, 0, dz);
                if (candidate.equals(now) || !darkSpot(level, owner, candidate)) continue;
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

    static boolean craftBatchFromSurplus(ServerLevel level, LivingEntityInventory bag, int coalReserve, boolean preserveCharcoal) {
        int coal = countPlain(bag, Items.COAL);
        ItemStack fuel = ItemStack.EMPTY;
        if (!preserveCharcoal) {
            for (var stack : bag.main) {
                if (stack.is(Items.CHARCOAL) && BackpackCrafting.plain(stack)) {
                    fuel = stack;
                    break;
                }
            }
        }
        if (fuel.isEmpty() && coal > coalReserve) {
            for (var stack : bag.main) {
                if (stack.is(Items.COAL) && BackpackCrafting.plain(stack)) {
                    fuel = stack;
                    break;
                }
            }
        }
        if (fuel.isEmpty()) return false;

        ItemStack sticks = findPlain(bag, Items.STICK);
        if (sticks.isEmpty()) {
            if (countPlainPlanks(bag) >= 6 && hasRoomFor(bag, Items.STICK)) {
                craftSticksFromPlanks(level, bag);
                sticks = findPlain(bag, Items.STICK);
            }
        }
        if (sticks.isEmpty() || !hasRoomFor(bag, Items.TORCH)) return false;

        var input = CraftingInput.of(1, 2, List.of(fuel.copyWithCount(1), sticks.copyWithCount(1)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        if (recipe == null) return false;
        var torches = recipe.value().assemble(input, level.registryAccess());
        if (!torches.is(Items.TORCH) || torches.isEmpty()) return false;

        // Simula espaço antes de consumir qualquer ingrediente.
        if (!canInsertAll(bag, torches)) return false;
        if (!bag.insertStack(torches.copy())) return false;
        fuel.shrink(1);
        sticks.shrink(1);
        bag.setChanged();
        return true;
    }

    private static void craftSticksFromPlanks(ServerLevel level, LivingEntityInventory bag) {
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
        if (first.isEmpty() || second.isEmpty()) return;
        var input = CraftingInput.of(1, 2, List.of(first.copyWithCount(1), second.copyWithCount(1)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
        if (recipe == null) return;
        var result = recipe.value().assemble(input, level.registryAccess());
        if (!result.is(Items.STICK) || !canInsertAll(bag, result)) return;
        if (bag.insertStack(result.copy())) {
            first.shrink(1);
            second.shrink(1);
            bag.setChanged();
        }
    }

    private static ItemStack findPlain(LivingEntityInventory bag, Item item) {
        for (var stack : bag.main) {
            if (!stack.isEmpty() && stack.is(item) && BackpackCrafting.plain(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean hasRoomFor(LivingEntityInventory bag, Item item) {
        if (bag.getEmptySlot() >= 0) return true;
        var sample = item.getDefaultInstance();
        for (var stack : bag.main) {
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, sample)
                    && stack.getCount() < stack.getMaxStackSize()) return true;
        }
        return false;
    }

    private static boolean canInsertAll(LivingEntityInventory bag, ItemStack toAdd) {
        int remaining = toAdd.getCount();
        int maxStack = Math.min(toAdd.getMaxStackSize(), bag.getMaxStackSize());
        for (var stack : bag.main) {
            if (remaining <= 0) return true;
            if (stack.isEmpty()) {
                remaining -= maxStack;
            } else if (ItemStack.isSameItemSameComponents(stack, toAdd)) {
                remaining -= Math.max(0, maxStack - stack.getCount());
            }
        }
        return remaining <= 0;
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
        if (!level.mayInteract(owner, candidate) || !owner.mayUseItemAt(candidate, Direction.UP, real)) return false;

        BlockPos support = candidate.below();
        if (!level.mayInteract(owner, support)) return false;
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(candidate), Direction.UP, support, false);
        var placement = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, real.copyWithCount(1), hit) {
            @Override
            public Direction[] getNearestLookingDirections() {
                return new Direction[]{Direction.DOWN};
            }
        };
        if (!placement.getClickedPos().equals(candidate)) return false;
        ((BlockItem) Items.TORCH).place(placement);
        if (!level.getBlockState(candidate).is(Blocks.TORCH)) return false;

        real.shrink(1);
        if (real.isEmpty()) bag.main.set(torchSlot, ItemStack.EMPTY);
        bag.setChanged();
        nilo.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }
}
