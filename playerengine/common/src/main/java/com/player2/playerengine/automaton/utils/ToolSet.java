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

package com.player2.playerengine.automaton.utils;

import com.player2.playerengine.automaton.Baritone;
import com.player2.playerengine.automaton.api.IBaritone;
import com.player2.playerengine.automaton.api.entity.IInventoryProvider;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import com.player2.playerengine.util.EnchantmentUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class ToolSet {
   private final Map<Block, Double> breakStrengthCache = new HashMap<>();
   private final Function<Block, Double> backendCalculation;
   private final LivingEntity player;
   private final IBaritone baritone;

   public ToolSet(LivingEntity player) {
      this.player = player;
      this.baritone = IBaritone.KEY.get(player);
      if (this.baritone.settings().considerPotionEffects.get()) {
         double amplifier = this.potionAmplifier();
         Function<Double, Double> amplify = x -> amplifier * x;
         this.backendCalculation = amplify.compose(this::getBestDestructionTime);
      } else {
         this.backendCalculation = this::getBestDestructionTime;
      }
   }

   public double getStrVsBlock(BlockState state) {
      return this.breakStrengthCache.computeIfAbsent(state.getBlock(), this.backendCalculation);
   }

   private int getMaterialCost(ItemStack itemStack) {
      return itemStack.getItem() instanceof TieredItem ? 1 : -1;
   }

   public boolean hasSilkTouch(ItemStack stack) {
      return EnchantmentUtils.getEnchantmentLevel(stack, Enchantments.SILK_TOUCH)!=0;
   }

   public int getBestSlot(Block b, boolean preferSilkTouch) {
      return this.getBestSlot(b, preferSilkTouch, false);
   }

   public int getBestSlot(Block b, boolean preferSilkTouch, boolean pathingCalculation) {
      return this.getBestSlotInInventory(b, preferSilkTouch, pathingCalculation, true);
   }

   public int getBestSlotInInventory(Block b, boolean preferSilkTouch, boolean hotbarOnly) {
      return this.getBestSlotInInventory(b, preferSilkTouch, false, hotbarOnly, null);
   }

   public int getBestSlotInInventory(Block b, boolean preferSilkTouch, boolean hotbarOnly, com.player2.playerengine.util.EngineDiagnosticListener listener) {
      return this.getBestSlotInInventory(b, preferSilkTouch, false, hotbarOnly, listener);
   }

   private int getBestSlotInInventory(Block b, boolean preferSilkTouch, boolean pathingCalculation, boolean hotbarOnly) {
      return this.getBestSlotInInventory(b, preferSilkTouch, pathingCalculation, hotbarOnly, null);
   }

   private int getBestSlotInInventory(Block b, boolean preferSilkTouch, boolean pathingCalculation, boolean hotbarOnly, com.player2.playerengine.util.EngineDiagnosticListener listener) {
      if (b.defaultBlockState().getBlock().defaultDestroyTime() == 0.0F) {
         return ((IInventoryProvider)this.player).getLivingInventory().selectedSlot;
      } else if (this.baritone.settings().disableAutoTool.get() && pathingCalculation) {
         return ((IInventoryProvider)this.player).getLivingInventory().selectedSlot;
      } else {
         int limit = hotbarOnly ? 9 : ((IInventoryProvider)this.player).getLivingInventory().main.size();
         boolean economy = this.baritone instanceof Baritone concreteBaritone
            && concreteBaritone.getExtraBaritoneSettings().isPickaxeEconomy();
         BlockState blockState = b.defaultBlockState();
         boolean isOre = isValueOre(blockState);
         boolean pickaxeBlock = blockState.is(BlockTags.MINEABLE_WITH_PICKAXE);
         int best = 0;
         boolean foundValid = false;
         boolean bestCorrectDrop = false;
         int bestTier = Integer.MAX_VALUE;
         double bestScore = Double.NEGATIVE_INFINITY;
         int lowestCost = Integer.MIN_VALUE;
         boolean bestSilkTouch = false;

         int highestValidPickSlot = -1;
         int highestValidPickTier = -1;
         for (int i = 0; i < limit; i++) {
            ItemStack itemStack = ((IInventoryProvider)this.player).getLivingInventory().getItem(i);
            if (!(this.baritone.settings().useSwordToMine.get() || !(itemStack.getItem() instanceof SwordItem))
               || !(!this.baritone.settings().itemSaver.get() || itemStack.getDamageValue() < itemStack.getMaxDamage() || itemStack.getMaxDamage() <= 1)) {
               continue;
            }
            boolean correctDrop = !blockState.requiresCorrectToolForDrops() || (!itemStack.isEmpty() && itemStack.isCorrectToolForDrops(blockState));
            if (listener != null && !pathingCalculation && economy && pickaxeBlock && correctDrop && itemStack.getItem() instanceof PickaxeItem) {
               int rawTier = toolTierRank(itemStack);
               if (rawTier > highestValidPickTier) {
                  highestValidPickTier = rawTier;
                  highestValidPickSlot = i;
               }
            }
            double speed = calculateSpeedVsBlock(itemStack, blockState);
            boolean silkTouch = this.hasSilkTouch(itemStack);
            if (economy && pickaxeBlock) {
               // Economia ligada: trata madeira e pedra no mesmo piso (usa pedra sobre madeira, mas poupa ferro/diamante).
               int tier = Math.max(1, toolTierRank(itemStack));
               boolean isPickaxe = itemStack.getItem() instanceof PickaxeItem;
               double econScore = speed + enchantmentTieBonus(itemStack, isOre, preferSilkTouch);
               boolean better;
               if (!foundValid) {
                  better = true;
               } else if (correctDrop != bestCorrectDrop) {
                  better = correctDrop;
               } else if (correctDrop && isPickaxe != (((IInventoryProvider)this.player).getLivingInventory().getItem(best).getItem() instanceof PickaxeItem)) {
                  better = isPickaxe;
               } else if (correctDrop && isPickaxe && tier != bestTier) {
                  // Economia ligada: prefere pedra (tier 1) sobre ferro/diamante onde pedra já rende o drop.
                  better = tier < bestTier;
               } else if (econScore != bestScore) {
                  better = econScore > bestScore;
               } else {
                  int cost = this.getMaterialCost(itemStack);
                  better = cost < lowestCost && (silkTouch || !bestSilkTouch) || preferSilkTouch && !bestSilkTouch && silkTouch;
               }
               if (better) {
                  foundValid = true;
                  best = i;
                  bestCorrectDrop = correctDrop;
                  bestTier = isPickaxe ? tier : Integer.MAX_VALUE;
                  bestScore = econScore;
                  lowestCost = this.getMaterialCost(itemStack);
                  bestSilkTouch = silkTouch;
               }
            } else {
               double score = speed + enchantmentTieBonus(itemStack, isOre, preferSilkTouch);
               boolean better;
               if (!foundValid) {
                  better = true;
               } else if (correctDrop != bestCorrectDrop) {
                  better = correctDrop;
               } else if (score != bestScore) {
                  better = score > bestScore;
               } else {
                  int cost = this.getMaterialCost(itemStack);
                  better = cost < lowestCost && (silkTouch || !bestSilkTouch) || preferSilkTouch && !bestSilkTouch && silkTouch;
               }
               if (better) {
                  foundValid = true;
                  best = i;
                  bestCorrectDrop = correctDrop;
                  bestScore = score;
                  lowestCost = this.getMaterialCost(itemStack);
                  bestSilkTouch = silkTouch;
               }
            }
         }

         if (listener != null && !pathingCalculation && economy && pickaxeBlock && highestValidPickSlot >= 0 && highestValidPickSlot != best) {
            ItemStack selected = ((IInventoryProvider)this.player).getLivingInventory().getItem(best);
            ItemStack higher = ((IInventoryProvider)this.player).getLivingInventory().getItem(highestValidPickSlot);
            if (toolTierRank(selected) < highestValidPickTier) {
               String selId = selected.isEmpty() ? "minecraft:air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(selected.getItem()).toString();
               String highId = higher.isEmpty() ? "minecraft:air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(higher.getItem()).toString();
               String blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
               listener.onToolEconomySelection(selId, highId, selected.getDamageValue(), higher.getDamageValue(), blkId);
            }
         }
         return best;
      }
   }

   private static boolean isValueOre(BlockState state) {
      return state.is(BlockTags.COAL_ORES)
         || state.is(BlockTags.IRON_ORES)
         || state.is(BlockTags.GOLD_ORES)
         || state.is(BlockTags.COPPER_ORES)
         || state.is(BlockTags.LAPIS_ORES)
         || state.is(BlockTags.REDSTONE_ORES)
         || state.is(BlockTags.DIAMOND_ORES)
         || state.is(BlockTags.EMERALD_ORES);
   }

   private static double enchantmentTieBonus(ItemStack stack, boolean isOre, boolean preferSilkTouch) {
      if (stack.isEmpty()) {
         return 0.0;
      }
      double bonus = 0.0;
      if (isOre && !preferSilkTouch) {
         bonus += EnchantmentUtils.getEnchantmentLevel(stack, Enchantments.FORTUNE) * 100.0;
      }
      if (preferSilkTouch) {
         bonus += EnchantmentUtils.getEnchantmentLevel(stack, Enchantments.SILK_TOUCH) * 100.0;
      }
      bonus += EnchantmentUtils.getEnchantmentLevel(stack, Enchantments.UNBREAKING) * 0.05;
      return bonus;
   }

   public static int toolTierRank(ItemStack stack) {
      if (stack.is(Items.WOODEN_PICKAXE) || stack.is(Items.GOLDEN_PICKAXE)) return 0;
      if (stack.is(Items.STONE_PICKAXE)) return 1;
      if (stack.is(Items.IRON_PICKAXE)) return 2;
      if (stack.is(Items.DIAMOND_PICKAXE)) return 3;
      if (stack.is(Items.NETHERITE_PICKAXE)) return 4;
      if (stack.getItem() instanceof TieredItem tiered) {
         if (tiered.getTier() == Tiers.WOOD || tiered.getTier() == Tiers.GOLD) return 0;
         if (tiered.getTier() == Tiers.STONE) return 1;
         if (tiered.getTier() == Tiers.IRON) return 2;
         if (tiered.getTier() == Tiers.DIAMOND) return 3;
         if (tiered.getTier() == Tiers.NETHERITE) return 4;
      }
      return 99;
   }

   private double getBestDestructionTime(Block b) {
      ItemStack stack = ((IInventoryProvider)this.player).getLivingInventory().getItem(this.getBestSlotInInventory(b, false, true, false));
      return calculateSpeedVsBlock(stack, b.defaultBlockState()) * this.avoidanceMultiplier(b);
   }

   private double avoidanceMultiplier(Block b) {
      return this.baritone.settings().blocksToAvoidBreaking.get().contains(b.builtInRegistryHolder().value()) ? 0.1 : 1.0;
   }

   public static double calculateSpeedVsBlock(ItemStack item, BlockState state) {
      float hardness = state.getDestroySpeed(null, null);
      if (hardness < 0.0F) {
         return -1.0;
      } else {
         float speed = item.getDestroySpeed(state);
         if (speed > 1.0F) {
            int effLevel = EnchantmentUtils.getEnchantmentLevel(item, Enchantments.EFFICIENCY);
            if (effLevel > 0 && !item.isEmpty()) {
               speed += effLevel * effLevel + 1;
            }
         }

         speed /= hardness;
         return state.requiresCorrectToolForDrops() && (item.isEmpty() || !item.isCorrectToolForDrops(state)) ? speed / 100.0F : speed / 30.0F;
      }
   }

   private double potionAmplifier() {
      double speed = 1.0;
      MobEffectInstance hasteEffect = this.player.getEffect(MobEffects.DIG_SPEED);
      if (hasteEffect != null) {
         speed *= 1.0 + (hasteEffect.getAmplifier() + 1) * 0.2;
      }

      MobEffectInstance fatigueEffect = this.player.getEffect(MobEffects.DIG_SLOWDOWN);
      if (fatigueEffect != null) {
         switch (fatigueEffect.getAmplifier()) {
            case 0:
               speed *= 0.3;
               break;
            case 1:
               speed *= 0.09;
               break;
            case 2:
               speed *= 0.0027;
               break;
            default:
               speed *= 8.1E-4;
         }
      }

      return speed;
   }
}
