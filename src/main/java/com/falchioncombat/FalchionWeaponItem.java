package com.falchioncombat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

public class FalchionWeaponItem extends SwordItem {
    public final int weaponType; // 0 = Longsword, 1 = Halberd, 2 = Claymore

    public FalchionWeaponItem(Tier tier, int attackDamageModifier, float attackSpeedModifier,
                              Properties properties, int weaponType) {
        super(tier, attackDamageModifier, attackSpeedModifier, properties);
        this.weaponType = weaponType;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
}
