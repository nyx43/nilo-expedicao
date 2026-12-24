package br.com.joaovt.nilo.core;

import java.util.Properties;
import java.util.UUID;

public record AiSettings(boolean enabled, String model, UUID player) {
    public static final AiSettings OFF = new AiSettings(false, "gemini-helium-low", null);

    public static AiSettings read(Properties values) {
        if (!"true".equalsIgnoreCase(values.getProperty("aiEnabled", "").strip())) return OFF;
        String model = values.getProperty("aiModel", OFF.model()).strip();
        if (!model.matches("[a-z][a-z0-9-]{0,63}")) return OFF;
        String id = values.getProperty("aiPlayer", "").strip();
        if (id.isEmpty()) return new AiSettings(true, model, null);
        try {
            UUID player = UUID.fromString(id);
            return player.toString().equalsIgnoreCase(id) ? new AiSettings(true, model, player) : OFF;
        } catch (IllegalArgumentException badId) {
            return OFF;
        }
    }

    public boolean allows(UUID id, boolean localOwner) {
        return enabled && (player == null ? localOwner : player.equals(id));
    }
}
