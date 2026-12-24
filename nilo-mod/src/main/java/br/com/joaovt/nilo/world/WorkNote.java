package br.com.joaovt.nilo.world;

/** Último resultado apresentado no painel. Apenas códigos conhecidos vão para a rede e o disco. */
public enum WorkNote {
    IDLE, STOCK, COMPLETE, NO_ORE, MINED, NEED_MATERIAL, FOUND, NO_BIOME, REGION_LIMIT, MISSING_LOAD, DEPOT_FULL, DEPOT_MISSING, PLAYER_FULL, DELIVERED, CANCELLED, PAUSED, NO_TREE, NO_PATH, DENIED, FULL, INTERRUPTED,
    TOOL_CHANGED, TREE_CHANGED, TIMEOUT, NO_DROPS, KIT_READY, BLOCKED, NO_RECIPE, NEED_WOOD,
    PREVIEW, FARMLAND, OBSTACLE, BUILT, HARVESTED, NOT_RIPE, PARTIAL_DIG, NEED_FOOD;

    public String key() { return "nilo.note." + name().toLowerCase(java.util.Locale.ROOT); }

    static WorkNote read(String name) {
        for (WorkNote value : values()) if (value.name().equals(name)) return value;
        return IDLE;
    }

    static WorkNote fromResult(String key) {
        return switch (key) {
            case "nilo.collected" -> COMPLETE;
            case "nilo.partial" -> NO_TREE;
            default -> read(key.replace("nilo.", "").toUpperCase(java.util.Locale.ROOT));
        };
    }
}
