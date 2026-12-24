package br.com.joaovt.nilo.world;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import br.com.joaovt.nilo.core.SearchRing;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.levelgen.Heightmap;

/** Amplia a busca após o bosque inicial, lendo só colunas carregadas e no máximo um setor por tick. */
final class ForestSurvey {
    private static final int COLUMNS = 64;
    private final ServerLevel level;
    private final NiloEntity nilo;
    private final BlockPos origin;
    private final int radius;
    private final Travel travel = new Travel();
    private Iterator<SearchRing.Offset> sectors = Collections.emptyIterator();
    private BlockPos center;
    private int ring, column;
    private boolean limited, blocked;

    ForestSurvey(ServerLevel level, NiloEntity nilo, BlockPos origin) {
        this.level = level;
        this.nilo = nilo;
        this.origin = origin;
        radius = nilo.settings.radius();
    }

    boolean limited() { return limited; }
    boolean blocked() { return blocked; }

    /** true enquanto há outro setor a avaliar ou uma aproximação em curso. */
    boolean advance(List<ForestTree> candidates) {
        if (radius <= 16) return false;
        if (center == null) {
            if (!sectors.hasNext()) {
                if (++ring > (radius + 8) / 16) return false;
                sectors = SearchRing.offsets(ring, radius).iterator();
                if (!sectors.hasNext()) return false;
            }
            var offset = sectors.next();
            center = origin.offset(16 * offset.x(), 0, 16 * offset.z());
            column = 0;
        }
        if (!level.getWorldBorder().isWithinBounds(center)) {
            center = null;
            return true;
        }
        if (!level.isLoaded(center) || !level.isLoaded(center.offset(-11, 0, -11))
                || !level.isLoaded(center.offset(11, 0, 11))) {
            if (!nilo.settings.loadChunks()) {
                limited = true;
                center = null;
            } else {
                var result = travel.toward(level, nilo, center.atY(nilo.getBlockY()), 5);
                if (result != Travel.Result.WALKING) {
                    blocked = true;
                    center = null;
                }
            }
            return true;
        }
        if (column == 0) travel.reset(nilo);
        for (int i = 0; i < COLUMNS && column < 256; ++i, ++column) {
            int x = center.getX() + (column & 15) - 8;
            int z = center.getZ() + (column >> 4) - 8;
            int dx = x - origin.getX(), dz = z - origin.getZ();
            int d2 = dx * dx + dz * dz;
            if (d2 > radius * radius || d2 <= 16 * 16) continue;
            var pos = new BlockPos(x, origin.getY(), z);
            if (!level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)) continue;
            var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos).below();
            if (!level.getBlockState(top).is(BlockTags.LOGS)) continue;
            for (int j = 0; j < 12 && level.getBlockState(top.below()).is(BlockTags.LOGS); ++j) top = top.below();
            var tree = ForestTree.find(level, top);
            if (tree != null) candidates.add(tree);
        }
        if (column == 256) center = null;
        return true;
    }
}
