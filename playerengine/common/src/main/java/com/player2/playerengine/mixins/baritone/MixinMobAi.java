package com.player2.playerengine.mixins.baritone;

import com.player2.playerengine.automaton.BaritoneProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MixinMobAi {
   @Inject(
      method = "serverAiStep",
      at = @At("HEAD"),
      cancellable = true
   )
   private void cancelMobAiTick(CallbackInfo ci) {
      Mob self = (Mob) (Object) this;
      if (BaritoneProvider.INSTANCE.isPathing(self)) {
         float forwardSpeed = self.zza;
         self.setSpeed((float) self.getAttributeValue(Attributes.MOVEMENT_SPEED));
         self.zza = forwardSpeed;
         ci.cancel();
      }
   }
}
