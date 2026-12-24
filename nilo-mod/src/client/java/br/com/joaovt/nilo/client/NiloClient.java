package br.com.joaovt.nilo.client;

import java.util.EnumMap;
import java.util.Map;

import br.com.joaovt.nilo.fabric.NiloMod;
import br.com.joaovt.nilo.world.NiloEntity;
import br.com.joaovt.nilo.world.NiloMenu;
import br.com.joaovt.nilo.world.NiloSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

public final class NiloClient implements ClientModInitializer {
    private static final Map<NiloSkin, ResourceLocation> SKINS = new EnumMap<>(NiloSkin.class);

    @Override
    public void onInitializeClient() {
        for (var skin : NiloSkin.values()) {
            SKINS.put(skin, NiloMod.id("textures/entity/" + skin.key() + ".png"));
        }
        NiloShortcut.register();
        MenuScreens.register(NiloMenu.TYPE, NiloScreen::new);
        EntityRendererRegistry.register(NiloMod.COMPANION, Renderer::new);
    }

    static ResourceLocation texture(NiloSkin skin) {
        return SKINS.get(skin);
    }

    private static final class Renderer extends HumanoidMobRenderer<NiloEntity, PlayerModel<NiloEntity>> {
        private final PlayerModel<NiloEntity> classic;
        private final PlayerModel<NiloEntity> slim;

        Renderer(EntityRendererProvider.Context context) {
            super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.45f);
            classic = model;
            slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            addLayer(new HumanoidArmorLayer<>(this,
                    new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                    context.getModelManager()));
        }

        @Override
        public void render(NiloEntity entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            model = entity.skin().slim() ? slim : classic;
            super.render(entity, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(NiloEntity entity) {
            return texture(entity.skin());
        }
    }
}
