package br.com.joaovt.nilo;

import java.util.HashSet;
import java.util.List;

import br.com.joaovt.nilo.core.CompanionBrain.Order;
import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloEntity;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.NiloSkin;
import br.com.joaovt.nilo.world.ToolRecipe;
import br.com.joaovt.nilo.world.ToolRecipe.Material;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class NiloGameTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void menuActionsAreUniqueAndFitButtonPackets(GameTestHelper test) {
        var actions = new HashSet<>(List.of(NiloMenu.TOGGLE, NiloMenu.PLANKS, NiloMenu.STICKS,
                NiloMenu.TABLE, NiloMenu.CANCEL, NiloMenu.RESUME, NiloMenu.CALL, NiloMenu.PAUSE, NiloMenu.DESTINATION));
        test.assertTrue(actions.size() == 9, "Ações básicas distintas");
        for (int i = 0; i < NiloMenu.LOG_GOALS.size(); i++) {
            test.assertTrue(actions.add(NiloMenu.COLLECT + i), "Meta de coleta com índice repetido");
        }
        for (Material material : Material.values()) {
            test.assertTrue(actions.add(NiloMenu.kitAction(material)), "Kit com índice repetido");
            for (ToolRecipe tool : ToolRecipe.values()) {
                test.assertTrue(actions.add(NiloMenu.toolAction(material, tool)), "Ferramenta com índice repetido");
            }
        }
        for (NiloSkin skin : NiloSkin.values()) {
            test.assertTrue(actions.add(NiloMenu.SKIN + skin.ordinal()), "Skin com índice repetido");
        }
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        test.assertTrue(actions.stream().allMatch(i -> i >= 0 && i <= Byte.MAX_VALUE), "Faixa de um byte");
        for (int i = Byte.MIN_VALUE; i <= Byte.MAX_VALUE; i++) {
            if (!actions.contains(i)) test.assertFalse(menu.clickMenuButton(owner, i), "Índice inválido " + i);
        }
        test.succeed();
    }

    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    // No 1.21.1, os testes do apito precisam de um ServerPlayer ligado ao mundo.
    @SuppressWarnings("removal")
    static ServerPlayer player(GameTestHelper test) {
        for (int x = 0; x < 8; ++x) for (int z = 0; z < 8; ++z) test.setBlock(x, 0, z, Blocks.STONE);
        ServerPlayer owner = test.makeMockServerPlayerInLevel();
        owner.moveTo(test.absolutePos(new BlockPos(3, 1, 3)), 0, 0);
        return owner;
    }

    static void whistle(ServerPlayer player, boolean sneak) {
        // O ajudante simula trocar para o apito e voltar à mão vazia. Nunca
        // sobrescreva a nona pilha recebida por Shift + clique na barra cheia.
        if (!player.getItemInHand(HAND).isEmpty()) {
            var inventory = player.getInventory();
            int free = inventory.getFreeSlot();
            if (free < 0) throw new IllegalStateException("O jogador de teste não tem espaço para guardar a mão");
            inventory.setItem(free, inventory.removeItemNoUpdate(inventory.selected));
        }
        player.setItemInHand(HAND, new ItemStack(NiloMod.WHISTLE));
        player.setShiftKeyDown(sneak);
        player.getCooldowns().removeCooldown(NiloMod.WHISTLE);
        NiloMod.WHISTLE.use(player.level(), player, HAND);
        player.setShiftKeyDown(false);
        player.setItemInHand(HAND, ItemStack.EMPTY);
    }

    static void recall(ServerPlayer owner) {
        whistle(owner, false);
        if (!(owner.containerMenu instanceof NiloMenu menu) || !menu.clickMenuButton(owner, NiloMenu.CALL))
            throw new AssertionError("Apito deve abrir o painel que permite chamar");
    }

    static NiloEntity firstCall(GameTestHelper test, ServerPlayer owner) {
        whistle(owner, false);
        return test.findOneEntity(NiloMod.COMPANION);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void recipeWorksInPlayerInventory(GameTestHelper test) {
        var level = test.getLevel();
        test.assertTrue(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator, "É preciso testar com o gerador de mundo normal");
        var grid = CraftingInput.of(2, 2, List.of(new ItemStack(Items.FEATHER), ItemStack.EMPTY,
                new ItemStack(Items.STICK), new ItemStack(Items.COPPER_INGOT)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        ItemStack output = recipe.value().assemble(grid, level.registryAccess());
        test.assertTrue(output.is(NiloMod.WHISTLE) && output.getCount() == 1, "Receita do apito");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void whistleReusesCompanionAndToggles(GameTestHelper test) {
        ServerPlayer owner = player(test);
        whistle(owner, true);
        test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Pausa não deve criar o Nilo");
        NiloEntity nilo = firstCall(test, owner);
        test.assertTrue(nilo.order() == Order.FOLLOW, "Primeiro chamado deve seguir");
        whistle(owner, true);
        test.assertTrue(nilo.order() == Order.STAY && nilo.getNavigation().isDone(), "Parada imediata");
        whistle(owner, true);
        test.assertTrue(nilo.order() == Order.FOLLOW, "Retomar");
        whistle(owner, false);
        test.assertTrue(test.findOneEntity(NiloMod.COMPANION) == nilo, "Chamar não deve duplicar");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rejectsUnsafeGround(GameTestHelper test) {
        ServerPlayer owner = player(test);
        for (int x = 0; x < 8; ++x) for (int z = 0; z < 8; ++z) test.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
        whistle(owner, false);
        test.assertTrue(test.getEntities(NiloMod.COMPANION).isEmpty(), "Nilo não deve aparecer no magma");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void backpackOwnerAndSave(GameTestHelper test) {
        ServerPlayer owner = player(test);
        NiloEntity nilo = firstCall(test, owner);
        var stranger = test.makeMockPlayer(GameType.SURVIVAL);
        stranger.setShiftKeyDown(true);
        nilo.interact(stranger, HAND);
        test.assertTrue(nilo.order() == Order.FOLLOW, "Estranho não pode parar");
        stranger.setShiftKeyDown(false);
        nilo.interact(stranger, HAND);
        test.assertFalse(stranger.containerMenu instanceof NiloMenu, "A mochila é privada");
        owner.setShiftKeyDown(true);
        nilo.interact(owner, HAND);
        owner.setShiftKeyDown(false);
        nilo.interact(owner, HAND);
        var menu = (NiloMenu) owner.containerMenu;
        test.assertTrue(menu.getContainer().getContainerSize() == 36, "Trinta e seis espaços");
        test.assertFalse(menu.stillValid(stranger), "Validar o dono no servidor");
        menu.getContainer().setItem(7, new ItemStack(Items.DIAMOND, 3));
        owner.closeContainer();
        CompoundTag state = nilo.saveWithoutId(new CompoundTag());
        var restored = NiloMod.COMPANION.create(test.getLevel());
        restored.load(state);
        test.assertTrue(restored.order() == Order.STAY, "Pausa foi perdida ao carregar");
        restored.interact(owner, HAND);
        var stack = ((NiloMenu) owner.containerMenu).getContainer().getItem(7);
        test.assertTrue(stack.is(Items.DIAMOND) && stack.getCount() == 3, "Preservar item, espaço e quantidade");
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void eatsOnlyOrdinaryBread(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, HAND);
        var bag = ((NiloMenu) owner.containerMenu).getContainer();
        ItemStack named = new ItemStack(Items.BREAD);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Lembrança"));
        bag.setItem(0, named);
        bag.setItem(1, new ItemStack(Items.BREAD, 3));
        owner.closeContainer();
        nilo.setHealth(9);
        test.runAfterDelay(25, () -> {
            test.assertTrue(nilo.getHealth() == 13 && bag.getItem(1).getCount() == 2, "Comer uma única vez");
            test.assertTrue(bag.getItem(0).getCount() == 1, "Poupar pão com nome");
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
    public void followsAndStops(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        owner.moveTo(test.absolutePos(new BlockPos(0, 1, 0)), 0, 0);
        var origin = nilo.position();
        test.runAfterDelay(20, () -> {
            test.assertTrue(nilo.position().distanceTo(origin) > 0.5, "Esperava deslocamento real");
            whistle(owner, true);
            owner.moveTo(test.absolutePos(new BlockPos(7, 1, 7)), 0, 0);
        });
        test.runAfterDelay(32, () -> {
            var paused = nilo.position();
            test.runAfterDelay(25, () -> {
                test.assertTrue(paused.distanceTo(nilo.position()) < 0.1, "Recomeçou a andar depois da pausa");
                test.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void craftsUsingOnlyBackpack(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, HAND);
        var menu = (NiloMenu) owner.containerMenu;
        var bag = menu.getContainer();
        owner.getInventory().setItem(2, new ItemStack(Items.OAK_LOG, 2));
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        test.assertTrue(bag.isEmpty() && owner.getInventory().getItem(2).getCount() == 2, "Não pegar do jogador");
        menu.quickMoveStack(owner, NiloMenu.SIZE + 27 + 2);
        test.assertTrue(bag.countItem(Items.OAK_LOG) == 2, "Shift+clique deve transferir a pilha");
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        test.assertTrue(bag.countItem(Items.OAK_PLANKS) == 8 && bag.countItem(Items.OAK_LOG) == 0, "Duas receitas");
        menu.clickMenuButton(owner, NiloMenu.TABLE);
        menu.clickMenuButton(owner, NiloMenu.STICKS);
        test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) == 1 && bag.countItem(Items.STICK) == 4
                && bag.countItem(Items.OAK_PLANKS) == 2, "Conservar materiais ao fabricar");
        menu.clickMenuButton(owner, NiloMenu.TABLE);
        test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) == 1
                && bag.countItem(Items.OAK_PLANKS) == 2, "Recusar bancada sem material");
        menu.clickMenuButton(owner, NiloMenu.TOGGLE);
        test.assertTrue(nilo.order() == Order.STAY, "Parar pelo menu");
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void noLossOnFullBackpack(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, HAND);
        var menu = (NiloMenu) owner.containerMenu;
        var bag = menu.getContainer();
        for (int i = 0; i < NiloMenu.SIZE; ++i) bag.setItem(i, new ItemStack(Items.STONE, 64));
        bag.setItem(0, new ItemStack(Items.BIRCH_LOG, 2));
        bag.setItem(1, new ItemStack(Items.BIRCH_PLANKS, 63));
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        test.assertTrue(menu.feedbackKey().equals("nilo.full"), "Informar mochila cheia");
        test.assertTrue(bag.countItem(Items.BIRCH_LOG) == 2 && bag.countItem(Items.BIRCH_PLANKS) == 63,
                "Nem mesmo um resultado parcial deve alterar a mochila");
        bag.setItem(0, new ItemStack(Items.BIRCH_LOG));
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        test.assertTrue(bag.countItem(Items.BIRCH_LOG) == 0 && bag.countItem(Items.BIRCH_PLANKS) == 67,
                "Aproveitar o espaço liberado pelo último ingrediente");
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rejectsStaleButtonsAndSpecialItems(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, HAND);
        var menu = (NiloMenu) owner.containerMenu;
        var bag = menu.getContainer();
        var log = new ItemStack(Items.SPRUCE_LOG);
        log.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Reserva"));
        bag.setItem(0, log);
        menu.clickMenuButton(owner, NiloMenu.PLANKS);
        test.assertTrue(bag.countItem(Items.SPRUCE_LOG) == 1, "Preservar troncos especiais");
        bag.setItem(1, new ItemStack(Items.SPRUCE_LOG, 2));
        test.assertFalse(menu.clickMenuButton(owner, 42), "Botão desconhecido");
        test.assertFalse(menu.clickMenuButton(test.makeMockPlayer(GameType.SURVIVAL), NiloMenu.PLANKS), "Outro dono");
        var before = owner.position();
        owner.moveTo(before.add(0, 12, 0));
        test.assertFalse(menu.clickMenuButton(owner, NiloMenu.PLANKS), "Fora do alcance");
        owner.moveTo(before);
        owner.closeContainer();
        test.assertFalse(menu.clickMenuButton(owner, NiloMenu.PLANKS), "Menu fechado");
        test.assertTrue(bag.countItem(Items.SPRUCE_LOG) == 3, "Acesso negado não deve mexer nos itens");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void deathDropsOnceThenAllowsNewCompanion(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        nilo.interact(owner, HAND);
        var menu = (NiloMenu) owner.containerMenu;
        menu.getContainer().setItem(0, new ItemStack(Items.EMERALD, 3));
        owner.closeContainer();
        nilo.kill();
        test.assertFalse(menu.stillValid(owner), "Mochila inválida depois da morte");
        test.runAfterDelay(30, () -> {
            test.assertItemEntityCountIs(Items.EMERALD, new BlockPos(3, 1, 5), 4, 3);
            var another = firstCall(test, owner);
            test.assertFalse(another.getUUID().equals(nilo.getUUID()), "O vínculo anterior deve ser liberado");
            another.interact(owner, HAND);
            test.assertTrue(((NiloMenu) owner.containerMenu).getContainer().isEmpty(), "Sem duplicar itens");
            owner.closeContainer();
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void separateCompanionsForTwoPlayers(GameTestHelper test) {
        var owner = player(test);
        var first = firstCall(test, owner);
        var other = player(test);
        other.moveTo(test.absolutePos(new BlockPos(5, 1, 3)), 0, 0);
        whistle(other, false);
        test.assertTrue(test.getEntities(NiloMod.COMPANION).size() == 2, "Um Nilo por jogador");
        whistle(owner, true);
        whistle(other, false);
        test.assertTrue(first.order() == Order.STAY, "Apito do vizinho não controla meu Nilo");
        test.assertTrue(test.getEntities(NiloMod.COMPANION).size() == 2, "Não duplicar ao chamar de novo");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void prefersVisibleSpotAcrossSmallSlope(GameTestHelper test) {
        var owner = player(test);
        test.setBlock(3, 0, 5, Blocks.AIR);
        test.setBlock(3, -1, 5, Blocks.GRASS_BLOCK);
        test.setBlock(3, 0, 5, Blocks.SHORT_GRASS);
        test.setBlock(3, 0, 4, Blocks.MAGMA_BLOCK);
        for (int x : new int[] {2, 4}) {
            test.setBlock(x, 0, 5, Blocks.MAGMA_BLOCK);
        }
        var nilo = firstCall(test, owner);
        test.assertTrue(nilo.blockPosition().equals(test.absolutePos(new BlockPos(3, 0, 5))),
                "Preferir terreno em frente mesmo com um degrau e grama baixa");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void doesNotCallThroughWall(GameTestHelper test) {
        var owner = player(test);
        for (int x = 0; x < 8; x++) {
            for (int y = 1; y <= 3; y++) test.setBlock(x, y, 4, Blocks.STONE);
        }
        var nilo = firstCall(test, owner);
        test.assertTrue(nilo.getZ() < test.absolutePos(new BlockPos(3, 1, 4)).getZ(),
                "Não atravessar uma parede para aparecer na frente");
        test.succeed();
    }

    static NiloMenu open(ServerPlayer owner, NiloEntity nilo) {
        nilo.interact(owner, HAND);
        return (NiloMenu) owner.containerMenu;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void skinBelongsToCompanionAndSurvivesSave(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var menu = open(owner, nilo);
        for (var skin : NiloSkin.values()) {
            test.assertTrue(menu.clickMenuButton(owner, NiloMenu.SKIN + skin.ordinal()), "Alterar aparência");
            var saved = nilo.saveWithoutId(new CompoundTag());
            test.assertTrue(saved.getString("NiloSkin").equals(skin.key()), "Gravar nome da aparência");
            var loaded = NiloMod.COMPANION.create(test.getLevel());
            loaded.load(saved);
            test.assertTrue(loaded.skin() == skin, "Restaurar " + skin.key());
            test.assertTrue(menu.getContainer().isEmpty(), "Trocar a aparência não deve fabricar itens");
            test.assertTrue(nilo.skin() == skin && menu.skin() == skin, "Sincronizar aparência");
        }
        var stranger = test.makeMockPlayer(GameType.SURVIVAL);
        test.assertFalse(menu.clickMenuButton(stranger, NiloMenu.SKIN), "Outro jogador não pode mudar a aparência");
        test.assertFalse(menu.clickMenuButton(owner, NiloMenu.SKIN + NiloSkin.values().length), "Bloquear variante inválida");
        owner.closeContainer();
        var state = nilo.saveWithoutId(new CompoundTag());
        var restored = NiloMod.COMPANION.create(test.getLevel());
        restored.load(state);
        test.assertTrue(restored.skin() == NiloSkin.FEMME_SOULE, "Persistir aparência feminina");
        state.remove("NiloSkin");
        restored.load(state);
        test.assertTrue(restored.skin() == NiloSkin.ORIGINAL, "Compatibilidade com 0.1.0");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void allToolsUseRealRecipes(GameTestHelper test) {
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        var bag = menu.getContainer();
        for (var material : Material.values()) {
            var resource = switch (material) {
                case WOOD -> Items.BIRCH_PLANKS;
                case STONE -> Items.COBBLESTONE;
                case IRON -> Items.IRON_INGOT;
                case GOLD -> Items.GOLD_INGOT;
                case DIAMOND -> Items.DIAMOND;
            };
            for (var tool : ToolRecipe.values()) {
                bag.clearContent();
                bag.setItem(0, new ItemStack(resource, 3));
                bag.setItem(1, new ItemStack(Items.STICK, 2));
                bag.setItem(2, new ItemStack(Items.CRAFTING_TABLE));
                menu.clickMenuButton(owner, NiloMenu.toolAction(material, tool));
                test.assertTrue(bag.countItem(material.item(tool)) == 1, "Ferramenta errada " + material + " " + tool);
                test.assertTrue(bag.countItem(Items.CRAFTING_TABLE) == 1, "Não gastar bancada");
            }
        }
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void kitUsesSixLogsAndKeepsLeftovers(GameTestHelper test) {
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        var bag = menu.getContainer();
        bag.setItem(5, new ItemStack(Items.OAK_LOG, 8));
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD));
        for (var tool : ToolRecipe.values()) {
            test.assertTrue(bag.countItem(Material.WOOD.item(tool)) == 1, "Falta " + tool);
        }
        test.assertTrue(bag.countItem(Items.OAK_LOG) == 2 && bag.countItem(Items.OAK_PLANKS) == 3
                && bag.countItem(Items.STICK) == 3 && bag.countItem(Items.CRAFTING_TABLE) == 1, "Saldo do kit");
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD));
        test.assertTrue(menu.feedbackKey().equals("nilo.already") && bag.countItem(Items.OAK_LOG) == 2,
                "Kit completo não deve repetir ferramentas");
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void toolsNeverLeavePartialRecipe(GameTestHelper test) {
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.OAK_LOG, 8));
        bag.setItem(1, new ItemStack(Items.IRON_INGOT, 10));
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.IRON));
        test.assertTrue(bag.countItem(Items.IRON_INGOT) == 10 && bag.countItem(Items.OAK_LOG) == 8
                && bag.countItem(Items.IRON_AXE) == 0 && !menu.collecting(), "Reverter kit sem ferro");
        for (int i = 2; i < NiloMenu.SIZE; i++) bag.setItem(i, new ItemStack(Items.STONE, 64));
        menu.clickMenuButton(owner, NiloMenu.toolAction(Material.WOOD, ToolRecipe.PICKAXE));
        test.assertTrue(menu.feedbackKey().equals("nilo.full") && bag.countItem(Items.OAK_LOG) == 8
                && bag.countItem(Items.WOODEN_PICKAXE) == 0, "Falta de espaço precisa reverter bancada e gravetos");
        owner.closeContainer();
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void checksWholeIronSetBeforeAskingForHandles(GameTestHelper test) {
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        var bag = menu.getContainer();
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 3));
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.IRON));
        test.assertTrue(menu.feedbackKey().equals("nilo.need_material"), "Ainda faltam oito lingotes no kit");
        test.assertTrue(bag.countItem(Items.IRON_INGOT) == 3, "Não gastar ferro antes de completar o pedido");
        var iron = Component.translatable(Material.IRON.key());
        test.assertTrue(menu.feedbackMessage().equals(Component.translatable("nilo.missing_many", iron, 8)),
                "Oito lingotes faltando no menu");
        bag.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        test.assertTrue(menu.feedbackMessage().equals(Component.translatable("nilo.missing_one", iron, 1)),
                "Atualizar a contagem com o kit parcial e a nova pilha");
        bag.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        test.assertTrue(menu.feedbackMessage().equals(Component.translatable("nilo.backpack")),
                "Limpar o aviso quando o material chegar");
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.IRON));
        test.assertTrue(menu.feedbackKey().equals("nilo.need_wood"), "Descontar a picareta existente");
        bag.setItem(2, new ItemStack(Items.OAK_LOG, 3));
        menu.clickMenuButton(owner, NiloMenu.kitAction(Material.IRON));
        for (var tool : ToolRecipe.values()) {
            test.assertTrue(bag.countItem(Material.IRON.item(tool)) == 1, "Completar sem duplicar " + tool);
        }
        test.assertTrue(bag.countItem(Items.IRON_INGOT) == 0, "Gastar os oito lingotes");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void neverStartsImpossibleWoodenKit(GameTestHelper test) {
        var owner = player(test);
        var menu = open(owner, firstCall(test, owner));
        var bag = menu.getContainer();
        for (int i = 0; i < NiloMenu.SIZE - 5; i++) bag.setItem(i, new ItemStack(Items.STONE, 64));
        test.assertTrue(menu.clickMenuButton(owner, NiloMenu.kitAction(Material.WOOD)), "Pedir kit");
        test.assertFalse(menu.collecting(), "Cinco espaços não comportam bancada e ferramentas");
        test.assertTrue(owner.containerMenu == menu && menu.feedbackKey().equals("nilo.full"),
                "Explicar o espaço sem fechar a mochila");
        test.assertTrue(bag.countItem(Items.STONE) == (NiloMenu.SIZE - 5) * 64, "Manter a carga");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void migratesNineSlotsAndRoundTripsLastSlot(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var original = open(owner, nilo);
        original.clickMenuButton(owner, NiloMenu.SKIN + NiloSkin.RUBY.ordinal());
        var old = net.minecraft.core.NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < 8; ++i) old.set(i, new ItemStack(Items.DIAMOND, i + 1));
        var axe = new ItemStack(Items.DIAMOND_AXE);
        axe.setDamageValue(77);
        axe.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Savana"));
        axe.enchant(owner.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 3);
        old.set(8, axe);
        var state = nilo.saveWithoutId(new CompoundTag());
        state.put("NiloBackpack", net.minecraft.world.ContainerHelper.saveAllItems(new CompoundTag(), old, owner.registryAccess()));
        var restored = NiloMod.COMPANION.create(test.getLevel());
        restored.load(state);
        var bag = open(owner, restored).getContainer();
        for (int i = 0; i < 9; i++) test.assertTrue(ItemStack.matches(old.get(i), bag.getItem(i)), "Migrar vaga " + i);
        for (int i = 9; i < 36; i++) test.assertTrue(bag.getItem(i).isEmpty(), "As novas vagas começam vazias");
        bag.setItem(35, new ItemStack(Items.BIRCH_LOG, 37));
        var reloaded = NiloMod.COMPANION.create(test.getLevel());
        reloaded.load(restored.saveWithoutId(new CompoundTag()));
        var finalBag = open(owner, reloaded).getContainer();
        test.assertTrue(reloaded.getUUID().equals(nilo.getUUID()) && reloaded.skin() == NiloSkin.RUBY, "Mesmo Nilo e skin");
        test.assertTrue(ItemStack.matches(finalBag.getItem(8), axe) && finalBag.getItem(35).getCount() == 37,
                "Preservar encantamento, nome, desgaste e última vaga");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void remoteMenuRefusesAllInventoryMovesAndOtherOwners(GameTestHelper test) {
        var owner = player(test);
        var nilo = firstCall(test, owner);
        var stranger = player(test);
        var menu = open(owner, nilo);
        menu.getContainer().setItem(35, new ItemStack(Items.DIAMOND, 29));
        owner.getInventory().setItem(0, new ItemStack(Items.EMERALD, 3));
        owner.moveTo(nilo.getX() + 12, nilo.getY(), nilo.getZ());
        test.assertTrue(menu.stillValid(owner) && menu.remote(), "Distância altera a permissão sem fechar o painel");
        test.assertFalse(menu.stillValid(stranger) || menu.clickMenuButton(stranger, NiloMenu.CALL), "Privacidade");
        for (var mode : net.minecraft.world.inventory.ClickType.values()) {
            menu.clicked(35, 0, mode, owner);
            test.assertTrue(menu.getCarried().isEmpty() && menu.getContainer().countItem(Items.DIAMOND) == 29
                    && owner.getInventory().countItem(Items.EMERALD) == 3, "Sem transferência por " + mode);
        }
        test.assertTrue(menu.quickMoveStack(owner, 35).isEmpty(), "Bloquear atalho");
        owner.moveTo(nilo.getX() + 2, nilo.getY(), nilo.getZ());
        test.assertTrue(!menu.remote() && menu.quickMoveStack(owner, 35).getCount() == 29, "Permitir ao voltar");
        owner.closeContainer();
        test.assertTrue(owner.getInventory().countItem(Items.DIAMOND) == 29, "Sem duplicação");
        test.succeed();
    }
}
