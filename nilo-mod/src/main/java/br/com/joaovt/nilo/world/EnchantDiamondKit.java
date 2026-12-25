package br.com.joaovt.nilo.world;

import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.construction.PlaceBlockNearbyTask;
import com.player2.playerengine.tasks.movement.GetWithinRangeOfBlockTask;
import com.player2.playerengine.util.ItemTarget;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;

final class EnchantDiamondKit extends Task {
    static final List<Item> PIECES = List.of(
            Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL,
            Items.DIAMOND_HOE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
    private static final List<Item> PROGRESSIVE_CRAFT_ORDER = List.of(
            Items.DIAMOND_PICKAXE, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET,
            Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD);
    static final int TABLE_DIAMONDS = 2;

    private final NiloEntity nilo;
    private final RandomSource offers = RandomSource.create();
    private long seed;
    private BlockPos table;
    private Task collectExperience;
    private ExperienceOrb orb;
    private int orbDeadline;
    private int nextOrbSearch;
    private Task collectLapis;
    private int targetXpLevel = 3;
    private int targetLapis = 1;
    private int nextEnchant;
    private String decision = "iniciando";
    private int lastProgress;
    private int previousDiamonds = -1;
    private int previousMissing = -1;
    private long previousEnchanted = -1;
    private boolean reportedStall;
    private String lastMilestoneDecision = "";

    String decision() {
        return decision;
    }

    void observeProgress(int age) {
        int diamonds = controller.getItemStorage().getItemCountInventoryOnly(Items.DIAMOND);
        int missing = remainingDiamondsNeeded(nilo, table != null);
        long enchanted = completed(nilo);
        if (!decision.equals(lastMilestoneDecision)) {
            lastMilestoneDecision = decision;
            nilo.trace.recordMilestone(nilo.level().getGameTime(), age, "kit_decisao",
                    decision + " diam=" + diamonds + " rest=" + missing + " enc=" + enchanted + "/9");
        }
        if (diamonds != previousDiamonds || missing != previousMissing || enchanted != previousEnchanted) {
            previousDiamonds = diamonds;
            previousMissing = missing;
            previousEnchanted = enchanted;
            lastProgress = age;
            reportedStall = false;
            nilo.trace.event(nilo, "progresso",
                    "categoria=avanco_objetivo kit custoRestante=" + missing + " encantadas=" + enchanted + "/9", "-");
        } else if (!reportedStall && age - lastProgress >= 1200) {
            reportedStall = true;
            String cat = (decision.startsWith("repor ") || decision.startsWith("obter ") || decision.startsWith("fabricar "))
                    ? "trabalho_prerequisito" : "impasse";
            nilo.trace.event(nilo, "sem_progresso", "categoria=" + cat
                    + " criterio=kit_1200t kit sem mudança diamantes=" + diamonds
                    + " custoRestante=" + missing + " encantadas=" + enchanted + "/9"
                    + " decisao=" + decision, "-");
            nilo.trace.dump(nilo, "kit sem mudança de diamantes ou peças por 1200 ticks");
        }
    }

    EnchantDiamondKit(NiloEntity nilo) {
        this.nilo = nilo;
        seed = nilo.getRandom().nextLong();
    }

    static int diamondCost(Item item) {
        if (item == Items.DIAMOND_PICKAXE || item == Items.DIAMOND_AXE) return 3;
        if (item == Items.DIAMOND_SWORD || item == Items.DIAMOND_HOE) return 2;
        if (item == Items.DIAMOND_SHOVEL) return 1;
        if (item == Items.DIAMOND_HELMET) return 5;
        if (item == Items.DIAMOND_CHESTPLATE) return 8;
        if (item == Items.DIAMOND_LEGGINGS) return 7;
        if (item == Items.DIAMOND_BOOTS) return 4;
        return 0;
    }

    static int remainingDiamondsNeeded(NiloEntity nilo, boolean hasTable) {
        int total = hasTable ? 0 : TABLE_DIAMONDS;
        for (Item item : PIECES) {
            if (find(nilo, item, false) == null) {
                total += diamondCost(item);
            }
        }
        return total;
    }

    static long completed(NiloEntity nilo) {
        return PIECES.stream().filter(item -> find(nilo, item, true) != null).count();
    }

    private static ItemStack find(NiloEntity nilo, Item item, boolean enchanted) {
        var inventory = nilo.getLivingInventory();
        for (var list : List.of(inventory.main, inventory.armor, inventory.offHand)) {
            for (ItemStack stack : list) {
                if (stack.is(item) && (!enchanted || stack.isEnchanted())) return stack;
            }
        }
        if (enchanted || !nilo.collecting()) {
            var bag = nilo.backpack();
            for (int slot = 0; slot < bag.getContainerSize(); slot++) {
                var stack = bag.getItem(slot);
                if (stack.is(item) && (!enchanted || stack.isEnchanted())) return stack;
            }
        }
        return null;
    }

    @Override protected void onStart() {}

    @Override protected Task onTick() {
        var world = controller.getWorld();
        var storage = controller.getItemStorage();
        if (table != null && (!world.isLoaded(table) || !world.getBlockState(table).is(Blocks.ENCHANTING_TABLE))) table = null;
        if (table == null) {
            for (BlockPos pos : BlockPos.withinManhattan(nilo.blockPosition(), 4, 2, 4)) {
                if (world.isLoaded(pos) && world.getBlockState(pos).is(Blocks.ENCHANTING_TABLE)) {
                    table = pos.immutable();
                    break;
                }
            }
            if (table == null) table = controller.getBlockScanner().getNearestBlock(Blocks.ENCHANTING_TABLE).orElse(null);
        }

        boolean hasTable = table != null || storage.getItemCount(Items.ENCHANTING_TABLE) > 0;
        var missing = PIECES.stream().filter(item -> find(nilo, item, false) == null)
                .map(item -> new ItemTarget(item, 1)).toArray(ItemTarget[]::new);
        if (missing.length > 0 || !hasTable) {
            int diamondsInBag = storage.getItemCount(Items.DIAMOND);
            int totalDiamonds = remainingDiamondsNeeded(nilo, hasTable);
            // Não interrompe no meio de um veio de diamante ao alcance, mas fabrica upgrades aos poucos assim que fecha o veio.
            boolean adjacentOre = hasAdjacentDiamondOre(world);
            if (!adjacentOre) {
                Item earlyCraft = nextProgressiveCraft(diamondsInBag);
                if (earlyCraft != null) {
                    decision = "fabricar " + earlyCraft.getDescriptionId()
                            + " (diamantes=" + diamondsInBag + "/" + diamondCost(earlyCraft) + ")";
                    return TaskCatalogue.getItemTask(earlyCraft, 1);
                }
            }
            if (diamondsInBag < totalDiamonds) {
                decision = adjacentOre
                        ? "minerar diamantes (adiado=minerio_adjacente diamantes=" + diamondsInBag + "/" + totalDiamonds + ")"
                        : "minerar diamantes (faltam=" + diamondsInBag + "/" + totalDiamonds + ")";
                return TaskCatalogue.getItemTask(Items.DIAMOND, totalDiamonds);
            }
        }
        if (table == null) {
            if (storage.getItemCount(Items.ENCHANTING_TABLE) == 0) {
                decision = "obter mesa de encantamento (faltam_insumos)";
                if (find(nilo, Items.DIAMOND_PICKAXE, false) == null) {
                    return TaskCatalogue.getItemTask(Items.DIAMOND_PICKAXE, 1);
                }
                return TaskCatalogue.getItemTask(Items.ENCHANTING_TABLE, 1);
            }
            decision = "colocar mesa de encantamento";
            return PlaceBlockNearbyTask.workstation(controller, Blocks.ENCHANTING_TABLE);
        }
        if (missing.length > 0) {
            decision = "completar peças (restantes=" + missing.length + ")";
            return TaskCatalogue.getSquashedItemTask(missing);
        }

        int lapis = storage.getItemCountInventoryOnly(Items.LAPIS_LAZULI);
        int level = nilo.experienceLevel();
        if (collectExperience != null && (level >= targetXpLevel
                || (collectExperience.controller != null && (collectExperience.isFinished() || collectExperience.stopped())))) {
            collectExperience = null;
        }
        if (collectLapis != null && (lapis >= targetLapis
                || (collectLapis.controller != null && (collectLapis.isFinished() || collectLapis.stopped())))) {
            collectLapis = null;
        }

        if (collectExperience != null) return collectExperience;
        if (collectLapis != null) return collectLapis;

        // Recolher XP próximo antes de pedir mais carvão ao scanner de toda a coluna.
        if (level < targetXpLevel) {
            decision = "repor XP (nivel=" + level + "/" + targetXpLevel + ")";
            Task pickup = approachExperience();
            if (pickup != null) return pickup;
        } else {
            orb = null;
        }
        if (level < targetXpLevel) {
            decision = "repor XP (nivel=" + level + "/" + targetXpLevel + ")";
            collectExperience = TaskCatalogue.getItemTask(Items.COAL, storage.getItemCount(Items.COAL) + 1);
            return collectExperience;
        }
        if (lapis < targetLapis) {
            decision = "repor lapis (lapis=" + lapis + "/" + targetLapis + ")";
            collectLapis = TaskCatalogue.getItemTask(Items.LAPIS_LAZULI, targetLapis);
            return collectLapis;
        }
        if (table.distSqr(nilo.blockPosition()) > 9) {
            decision = "aproximar mesa";
            return new GetWithinRangeOfBlockTask(table, 3);
        }
        if (nilo.tickCount < nextEnchant) return null;

        var item = PIECES.stream().filter(piece -> find(nilo, piece, true) == null)
                .findFirst().orElse(null);
        if (item == null) return null;
        decision = "encantar " + item.getDescriptionId();
        var stack = find(nilo, item, false);
        if (stack == null) return null;
        int power = (int) EnchantingTableBlock.BOOKSHELF_OFFSETS.stream()
                .filter(offset -> EnchantingTableBlock.isValidBookShelf(world, table, offset)).count();
        var registry = world.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var allowed = registry.getTag(EnchantmentTags.IN_ENCHANTING_TABLE);
        offers.setSeed(seed);
        int lowestCost = Integer.MAX_VALUE;
        int neededLapisForLowest = 3;
        for (int slot = 0; slot < 3; slot++) {
            int cost = EnchantmentHelper.getEnchantmentCost(offers, slot, power, stack);
            if (cost < slot + 1) continue;
            var roll = RandomSource.create(seed + slot);
            var result = EnchantmentHelper.selectEnchantment(roll, stack, cost,
                    allowed.stream().flatMap(set -> set.stream()));
            if (result.isEmpty()) continue;
            if (cost < lowestCost) {
                lowestCost = cost;
                neededLapisForLowest = slot + 1;
            }
            if (cost > level || slot + 1 > lapis) continue;
            if (!nilo.spendExperienceLevels(slot + 1)) return null;
            var inventory = nilo.getLivingInventory();
            inventory.remove(s -> s.is(Items.LAPIS_LAZULI), slot + 1, inventory);
            result.forEach(enchant -> stack.enchant(enchant.enchantment, enchant.level));
            inventory.setChanged();
            seed = nilo.getRandom().nextLong();
            collectExperience = null;
            collectLapis = null;
            targetXpLevel = 3;
            targetLapis = 1;
            nextEnchant = nilo.tickCount + 20;
            nilo.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return null;
        }
        // Com estantes, a oferta utilizável mais barata pode exigir mais lápis ou nível de XP.
        int nextXpGoal = lowestCost == Integer.MAX_VALUE ? Math.max(level + 1, 3) : Math.max(level + 1, lowestCost);
        if (level < nextXpGoal) {
            targetXpLevel = Math.max(targetXpLevel, nextXpGoal);
        }
        if (lapis < neededLapisForLowest) {
            targetLapis = Math.max(targetLapis, neededLapisForLowest);
            collectLapis = TaskCatalogue.getItemTask(Items.LAPIS_LAZULI, targetLapis);
            return collectLapis;
        }
        targetXpLevel = Math.max(targetXpLevel, nextXpGoal);
        collectExperience = TaskCatalogue.getItemTask(Items.COAL, storage.getItemCount(Items.COAL) + 1);
        return collectExperience;
    }

    private Task approachExperience() {
        if (orb != null && (!orb.isAlive() || orb.level() != nilo.level())) orb = null;
        if (orb != null && nilo.tickCount >= orbDeadline) {
            orb = null;
            nextOrbSearch = nilo.tickCount + 100;
        }
        if (orb == null && nilo.tickCount >= nextOrbSearch) {
            orb = nilo.level().getEntitiesOfClass(ExperienceOrb.class, nilo.getBoundingBox().inflate(6, 3, 6),
                            candidate -> candidate.isAlive() && candidate.getValue() > 0)
                    .stream().max(Comparator.comparingInt(ExperienceOrb::getValue)
                            .thenComparingDouble(candidate -> -nilo.distanceToSqr(candidate))).orElse(null);
            orbDeadline = nilo.tickCount + 120;
        }
        // Só pickupExperience credita XP. O orbe pode mudar de posição ou ser recolhido por outro jogador.
        return orb == null ? null : new GetWithinRangeOfBlockTask(orb.blockPosition(), 0);
    }

    private boolean hasAdjacentDiamondOre(net.minecraft.world.level.Level world) {
        BlockPos origin = nilo.blockPosition();
        for (BlockPos pos : BlockPos.withinManhattan(origin, 5, 3, 5)) {
            if (!world.isLoaded(pos)) continue;
            var state = world.getBlockState(pos);
            if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)) {
                return true;
            }
        }
        return false;
    }

    private Item nextProgressiveCraft(int diamondsInBag) {
        if (find(nilo, Items.DIAMOND_PICKAXE, false) == null) {
            return diamondsInBag >= diamondCost(Items.DIAMOND_PICKAXE) ? Items.DIAMOND_PICKAXE : null;
        }
        for (Item item : PROGRESSIVE_CRAFT_ORDER) {
            if (find(nilo, item, false) == null && diamondsInBag >= diamondCost(item)) {
                return item;
            }
        }
        return null;
    }

    List<String> plannedNextSteps() {
        var steps = new java.util.ArrayList<String>();
        boolean hasTable = table != null
                || (controller != null && controller.getItemStorage().getItemCount(Items.ENCHANTING_TABLE) > 0)
                || nilo.backpack().countItem(Items.ENCHANTING_TABLE) > 0;
        int remainingDiamonds = remainingDiamondsNeeded(nilo, hasTable);
        int haveDiamonds = controller != null
                ? controller.getItemStorage().getItemCount(Items.DIAMOND)
                : nilo.backpack().countItem(Items.DIAMOND);
        if (find(nilo, Items.DIAMOND_PICKAXE, false) == null) {
            steps.add("Fabricar picareta de diamante (3 diamantes)");
        }
        long missingArmor = List.of(Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET, Items.DIAMOND_BOOTS)
                .stream().filter(item -> find(nilo, item, false) == null).count();
        if (missingArmor > 0) {
            steps.add("Fabricar e equipar armadura de diamante (" + (4 - missingArmor) + "/4)");
        }
        long missingTools = List.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE)
                .stream().filter(item -> find(nilo, item, false) == null).count();
        if (missingTools > 0) {
            steps.add("Completar ferramentas de diamante (" + (4 - missingTools) + "/4)");
        }
        if (haveDiamonds < remainingDiamonds) {
            steps.add("Minerar diamantes restantes (" + haveDiamonds + "/" + remainingDiamonds + ")");
        }
        if (!hasTable) {
            steps.add("Obter obsidiana, livro e mesa de encantamento");
        }
        long enchanted = completed(nilo);
        if (enchanted < PIECES.size()) {
            steps.add("Encantar kit de diamante (" + enchanted + "/9)");
        }
        return steps;
    }

    @Override protected void onStop(Task interruptTask) {}
    @Override public boolean isFinished() { return completed(nilo) == PIECES.size(); }
    @Override protected boolean isEqual(Task other) { return this == other; }
    @Override protected String toDebugString() { return "Diamond kit: " + completed(nilo) + "/9 enchanted, XP " + nilo.experienceLevel(); }
}
