package br.com.joaovt.nilo.world;

import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.mixin.ExperienceOrbAccess;
import com.player2.playerengine.TaskCatalogue;
import com.player2.playerengine.tasks.base.Task;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class EngineExpeditionGameTests implements FabricGameTest {
    @GameTest(template = "nilo_tests:grove", batch = "nilo_experience", timeoutTicks = 100)
    public void consumesEachUnitOfAMergedExperienceOrbOnce(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner);
        var orb = new ExperienceOrb(test.getLevel(), nilo.getX(), nilo.getY(), nilo.getZ(), 7);
        ((ExperienceOrbAccess) orb).nilo$setCount(2);
        test.getLevel().addFreshEntity(orb);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> new IdleTask()), "Iniciar missão");
        test.succeedWhen(() -> {
            test.assertTrue(orb.isRemoved(), "Consumir os dois orbes empilhados");
            test.assertTrue(nilo.saveWithoutId(new CompoundTag()).getInt("NiloExperience") == 14,
                    "Registrar 14 XP, sem multiplicar nem perder unidades");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_enchanted_diamond", timeoutTicks = 500)
    public void enchantsAllNinePiecesUsingLapisAndExperience(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        int index = 0;
        for (var item : EnchantDiamondKit.PIECES) bag.setItem(index++, new ItemStack(item));
        bag.setItem(index, new ItemStack(Items.LAPIS_LAZULI, 27));
        test.setBlock(7, 1, 5, Blocks.ENCHANTING_TABLE);
        test.getLevel().addFreshEntity(new ExperienceOrb(test.getLevel(), nilo.getX(), nilo.getY(), nilo.getZ(), 600));
        test.assertTrue(nilo.runAutonomous(owner, AutonomousGather.enchantedKit(nilo)), "Iniciar etapa de encanto");
        test.succeedWhen(() -> {
            test.assertTrue(EnchantDiamondKit.completed(nilo) == 9, "Encantar as nove peças: " + nilo.engineStatus());
            test.assertTrue(bag.countItem(Items.LAPIS_LAZULI) < 27, "Consumir lápis-lazúli");
            test.assertTrue(nilo.saveWithoutId(new CompoundTag()).getInt("NiloExperience") < 600,
                    "Descontar XP de verdade");
            test.assertTrue(!nilo.collecting() && nilo.orders.note == WorkNote.COMPLETE, "Confirmar conclusão");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_rank_veins", timeoutTicks = 500)
    public void choosesAccessibleLargerVeinBeforeIsolatedOre(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner);
        nilo.backpack().setItem(0, new ItemStack(Items.STONE_PICKAXE));
        var isolated = new BlockPos(5, 1, 7);
        test.setBlock(isolated, Blocks.IRON_ORE);
        for (int y = 1; y <= 2; y++) {
            for (int z = 4; z <= 6; z++) test.setBlock(8, y, z, Blocks.IRON_ORE);
        }
        test.assertTrue(nilo.runAutonomous(owner, new AutonomousGather(Items.RAW_IRON, 1)), "Iniciar coleta");
        test.succeedWhen(() -> {
            test.assertTrue(nilo.backpack().countItem(Items.RAW_IRON) == 1,
                    "Recolher ferro: " + nilo.engineStatus() + " iso=" + test.getBlockState(isolated));
            test.assertTrue(test.getBlockState(isolated).is(Blocks.IRON_ORE),
                    "Isolado quebrado! status=" + nilo.engineStatus() + " pos=" + nilo.blockPosition().toShortString()
                            + " veinAir=" + BlockPos.betweenClosedStream(8, 1, 4, 8, 2, 6)
                            .filter(pos -> test.getBlockState(pos).isAir()).count());
            test.assertTrue(BlockPos.betweenClosedStream(8, 1, 4, 8, 2, 6)
                    .anyMatch(pos -> test.getBlockState(pos).isAir()), "Extrair do veio maior");
        });
    }

    @GameTest(template = "nilo_tests:grove", batch = "nilo_pickaxe_budget", timeoutTicks = 600)
    public void makesSpareWithLocalMaterialsBeforeWornPickBreaks(GameTestHelper test) {
        var owner = player(test);
        var nilo = companion(test, owner);
        var bag = nilo.backpack();
        var worn = new ItemStack(Items.STONE_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 2);
        bag.setItem(0, worn);
        bag.setItem(1, new ItemStack(Items.COBBLESTONE, 3));
        bag.setItem(2, new ItemStack(Items.STICK, 2));
        bag.setItem(3, new ItemStack(Items.OAK_PLANKS, 4));
        for (int x = 8; x <= 10; x++) test.setBlock(x, 1, 5, Blocks.IRON_ORE);
        test.assertTrue(nilo.runEngine(owner, WorkNote.COMPLETE, ignored -> TaskCatalogue.getItemTask(Items.RAW_IRON, 6)),
                "Iniciar coleta longa com picareta gasta");
        test.succeedWhen(() -> test.assertTrue(bag.countItem(Items.STONE_PICKAXE) == 2,
                "Fabricar reserva antes da quebra: " + nilo.engineStatus()));
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) {
            test.setBlock(x, 0, z, Blocks.STONE);
            for (int y = 1; y <= 5; y++) test.setBlock(x, y, z, Blocks.AIR);
        }
        var owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
        return owner;
    }

    private static NiloEntity companion(GameTestHelper test, ServerPlayer owner) {
        var nilo = NiloMod.COMPANION.create(test.getLevel());
        nilo.bind(owner);
        var pos = test.absolutePos(new BlockPos(5, 1, 5));
        nilo.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        test.getLevel().addFreshEntity(nilo);
        return nilo;
    }

    private static final class IdleTask extends Task {
        @Override protected void onStart() {}
        @Override protected Task onTick() { return null; }
        @Override protected void onStop(Task other) {}
        @Override protected boolean isEqual(Task other) { return other instanceof IdleTask; }
        @Override protected String toDebugString() { return "Esperando orbes"; }
    }
}
