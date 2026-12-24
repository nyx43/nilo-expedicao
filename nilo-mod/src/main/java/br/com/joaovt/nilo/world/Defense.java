package br.com.joaovt.nilo.world;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.AABB;

/** Defesa próxima do companheiro e do jogador. */
final class Defense {
    private static final double RANGE_SQR = 64.0D;
    private static final double ATTACK_RANGE_SQR = 6.25D;
    private static final double MOVE_SPEED = 1.15D;
    private static final int SCAN_INTERVAL = 10;
    private static final int ATTACK_COOLDOWN = 20;
    private static final int MAX_THREATS = 3;
    private static final float MIN_HEALTH = 6.0F;

    private Monster target;
    private int nextScanTick;
    private int nextAttackTick;

    boolean act(NiloEntity nilo, ServerPlayer owner) {
        if (nilo.getHealth() < MIN_HEALTH || nilo.level() != owner.level()) {
            target = null;
            return false;
        }
        int tick = nilo.tickCount;
        if (tick >= nextScanTick) {
            nextScanTick = tick + SCAN_INTERVAL;
            target = scan(nilo, owner);
        }
        if (!isValidTarget(target, nilo, owner)) {
            target = null;
            return false;
        }
        if (nilo.distanceToSqr(target) <= ATTACK_RANGE_SQR && nilo.hasLineOfSight(target)) {
            nilo.getNavigation().stop();
            nilo.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (tick >= nextAttackTick) {
                nilo.swing(InteractionHand.MAIN_HAND);
                nilo.doHurtTarget(target);
                nextAttackTick = tick + ATTACK_COOLDOWN;
            }
        } else {
            nilo.getNavigation().moveTo(target, MOVE_SPEED);
        }
        return true;
    }

    private Monster scan(NiloEntity nilo, ServerPlayer owner) {
        AABB box = nilo.getBoundingBox().inflate(8.0D);
        List<Monster> monsters = nilo.level().getEntitiesOfClass(Monster.class, box, Monster::isAlive);
        Monster closest = null;
        double closestDist = Double.MAX_VALUE;
        int threats = 0;

        for (Monster monster : monsters) {
            if (monster.level() != nilo.level() || monster.level() != owner.level()) {
                continue;
            }
            double distToNilo = monster.distanceToSqr(nilo);
            if (distToNilo > RANGE_SQR || monster.distanceToSqr(owner) > RANGE_SQR) {
                continue;
            }
            if (monster instanceof Creeper) {
                return null;
            }
            if (monster instanceof Warden || monster instanceof WitherBoss) {
                continue;
            }
            if (monster.getTarget() != owner && monster.getTarget() != nilo) {
                continue;
            }
            if (++threats > MAX_THREATS) {
                return null;
            }
            if (distToNilo < closestDist) {
                closestDist = distToNilo;
                closest = monster;
            }
        }
        return closest;
    }

    private boolean isValidTarget(Monster monster, NiloEntity nilo, ServerPlayer owner) {
        return monster != null
                && monster.isAlive()
                && monster.level() == nilo.level()
                && monster.level() == owner.level()
                && !(monster instanceof Creeper)
                && !(monster instanceof Warden)
                && !(monster instanceof WitherBoss)
                && (monster.getTarget() == owner || monster.getTarget() == nilo)
                && monster.distanceToSqr(nilo) <= RANGE_SQR
                && monster.distanceToSqr(owner) <= RANGE_SQR;
    }
}
