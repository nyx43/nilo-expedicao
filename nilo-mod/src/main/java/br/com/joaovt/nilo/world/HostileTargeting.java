package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.mixin.MobTargetAccess;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.ZombifiedPiglin;

/** Permite que mobs hostis naturais mirem o Nilo como fariam com um jogador comum. */
public final class HostileTargeting {
    private HostileTargeting() {}

    public static void attach(Entity entity) {
        if (!(entity instanceof Mob mob) || !(entity instanceof Enemy)) return;
        if (entity instanceof EnderMan || entity instanceof ZombifiedPiglin) return;
        var selector = ((MobTargetAccess) mob).nilo$targetSelector();
        for (var wrapped : selector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof TargetNiloGoal) return;
        }
        selector.addGoal(2, new TargetNiloGoal(mob));
    }

    private static final class TargetNiloGoal extends NearestAttackableTargetGoal<NiloEntity> {
        TargetNiloGoal(Mob mob) {
            super(mob, NiloEntity.class, true, TargetNiloGoal::eligible);
        }

        private static boolean eligible(LivingEntity target) {
            return target.isAlive() && !target.isSpectator();
        }

        @Override
        public boolean canUse() {
            if (mob.level().getDifficulty() == Difficulty.PEACEFUL) return false;
            if (mob instanceof Spider && mob.getLightLevelDependentMagicValue() >= 0.5F) return false;
            return super.canUse();
        }
    }
}
