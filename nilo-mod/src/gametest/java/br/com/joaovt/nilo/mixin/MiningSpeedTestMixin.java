package br.com.joaovt.nilo.mixin;

import com.player2.playerengine.automaton.api.entity.LivingEntityInteractionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = LivingEntityInteractionManager.class, remap = false)
abstract class MiningSpeedTestMixin {
    @Inject(method = "calcBlockBreakingDelta", at = @At("HEAD"), cancellable = true)
    private void nilo$controlSelectedOreSpeed(BlockState state, LivingEntity miner, BlockGetter world,
                                               BlockPos pos, CallbackInfoReturnable<Float> result) {
        if (miner.getTags().contains("nilo_test_mining_stall:" + pos.asLong())) {
            result.setReturnValue(0.0F);
        }
        if (miner.getTags().contains("nilo_test_mining_slow:" + pos.asLong())) {
            result.setReturnValue(0.003F);
        }
    }
}
