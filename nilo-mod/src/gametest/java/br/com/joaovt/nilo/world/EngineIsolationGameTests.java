package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.fabric.NiloMod;
import com.player2.playerengine.PlayerEngineController;
import com.player2.playerengine.tasks.speedrun.beatgame.BeatMinecraftTask;
import com.player2.playerengine.automaton.api.utils.input.Input;
import java.lang.reflect.Field;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Examina as missões no mesmo tick, antes de qualquer deslocamento no mundo. */
public final class EngineIsolationGameTests implements FabricGameTest {
    private static final class Mission {
        final ServerPlayer owner;
        final NiloEntity unit;
        final Item marker;
        PlayerEngineController controller;
        BeatMinecraftTask root;

        @SuppressWarnings("removal")
        Mission(GameTestHelper test, int x, Item marker, boolean nether) {
            this.marker = marker;
            owner = test.makeMockServerPlayerInLevel();
            var level = nether ? test.getLevel().getServer().getLevel(Level.NETHER) : test.getLevel();
            test.assertTrue(level != null, "Dimensão ausente");
            var pos = nether ? new BlockPos(x, 84, 4) : test.absolutePos(new BlockPos(x, 1, 4));
            if (nether) owner.teleportTo(level, pos.getX(), pos.getY(), pos.getZ() - 1, 0, 0);
            else owner.moveTo(pos.north(), 0, 0);
            unit = NiloMod.COMPANION.create(level);
            unit.bind(owner);
            unit.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            test.assertTrue(level.addFreshEntity(unit), "Falha ao criar Nilo");
            unit.backpack().setItem(0, new ItemStack(marker, 3));
        }

        void start(GameTestHelper test) {
            test.assertTrue(unit.runEngine(owner, WorkNote.COMPLETE, ctrl -> {
                controller = ctrl;
                root = new BeatMinecraftTask(ctrl);
                return root;
            }), "Missão recusada");
            check(test);
        }

        void check(GameTestHelper test) {
            test.assertTrue(!controller.isStopping && controller.getOwner() == owner
                    && controller.getPlayer() == unit && controller.getWorld() == owner.serverLevel()
                    && unit.belongsTo(owner), "Controlador, dono ou dimensão divergente");
            test.assertTrue(unit.backpack().countItem(marker) == 3, "Inventário divergente");
        }

        void close() {
            if (controller != null && !controller.isStopping) unit.cancelOrder(owner);
            unit.discard();
        }
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = BeatMinecraftTask.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @GameTest(template = "nilo_tests:cliff", batch = "portal_solo")
    public void portalSolo(GameTestHelper test) throws ReflectiveOperationException {
        Mission a = new Mission(test, 2, Items.APPLE, false);
        try {
            a.start(test);
            Field search = field("locateStrongholdTask");
            Object first = search.get(a.root);
            a.check(test);
            test.assertTrue(first != null && first == search.get(a.root), "Busca instável sem concorrente");
            test.assertTrue(!field("openingEndPortal").getBoolean(a.root), "Abertura prematura");
        } finally {
            a.close();
        }
        test.succeed();
    }

    @GameTest(template = "nilo_tests:cliff", batch = "portal_duplo")
    public void portalPair(GameTestHelper test) throws ReflectiveOperationException {
        pair(test, false, false);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "portal_inverso")
    public void portalReverse(GameTestHelper test) throws ReflectiveOperationException {
        pair(test, true, false);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "portal_mundos")
    public void portalDimensions(GameTestHelper test) throws ReflectiveOperationException {
        pair(test, false, true);
    }

    @GameTest(template = "nilo_tests:cliff", batch = "portal_mundos_inverso")
    public void portalDimensionsReverse(GameTestHelper test) throws ReflectiveOperationException {
        pair(test, true, true);
    }

    private void pair(GameTestHelper test, boolean reverse, boolean nether) throws ReflectiveOperationException {
        Mission left = new Mission(test, 2, Items.APPLE, false);
        Mission right = new Mission(test, 6, Items.CARROT, nether);
        Mission a = reverse ? right : left;
        Mission b = reverse ? left : right;
        Field search = field("locateStrongholdTask");
        Field opening = field("openingEndPortal");
        try {
            test.assertTrue(!a.owner.getUUID().equals(b.owner.getUUID()), "Donos iguais");
            a.start(test);
            Object initial = search.get(a.root);
            var observer = a.controller.getDiagnosticListener();
            a.controller.getInputControls().hold(Input.JUMP);
            test.assertTrue(observer != null && initial != null, "Missão incompleta");
            b.start(test);
            a.check(test);
            test.assertTrue(a.controller != b.controller && a.root != b.root, "Raízes compartilhadas");
            boolean stable = initial == search.get(a.root);
            boolean shared = search.get(a.root) == search.get(b.root);
            // Simula somente o marcador de abertura. Não há travessia do portal neste teste.
            boolean saved = opening.getBoolean(b.root);
            boolean leaked;
            try {
                opening.setBoolean(b.root, true);
                leaked = opening.getBoolean(a.root);
            } finally {
                opening.setBoolean(b.root, saved);
            }
            test.assertTrue(!b.controller.getInputControls().isHeldDown(Input.JUMP), "Entrada herdada");
            b.controller.getInputControls().hold(Input.SNEAK);
            test.assertTrue(b.controller.getDiagnosticListener() != null
                    && b.controller.getDiagnosticListener() != observer, "Observador compartilhado");
            b.unit.cancelOrder(b.owner);
            a.check(test);
            test.assertTrue(b.controller.isStopping, "Cancelamento incompleto");
            test.assertTrue(b.controller.getDiagnosticListener() == null
                    && !b.controller.getInputControls().isHeldDown(Input.SNEAK)
                    && a.controller.getInputControls().isHeldDown(Input.JUMP)
                    && a.controller.getDiagnosticListener() == observer, "Limpeza cruzada");
            test.assertTrue(b.unit.backpack().countItem(b.marker) == 3
                    && b.unit.backpack().countItem(a.marker) == 0
                    && a.unit.backpack().countItem(b.marker) == 0, "Mistura de mochilas");
            boolean after = initial == search.get(a.root);
            System.out.println("AUDIT portal reverse=" + reverse + " nether=" + nether + " stable=" + stable + " shared=" + shared
                    + " syntheticLeak=" + leaked + " stableAfterCancel=" + after);
            test.assertTrue(stable && !shared && !leaked && after, "Interferência entre missões de portal");
        } finally {
            b.close();
            a.close();
        }
        test.succeed();
    }
}
