package br.com.joaovt.nilo.mixin;

import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ExperienceOrb.class)
public interface ExperienceOrbAccess {
    @Accessor("count") int nilo$getCount();
    @Accessor("count") void nilo$setCount(int count);
}
