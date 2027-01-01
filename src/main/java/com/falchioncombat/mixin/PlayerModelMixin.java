package com.falchioncombat.mixin;

import com.falchioncombat.ClientCombatAnimator;
import com.falchioncombat.FalchionWeaponItem;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void falchioncombat$applyArticulatedCombat(
            T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof Player player
                && player.getMainHandItem().getItem() instanceof FalchionWeaponItem weapon) {
            PlayerModel<?> self = (PlayerModel<?>) (Object) this;
            ClientCombatAnimator.applyPlayerLimbAnim(player, self, weapon.weaponType);
        }
    }
}
