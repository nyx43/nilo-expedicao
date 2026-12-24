package br.com.joaovt.nilo.core;

/** Saldo de um pedido em várias viagens. Inclui o estoque creditado e cada corte confirmado. */
public record WoodOrder(int requested, int gathered) {
    // A meta pode ser ultrapassada somente pelos troncos da última árvore.
    public static final int MAX_TREE_LOGS = 12;
    public static final int STACK = 64;
    public static final int MAX_STACKS = 10;
    public static final int MAX_LOGS = STACK * MAX_STACKS;

    public WoodOrder {
        if (requested < 1 || requested > MAX_LOGS || gathered < 0 || gathered > requested + MAX_TREE_LOGS - 1) {
            throw new IllegalArgumentException("Quantidade de troncos inválida");
        }
    }

    public int remaining() { return Math.max(0, requested - gathered); }
    public int nextGoal() { return Math.min(STACK, remaining()); }

    /** Uma intervenção de outro mod pode encerrar um corte após um único bloco. */
    public WoodOrder afterCut(int logs) {
        if (remaining() == 0 || logs < 1 || logs > MAX_TREE_LOGS) {
            throw new IllegalArgumentException("Corte fora do pedido");
        }
        return new WoodOrder(requested, gathered + logs);
    }
}
