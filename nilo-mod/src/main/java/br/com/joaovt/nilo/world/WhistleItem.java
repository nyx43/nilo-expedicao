package br.com.joaovt.nilo.world;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class WhistleItem extends Item {
    private final EntityType<NiloEntity> type;

    public WhistleItem(EntityType<NiloEntity> type) {
        super(new Item.Properties().stacksTo(1));
        this.type = type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("nilo.use").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("nilo.sneak").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("nilo.open").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("nilo.depot_tip").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("nilo.food").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        var pos = context.getClickedPos();
        var block = context.getLevel().getBlockState(pos);
        if (!block.is(net.minecraft.world.level.block.Blocks.CHEST)
                && !block.is(net.minecraft.world.level.block.Blocks.BARREL)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer owner) {
            var nilo = NiloBonds.companionOf(owner);
            if (nilo == null || !nilo.canControl(owner)) owner.sendSystemMessage(Component.translatable("nilo.not_near"));
            else if (nilo.collecting() || nilo.woodOrder() != null) owner.sendSystemMessage(Component.translatable("nilo.busy"));
            else nilo.home.toggle(owner, pos);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || !player.isAlive()) return InteractionResultHolder.fail(stack);
        if (player instanceof ServerPlayer serverPlayer) {
            player.getCooldowns().addCooldown(this, 15);
            level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(),
                    SoundSource.PLAYERS, 0.7f, 1.5f);
            NiloBonds.of(serverPlayer.server).useWhistle(serverPlayer, type);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
