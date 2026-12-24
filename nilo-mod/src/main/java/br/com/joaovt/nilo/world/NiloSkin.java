package br.com.joaovt.nilo.world;

/** O mundo guarda o nome da variante. A rede só transmite um índice validado. */
public enum NiloSkin {
    ORIGINAL("nilo", false), MASCULINE("explorer", false), FEMININE("explorer_slim", true),
    YUTA("yuta", false), DOUBT("doubt", true), SPIDER("spider", true),
    RUBY("ruby", true), IN_THE_END("in_the_end", true), FEMME_SOULE("femme_soule", true);

    private final String key;

    private final boolean slim;

    NiloSkin(String key, boolean slim) {
        this.slim = slim;
        this.key = key;
    }

    public boolean slim() { return slim; }
    public String key() { return key; }

    public static NiloSkin read(String saved) {
        for (var skin : values()) if (skin.key.equals(saved)) return skin;
        return ORIGINAL;
    }

    public static NiloSkin at(int index) {
        return index >= 0 && index < values().length ? values()[index] : ORIGINAL;
    }
}
