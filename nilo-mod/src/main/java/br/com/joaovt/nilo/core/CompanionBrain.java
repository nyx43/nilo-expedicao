package br.com.joaovt.nilo.core;

import java.util.UUID;

/**
 * Decisões locais, sem relógio de parede ou dependência do jogo.
 * A cada meio segundo, recebe o estado observado pelo servidor.
 */
public final class CompanionBrain {
    public enum Order {
        FOLLOW, STAY;

        public static Order read(String saved) {
            return FOLLOW.name().equals(saved) ? FOLLOW : STAY;
        }
    }

    public enum Action { WAIT, WALK, RUN, BLOCKED }

    public enum Decision { SEGUIR, ESPERAR, DEFESA, KIT_MADEIRA, NADA }

    public record Snapshot(UUID owner, UUID companion, String dimension, long revision, boolean available) {}

    private static final long MAX_ELAPSED_MILLIS = 60_000L;
    private static final double START_DISTANCE = 4.0;
    private static final double STOP_DISTANCE = 2.0;
    private static final int STALL_LIMIT = 12;
    private Order order = Order.STAY;
    private boolean walking;
    private int stalled;
    private double lastX, lastY, lastZ;

    public Order order() {
        return order;
    }

    public void order(Order next) {
        order = next;
        walking = false;
        stalled = 0;
    }

    /** Volte até a distância em que o jogador consegue abrir a mochila. */
    public void returnToOwner() {
        order(Order.FOLLOW);
        walking = true;
    }

    public Action step(boolean ownerAvailable, double distanceSquared, double x, double y, double z) {
        double threshold = walking ? STOP_DISTANCE : START_DISTANCE;
        if (order == Order.STAY || !ownerAvailable || distanceSquared <= threshold * threshold) {
            walking = false;
            stalled = 0;
            return Action.WAIT;
        }

        // Um desvio legítimo pode afastar o Nilo do jogador. Meça o deslocamento
        // do próprio Nilo, não a distância ao jogador, que também pode estar andando.
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
        if (!walking || dx * dx + dy * dy + dz * dz >= 0.25) {
            lastX = x;
            lastY = y;
            lastZ = z;
            stalled = 0;
        } else if (++stalled >= STALL_LIMIT) {
            order(Order.STAY);
            return Action.BLOCKED;
        }
        walking = true;
        return distanceSquared > 100.0 ? Action.RUN : Action.WALK;
    }

    public static boolean needsMeal(float health, float maximum) {
        return health > 0 && maximum - health >= 4.0f;
    }

    public static Decision decide(String reply, Snapshot requested, Snapshot current, long elapsedMillis) {
        if (reply == null || requested == null || current == null) {
            return Decision.NADA;
        }
        if (elapsedMillis < 0 || elapsedMillis >= MAX_ELAPSED_MILLIS) {
            return Decision.NADA;
        }
        if (!requested.available() || !current.available()) {
            return Decision.NADA;
        }
        if (requested.owner() == null || requested.companion() == null || requested.dimension() == null) {
            return Decision.NADA;
        }
        if (current.owner() == null || current.companion() == null || current.dimension() == null) {
            return Decision.NADA;
        }
        if (requested.dimension().isBlank() || !requested.equals(current)) {
            return Decision.NADA;
        }
        return switch (reply) {
            case "SEGUIR" -> Decision.SEGUIR;
            case "ESPERAR" -> Decision.ESPERAR;
            case "DEFESA" -> Decision.DEFESA;
            case "KIT_MADEIRA" -> Decision.KIT_MADEIRA;
            default -> Decision.NADA;
        };
    }
}
