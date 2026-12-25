package br.com.joaovt.nilo.fabric;

import br.com.joaovt.nilo.world.HostileTargeting;
import br.com.joaovt.nilo.world.NiloBonds;
import br.com.joaovt.nilo.world.NiloCommands;
import br.com.joaovt.nilo.world.NiloEntity;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.WhistleItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;

public final class NiloMod implements ModInitializer {
    private static NiloConfig config = NiloConfig.DEFAULT;
    private static final TreeBreakEvents BREAK_EVENTS = new TreeBreakEvents();

    public static final EntityType<NiloEntity> COMPANION = EntityType.Builder.<NiloEntity>of(
            (type, level) -> new NiloEntity(type, level, config.initialSkin(), BREAK_EVENTS, config.work()), MobCategory.CREATURE)
            .sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10).noSummon().build();
    public static final Item WHISTLE = new WhistleItem(COMPANION);

    public static NiloConfig config() { return config; }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("nilo", path);
    }

    @Override
    public void onInitialize() {
        DepotMarker.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                NiloCommands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> config = NiloConfig.load());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> br.com.joaovt.nilo.world.MissionTrace.clearDeathSnapshots());
        Registry.register(BuiltInRegistries.ENTITY_TYPE, id("companion"), COMPANION);
        FabricDefaultAttributeRegistry.register(COMPANION, NiloEntity.attributes());
        Registry.register(BuiltInRegistries.MENU, id("backpack"), NiloMenu.TYPE);
        Registry.register(BuiltInRegistries.ITEM, id("whistle"), WHISTLE);
        ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB,
                ResourceLocation.withDefaultNamespace("tools_and_utilities"))).register(entries -> entries.accept(WHISTLE));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof NiloEntity nilo) nilo.updateBond(level);
            else HostileTargeting.attach(entity);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof NiloEntity nilo) nilo.onServerUnload(level);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (config.autoJoin()) NiloBonds.onJoin(handler.player, COMPANION);
        });
        // A região pode parar de simular no mesmo tick em que o jogador sai.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                NiloBonds.stopPlayerTasks(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) ->
                NiloBonds.stopPlayerTasks(player));
        ServerTickEvents.END_SERVER_TICK.register(NiloBonds::tick);
    }
}
