package br.com.joaovt.nilo.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/** Autorização e notificação de quebra fornecidas pelo carregador do mod. */
public interface BlockBreakHooks {
    boolean allowed(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state);
    void broken(ServerLevel level, ServerPlayer owner, BlockPos pos, BlockState state);
}
