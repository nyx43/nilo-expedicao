package br.com.joaovt.nilo.fabric;

import br.com.joaovt.nilo.world.BlockBreakHooks;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Encaminha a autorização ao evento de proteção do Fabric em nome do dono. */
final class TreeBreakEvents implements BlockBreakHooks {

    @Override
    public boolean allowed(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state) {
        if (!level.mayInteract(owner, pos)) return false;
        if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, owner, pos, state, null)) return true;
        PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, owner, pos, state, null);
        return false;
    }

    @Override
    public void broken(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state) {
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, owner, pos, state, null);
    }
}
