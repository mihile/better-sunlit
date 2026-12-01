package dev.sunlit.fishvisuals.mixin;

import dev.sunlit.bettersunlit.husbandry.BarnWander;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WaterAvoidingRandomStrollGoal.class, remap = false)
public abstract class BarnWanderMixin extends RandomStrollGoal {
    protected BarnWanderMixin(PathfinderMob mob, double speed) {
        super(mob, speed);
    }

    @Inject(method = "m_7037_", at = @At("HEAD"), cancellable = true)
    private void sunlit$findRoomToWander(CallbackInfoReturnable<Vec3> cir) {
        Vec3 destination = BarnWander.chooseDestination(this.f_25725_);
        if (destination != null) cir.setReturnValue(destination);
    }
}
