package br.com.joaovt.nilo.world;

import net.minecraft.server.level.ServerPlayer;

/** Trabalho em execução no servidor. A ordem persistida é independente da viagem ativa. */
interface CompanionTask {
    void tick(ServerPlayer owner);
    void stop();
    int gathered();
    int goal();
    default String activity() { return "cutting_short"; }
}
