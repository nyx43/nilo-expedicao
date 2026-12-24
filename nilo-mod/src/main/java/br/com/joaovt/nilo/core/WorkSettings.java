package br.com.joaovt.nilo.core;

/** Política do servidor para trabalho fora do alcance do jogador. */
public record WorkSettings(int radius, boolean loadChunks, boolean autoDeposit) {
    public static final WorkSettings DEFAULT = new WorkSettings(1000, true, true);
}
