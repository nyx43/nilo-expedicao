package com.player2.playerengine.util.helpers;

import com.player2.playerengine.util.Debug;
import com.player2.playerengine.util.baritone.CachedProjectile;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

public class ProjectileHelper {
   public static final double ARROW_GRAVITY_ACCEL = 0.05F;
   public static final double THROWN_ENTITY_GRAVITY_ACCEL = 0.03;

   public static boolean hasGravity(Projectile entity) {
      return entity instanceof AbstractHurtingProjectile ? false : !entity.isNoGravity();
   }

   public static final double DODGE_RADIUS = 2.0;
   public static final double DODGE_HEIGHT = 2.5;
   // A shot already within the body and arrow hit margin can still connect this tick.
   private static final double CONTACT_RADIUS_SQ = 0.6 * 0.6;
   private static final int PREDICTION_TICKS = 24;
   private static final double AIR_DRAG = 0.99F;
   private static final double MIN_HORIZONTAL_SPEED_SQ = 1.0E-12;

   public record Approach(Vec3 point, double ticks, double horizontalSq) {}

   /** A bounded sweep of future tick segments. Null means no threat within the requested margins. */
   public static Approach predictThreat(CachedProjectile shot, Vec3 feet, double radius, double vertical) {
      if (shot == null || shot.position == null || shot.velocity == null || !(radius > 0 && vertical > 0)) {
         return null;
      }
      return sweep(shot.position, shot.velocity, shot.gravity, feet, radius * radius, vertical);
   }

   private static Approach sweep(Vec3 start, Vec3 velocity, double gravity, Vec3 target, double radiusSq, double vertical) {
      // In air an arrow moves first, then drag and gravity change next tick's velocity.
      // Gravity-free projectiles use a linear extrapolation from the latest tracker sample.
      double drag = gravity == 0 ? 1.0 : AIR_DRAG;
      double x = start.x - target.x, y = start.y - target.y, z = start.z - target.z;
      double vx = velocity.x, vy = velocity.y, vz = velocity.z;
      double speedSq = vx * vx + vz * vz;
      boolean verticalShot = speedSq < MIN_HORIZONTAL_SPEED_SQ;
      double along = -(x * vx + z * vz);
      boolean bounded = Double.isFinite(vertical);
      if (!Double.isFinite(x + y + z + vx + vy + vz + gravity) || !Double.isFinite(speedSq)) {
         return null;
      }
      if (!verticalShot) {
         // Horizontal drag changes speed, but not direction. Reject misses before stepping.
         double cross = x * vz - z * vx;
         if (cross * cross >= radiusSq * speedSq || (bounded && along < 0 && x * x + z * z >= CONTACT_RADIUS_SQ)) {
            return null;
         }
      } else if (x * x + z * z >= radiusSq) {
         return null;
      }

      // A node denotes the feet. Allow a block of downward clearance for a descending
      // shot and cover the body plus a small margin above the head.
      double low = bounded ? -Math.min(1.0, vertical) : Double.NEGATIVE_INFINITY;
      double high = bounded ? Math.min(DODGE_HEIGHT, vertical) : Double.POSITIVE_INFINITY;
      double bestSq = radiusSq;
      double bestTime = -1;
      double bestX = 0, bestY = 0, bestZ = 0;
      for (int tick = 0; tick < PREDICTION_TICKS; tick++) {
         if (y < low && vy <= 0) break;
         double from = 0, to = 1;
         if (vy != 0) {
            double a = (low - y) / vy, b = (high - y) / vy;
            from = Math.max(0, Math.min(a, b));
            to = Math.min(1, Math.max(a, b));
         } else if (y < low || y > high) {
            to = -1;
         }
         double projection = verticalShot ? (vy == 0 ? 0 : -y / vy) : -(x * vx + z * vz) / (vx * vx + vz * vz);
         if (from <= to) {
            double u = Math.clamp(projection, from, to);
            double dx = x + u * vx, dz = z + u * vz;
            double distanceSq = dx * dx + dz * dz;
            if (distanceSq < bestSq) {
               bestSq = distanceSq;
               bestTime = tick + u;
               bestX = dx;
               bestY = y + u * vy;
               bestZ = dz;
            }
         }
         // Past the horizontal minimum no later segment can improve an accepted point.
         if (bestTime >= 0 && (verticalShot || projection <= 1)) break;
         x += vx;
         y += vy;
         z += vz;
         if (projection <= 1 && !verticalShot && x * x + z * z >= radiusSq) break;
         vx *= drag;
         vy = vy * drag - gravity;
         vz *= drag;
      }
      return bestTime < 0 ? null : new Approach(target.add(bestX, bestY, bestZ), bestTime, bestSq);
   }

   public static Vec3 calculateArrowClosestApproach(Vec3 origin, Vec3 velocity, double gravity, Vec3 target) {
      Approach result = sweep(origin, velocity, gravity, target, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
      return result == null ? origin : result.point();
   }

   public static Vec3 calculateArrowClosestApproach(CachedProjectile projectile, Vec3 pos) {
      return calculateArrowClosestApproach(projectile.position, projectile.velocity, projectile.gravity, pos);
   }

   public static double[] calculateAnglesForSimpleProjectileMotion(double launchHeight, double launchTargetDistance, double launchVelocity, double gravity) {
      double y = -1.0 * launchHeight;
      double root = launchVelocity * launchVelocity * launchVelocity * launchVelocity
         - gravity * (gravity * launchTargetDistance * launchTargetDistance + 2.0 * y * launchVelocity * launchVelocity);
      if (root < 0.0) {
         Debug.logMessage("Not enough velocity, returning 45 degrees.");
         return new double[]{45.0, 45.0};
      } else {
         double tanTheta0 = (launchVelocity * launchVelocity + Math.sqrt(root)) / gravity * launchTargetDistance;
         double tanTheta1 = (launchVelocity * launchVelocity - Math.sqrt(root)) / gravity * launchTargetDistance;
         double[] angles = new double[]{Math.toDegrees(Math.atan(tanTheta0)), Math.toDegrees(Math.atan(tanTheta1))};
         return new double[]{Math.min(angles[0], angles[1]), Math.max(angles[0], angles[1])};
      }
   }

   public static Vec3 getThrowOrigin(Entity entity) {
      return entity.position().subtract(0.0, 0.1, 0.0);
   }

   @Deprecated
   private static double getNearestTimeOfShotProjectile(Vec3 shootOrigin, Vec3 shootVelocity, double yGravity, Vec3 playerOrigin) {
      Vec3 D = playerOrigin.subtract(shootOrigin);
      double a = yGravity * yGravity / 2.0;
      double b = -(3.0 * yGravity * shootVelocity.y) / 2.0;
      double c = shootVelocity.lengthSqr() + yGravity * shootVelocity.y;
      double d = -1.0 * shootVelocity.dot(D);
      double p = -b / 3.0 * a;
      double q = p * p * p + (b * c - 3.0 * a * d) / 6.0 * a * a;
      double r = c / 3.0 * a;
      double rootInner = q * q + Math.pow(r - p * p, 3.0);
      if (rootInner < 0.0) {
         return -1.0;
      } else {
         rootInner = Math.sqrt(rootInner);
         double outerPreCubeLeft = q + rootInner;
         double outerPreCubeRight = q - rootInner;
         return Math.pow(outerPreCubeLeft, 0.3333333333333333) + Math.pow(outerPreCubeRight, 0.3333333333333333) + p;
      }
   }
}
