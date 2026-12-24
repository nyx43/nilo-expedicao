package br.com.joaovt.nilo.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Somente no mod de testes. O servidor de GameTest do 1.21.1 fixa o gerador
 * plano e a altura -59. Use o gerador comum e isole as estruturas de ensaio
 * acima das árvores. Este mixin não é empacotado com o Nilo. */
@Mixin(GameTestServer.class)
abstract class NormalWorldTestMixin {
    @Redirect(method = "*", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/presets/WorldPresets;FLAT:Lnet/minecraft/resources/ResourceKey;"),
            require = 1)
    private static ResourceKey<WorldPreset> nilo$normalPreset() {
        return WorldPresets.NORMAL;
    }

    @ModifyConstant(method = "startTests", constant = @Constant(intValue = -59), require = 1)
    private int nilo$surface(int value) {
        return 220;
    }
}
