package dev.goddessrpg.mixin;

import dev.goddessrpg.skill.client.BowControls;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Camera.class, remap = false)
abstract class BowCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void goddessrpg$shoulder(BlockGetter world, Entity viewer, boolean detached, boolean mirrored,
                                     float partial, CallbackInfo ci) {
        if (!detached || mirrored || viewer != Minecraft.getInstance().player || !BowControls.aiming()) return;
        Camera camera = (Camera) (Object) this;
        Vec3 eye = viewer.getEyePosition(partial);
        Vec3 forward = viewer.getViewVector(partial);
        Vec3 right = Vec3.directionFromRotation(0, viewer.getViewYRot(partial) + 90);
        // Preserve vanilla's wall zoom and check the extra shoulder offset for obstructions.
        double back = Math.min(2.7, camera.getPosition().distanceTo(eye));
        Vec3 offset = forward.scale(-back).add(right.scale(.78)).add(0, .18, 0);
        var wall = world.clip(new ClipContext(eye, eye.add(offset), ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, viewer));
        if (wall.getType() != HitResult.Type.MISS) {
            offset = offset.normalize().scale(Math.max(0, eye.distanceTo(wall.getLocation()) - .18));
        }
        Vec3 origin = eye.add(offset);
        // Converge on the player's unobstructed shooting ray without snapping to entities.
        Vec3 end = world.clip(new ClipContext(eye, eye.add(forward.scale(32)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, viewer)).getLocation();
        Vec3 aim = end.subtract(origin);
        setPosition(origin);
        setRotation((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)),
                (float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())), 0);
    }
}
