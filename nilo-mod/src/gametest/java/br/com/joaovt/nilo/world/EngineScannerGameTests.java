package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.commands.BlockScanner;
import com.player2.playerengine.eventbus.EventBus;
import com.player2.playerengine.player2api.Character;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class EngineScannerGameTests implements FabricGameTest {
    // A troca de contexto é simulada. O scanner, os dois mundos e os lotes incrementais são reais.
    static final class Context extends PlayerEngineController {
        NiloEntity target;
        Context(NiloEntity first) {
            super(IBaritone.KEY.get(first), new Character("Nilo","Nilo","","","",new String[0]),"nilo-local");
            target=first;
            setManageChunks(false);
        }
        @Override public ServerLevel getWorld() {
            return target == null ? super.getWorld() : (ServerLevel) target.level();
        }
        @Override public LivingEntity getPlayer() {
            return target == null ? super.getPlayer() : target;
        }
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_exploration_negative")
    public void explorationUsesFloorOnNegativeBorders(GameTestHelper t) {
        var unit = NiloMod.COMPANION.create(t.getLevel());
        unit.moveTo(-16.25, 70, -0.25, 0, 0);
        var context = new Context(unit);
        try {
            var world = context.getBaritone().getWorldProvider().getCurrentWorld();
            new com.player2.playerengine.trackers.CacheTracker(context).tick();
            t.assertTrue(world.getCachedWorld().isCached(-17, -1), "Exploração registrada no chunk (-2, -1)");
        } finally {
            context.stop();
        }
        t.succeed();
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_incremental_world", timeoutTicks = 800)
    public void switchingWorldWhileScanningDropsOldCandidates(GameTestHelper t) {
        var from = t.getLevel();
        var to = from.getServer().getLevel(Level.NETHER);
        var marker = t.absolutePos(new BlockPos(3, 1, 3));
        var chunk = new net.minecraft.world.level.ChunkPos(marker);
        boolean forced = to.setChunkForced(chunk.x, chunk.z, true);
        var old = to.getBlockState(marker);
        from.setBlockAndUpdate(marker, Blocks.DIAMOND_BLOCK.defaultBlockState());
        to.setBlockAndUpdate(marker, Blocks.EMERALD_BLOCK.defaultBlockState());
        var a = NiloMod.COMPANION.create(from);
        var b = NiloMod.COMPANION.create(to);
        a.moveTo(marker.above(), 0, 0);
        b.moveTo(marker.above(), 0, 0);
        int base = EventBus.activeSubscriberCount();
        var c = new Context(a);
        var scanner = c.getBlockScanner();
        var seq = t.startSequence();
        seq.thenWaitUntil(() -> t.assertTrue(to.getChunkSource().getChunkNow(chunk.x, chunk.z) != null,
                "Aguardar região de destino"));
        seq.thenExecute(() -> {
            scanner.tick();
            t.assertTrue(scanner.getKnownLocations(Blocks.DIAMOND_BLOCK).contains(marker), "Marcador inicial");
            c.target = b;
            scanner.tick();
            t.assertTrue(!scanner.getKnownLocations(Blocks.DIAMOND_BLOCK).contains(marker)
                    && scanner.getKnownLocations(Blocks.EMERALD_BLOCK).contains(marker), "Mudança de dimensão");
        });
        seq.thenWaitUntil(() -> {
            scanner.tick();
            var regional = EngineIntegrityGameTests.regionalSnapshot(scanner);
            t.assertTrue(regional.containsKey(Blocks.EMERALD_BLOCK)
                    && ((java.util.Set<?>) regional.get(Blocks.EMERALD_BLOCK)).contains(marker), "Resultado do novo mundo");
        });
        seq.thenExecute(() -> {
            to.setBlockAndUpdate(marker, Blocks.AIR.defaultBlockState());
            t.assertFalse(scanner.getKnownLocations(Blocks.EMERALD_BLOCK).contains(marker), "Invalidar bloco removido");
            to.setBlockAndUpdate(marker, Blocks.GOLD_BLOCK.defaultBlockState());
            EventBus.publish(new com.player2.playerengine.eventbus.events.BlockPlaceEvent(marker,
                    Blocks.GOLD_BLOCK.defaultBlockState()));
            t.assertTrue(scanner.getKnownLocations(Blocks.GOLD_BLOCK).contains(marker), "Colocação recente");
            c.stop();
            scanner.tick();
            t.assertTrue(EngineIntegrityGameTests.regionalSnapshot(scanner).isEmpty()
                    && EventBus.activeSubscriberCount() == base, "Limpar candidatos e ouvintes");
            to.setBlockAndUpdate(marker, old);
            if (forced) to.setChunkForced(chunk.x, chunk.z, false);
        });
        seq.thenSucceed();
    }
}
