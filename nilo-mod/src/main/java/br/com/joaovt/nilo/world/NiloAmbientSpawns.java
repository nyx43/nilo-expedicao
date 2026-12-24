package br.com.joaovt.nilo.world;

import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Mantém o spawn natural de monstros à noite e em cavernas escuras ao redor do Nilo
 * quando não há jogador em sobrevivência por perto (por exemplo, observação em espectador
 * ou expedição autônoma distante), respeitando bioma, luz e regras vanilla.
 */
final class NiloAmbientSpawns {
    private static final int LOCAL_CAP = 28;
    private static final int COUNT_RADIUS = 96;
    private static final int MIN_DIST = 24;
    private static final int MAX_DIST = 52;
    private static final int ATTEMPTS_PER_SECOND = 6;

    private NiloAmbientSpawns() {}

    static void tick(ServerLevel level, NiloEntity nilo) {
        if (!nilo.isAlive() || nilo.isDeadOrDying()) return;
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        if (!nilo.collecting() && !nilo.hasPausedAutonomous()) return;
        if (nilo.tickCount % 20 != 0) return;

        // Se já existe um jogador em sobrevivência/aventura perto, o spawner vanilla já cobre a área.
        boolean survivalPlayerNearby = !level.getPlayers(player ->
                player.isAlive() && !player.isSpectator() && player.distanceToSqr(nilo) < 128.0 * 128.0).isEmpty();
        if (survivalPlayerNearby) return;

        BlockPos origin = nilo.blockPosition();
        spawnNear(level, origin, ATTEMPTS_PER_SECOND, attempt -> findSpawn(level, nilo, origin, attempt));
    }

    static int spawnNear(ServerLevel level, BlockPos origin, int attempts, IntFunction<Mob> findCandidate) {
        int nearbyMonsters = level.getEntitiesOfClass(Mob.class,
                new AABB(origin).inflate(COUNT_RADIUS),
                mob -> mob.isAlive() && mob instanceof Enemy).size();
        int spawnLimit = Math.min(2, LOCAL_CAP - nearbyMonsters);
        int spawned = 0;
        for (int i = 0; i < attempts && spawned < spawnLimit; i++) {
            Mob mob = findCandidate.apply(i);
            if (mob == null) continue;
            var hostiles = mob.getSelfAndPassengers().filter(entity -> entity instanceof Enemy).toList();
            if (hostiles.isEmpty() || hostiles.size() > spawnLimit - spawned) continue;
            if (level.tryAddFreshEntityWithPassengers(mob)) {
                for (var hostile : hostiles) {
                    if (level.getEntity(hostile.getUUID()) == hostile) spawned++;
                }
            }
        }
        return spawned;
    }

    private static Mob findSpawn(ServerLevel level, NiloEntity nilo, BlockPos origin, int attempt) {
        var random = level.random;
        double angle = random.nextDouble() * Math.PI * 2.0;
        double dist = MIN_DIST + random.nextDouble() * (MAX_DIST - MIN_DIST);
        int x = origin.getX() + (int) Math.round(Math.cos(angle) * dist);
        int z = origin.getZ() + (int) Math.round(Math.sin(angle) * dist);
        if (!level.isLoaded(new BlockPos(x, origin.getY(), z))) return null;

        // Alterna entre superfície (noite) e camada próxima ao Nilo (cavernas).
        int y;
        if (attempt % 2 == 0) {
            y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        } else {
            y = origin.getY() + random.nextInt(17) - 8;
        }
        if (y <= level.getMinBuildHeight() + 1 || y >= level.getMaxBuildHeight() - 2
                || Math.abs(y - origin.getY()) > COUNT_RADIUS) return null;
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.isLoaded(pos)) return null;
        if (pos.distToCenterSqr(nilo.getX(), nilo.getY(), nilo.getZ()) < MIN_DIST * MIN_DIST) return null;
        boolean tooCloseToPlayer = !level.getPlayers(player ->
                player.isAlive() && !player.isSpectator() && pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) < MIN_DIST * MIN_DIST).isEmpty();
        if (tooCloseToPlayer) return null;

        var entries = level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER);
        var picked = entries.getRandom(random);
        if (picked.isEmpty()) return null;
        EntityType<?> type = picked.get().type;
        if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)) return null;
        if (!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, random)) return null;

        var created = type.create(level);
        if (!(created instanceof Mob mob)) return null;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        if (!mob.checkSpawnRules(level, MobSpawnType.NATURAL) || !mob.checkSpawnObstruction(level)) return null;
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
        return mob;
    }
}
