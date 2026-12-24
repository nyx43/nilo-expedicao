package br.com.joaovt.nilo.world;

import java.util.Locale;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Recursos aceitos em pedidos de mineração. */
public enum OreKind {
    STONE(Blocks.STONE, null, Items.COBBLESTONE),
    COAL(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Items.COAL),
    IRON(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Items.RAW_IRON),
    GOLD(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Items.RAW_GOLD),
    DIAMOND(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Items.DIAMOND);

    private final Block primary;
    private final Block deepslate;
    private final Item drop;

    OreKind(Block primary, Block deepslate, Item drop) {
        this.primary = primary;
        this.deepslate = deepslate;
        this.drop = drop;
    }

    boolean matches(BlockState state) {
        return state != null && (state.is(primary) || (deepslate != null && state.is(deepslate)));
    }

    BlockState sample() { return primary.defaultBlockState(); }

    public static final int HORIZONTAL = 16;
    public static final int VERTICAL = 6;

    public Item drop() {
        return drop;
    }

    public String command() {
        return switch (this) {
            case STONE -> "pedra";
            case COAL -> "carvao";
            case IRON -> "ferro";
            case GOLD -> "ouro";
            case DIAMOND -> "diamante";
        };
    }

    public String key() {
        return "nilo.ore." + name().toLowerCase(Locale.ROOT);
    }
}
