/*
 * This file is part of Baritone.
 *
 * Baritone is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Baritone is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Baritone.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.player2.playerengine.automaton.api.entity;

import com.player2.playerengine.automaton.api.utils.IBucketAccessor;
import com.mojang.logging.LogUtils;
import java.util.Objects;

import com.player2.playerengine.util.EnchantmentUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

public class LivingEntityInteractionManager {
   private static final Logger LOGGER = LogUtils.getLogger();
   protected Level world;
   protected final LivingEntity livingEntity;
   private GameType gameMode = GameType.SURVIVAL;
   @Nullable
   private GameType previousGameMode;
   private boolean mining;
   private int startMiningTime;
   private BlockPos miningPos = BlockPos.ZERO;
   private int tickCounter;
   private boolean failedToMine;
   private BlockPos failedMiningPos = BlockPos.ZERO;
   private int failedStartMiningTime;
   private int blockBreakingProgress = -1;
   private boolean brokeBlock;

   public LivingEntityInteractionManager(LivingEntity livingEntity) {
      this.livingEntity = livingEntity;
      this.world = livingEntity.level();
   }

   public GameType getGameMode() {
      return this.gameMode;
   }

   @Nullable
   public GameType getPreviousGameMode() {
      return this.previousGameMode;
   }

   public boolean isSurvivalLike() {
      return this.gameMode.isSurvival();
   }

   public boolean isCreative() {
      return this.gameMode.isCreative();
   }

   public void update() {
      this.tickCounter++;
      if (this.failedToMine) {
         BlockState blockState = this.world.getBlockState(this.failedMiningPos);
         if (blockState.isAir()) {
            this.failedToMine = false;
         } else {
            float f = this.continueMining(blockState, this.failedMiningPos, this.failedStartMiningTime);
            if (f >= 1.0F) {
               this.failedToMine = false;
               this.tryBreakBlock(this.failedMiningPos);
            }
         }
      } else if (this.mining) {
         BlockState blockState = this.world.getBlockState(this.miningPos);
         if (blockState.isAir()) {
            this.world.destroyBlockProgress(this.livingEntity.getId(), this.miningPos, -1);
            this.blockBreakingProgress = -1;
            this.mining = false;
         } else {
            this.continueMining(blockState, this.miningPos, this.startMiningTime);
         }
      }
   }

   private float continueMining(BlockState state, BlockPos pos, int progress) {
      float f = this.miningProgress(state, pos, progress);
      int j = (int)(f * 10.0F);
      if (j != this.blockBreakingProgress) {
         this.world.destroyBlockProgress(this.livingEntity.getId(), pos, j);
         this.blockBreakingProgress = j;
      }

      return f;
   }

   private float miningProgress(BlockState state, BlockPos pos, int startTick) {
      return this.calcBlockBreakingDelta(state, this.livingEntity, this.livingEntity.level(), pos)
         * (this.tickCounter - startTick + 1);
   }

   private void method_41250(BlockPos pos, boolean bl, int i, String string) {
   }

   public void processBlockBreakingAction(BlockPos pos, Action action, Direction direction, int worldHeight, int i) {
      if (this.livingEntity.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > Mth.square((double)6.0F)) {
         this.method_41250(pos, false, i, "too far");
         this.emitBreak(pos, "recusada", "fora_alcance", 0.0F, false, null);
      } else if (pos.getY() >= worldHeight) {
         this.method_41250(pos, false, i, "too high");
         this.emitBreak(pos, "recusada", "fora_altura", 0.0F, false, null);
      } else if (action == Action.START_DESTROY_BLOCK) {
         if (!this.breakGuard.test(pos)) {
            this.method_41250(pos, false, i, "blocked by break guard");
            this.emitBreak(pos, "recusada", "guarda", 0.0F, false, null);
            return;
         }
         if (this.isCreative()) {
            this.finishMining(pos, i, "creative destroy");
            return;
         }

         this.startMiningTime = this.tickCounter;
         float f = 1.0F;
         BlockState blockState = this.world.getBlockState(pos);
         if (!blockState.isAir()) {
            f = this.calcBlockBreakingDelta(blockState, this.livingEntity, this.livingEntity.level(), pos);
         }

         if (!blockState.isAir() && f >= 1.0F) {
            this.finishMining(pos, i, "insta mine");
         } else {
            if (this.mining) {
               this.method_41250(pos, false, i, "abort destroying since another started (client insta mine, server disagreed)");
            }

            this.mining = true;
            this.miningPos = pos.immutable();
            this.brokeBlock = true;
            int j = (int)(f * 10.0F);
            this.world.destroyBlockProgress(this.livingEntity.getId(), pos, j);
            this.method_41250(pos, true, i, "actual start of destroying");
            this.blockBreakingProgress = j;
            this.emitBreakState(pos, blockState, "iniciada", "-", f, this.canHarvest(blockState, this.livingEntity.getMainHandItem()), null);
         }
      } else if (action == Action.STOP_DESTROY_BLOCK) {
         if (!this.breakGuard.test(pos)) {
            float prevProg = this.blockBreakingProgress >= 0 ? this.blockBreakingProgress / 10.0F : 0.0F;
            this.mining = false;
            this.world.destroyBlockProgress(this.livingEntity.getId(), pos, -1);
            this.method_41250(pos, false, i, "blocked by break guard");
            this.emitBreak(pos, "recusada", "guarda", prevProg, false, null);
            return;
         }
         if (pos.equals(this.miningPos)) {
            int k = this.tickCounter - this.startMiningTime;
            BlockState blockStatex = this.world.getBlockState(pos);
            if (!blockStatex.isAir()) {
               float g = this.calcBlockBreakingDelta(blockStatex, this.livingEntity, this.livingEntity.level(), pos) * (k + 1);
               if (g >= 0.7F) {
                  this.mining = false;
                  this.world.destroyBlockProgress(this.livingEntity.getId(), pos, -1);
                  this.finishMining(pos, i, "destroyed");
                  return;
               }

               if (!this.failedToMine) {
                  this.mining = false;
                  this.failedToMine = true;
                  this.failedMiningPos = pos;
                  this.failedStartMiningTime = this.startMiningTime;
               }
            }
         }

         this.method_41250(pos, true, i, "stopped destroying");
      } else if (action == Action.ABORT_DESTROY_BLOCK) {
         float lastProg = this.blockBreakingProgress >= 0 ? this.blockBreakingProgress / 10.0F : 0.0F;
         this.mining = false;
         if (!Objects.equals(this.miningPos, pos)) {
            LOGGER.warn("Mismatch in destroy block pos: {} {}", this.miningPos, pos);
            this.world.destroyBlockProgress(this.livingEntity.getId(), this.miningPos, -1);
            this.method_41250(pos, true, i, "aborted mismatched destroying");
         }

         this.world.destroyBlockProgress(this.livingEntity.getId(), pos, -1);
         this.method_41250(pos, true, i, "aborted destroying");
         this.emitBreak(pos, "abandonada", "abortada", lastProg, false, null);
      }
   }

   public float calcBlockBreakingDelta(BlockState state, LivingEntity player, BlockGetter world, BlockPos pos) {
      float f = state.getDestroySpeed(world, pos);
      if (f == -1.0F) {
         return 0.0F;
      } else {
         int i = this.canHarvest(state, player.getItemInHand(InteractionHand.MAIN_HAND)) ? 30 : 100;
         return this.getBlockBreakingSpeed(player, state) / f / i;
      }
   }

   public boolean canHarvest(BlockState state, ItemStack heldItem) {
      return !state.requiresCorrectToolForDrops() || heldItem.isCorrectToolForDrops(state);
   }

   public float getBlockBreakingSpeed(LivingEntity entity, BlockState block) {
      float f = this.livingEntity.getItemInHand(InteractionHand.MAIN_HAND).getDestroySpeed(block);
      if (f > 1.0F) {
         ItemStack itemStack = this.livingEntity.getItemInHand(InteractionHand.MAIN_HAND);
         int i = EnchantmentUtils.getEnchantmentLevel(itemStack, Enchantments.EFFICIENCY);
         if (i > 0 && !itemStack.isEmpty()) {
            f += i * i + 1;
         }
      }

      if (MobEffectUtil.hasDigSpeed(entity)) {
         f *= 1.0F + (MobEffectUtil.getDigSpeedAmplification(entity) + 1) * 0.2F;
      }

      if (entity.hasEffect(MobEffects.DIG_SLOWDOWN)) {
         f *= switch (entity.getEffect(MobEffects.DIG_SLOWDOWN).getAmplifier()) {
            case 0 -> 0.3F;
            case 1 -> 0.09F;
            case 2 -> 0.0027F;
            default -> 8.1E-4F;
         };
      }

      if (entity.isEyeInFluid(FluidTags.WATER) && EnchantmentUtils.getEnchantmentLevel(entity.getItemBySlot(EquipmentSlot.HEAD), Enchantments.AQUA_AFFINITY) == 0) {
         f /= 5.0F;
      }

      if (!entity.onGround()) {
         f /= 5.0F;
      }

      return f;
   }

   public void finishMining(BlockPos pos, int i, String reason) {
      if (this.tryBreakBlock(pos)) {
         this.method_41250(pos, true, i, reason);
      } else {
         this.method_41250(pos, false, i, reason);
      }
   }

   private java.util.function.Predicate<BlockPos> breakGuard = pos -> true;
   private java.util.function.Predicate<BlockPos> placeGuard = pos -> true;
   private java.util.function.BiConsumer<BlockPos, BlockState> breakPostHook;
   private com.player2.playerengine.util.EngineDiagnosticListener diagnosticListener;
   private boolean suppressBuildDiagnostic;

   public void setDiagnosticListener(com.player2.playerengine.util.EngineDiagnosticListener listener) {
      this.diagnosticListener = listener;
   }

   public com.player2.playerengine.util.EngineDiagnosticListener getDiagnosticListener() {
      return this.diagnosticListener;
   }

   public void setSuppressBuildDiagnostic(boolean suppress) {
      this.suppressBuildDiagnostic = suppress;
   }

   private void emitBreak(BlockPos pos, String stage, String reason, float progress, boolean canHarvest, @Nullable String brokenToolId) {
      if (this.diagnosticListener == null) return;
      BlockState state = this.world != null && this.world.isLoaded(pos) ? this.world.getBlockState(pos) : null;
      this.emitBreakState(pos, state, stage, reason, progress, canHarvest, brokenToolId);
   }

   private void emitBreakState(BlockPos pos, @Nullable BlockState state, String stage, String reason, float progress, boolean canHarvest, @Nullable String brokenToolId) {
      com.player2.playerengine.util.EngineDiagnosticListener listener = this.diagnosticListener;
      if (listener == null) return;
      String blockId = state == null ? "desconhecido" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
      ItemStack held = this.livingEntity.getMainHandItem();
      String toolId = held.isEmpty() ? "minecraft:air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
      listener.onBlockBreak(pos, blockId, stage, reason, toolId, progress, canHarvest, brokenToolId);
   }

   public void setBreakGuard(java.util.function.Predicate<BlockPos> guard) {
      this.breakGuard = guard == null ? pos -> true : guard;
   }

   public java.util.function.Predicate<BlockPos> getBreakGuard() {
      return this.breakGuard;
   }

   public void setPlaceGuard(java.util.function.Predicate<BlockPos> guard) {
      this.placeGuard = guard == null ? pos -> true : guard;
   }

   public java.util.function.Predicate<BlockPos> getPlaceGuard() {
      return this.placeGuard;
   }

   public void setBreakPostHook(java.util.function.BiConsumer<BlockPos, BlockState> hook) {
      this.breakPostHook = hook;
   }

   public boolean tryBreakBlock(BlockPos pos) {
      if (this.world != this.livingEntity.level()) {
         this.emitBreak(pos, "recusada", "dimensao", 0.0F, false, null);
         return false;
      }
      if (!this.breakGuard.test(pos)) {
         this.emitBreak(pos, "recusada", "guarda", 0.0F, false, null);
         return false;
      }
      BlockState blockState = this.world.getBlockState(pos);
      if (blockState.getDestroySpeed(this.world, pos) < 0.0F) {
         this.emitBreakState(pos, blockState, "recusada", "indestrutivel", 0.0F, false, null);
         return false;
      }
      BlockEntity blockEntity = this.world.getBlockEntity(pos);
      Block block = blockState.getBlock();
      if (block instanceof GameMasterBlock) {
         this.world.sendBlockUpdated(pos, blockState, blockState, 3);
         this.emitBreakState(pos, blockState, "recusada", "game_master", 0.0F, false, null);
         return false;
      } else {
         this.world.gameEvent(GameEvent.BLOCK_DESTROY, pos, Context.of(this.livingEntity, blockState));
         boolean bl = this.world.removeBlock(pos, false);
         if (bl) {
            block.destroy(this.world, pos, blockState);
            if (this.breakPostHook != null) {
               this.breakPostHook.accept(pos, blockState);
            }
         }

         if (this.isCreative()) {
            if (bl) {
               this.emitBreakState(pos, blockState, "concluida", "-", 1.0F, true, null);
            }
            return true;
         } else {
            ItemStack itemStack = this.livingEntity.getMainHandItem();
            ItemStack itemStack2 = itemStack.copy();
            boolean canHarvest = this.canHarvest(blockState, itemStack2);
            itemStack.getItem().mineBlock(itemStack, this.world, blockState, pos, this.livingEntity);
            String brokenToolId = null;
            if (this.diagnosticListener != null && !itemStack2.isEmpty() && itemStack2.isDamageableItem()
               && this.livingEntity.getMainHandItem().isEmpty()) {
               brokenToolId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(itemStack2.getItem()).toString();
            }
            if (bl && canHarvest && this.world.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)) {
               Block.dropResources(blockState, this.world, pos, blockEntity, this.livingEntity, itemStack2);
            }
            if (this.livingEntity instanceof IHungerManagerProvider hp) {
               hp.getHungerManager().addExhaustion(0.005F);
            }
            if (bl) {
               String toolId = itemStack2.isEmpty() ? "minecraft:air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(itemStack2.getItem()).toString();
               if (this.diagnosticListener != null) {
                  String blockId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blockState.getBlock()).toString();
                  this.diagnosticListener.onBlockBreak(pos, blockId, "concluida", "-", toolId, 1.0F, canHarvest, brokenToolId);
               }
            }

            return true;
         }
      }
   }

   public InteractionResult interactItem(LivingEntity player, Level world, ItemStack stack, InteractionHand hand) {
      if (this.gameMode == GameType.SPECTATOR) {
         return InteractionResult.PASS;
      } else {
         int i = stack.getCount();
         int j = stack.getDamageValue();

         try {
            InteractionResultHolder<ItemStack> typedActionResult;
            if (stack.getItem() instanceof BucketItem bucketItem) {
               typedActionResult = this.useBucket(bucketItem, world, player, hand);
            } else if (stack.getItem() instanceof ThrowablePotionItem) {
               if (!world.isClientSide) {
                  ThrownPotion potion = new ThrownPotion(world, player);
                  potion.setItem(stack.copyWithCount(1));
                  potion.shootFromRotation(player, player.getXRot(), player.getYRot(), -20.0F, 0.5F, 1.0F);
                  world.addFreshEntity(potion);
                  world.playSound(null, player.getX(), player.getY(), player.getZ(),
                     stack.is(Items.LINGERING_POTION) ? SoundEvents.LINGERING_POTION_THROW : SoundEvents.SPLASH_POTION_THROW,
                     SoundSource.NEUTRAL, 0.5F, 0.4F / (world.getRandom().nextFloat() * 0.4F + 0.8F));
                  if (!this.isCreative()) {
                     stack.shrink(1);
                  }
                  player.swing(hand, true);
               }
               return InteractionResult.SUCCESS;
            } else if (stack.getItem() instanceof PotionItem || stack.getUseAnimation() == UseAnim.DRINK) {
               if (!player.isUsingItem()) {
                  player.startUsingItem(hand);
               }
               return InteractionResult.CONSUME;
            } else if (stack.getItem() instanceof ShieldItem || stack.getUseAnimation() == UseAnim.BLOCK) {
               if (!player.isUsingItem()) {
                  player.startUsingItem(hand);
               }
               return InteractionResult.CONSUME;
            } else if (stack.get(DataComponents.FOOD) != null) {
               FoodProperties food = stack.get(DataComponents.FOOD);
               boolean canEat = food.canAlwaysEat() || (player instanceof IHungerManagerProvider hp && hp.getHungerManager().isNotFull());
               if (canEat && !player.isUsingItem()) {
                  player.startUsingItem(hand);
                  return InteractionResult.CONSUME;
               }
               return InteractionResult.PASS;
            } else if (stack.getItem() instanceof EnderEyeItem) {
               if (world instanceof ServerLevel serverLevel) {
                  BlockPos structurePos = serverLevel.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, player.blockPosition(), 100, false);
                  if (structurePos != null) {
                     return this.launchEnderEye(serverLevel, player, stack, hand, structurePos);
                  }
               }
               return InteractionResult.PASS;
            } else if (stack.getItem() instanceof EnderpearlItem) {
               if (!world.isClientSide) {
                  ThrownEnderpearl pearl = new ThrownEnderpearl(world, player);
                  pearl.setItem(stack.copyWithCount(1));
                  pearl.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
                  world.addFreshEntity(pearl);
                  world.playSound(null, player.getX(), player.getY(), player.getZ(),
                     SoundEvents.ENDER_PEARL_THROW, SoundSource.NEUTRAL, 0.5F,
                     0.4F / (world.getRandom().nextFloat() * 0.4F + 0.8F));
                  if (!this.isCreative()) {
                     stack.shrink(1);
                  }
                  player.swing(hand, true);
               }
               return InteractionResult.SUCCESS;
            } else {
               typedActionResult = stack.use(world, null, hand);
            }

            ItemStack itemStack = (ItemStack)typedActionResult.getObject();
            if (itemStack == stack && itemStack.getCount() == i && itemStack.getUseDuration(player) <= 0 && itemStack.getDamageValue() == j) {
               return typedActionResult.getResult();
            } else if (typedActionResult.getResult() == InteractionResult.FAIL && itemStack.getUseDuration(player) > 0 && !player.isUsingItem()) {
               return typedActionResult.getResult();
            } else {
               if (stack != itemStack) {
                  player.setItemInHand(hand, itemStack);
               }

               if (this.isCreative() && itemStack != ItemStack.EMPTY) {
                  itemStack.setCount(i);
                  if (itemStack.isDamageableItem() && itemStack.getDamageValue() != j) {
                     itemStack.setDamageValue(j);
                  }
               }

               if (itemStack.isEmpty()) {
                  player.setItemInHand(hand, ItemStack.EMPTY);
               }

               return typedActionResult.getResult();
            }
         } catch (Exception var10) {
            return InteractionResult.PASS;
         }
      }
   }

   public InteractionResult launchEnderEye(ServerLevel serverLevel, LivingEntity player, ItemStack stack, InteractionHand hand, BlockPos targetPos) {
      EyeOfEnder eye = new EyeOfEnder(serverLevel, player.getX(), player.getY(0.5), player.getZ());
      eye.setItem(stack.copyWithCount(1));
      eye.signalTo(targetPos);
      serverLevel.gameEvent(GameEvent.PROJECTILE_SHOOT, eye.position(), Context.of(player));
      serverLevel.addFreshEntity(eye);
      serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
         SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 0.5F,
         0.4F / (serverLevel.getRandom().nextFloat() * 0.4F + 0.8F));
      serverLevel.levelEvent(null, 1003, player.blockPosition(), 0);
      if (!this.isCreative()) {
         stack.shrink(1);
      }
      player.swing(hand, true);
      return InteractionResult.SUCCESS;
   }

   public InteractionResultHolder<ItemStack> useBucket(BucketItem bucket, Level world, LivingEntity user, InteractionHand hand) {
      ItemStack itemStack = user.getItemInHand(hand);
      BlockHitResult blockHitResult = raycast(world, user, ((IBucketAccessor)bucket).getFluid() == Fluids.EMPTY ? Fluid.SOURCE_ONLY : Fluid.NONE);
      if (blockHitResult.getType() == Type.MISS) {
         return InteractionResultHolder.pass(itemStack);
      } else if (blockHitResult.getType() != Type.BLOCK) {
         return InteractionResultHolder.pass(itemStack);
      } else {
         BlockPos blockPos = blockHitResult.getBlockPos();
         Direction direction = blockHitResult.getDirection();
         BlockPos blockPos2 = blockPos.relative(direction);
         if (((IBucketAccessor)bucket).getFluid() == Fluids.EMPTY) {
            if (!this.placeGuard.test(blockPos)) {
               return InteractionResultHolder.fail(itemStack);
            }
            BlockState blockState = world.getBlockState(blockPos);
            if (blockState.getBlock() instanceof BucketPickup) {
               BucketPickup fluidDrainable = (BucketPickup)blockState.getBlock();
               ItemStack itemStack2 = fluidDrainable.pickupBlock(null, world, blockPos, blockState);
               if (!itemStack2.isEmpty()) {
                  fluidDrainable.getPickupSound().ifPresent(sound -> user.playSound(sound, 1.0F, 1.0F));
                  world.gameEvent(user, GameEvent.FLUID_PICKUP, blockPos);
                  ItemStack itemStack3 = exchangeStack(itemStack, user, itemStack2);
                  return InteractionResultHolder.sidedSuccess(itemStack3, world.isClientSide());
               }
            }

            return InteractionResultHolder.fail(itemStack);
         } else {
            BlockState blockState = world.getBlockState(blockPos);
            BlockPos blockPos3 = blockState.getBlock() instanceof LiquidBlockContainer && ((IBucketAccessor)bucket).getFluid() == Fluids.WATER
               ? blockPos
               : blockPos2;
            if (!this.placeGuard.test(blockPos3)) {
               return InteractionResultHolder.fail(itemStack);
            }
            if (bucket.emptyContents(null, world, blockPos3, blockHitResult)) {
               bucket.checkExtraContent(null, world, itemStack, blockPos3);
               return InteractionResultHolder.sidedSuccess(new ItemStack(Items.BUCKET), world.isClientSide());
            } else {
               return InteractionResultHolder.fail(itemStack);
            }
         }
      }
   }

   public boolean canPlaceOn(LivingEntity entity, BlockPos pos, Direction facing, ItemStack stack) {
      BlockPos blockPos = pos.relative(facing.getOpposite());
      BlockInWorld cachedBlockPosition = new BlockInWorld(entity.level(), blockPos, false);
      return stack.canPlaceOnBlockInAdventureMode(cachedBlockPosition);
   }

   protected static BlockHitResult raycast(Level world, LivingEntity player, Fluid fluidHandling) {
      float f = player.getXRot();
      float g = player.getYRot();
      Vec3 vec3d = player.getEyePosition();
      float h = Mth.cos(-g * (float) (Math.PI / 180.0) - (float) Math.PI);
      float i = Mth.sin(-g * (float) (Math.PI / 180.0) - (float) Math.PI);
      float j = -Mth.cos(-f * (float) (Math.PI / 180.0));
      float k = Mth.sin(-f * (float) (Math.PI / 180.0));
      float l = i * j;
      float n = h * j;
      double d = 5.0;
      Vec3 vec3d2 = vec3d.add(l * 5.0, k * 5.0, n * 5.0);
      return world.clip(new ClipContext(vec3d, vec3d2, net.minecraft.world.level.ClipContext.Block.OUTLINE, fluidHandling, player));
   }

   public static ItemStack exchangeStack(ItemStack inputStack, LivingEntity player, ItemStack outputStack) {
      inputStack.shrink(1);
      if (inputStack.isEmpty()) {
         return outputStack;
      } else {
         if (!((IInventoryProvider)player).getLivingInventory().insertStack(outputStack)) {
            player.spawnAtLocation(outputStack);
         }

         return inputStack;
      }
   }

   public boolean shouldCancelInteraction() {
      return false;
   }

   public InteractionResult interactBlock(LivingEntity player, Level world, ItemStack stack, InteractionHand hand, BlockHitResult hitResult) {
      BlockPos blockPos = hitResult.getBlockPos();
      boolean trackBuild = this.diagnosticListener != null && !this.suppressBuildDiagnostic
         && !stack.isEmpty() && stack.getItem() instanceof net.minecraft.world.item.BlockItem;
      if (player != this.livingEntity || world != player.level() || !this.placeGuard.test(blockPos)) {
         if (trackBuild) {
            BlockState baseState = world.isLoaded(blockPos) ? world.getBlockState(blockPos) : null;
            BlockPos placeTarget = baseState != null && baseState.canBeReplaced() ? blockPos : blockPos.relative(hitResult.getDirection());
            this.emitInteractBuild(world, placeTarget, blockPos, hitResult, stack, "recusada", "FAIL");
         }
         return InteractionResult.FAIL;
      }
      BlockState blockState = world.getBlockState(blockPos);
      if (!blockState.getBlock().isEnabled(world.enabledFeatures())) {
         if (trackBuild) {
            this.emitInteractBuild(world, blockPos, blockPos, hitResult, stack, "recusada", "FAIL");
         }
         return InteractionResult.FAIL;
      } else {
         BlockPos placeTarget = blockState.canBeReplaced() ? blockPos : blockPos.relative(hitResult.getDirection());
         boolean bl = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
         boolean bl2 = this.shouldCancelInteraction() && bl;
         if (!bl2) {
            try {
               InteractionResult actionResult = blockState.useItemOn(stack, world, null, hand, hitResult).result();
               if (actionResult.consumesAction()) {
                  return actionResult;
               }
            } catch (NullPointerException var14) {
            }
         }

         if (!stack.isEmpty()) {
            if (!this.placeGuard.test(blockPos)
               || (!placeTarget.equals(blockPos) && !this.placeGuard.test(placeTarget))) {
               if (trackBuild) {
                  this.emitInteractBuild(world, placeTarget, blockPos, hitResult, stack, "recusada", "FAIL");
               }
               return InteractionResult.FAIL;
            }
            BlockState beforeTarget = trackBuild && world.isLoaded(placeTarget) ? world.getBlockState(placeTarget) : null;
            String itemIdBefore = trackBuild ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString() : null;
            UseOnContext itemUsageContext = new UseOnContext(player.level(), null, hand, player.getItemInHand(hand), hitResult) {
               public boolean isSecondaryUseActive() {
                  return player.isShiftKeyDown();
               }
            };
            InteractionResult actionResult2;
            if (this.isCreative()) {
               int i = stack.getCount();
               actionResult2 = stack.useOn(itemUsageContext);
               stack.setCount(i);
            } else {
               actionResult2 = stack.useOn(itemUsageContext);
            }
            if (trackBuild) {
               BlockState afterTarget = world.isLoaded(placeTarget) ? world.getBlockState(placeTarget) : null;
               boolean confirmed = afterTarget != null && !afterTarget.isAir() && afterTarget != beforeTarget;
               int slot = player instanceof IInventoryProvider inv ? inv.getLivingInventory().selectedSlot : -1;
               String blockAfterId = afterTarget == null ? "desconhecido" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(afterTarget.getBlock()).toString();
               double dist = Math.sqrt(player.position().distanceToSqr(Vec3.atCenterOf(placeTarget)));
               this.diagnosticListener.onBuildAttempt(
                  "interacao", placeTarget, blockPos, hitResult.getDirection().getName(), itemIdBefore,
                  slot, slot >= 0 && slot <= 8, dist,
                  player.getYRot(), player.getXRot(), Float.NaN, Float.NaN,
                  confirmed ? "confirmada" : "sem_efeito", actionResult2.name(), blockAfterId
               );
            }

            return actionResult2;
         } else {
            return InteractionResult.PASS;
         }
      }
   }

   private void emitInteractBuild(Level world, BlockPos target, BlockPos support, BlockHitResult hit, ItemStack stack, String stage, String result) {
      if (this.diagnosticListener == null) return;
      String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
      int slot = this.livingEntity instanceof IInventoryProvider inv ? inv.getLivingInventory().selectedSlot : -1;
      BlockState after = world.isLoaded(target) ? world.getBlockState(target) : null;
      String blockAfterId = after == null ? "desconhecido" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(after.getBlock()).toString();
      double dist = Math.sqrt(this.livingEntity.position().distanceToSqr(Vec3.atCenterOf(target)));
      this.diagnosticListener.onBuildAttempt(
         "interacao", target, support, hit.getDirection().getName(), itemId,
         slot, slot >= 0 && slot <= 8, dist,
         this.livingEntity.getYRot(), this.livingEntity.getXRot(), Float.NaN, Float.NaN,
         stage, result, blockAfterId
      );
   }

   public void setWorld(ServerLevel world) {
      this.world = world;
   }

   @Nullable
   public BlockPos getActiveMiningPos() {
      return this.failedToMine ? this.failedMiningPos : (this.mining ? this.miningPos : null);
   }

   /** Returns this entity's active break fraction for the target, or -1 while it is not breaking it. */
   public float getMiningProgress(BlockPos target) {
      if (!target.equals(this.getActiveMiningPos())) {
         return -1.0F;
      }

      BlockState state = this.world.getBlockState(target);
      if (state.isAir()) {
         return -1.0F;
      }

      int startTick = this.failedToMine ? this.failedStartMiningTime : this.startMiningTime;
      return Math.min(1.0F, this.miningProgress(state, target, startTick));
   }

   public boolean isMining() {
      return this.mining;
   }

   public BlockPos getMiningPos() {
      return this.miningPos;
   }

   public int getBlockBreakingProgress() {
      return this.blockBreakingProgress;
   }

   public boolean hasBrokenBlock() {
      return this.brokeBlock;
   }
}
