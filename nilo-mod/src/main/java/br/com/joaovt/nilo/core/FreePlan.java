package br.com.joaovt.nilo.core;

import java.util.ArrayList;
import java.util.List;

/** Gramática fechada. Um turno usa um único referencial, os pés no início do turno. */
public record FreePlan(List<Step> steps, String speech) {
    public enum Kind {
        ANDAR, OLHAR, PULAR, QUEBRAR, COLOCAR, ATACAR, FABRICAR, ESPERAR, FIM
    }

    public record Step(Kind kind, int x, int y, int z, int slot) {}

    public static FreePlan parse(String text) {
        if (text == null) return null;
        String[] parts = text.split("\n", -1);
        if (parts.length > 2) return null;
        String speech = parts.length == 2 ? parts[1] : "";
        if (speech.length() > 120 || speech.contains("§") || speech.startsWith("/")
                || speech.codePoints().anyMatch(c -> Character.isISOControl(c)
                        || Character.getType(c) == Character.FORMAT || c == 0xfffd)) return null;
        text = parts[0];
        if (text.length() > 200 || !text.matches("[A-Z0-9 |\\-]+")) return null;
        var result = new ArrayList<Step>();
        try {
            for (var line : text.split("\\|", -1)) {
                if (result.size() == 6) return null;
                var args = line.split(" ", -1);
                var kind = Kind.valueOf(args[0]);
                int count = switch (kind) {
                    case ANDAR, OLHAR, QUEBRAR -> 3;
                    case COLOCAR -> 4;
                    case FABRICAR -> 2;
                    case ATACAR, ESPERAR -> 1;
                    case PULAR, FIM -> 0;
                };
                if (args.length != count + 1) return null;
                int[] values = new int[4];
                for (int i = 0; i < count; i++) values[i] = Integer.parseInt(args[i + 1]);
                int x = values[0], y = values[1], z = values[2], slot = values[3];
                if (count >= 3 && (x < -12 || x > 12 || y < -12 || y > 12 || z < -12 || z > 12)) return null;
                if (slot < 0 || slot > 35) return null;
                if (kind == Kind.FABRICAR && (x < 0 || x > 4 || y < 0 || y > 4)) return null;
                if (kind == Kind.ESPERAR && (x < 1 || x > 80)) return null;
                if (kind == Kind.ATACAR && (x < 0 || x > 7)) return null;
                result.add(new Step(kind, x, y, z, slot));
            }
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        return new FreePlan(List.copyOf(result), speech);
    }
}
