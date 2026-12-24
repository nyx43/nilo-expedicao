package br.com.joaovt.nilo.core;

import java.util.ArrayList;
import java.util.List;

/** Pequenas estruturas originais para terreno plano. As coordenadas são relativas ao centro no chão. */
public final class VillagePlans {
    public enum Model { PATH, LIGHTS, GARDEN }
    public enum Part { OAK_SLAB, FENCE, TORCH, WHEAT_SEEDS }
    public record Step(int x, int y, int z, Part part) {}
    private VillagePlans() {}

    public static List<Step> steps(Model model, int turns) {
        int t = Math.floorMod(turns, 4);
        List<Step> steps = new ArrayList<>();
        switch (model) {
            case PATH -> {
                for (int z = -3; z <= 3; z++) {
                    steps.add(rotated(0, 0, z, Part.OAK_SLAB, t));
                }
            }
            case LIGHTS -> {
                for (int y = 0; y <= 2; y++) {
                    Part part = y < 2 ? Part.FENCE : Part.TORCH;
                    for (int x : new int[] {-2, 2}) {
                        for (int z : new int[] {-2, 2}) {
                            steps.add(rotated(x, y, z, part, t));
                        }
                    }
                }
            }
            case GARDEN -> {
                for (int x = -2; x <= 2; x++) {
                    for (int z = -2; z <= 2; z++) {
                        if (x != 0 || z != 0) {
                            steps.add(rotated(x, 0, z, Part.WHEAT_SEEDS, t));
                        }
                    }
                }
            }
        }
        return List.copyOf(steps);
    }

    private static Step rotated(int x, int y, int z, Part part, int turns) {
        for (int i = 0; i < turns; i++) {
            int nx = -z;
            z = x;
            x = nx;
        }
        return new Step(x, y, z, part);
    }
}
