package br.com.joaovt.nilo;

import static br.com.joaovt.nilo.NiloGameTests.*;
import static br.com.joaovt.nilo.WoodcutGameTests.command;

import br.com.joaovt.nilo.world.NiloEntity;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.WorkNote;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;

public final class ProjectGameTests implements FabricGameTest {
    private static final String GROVE = "nilo_tests:grove";

    record Site(ServerPlayer owner, NiloEntity nilo, NiloMenu menu) {}

    private Site setup(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) test.setBlock(x, 0, z, Blocks.STONE);
        var nilo = firstCall(test, owner);
        owner.moveTo(test.absolutePos(new BlockPos(6, 1, 1)), 0, 0);
        nilo.moveTo(test.absolutePos(new BlockPos(4, 1, 3)), 0, 0);
        return new Site(owner, nilo, open(owner, nilo));
    }

    @GameTest(template = GROVE, batch = "nilo_path", timeoutTicks = 500)
    public void previewConsumesNothingAndRequiresClearSite(GameTestHelper test) {
        var s = setup(test);
        var bag = s.menu.getContainer();
        test.assertTrue(command(s.owner, "obra caminho") == 1 && !s.nilo.collecting(), "Só a prévia");
        test.assertTrue(command(s.owner, "obra confirmar") == 0, "Sem materiais");
        bag.setItem(0, new ItemStack(Items.OAK_SLAB, 7));
        test.setBlock(6, 1, 7, Blocks.CHEST);
        test.assertTrue(command(s.owner, "obra confirmar") == 0 && bag.countItem(Items.OAK_SLAB) == 7, "Proteger o baú");
        test.assertBlockPresent(Blocks.CHEST, 6, 1, 7);
        test.setBlock(6, 1, 7, Blocks.AIR);
        test.assertTrue(command(s.owner, "cancelar") == 1 && command(s.owner, "obra confirmar") == 0, "Cancelar prévia");
        command(s.owner, "obra caminho");
        test.assertTrue(command(s.owner, "obra confirmar") == 1, "Construir");
        test.succeedWhen(() -> {
            test.assertTrue(!s.nilo.collecting() && s.menu.note() == WorkNote.BUILT, "Caminho " + s.menu.note());
            for (int z = 3; z <= 9; z++) test.assertBlockPresent(Blocks.OAK_SLAB, 6, 1, z);
            test.assertTrue(bag.countItem(Items.OAK_SLAB) == 0, "Consumir uma laje por bloco");
        });
    }

    @GameTest(template = GROVE, batch = "nilo_lights", timeoutTicks = 800)
    public void fourPostsHaveSupportsBeforeTorches(GameTestHelper test) {
        var s = setup(test);
        var bag = s.menu.getContainer();
        bag.setItem(0, new ItemStack(Items.OAK_FENCE, 8));
        bag.setItem(1, new ItemStack(Items.TORCH, 4));
        command(s.owner, "obra luzes");
        test.assertTrue(command(s.owner, "obra confirmar") == 1, "Iluminar");
        test.succeedWhen(() -> {
            test.assertTrue(!s.nilo.collecting() && s.menu.note() == WorkNote.BUILT, "Postes " + s.menu.note());
            for (int x : new int[]{4, 8}) for (int z : new int[]{4, 8}) {
                test.assertBlockPresent(Blocks.OAK_FENCE, x, 1, z);
                test.assertBlockPresent(Blocks.OAK_FENCE, x, 2, z);
                test.assertBlockPresent(Blocks.TORCH, x, 3, z);
            }
            test.assertTrue(bag.isEmpty(), "Contagem dos materiais");
        });
    }

    @GameTest(template = GROVE, batch = "nilo_garden", timeoutTicks = 1300)
    public void gardenOnlyReplantsMatureWheatInItsPlot(GameTestHelper test) {
        var s = setup(test);
        var bag = s.menu.getContainer();
        bag.setItem(0, new ItemStack(Items.WHEAT_SEEDS, 24));
        test.assertTrue(command(s.owner, "colher") == 0, "Nenhuma horta autorizada");
        command(s.owner, "obra horta");
        test.assertTrue(command(s.owner, "obra confirmar") == 0, "Sem terreno preparado");
        test.setBlock(6, 0, 6, Blocks.WATER);
        for (int x = 4; x <= 9; x++) for (int z = 4; z <= 8; z++)
            if (x != 6 || z != 6) test.setBlock(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        test.assertTrue(command(s.owner, "obra confirmar") == 1, "Plantar");
        boolean[] planted = {false};
        test.succeedWhen(() -> {
            if (!planted[0]) {
                test.assertTrue(!s.nilo.collecting() && s.menu.note() == WorkNote.BUILT, "Horta " + s.menu.note());
                for (int x = 4; x <= 8; x++) for (int z = 4; z <= 8; z++)
                    if (x != 6 || z != 6) test.assertBlockPresent(Blocks.WHEAT, x, 1, z);
                test.assertTrue(bag.isEmpty() && s.nilo.saveWithoutId(new CompoundTag()).contains("NiloGarden"), "Salvar horta");
                var mature = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
                test.setBlock(4, 1, 4, mature);
                test.setBlock(9, 1, 4, mature);
                planted[0] = true;
                test.assertTrue(command(s.owner, "colher") == 1, "Colher");
            }
            test.assertTrue(!s.nilo.collecting() && s.menu.note() == WorkNote.HARVESTED, "Colheita " + s.menu.note());
            test.assertTrue(bag.countItem(Items.WHEAT) == 1, "Um trigo");
            test.assertTrue(test.getBlockState(new BlockPos(4, 1, 4)).getValue(CropBlock.AGE) < 7, "Replantou");
            test.assertTrue(test.getBlockState(new BlockPos(9, 1, 4)).getValue(CropBlock.AGE) == 7, "Preservou a vizinhança");
        });
    }

    @GameTest(template = GROVE, batch = "nilo_village", timeoutTicks = 100)
    public void villageMarkerOnlyUsesRealBells(GameTestHelper test) {
        var site = setup(test);
        test.assertTrue(command(site.owner, "aldeia") == 0, "Sem ponto de encontro");
        test.setBlock(7, 1, 6, Blocks.BELL);
        test.runAfterDelay(6, () -> {
            test.assertTrue(command(site.owner, "aldeia") == 1, "Sino localizado");
            test.assertBlockPresent(Blocks.BELL, 7, 1, 6);
            test.setBlock(7, 1, 6, Blocks.AIR);
            test.assertTrue(command(site.owner, "aldeia") == 0, "Descartar registro antigo");
            test.succeed();
        });
    }

    @GameTest(template = GROVE, batch = "nilo_guard", timeoutTicks = 120)
    public void defenseRequiresToggleAndActiveThreat(GameTestHelper test) {
        var s = setup(test);
        var enemy = test.spawn(EntityType.ZOMBIE, 5, 1, 3);
        enemy.setNoAi(true);
        enemy.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        float before = enemy.getHealth();
        test.assertTrue(command(s.owner, "defesa desligar") == 1, "Desligar");
        enemy.setTarget(s.owner);
        test.runAfterDelay(24, () -> {
            test.assertTrue(enemy.isAlive() && enemy.getHealth() == before, "Defesa desativada");
            enemy.setTarget(null);
            command(s.owner, "defesa ligar");
        });
        test.runAfterDelay(46, () -> {
            test.assertTrue(enemy.getHealth() == before, "Neutro");
            enemy.setTarget(s.owner);
        });
        test.succeedWhen(() -> test.assertTrue(test.getTick() > 46 && enemy.getHealth() < before, "Defender o dono"));
    }
}
