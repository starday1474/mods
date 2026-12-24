package dev.goddessrpg.mixin;

import dev.goddessrpg.compat.epicfight.BowPractice;
import dev.goddessrpg.item.GreatbowItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Epic Fight mirrors every pose when the right hand is empty and the left holds a weapon. The archer motions are already
 * made for a bow in the left hand, so mirroring would swap the bow arm and the string arm.
 */
@Mixin(value = LivingEntityPatch.class, remap = false)
abstract class BowMirrorMixin {
    @Inject(method = "isMirrorMode", at = @At("HEAD"), cancellable = true)
    private void goddessrpg$keepBowArm(CallbackInfoReturnable<Boolean> cir) {
        if (((LivingEntityPatch<?>) (Object) this).getOriginal() instanceof LivingEntity entity
                && (entity.getOffhandItem().getItem() instanceof GreatbowItem
                || entity instanceof Player player && BowPractice.equipped(player))) {
            cir.setReturnValue(false);
        }
    }
}
