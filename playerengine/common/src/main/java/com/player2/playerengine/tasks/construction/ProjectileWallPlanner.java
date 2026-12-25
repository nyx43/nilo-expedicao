package com.player2.playerengine.tasks.construction;

import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.entity.LivingEntityInventory;
import com.player2.playerengine.util.baritone.CachedProjectile;
import com.player2.playerengine.util.helpers.EntityHelper;
import com.player2.playerengine.util.helpers.ItemHelper;
import com.player2.playerengine.util.helpers.ProjectileHelper;
import com.player2.playerengine.util.helpers.WorldHelper;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Observação, planejamento e confirmação no servidor para cobertura contra projéteis (Fase 1.1B).
 * Todos os métodos aqui são livres de efeitos colaterais para uso seguro na avaliação de prioridade.
 */
public final class ProjectileWallPlanner {
   public static final double MAX_PLACE_REACH = 4.5;
   public static final double MIN_WALL_TICKS_FOR_IN_FLIGHT = 3.0;
   public static final double MIN_WALL_TICKS_SINGLE_BLOCK = 2.0;
   public static final double MIN_THREAT_DISTANCE_FOR_WALL = 2.2;
   public static final double MAX_SHOOTER_DISTANCE = 12.0;
   private static final double[] CANDIDATE_DISTANCES = new double[]{1.25, 1.5, 2.0};

   private ProjectileWallPlanner() {
   }

   public record ProjectileThreat(
      Vec3 origin,
      Entity sourceEntity,
      boolean projectileInFlight,
      double distance,
      double estimatedTicksToImpact,
      String label
   ) {
   }

   public record WallPlan(
      boolean viable,
      boolean alreadyCovered,
      BlockPos footPos,
      BlockPos headPos,
      BlockPos nextBlockPos,
      BlockPos supportPos,
      Direction supportSide,
      int hotbarSlot,
      String materialId,
      String failReason
   ) {
      public static WallPlan covered() {
         return new WallPlan(false, true, null, null, null, null, null, -1, "-", "ja_coberto");
      }

      public static WallPlan infeasible(String reason) {
         return new WallPlan(false, false, null, null, null, null, null, -1, "-", reason);
      }

      public static WallPlan feasible(
         BlockPos footPos,
         BlockPos headPos,
         BlockPos nextBlockPos,
         BlockPos supportPos,
         Direction supportSide,
         int hotbarSlot,
         String materialId
      ) {
         return new WallPlan(true, false, footPos, headPos, nextBlockPos, supportPos, supportSide, hotbarSlot, materialId, "-");
      }
   }

   public static Optional<ProjectileThreat> observeThreat(PlayerEngineController mod, boolean allowEarlyBow) {
      LivingEntity player = mod.getPlayer();
      if (player == null || mod.getWorld() == null) {
         return Optional.empty();
      }
      Vec3 playerPos = player.position();
      Vec3 playerEye = player.getEyePosition();

      ProjectileThreat bestProjectile = null;
      double bestTime = Double.POSITIVE_INFINITY;
      List<CachedProjectile> projectiles = mod.getEntityTracker().getProjectiles();
      for (CachedProjectile projectile : projectiles) {
         if (projectile == null || projectile.position == null || projectile.velocity == null) {
            continue;
         }
         if (projectile.projectileType != Arrow.class
            && projectile.projectileType != SpectralArrow.class
            && projectile.projectileType != SmallFireball.class) {
            continue;
         }
         double distSqr = projectile.position.distanceToSqr(playerPos);
         if (distSqr >= 150.0) {
            continue;
         }
         if (playerPos.distanceToSqr(projectile.position) < playerPos.distanceToSqr(projectile.position.add(projectile.velocity))) {
            continue;
         }
         Vec3 expectedHit = ProjectileHelper.calculateArrowClosestApproach(projectile, playerPos);
         Vec3 delta = playerPos.subtract(expectedHit);
         double horizontalSq = delta.x * delta.x + delta.z * delta.z;
         double vertical = Math.abs(delta.y);
         if (horizontalSq >= 4.0 || vertical >= 10.0) {
            continue;
         }
         double dist = Math.sqrt(projectile.position.distanceToSqr(playerEye));
         double speed = projectile.velocity.length();
         double ticksToImpact = speed > 0.05 ? dist / speed : 0.0;
         if (ticksToImpact < bestTime) {
            bestTime = ticksToImpact;
            String projName = projectile.projectileType instanceof Class<?> projClass
               ? projClass.getSimpleName()
               : projectile.projectileType.getTypeName();
            bestProjectile = new ProjectileThreat(
               projectile.position,
               null,
               true,
               dist,
               ticksToImpact,
               projName + "@" + (int)Math.round(dist) + "m"
            );
         }
      }
      if (bestProjectile != null) {
         return Optional.of(bestProjectile);
      }

      int minBowTicks = allowEarlyBow ? 3 : 12;
      Entity bestShooter = null;
      double bestShooterDist = Double.POSITIVE_INFINITY;
      for (Skeleton skeleton : mod.getEntityTracker().getTrackedEntities(Skeleton.class)) {
         if (isThreateningShooter(mod, player, skeleton, minBowTicks)) {
            double dist = skeleton.distanceTo(player);
            if (dist < bestShooterDist) {
               bestShooterDist = dist;
               bestShooter = skeleton;
            }
         }
      }
      for (Stray stray : mod.getEntityTracker().getTrackedEntities(Stray.class)) {
         if (isThreateningShooter(mod, player, stray, minBowTicks)) {
            double dist = stray.distanceTo(player);
            if (dist < bestShooterDist) {
               bestShooterDist = dist;
               bestShooter = stray;
            }
         }
      }
      if (bestShooter instanceof LivingEntity shooter) {
         double ticksBeforeShot = Math.max(0.0, 20.0 - shooter.getTicksUsingItem());
         double flightTicks = bestShooterDist / 1.6;
         return Optional.of(new ProjectileThreat(
            shooter.getEyePosition(),
            shooter,
            false,
            bestShooterDist,
            ticksBeforeShot + flightTicks,
            "skeleton_bow@" + (int)Math.round(bestShooterDist) + "m"
         ));
      }
      return Optional.empty();
   }

   private static boolean isThreateningShooter(PlayerEngineController mod, LivingEntity player, LivingEntity shooter, int minBowTicks) {
      if (shooter == null || !shooter.isAlive()) {
         return false;
      }
      if (shooter.distanceTo(player) > MAX_SHOOTER_DISTANCE) {
         return false;
      }
      if (shooter.getTicksUsingItem() <= minBowTicks) {
         return false;
      }
      return EntityHelper.isAngryAtPlayer(mod, shooter) && shooter.hasLineOfSight(player);
   }

   public static boolean isLineOfAttackCovered(ServerLevel level, LivingEntity defender, Vec3 threatOrigin) {
      if (level == null || defender == null || threatOrigin == null) {
         return false;
      }
      Vec3 eye = defender.getEyePosition();
      Vec3 torso = defender.position().add(0.0, defender.getBbHeight() * 0.55, 0.0);
      return isRayBlocked(level, defender, threatOrigin, eye) && isRayBlocked(level, defender, threatOrigin, torso);
   }

   private static boolean isRayBlocked(ServerLevel level, LivingEntity defender, Vec3 from, Vec3 to) {
      var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, defender));
      if (hit.getType() != HitResult.Type.BLOCK) {
         return false;
      }
      double fullDist = from.distanceTo(to);
      double hitDist = from.distanceTo(hit.getLocation());
      return hitDist < fullDist - 0.15;
   }

   public static boolean isUsableWallBlock(PlayerEngineController mod, ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return false;
      }
      if (!ItemHelper.canThrowAwayStack(mod, stack)) {
         return false;
      }
      if (!(stack.getItem() instanceof BlockItem blockItem)) {
         return false;
      }
      Block block = blockItem.getBlock();
      if (block instanceof FallingBlock || isClickable(block)) {
         return false;
      }
      BlockState state = block.defaultBlockState();
      return state.blocksMotion() && state.getFluidState().isEmpty();
   }

   public static int findUsableHotbarBlockSlot(PlayerEngineController mod) {
      LivingEntityInventory inv = mod.getInventory();
      if (inv == null) {
         return -1;
      }
      int selected = inv.selectedSlot;
      if (selected >= 0 && selected <= 8 && isUsableWallBlock(mod, inv.main.get(selected))) {
         return selected;
      }
      for (int i = 0; i < 9 && i < inv.main.size(); i++) {
         if (isUsableWallBlock(mod, inv.main.get(i))) {
            return i;
         }
      }
      return -1;
   }

   public static boolean hasUsableBlockOutsideHotbar(PlayerEngineController mod) {
      LivingEntityInventory inv = mod.getInventory();
      if (inv == null) {
         return false;
      }
      for (int i = 9; i < inv.main.size(); i++) {
         if (isUsableWallBlock(mod, inv.main.get(i))) {
            return true;
         }
      }
      return false;
   }

   public static WallPlan planWall(PlayerEngineController mod, ProjectileThreat threat) {
      ServerLevel level = mod.getWorld();
      LivingEntity player = mod.getPlayer();
      if (level == null || player == null || threat == null) {
         return WallPlan.infeasible("sem_ameaca");
      }
      if (isLineOfAttackCovered(level, player, threat.origin())) {
         return WallPlan.covered();
      }
      if (threat.projectileInFlight() && threat.estimatedTicksToImpact() < MIN_WALL_TICKS_SINGLE_BLOCK) {
         return WallPlan.infeasible("tardia");
      }
      if (threat.distance() < MIN_THREAT_DISTANCE_FOR_WALL) {
         return WallPlan.infeasible("muito_perto");
      }

      int hotbarSlot = findUsableHotbarBlockSlot(mod);
      if (hotbarSlot < 0) {
         return WallPlan.infeasible(hasUsableBlockOutsideHotbar(mod) ? "material_fora_barra" : "sem_material");
      }
      ItemStack matStack = mod.getInventory().main.get(hotbarSlot);
      String materialId = BuiltInRegistries.ITEM.getKey(matStack.getItem()).toString();

      Vec3 playerPos = player.position();
      Vec3 playerEye = player.getEyePosition();
      Vec3 horiz = new Vec3(threat.origin().x - playerPos.x, 0.0, threat.origin().z - playerPos.z);
      if (horiz.lengthSqr() < 1.0E-4) {
         return WallPlan.infeasible("sem_direcao");
      }
      Vec3 dir = horiz.normalize();
      BlockPos playerFoot = player.blockPosition();
      BlockPos threatBlock = BlockPos.containing(threat.origin());
      Vec3 torso = playerPos.add(0.0, player.getBbHeight() * 0.55, 0.0);
      boolean anyColumnOnLine = false;
      boolean anyTooLateForTwoBlocks = false;

      for (double dist : CANDIDATE_DISTANCES) {
         BlockPos footPos = computeWallFootPos(playerPos, dir, dist);
         BlockPos headPos = footPos.above();
         if ((footPos.getX() == playerFoot.getX() && footPos.getZ() == playerFoot.getZ())
            || (footPos.getX() == threatBlock.getX() && footPos.getZ() == threatBlock.getZ())) {
            continue;
         }
         if (!columnInterceptsLineOfAttack(footPos, headPos, threat.origin(), playerEye, torso)) {
            continue;
         }
         anyColumnOnLine = true;
         boolean headSolid = WorldHelper.isSolidBlock(mod, headPos);
         boolean footSolid = WorldHelper.isSolidBlock(mod, footPos);
         if (!headSolid && canPlace(mod, headPos)) {
            Direction headSupport = findReachablePlaceSide(mod, playerEye, headPos);
            if (headSupport != null) {
               return WallPlan.feasible(footPos, headPos, headPos, headPos.relative(headSupport), headSupport, hotbarSlot, materialId);
            }
            // Se o bloco na altura dos olhos ainda não tem apoio, ergue o bloco de base 1 bloco abaixo (máx. 2 blocos).
            if (!footSolid && canPlace(mod, footPos)) {
               if (threat.projectileInFlight() && threat.estimatedTicksToImpact() < MIN_WALL_TICKS_FOR_IN_FLIGHT) {
                  anyTooLateForTwoBlocks = true;
                  continue;
               }
               Direction footSupport = findReachablePlaceSide(mod, playerEye, footPos);
               if (footSupport != null) {
                  return WallPlan.feasible(footPos, headPos, footPos, footPos.relative(footSupport), footSupport, hotbarSlot, materialId);
               }
            }
         } else if (headSolid && !footSolid && canPlace(mod, footPos)) {
            // Cabeça já está coberta por apoio lateral, mas tronco ainda exposto: fecha o bloco de base.
            Direction footSupport = findReachablePlaceSide(mod, playerEye, footPos);
            if (footSupport != null) {
               return WallPlan.feasible(footPos, headPos, footPos, footPos.relative(footSupport), footSupport, hotbarSlot, materialId);
            }
         }
      }
      if (!anyColumnOnLine) {
         return WallPlan.infeasible("fora_linha_ataque");
      }
      if (anyTooLateForTwoBlocks) {
         return WallPlan.infeasible("tardia");
      }
      return WallPlan.infeasible("sem_apoio");
   }

   public static BlockPos computeWallFootPos(Vec3 playerPos, Vec3 horizontalDir, double distance) {
      int x = Mth.floor(playerPos.x + distance * horizontalDir.x);
      int y = Mth.floor(playerPos.y);
      int z = Mth.floor(playerPos.z + distance * horizontalDir.z);
      return new BlockPos(x, y, z);
   }

   public static double computeTargetYaw(double fromX, double fromZ, double targetX, double targetZ) {
      return Math.toDegrees(Math.atan2(targetZ - fromZ, targetX - fromX)) - 90.0;
   }

   public static double computeTargetPitch(double eyeX, double eyeY, double eyeZ, double targetX, double targetY, double targetZ) {
      double diffX = targetX - eyeX;
      double diffY = targetY - eyeY;
      double diffZ = targetZ - eyeZ;
      double diffXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);
      return -Math.toDegrees(Math.atan2(diffY, diffXZ));
   }

   public static boolean columnInterceptsLineOfAttack(
      BlockPos footPos, BlockPos headPos, Vec3 threatOrigin, Vec3 playerEye, Vec3 playerTorso
   ) {
      AABB column = new AABB(
         footPos.getX(), footPos.getY(), footPos.getZ(),
         headPos.getX() + 1.0, headPos.getY() + 1.0, headPos.getZ() + 1.0
      );
      return column.clip(threatOrigin, playerEye).isPresent() && column.clip(threatOrigin, playerTorso).isPresent();
   }

   public static boolean interceptsLine(BlockPos blockPos, Vec3 threatOrigin, Vec3 playerEye, Vec3 playerTorso) {
      AABB box = new AABB(blockPos);
      return box.clip(threatOrigin, playerEye).isPresent() || box.clip(threatOrigin, playerTorso).isPresent();
   }

   public static Direction findReachablePlaceSide(PlayerEngineController mod, Vec3 eyes, BlockPos blockPos) {
      ServerLevel level = mod.getWorld();
      if (level == null || !level.isLoaded(blockPos)) {
         return null;
      }
      for (Direction side : Direction.values()) {
         BlockPos neighbor = blockPos.relative(side);
         if (!level.isLoaded(neighbor)) {
            continue;
         }
         BlockState state = level.getBlockState(neighbor);
         if (state.isAir() || isClickable(state.getBlock()) || !state.getFluidState().isEmpty() || !state.blocksMotion()) {
            continue;
         }
         Vec3 hitPos = hitPointOnFace(blockPos, side);
         if (eyes.distanceToSqr(hitPos) <= MAX_PLACE_REACH * MAX_PLACE_REACH) {
            return side;
         }
      }
      return null;
   }

   public static Vec3 hitPointOnFace(BlockPos blockPos, Direction sideToSupport) {
      return Vec3.atCenterOf(blockPos).add(
         sideToSupport.getStepX() * 0.5,
         sideToSupport.getStepY() * 0.5,
         sideToSupport.getStepZ() * 0.5
      );
   }

   public static boolean canPlace(PlayerEngineController mod, BlockPos blockPos) {
      return canPlace(mod, blockPos, true);
   }

   public static boolean canPlace(PlayerEngineController mod, BlockPos blockPos, boolean checkEntities) {
      ServerLevel world = mod.getWorld();
      if (blockPos == null || world == null || !world.isLoaded(blockPos)) {
         return false;
      }
      if (!Level.isInSpawnableBounds(blockPos) || !world.isInWorldBounds(blockPos)) {
         return false;
      }
      if (!world.getBlockState(blockPos).canBeReplaced()) {
         return false;
      }
      return !checkEntities || world.isUnobstructed(Blocks.OBSIDIAN.defaultBlockState(), blockPos, CollisionContext.empty());
   }

   public static boolean isClickable(Block block) {
      return block instanceof CraftingTableBlock
         || block instanceof AnvilBlock
         || block instanceof ButtonBlock
         || block instanceof BasePressurePlateBlock
         || block instanceof BaseEntityBlock
         || block instanceof BedBlock
         || block instanceof FenceGateBlock
         || block instanceof DoorBlock
         || block instanceof NoteBlock
         || block instanceof TrapDoorBlock;
   }
}
