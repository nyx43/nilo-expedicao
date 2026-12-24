package br.com.joaovt.nilo.world;

import java.util.ArrayList;
import java.util.List;
import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Reavalia o estoque após cada ação. Nenhum ingrediente esperado é creditado antes da obtenção. */
final class ResourceTask implements CompanionTask {
    enum Product { RAW, BASIC, TOOLS, ARMOR, FULL }
    private ServerPlayer owner;
    private final NiloEntity nilo;
    private final SimpleContainer bag;
    private final BlockPos origin;
    private final Material material;
    private final Product product;
    private final OreKind resource;
    private final int amount;
    private WoodcutTask wood;
    private OreMining mining;
    private Smelting smelting;
    private int age;
    private int attempts;

    ResourceTask(ServerPlayer owner, NiloEntity nilo, SimpleContainer bag, Material material,
                 Product product, OreKind ore, int amount) {
        this.owner = owner;
        this.nilo = nilo;
        this.bag = bag;
        this.material = material;
        this.product = product;
        this.resource = ore;
        this.amount = amount;
        origin = nilo.blockPosition().immutable();
    }

    public String activity() {
        if (wood != null) return "cutting_short";
        if (mining != null) return "mining";
        return smelting != null ? "smelting" : "planning";
    }

    public int gathered() {
        if (smelting != null) return smelting.progress();
        if (product == Product.RAW) return Smelting.count(bag, resource.drop());
        int done = 0;
        for (var tool : wanted()) if (bag.hasAnyMatching(stack -> stack.is(material.item(tool)))) done++;
        if (armor()) for (var part : IronArmor.values()) if (bag.hasAnyMatching(s -> s.is(part.item))) done++;
        return done;
    }

    public int goal() {
        if (smelting != null) return smelting.duration();
        return product == Product.RAW ? amount : wanted().size() + (armor() ? 4 : 0);
    }

    private List<ToolRecipe> wanted() {
        return switch (product) {
            case FULL, TOOLS -> List.of(ToolRecipe.values());
            case BASIC -> List.of(ToolRecipe.PICKAXE, ToolRecipe.AXE, ToolRecipe.SHOVEL);
            default -> List.of();
        };
    }

    private boolean armor() { return product == Product.ARMOR || product == Product.FULL; }

    public void stop() {
        if (wood != null) wood.stop();
        if (mining != null) mining.stop();
        wood = null;
        mining = null;
        smelting = null;
    }

    boolean owns(CompanionTask task) { return wood != null && task == wood; }

    void woodFinished(String reason) {
        wood.stop();
        wood = null;
        if (!reason.equals("nilo.collected")) end(WorkNote.fromResult(reason));
    }

    private void end(WorkNote result) {
        if (!nilo.workingOn(this)) return;
        nilo.returnToOwner();
        nilo.orders.note = result;
        owner.sendSystemMessage(Component.translatable(result.key()));
    }

    public void tick(ServerPlayer actor) {
        if (nilo.isLeashed() || nilo.isPassenger()) {
            nilo.order(Order.STAY);
            return;
        }
        if (actor == null || !nilo.canControl(actor)) {
            // Dono morto, espectador ou ausente do nível: pausa física sem descartar a ordem.
            if (mining != null) {
                mining.stop();
                mining = null;
            }
            if (wood != null) {
                wood.stop();
                wood = null;
            }
            nilo.getNavigation().stop();
            return;
        }
        owner = actor;
        if (++age > 48000) { end(WorkNote.TIMEOUT); return; }
        if (wood != null) { wood.tick(actor); return; }
        if (mining != null) {
            var result = mining.tick();
            if (!nilo.workingOn(this)) return;
            if (result == OreMining.Step.MINED) mining = null;
            else if (result != OreMining.Step.WORKING) end(WorkNote.read(result.name()));
            return;
        }
        if (smelting != null) {
            var result = smelting.tick(owner.serverLevel(), nilo, bag);
            if (result == Smelting.Result.WORKING) return;
            smelting = null;
            switch (result) {
                case FUEL -> mine(OreKind.COAL);
                case INVALID -> end(WorkNote.NO_RECIPE);
                case FULL -> end(WorkNote.FULL);
                default -> {}
            }
            return;
        }
        if (++attempts > 500) { end(WorkNote.TIMEOUT); return; }
        if (product == Product.RAW) {
            if (gathered() >= amount) end(WorkNote.MINED);
            else mine(resource);
            return;
        }
        var tools = wanted().stream().filter(tool -> !bag.hasAnyMatching(s -> s.is(material.item(tool)))).toList();
        if (!tools.isEmpty()) {
            var plan = new ToolPlan(material, tools);
            var result = BackpackCrafting.craftTools(owner.serverLevel(), bag, plan);
            if (result == ActionResult.MATERIAL) {
                switch (material) {
                    case STONE -> mine(OreKind.STONE);
                    case IRON -> iron();
                    case DIAMOND -> mine(OreKind.DIAMOND);
                    default -> end(WorkNote.NEED_MATERIAL);
                }
            } else handleCraft(result);
        } else if (armor()) {
            var result = BackpackCrafting.ironArmor(owner.serverLevel(), bag);
            if (result == ActionResult.MATERIAL) iron();
            else if (result == ActionResult.COMPLETE || result == ActionResult.DONE) kitReady();
            else handleCraft(result);
        } else kitReady();
    }

    private void kitReady() {
        if (!DeliveryTask.requested(owner, nilo)) {
            end(WorkNote.KIT_READY);
            return;
        }
        var pieces = new ArrayList<Item>();
        for (var tool : wanted()) pieces.add(material.item(tool));
        if (armor()) for (var part : IronArmor.values()) pieces.add(part.item);
        nilo.work(new KitDelivery(owner, nilo, bag, pieces));
    }

    private void mine(OreKind ore) {
        if (OreMining.pickaxe(bag, ore.sample()) >= 0) {
            mining = new OreMining(owner, nilo, bag, ore, origin, this);
            return;
        }
        Material required = switch (ore) {
            case STONE, COAL -> Material.WOOD;
            case IRON -> Material.STONE;
            case GOLD, DIAMOND -> Material.IRON;
        };
        var pick = new ToolPlan(required, List.of(ToolRecipe.PICKAXE));
        var result = BackpackCrafting.craftTools(owner.serverLevel(), bag, pick);
        if (result == ActionResult.MATERIAL && required == Material.STONE) mine(OreKind.STONE);
        else if (result == ActionResult.MATERIAL && required == Material.IRON) iron();
        else handleCraft(result);
    }

    private void iron() {
        if (Smelting.count(bag, Items.RAW_IRON) == 0) {
            mine(OreKind.IRON);
            return;
        }
        var furnace = BackpackCrafting.furnace(owner.serverLevel(), bag);
        if (furnace == ActionResult.MATERIAL) mine(OreKind.STONE);
        else if (furnace == ActionResult.COMPLETE || furnace == ActionResult.DONE) smelting = new Smelting();
        else handleCraft(furnace);
    }

    private void handleCraft(ActionResult result) {
        switch (result) {
            case DONE, COMPLETE -> {}
            case WOOD -> {
                if (!TreeFelling.allowed(owner.serverLevel(), owner)) end(WorkNote.DENIED);
                else wood = new WoodcutTask(owner, nilo, bag, false, 1, nilo.breakHooks);
            }
            case FULL -> end(WorkNote.FULL);
            case MATERIAL -> end(WorkNote.NEED_MATERIAL);
            default -> end(WorkNote.NO_RECIPE);
        }
    }
}
