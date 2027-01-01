package com.falchioncombat;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class DuelHornItem extends Item {
    public DuelHornItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            Vec3 look = player.getLookAngle();
            double sx = player.getX() + look.x * 5.0;
            double sy = player.getY();
            double sz = player.getZ() + look.z * 5.0;

            Husk knight = EntityType.HUSK.create(serverLevel);
            if (knight != null) {
                knight.moveTo(sx, sy, sz, player.getYRot() + 180.0F, 0.0F);
                knight.setCustomName(Component.literal("Iron Knight"));
                knight.setCustomNameVisible(true);
                knight.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                knight.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                knight.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                knight.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                knight.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(FalchionCombatMod.IRON_HALBERD.get()));
                if (knight.getAttribute(Attributes.MAX_HEALTH) != null) {
                    knight.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60.0);
                }
                if (knight.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
                    knight.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7.0);
                }
                if (knight.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null) {
                    knight.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.6);
                }
                if (knight.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
                    knight.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.28);
                }
                knight.setHealth(60.0F);
                knight.setPersistenceRequired();
                knight.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
                serverLevel.addFreshEntity(knight);
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.RAID_HORN.get(), SoundSource.PLAYERS, 1.5F, 1.0F);
                player.getCooldowns().addCooldown(this, 60);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
