package br.com.joaovt.nilo.world;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import br.com.joaovt.nilo.world.ResourceTask.Product;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class ResourceCommands {
    private ResourceCommands() {}

    static void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        var mining = literal("minerar");
        for (var ore : OreKind.values()) {
            mining.then(literal(ore.command()).then(argument("quantidade", IntegerArgumentType.integer(1, 640))
                    .executes(ctx -> plan(ctx.getSource().getPlayerOrException(), Material.WOOD, Product.RAW, ore,
                            IntegerArgumentType.getInteger(ctx, "quantidade")))));
        }
        root.then(mining);
        var kit = literal("kit");
        for (var material : Material.values()) {
            if (material == Material.GOLD) continue;
            String name = switch (material) {
                case WOOD -> "madeira";
                case STONE -> "pedra";
                case IRON -> "ferro";
                case DIAMOND -> "diamante";
                default -> throw new IllegalStateException();
            };
            var action = literal(name)
                    .executes(ctx -> plan(ctx.getSource().getPlayerOrException(), material, Product.TOOLS, null, 1))
                    .then(literal("basico").executes(ctx ->
                            plan(ctx.getSource().getPlayerOrException(), material, Product.BASIC, null, 1)));
            if (material == Material.IRON) action.then(literal("completo")
                    .executes(ctx -> plan(ctx.getSource().getPlayerOrException(), material, Product.FULL, null, 1)));
            kit.then(action);
        }
        root.then(kit).then(literal("armadura").then(literal("ferro")
                .executes(ctx -> plan(ctx.getSource().getPlayerOrException(), Material.IRON, Product.ARMOR, null, 1))));
    }

    private static int plan(ServerPlayer owner, Material material, Product product, OreKind ore, int quantity) {
        var nilo = NiloBonds.companionOf(owner);
        if (nilo != null && nilo.plan(owner, material, product, ore, quantity)) return 1;
        owner.sendSystemMessage(Component.translatable(nilo == null ? "nilo.not_near" : "nilo.busy"));
        return 0;
    }
}
