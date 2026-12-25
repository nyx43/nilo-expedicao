package com.player2.playerengine.util.baritone;

import java.lang.reflect.Type;
import net.minecraft.world.phys.Vec3;

/** One tracker sample. Closest approach depends on the destination and must never be stored here. */
public class CachedProjectile {
   public Vec3 velocity;
   public Vec3 position;
   public double gravity;
   public Type projectileType;
}
