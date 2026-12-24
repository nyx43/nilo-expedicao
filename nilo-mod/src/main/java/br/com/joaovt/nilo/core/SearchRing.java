package br.com.joaovt.nilo.core;

import java.util.ArrayList;
import java.util.List;

/** Deslocamentos de setores 16 por 16, em espiral desde o ponto do pedido. */
public final class SearchRing {
    public record Offset(int x, int z) {}
    private SearchRing() {}

    public static List<Offset> offsets(int ring, int radius) {
        if (ring < 0 || ring > 64) {
            throw new IllegalArgumentException("ring fora de [0, 64]: " + ring);
        }
        if (radius < 1 || radius > 1000) {
            throw new IllegalArgumentException("radius fora de [1, 1000]: " + radius);
        }
        if (ring == 0) {
            return List.of(new Offset(0, 0));
        }

        long radiusSquared = (long) radius * radius;
        List<Offset> sectors = new ArrayList<>(8 * ring);
        for (int x = -ring; x <= ring; x++) {
            addIfInside(sectors, x, -ring, radiusSquared);
        }
        for (int z = -ring + 1; z <= ring; z++) {
            addIfInside(sectors, ring, z, radiusSquared);
        }
        for (int x = ring - 1; x >= -ring; x--) {
            addIfInside(sectors, x, ring, radiusSquared);
        }
        for (int z = ring - 1; z > -ring; z--) {
            addIfInside(sectors, -ring, z, radiusSquared);
        }
        return List.copyOf(sectors);
    }

    private static void addIfInside(List<Offset> out, int x, int z, long radiusSquared) {
        long dx = nearestBlockDistance(x);
        long dz = nearestBlockDistance(z);
        if (dx * dx + dz * dz <= radiusSquared) {
            out.add(new Offset(x, z));
        }
    }

    private static long nearestBlockDistance(int sector) {
        if (sector == 0) {
            return 0L;
        }
        return sector > 0 ? 16L * sector - 8L : -16L * sector - 7L;
    }
}
