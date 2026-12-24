package br.com.joaovt.nilo.world;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Avança por trechos próximos. Recalcular um trajeto completo a cada tick saturaria o servidor. */
final class Travel {
    enum Result { WALKING, ARRIVED, BLOCKED }

    private static final int STEP = 18;
    private static final int WAYPOINT_RANGE = 3;
    private static final int MAX_LANDINGS = 8;
    private static final double[] FORWARD_TURNS = {0.45, -0.45, 1.1, -1.1};
    private static final double[] ESCAPE_TURNS = {1.65, -1.65, 2.2, -2.2, Math.PI};

    private int checks, idle, detours;
    private double nearest = Double.MAX_VALUE;
    private Vec3 previous;
    private BlockPos lastGoal, bank;

    void reset(NiloEntity nilo) {
        nilo.getNavigation().stop();
        bank = null;
        lastGoal = null;
        previous = null;
        nearest = Double.MAX_VALUE;
        checks = idle = detours = 0;
    }

    private void swim(ServerLevel level, NiloEntity nilo, BlockPos goal) {
        var here = nilo.position();
        var direction = new Vec3(goal.getX() + 0.5 - here.x, 0, goal.getZ() + 0.5 - here.z).normalize();
        if (idle >= 2) direction = direction.yRot((idle % 4 < 2 ? 1 : -1) * 0.9f);
        var ahead = BlockPos.containing(here.add(direction.scale(1.2)));
        if (!level.isLoaded(ahead) || !level.getWorldBorder().isWithinBounds(ahead)
                || level.getBlockState(ahead).is(Blocks.LAVA)) return;
        nilo.getLookControl().setLookAt(here.x + direction.x * 3, here.y + 1.5, here.z + direction.z * 3);
        var velocity = nilo.getDeltaMovement();
        // Manter a cabeça fora da água. A colisão, a corrente e o arrasto continuam a cargo do jogo.
        double up = nilo.horizontalCollision ? 0.25 : nilo.isUnderWater() ? 0.12 : 0.025;
        if (bank != null && nilo.horizontalCollision && bank.closerToCenterThan(here, 2.5)) {
            // O arrasto reduz o impulso ao romper a superfície. Só subir o
            // degrau final de uma margem selecionada, ainda em contato com a água.
            up = 0.65;
        }
        nilo.setDeltaMovement(velocity.x * 0.65 + direction.x * 0.065, Math.max(velocity.y, up),
                velocity.z * 0.65 + direction.z * 0.065);
    }

    private static BlockPos waypoint(ServerLevel level, NiloEntity nilo, double angle, int step) {
        var pos = BlockPos.containing(nilo.getX() + Math.cos(angle) * step, nilo.getY(),
                nilo.getZ() + Math.sin(angle) * step);
        if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) return null;
        var surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
        return level.getBlockState(surface.below()).is(Blocks.LAVA) ? null : surface;
    }

    private static boolean foothold(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return false;
        return CompanionArrival.safeFloor(level, pos.below());
    }

    // Uma pedra isolada ou uma copa baixa pode impedir o passo seguinte.
    private static boolean landing(ServerLevel level, BlockPos pos) {
        if (!foothold(level, pos) || !level.isEmptyBlock(pos.above(2))) return false;
        for (var dir : Direction.Plane.HORIZONTAL) {
            var next = pos.relative(dir);
            if (foothold(level, next) || foothold(level, next.above())) return true;
        }
        return false;
    }

    private static Set<BlockPos> landings(ServerLevel level, NiloEntity nilo) {
        var here = nilo.blockPosition();
        var surface = level.isWaterAt(here) ? here.above() : here;
        var targets = new HashSet<BlockPos>();
        // Espiral reutiliza a posição mutável. Reter apenas alvos imutáveis.
        for (var pos : BlockPos.spiralAround(surface, STEP, Direction.EAST, Direction.SOUTH)) {
            if (landing(level, pos)) targets.add(pos.immutable());
            else if (landing(level, pos.above())) targets.add(pos.above());
            if (targets.size() >= MAX_LANDINGS) break;
        }
        return targets;
    }

    // Um trecho parcial pode terminar no fundo de uma depressão. Procurar uma
    // saída dos dois lados em uma única busca, incluindo recuo se já travou.
    private Set<BlockPos> alternatives(ServerLevel level, NiloEntity nilo, double heading) {
        var targets = new HashSet<BlockPos>();
        for (double turn : FORWARD_TURNS) {
            var pos = waypoint(level, nilo, heading + turn, STEP);
            if (pos != null) targets.add(pos);
        }
        if (idle >= 3 || checks >= 10) {
            for (double turn : ESCAPE_TURNS) {
                var pos = waypoint(level, nilo, heading + turn, 11);
                if (pos != null) targets.add(pos);
            }
        }
        return targets;
    }

    private boolean detour(ServerLevel level, NiloEntity nilo, double heading) {
        boolean afloat = nilo.isInWater();
        var targets = afloat ? landings(level, nilo) : alternatives(level, nilo, heading);
        if (targets.isEmpty()) return false;
        var path = nilo.getNavigation().createPath(targets, WAYPOINT_RANGE);
        if (path == null || !path.canReach() || !nilo.getNavigation().moveTo(path, 1.05)) return false;
        bank = afloat ? path.getTarget() : null;
        // Nadar de lado pode aumentar a distância ao destino. Dar tempo para
        // completar a saída, mantendo o limite de dois desvios sem progresso.
        if (afloat) checks = 0;
        idle = 0;
        detours++;
        return true;
    }

    Result toward(ServerLevel level, NiloEntity nilo, BlockPos goal, double range) {
        if (lastGoal == null || goal.distSqr(lastGoal) >= 9) {
            reset(nilo);
            lastGoal = goal.immutable();
        }
        double remaining = goal.distToCenterSqr(nilo.position());
        if (remaining <= range * range) {
            reset(nilo);
            return Result.ARRIVED;
        }
        boolean afloat = nilo.isInWater() && !nilo.isPassenger();
        // Na margem, respeitar o caminho até a saída lateral encontrada pelo jogo.
        if (afloat) {
            var route = nilo.getNavigation().getPath();
            var target = bank == null ? goal : bank;
            swim(level, nilo, route == null || route.isDone() ? target : route.getNextNodePos());
        } else if (bank != null && nilo.onGround()) {
            // Na saída da água, descartar o rumo lateral e o tempo gasto
            // nadando. O primeiro trecho em terra deve mirar o destino.
            nilo.getNavigation().stop();
            bank = null;
            checks = idle = 0;
            previous = null;
        } else if (bank != null && bank.closerToCenterThan(nilo.position(), 2.5)) {
            nilo.getMoveControl().setWantedPosition(bank.getX() + 0.5, bank.getY(), bank.getZ() + 0.5, 1.05);
        }
        if (nilo.tickCount % 10 != 0) return Result.WALKING;
        if (remaining + 1 < nearest) {
            nearest = remaining;
            checks = detours = 0;
        } else if (++checks > 24) return Result.BLOCKED;
        if (previous != null && previous.distanceToSqr(nilo.position()) < 0.16) idle++;
        else idle = 0;
        previous = nilo.position();
        if (idle > 10) return Result.BLOCKED;
        // Enquanto termina de subir, evitar iniciar um caminho de volta à água.
        if (bank != null && !afloat) return Result.WALKING;
        if (afloat && idle < 2 && (bank != null || !nilo.horizontalCollision)) return Result.WALKING;
        if (!nilo.getNavigation().isDone() && idle < 3) return Result.WALKING;

        double dx = goal.getX() - nilo.getX(), dz = goal.getZ() - nilo.getZ();
        double heading = Math.atan2(dz, dx);
        boolean distant = dx * dx + dz * dz > 24 * 24;
        var dest = goal;
        if (distant) {
            double turn = switch (checks % 3) {
                case 1 -> 0.45;
                case 2 -> -0.45;
                default -> 0;
            };
            dest = waypoint(level, nilo, heading + turn, STEP);
            if (dest == null) return Result.WALKING;
        } else if (!level.isLoaded(dest) || !level.getWorldBorder().isWithinBounds(dest)
                || level.getBlockState(dest.below()).is(Blocks.LAVA)) return Result.WALKING;
        var path = nilo.getNavigation().createPath(dest, distant ? WAYPOINT_RANGE : (int) Math.max(1, range - 1));
        // Ao sair do desvio, testar o caminho direto antes de mudar de direção outra vez.
        boolean blocked = idle >= 3 || path == null || !path.canReach();
        if (blocked && remaining > 64 && detours < 2 && detour(level, nilo, heading)) return Result.WALKING;
        if (path != null && path.getNodeCount() > 1) nilo.getNavigation().moveTo(path, 1.05);
        return Result.WALKING;
    }
}
