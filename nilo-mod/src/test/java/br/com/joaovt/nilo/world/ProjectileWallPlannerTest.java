package br.com.joaovt.nilo.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.player2.playerengine.tasks.construction.ProjectileWallPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class ProjectileWallPlannerTest {

    @Test
    void wallFootPosUsesFloorAcrossPositiveAndNegativeCoordinates() {
        // Coordenadas positivas: (10.5, 64.0, 20.5) olhando +X (1.5 blocos -> x=12.0 -> 12).
        BlockPos posPlus = ProjectileWallPlanner.computeWallFootPos(
                new Vec3(10.5, 64.0, 20.5), new Vec3(1.0, 0.0, 0.0), 1.5);
        assertEquals(new BlockPos(12, 64, 20), posPlus);

        // Coordenadas negativas fracionárias onde (int) truncaria errado em direção a zero:
        // player (-0.3, 79.0, -0.3) olhando -X (1.5 blocos -> x=-1.8 -> floor=-2, (int)=-1!).
        BlockPos posNegX = ProjectileWallPlanner.computeWallFootPos(
                new Vec3(-0.3, 79.0, -0.3), new Vec3(-1.0, 0.0, 0.0), 1.5);
        assertEquals(new BlockPos(-2, 79, -1), posNegX);

        // Coordenadas da expedição natural da bruxa (-120.21, 79.0, -53.4) olhando -Z.
        BlockPos posExpedition = ProjectileWallPlanner.computeWallFootPos(
                new Vec3(-120.21, 79.0, -53.4), new Vec3(0.0, 0.0, -1.0), 1.5);
        assertEquals(new BlockPos(-121, 79, -55), posExpedition);

        // Coordenadas negativas olhando +Z: (-5.2, -10.0, -5.2) + (0,0,1)*1.5 -> z=-3.7 -> floor=-4 (não -3!).
        BlockPos posNegZ = ProjectileWallPlanner.computeWallFootPos(
                new Vec3(-5.2, -10.0, -5.2), new Vec3(0.0, 0.0, 1.0), 1.5);
        assertEquals(new BlockPos(-6, -10, -4), posNegZ);
    }

    @Test
    void targetPitchLooksDownAtFloorAndUpAtHigherTarget() {
        double eyeY = 64.0 + 1.62;
        // Alvo na altura do chão (y=64.0) a 1.5m à frente: precisa olhar para baixo (pitch positivo em Minecraft).
        double pitchFloor = ProjectileWallPlanner.computeTargetPitch(0.5, eyeY, 0.5, 2.0, 64.0, 0.5);
        assertTrue(pitchFloor > 40.0 && pitchFloor < 52.0,
                "Pitch para bloco de base deve ser positivo (~47°), obtido=" + pitchFloor);

        // Alvo exatamente na altura do olho: pitch = 0.
        double pitchLevel = ProjectileWallPlanner.computeTargetPitch(0.5, eyeY, 0.5, 2.0, eyeY, 0.5);
        assertEquals(0.0, pitchLevel, 1.0E-6);

        // Alvo acima do olho: pitch negativo.
        double pitchUp = ProjectileWallPlanner.computeTargetPitch(0.5, eyeY, 0.5, 2.0, eyeY + 1.5, 0.5);
        assertTrue(pitchUp < -40.0 && pitchUp > -50.0,
                "Pitch para bloco acima do olho deve ser negativo (~-45°), obtido=" + pitchUp);
    }

    @Test
    void columnInterceptsLineOfAttackInAllQuadrantsAndRejectsOffLineCover() {
        // Quadrante negativo (-120, 70, -50) com ameaça a Oeste (-129, 71.5, -50).
        Vec3 playerEyeNeg = new Vec3(-120.5, 71.62, -50.5);
        Vec3 playerTorsoNeg = new Vec3(-120.5, 70.99, -50.5);
        Vec3 threatWest = new Vec3(-129.5, 71.5, -50.5);
        BlockPos validFootNeg = new BlockPos(-123, 70, -51);
        assertTrue(ProjectileWallPlanner.columnInterceptsLineOfAttack(
                validFootNeg, validFootNeg.above(), threatWest, playerEyeNeg, playerTorsoNeg),
                "Coluna na linha de ataque em coordenadas negativas deve interceptar olho e tronco");

        // Bloco deslocado lateralmente fora da linha de tiro NÃO deve contar como cobertura.
        BlockPos sideFootNeg = new BlockPos(-123, 70, -53);
        assertFalse(ProjectileWallPlanner.columnInterceptsLineOfAttack(
                sideFootNeg, sideFootNeg.above(), threatWest, playerEyeNeg, playerTorsoNeg),
                "Coluna lateral fora da linha de tiro deve ser rejeitada");

        // Tiro vindo muito de cima (altura +10m) passa por cima da coluna de 2 blocos: rejeitado.
        Vec3 threatHighAbove = new Vec3(-124.5, 82.0, -50.5);
        assertFalse(ProjectileWallPlanner.columnInterceptsLineOfAttack(
                validFootNeg, validFootNeg.above(), threatHighAbove, playerEyeNeg, playerTorsoNeg),
                "Tiro muito elevado que passa sobre a coluna de 2 blocos não deve ser considerado coberto");
    }
}
