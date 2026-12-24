package com.example.marblefadegolem.glacier.mixin;

import com.example.marblefadegolem.skills.client.SwordCamera;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game offers no way to put the third person view anywhere but behind or before the player, so the shots Sword
 * Arts is filmed in are set here, once the view has been placed as usual.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setRotation(float yRot, float xRot, float roll);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void move(float zoom, float dy, float dx);

    @Shadow
    private float getMaxZoom(float maxZoom) {
        throw new AssertionError();
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void marblefadegolem$swordShot(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                           float partialTick, CallbackInfo ci) {
        if (!detached) {
            return;
        }
        float[] shot = SwordCamera.shot(entity, partialTick);
        if (shot == null) {
            return;
        }
        this.setRotation(shot[0], shot[1], shot[2]);
        this.setPosition(Mth.lerp(partialTick, entity.xo, entity.getX()) + shot[5],
                Mth.lerp(partialTick, entity.yo, entity.getY()) + shot[4],
                Mth.lerp(partialTick, entity.zo, entity.getZ()) + shot[6]);
        this.move(-this.getMaxZoom(shot[3]), 0.0F, 0.0F);
    }
}
