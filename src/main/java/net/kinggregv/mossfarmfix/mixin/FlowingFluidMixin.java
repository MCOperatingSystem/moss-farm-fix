package net.kinggregv.mossfarmfix.mixin;

import net.kinggregv.mossfarmfix.WaterFirst;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
	@Inject(method = "spread", at = @At("HEAD"), cancellable = true)
	private void mossfarmfix$letWaterGoFirst(ServerLevel level, BlockPos pos, BlockState state, FluidState fluid, CallbackInfo ci) {
		if (fluid.is(FluidTags.LAVA) && WaterFirst.shouldWait(level, pos, state)) {
			// a full lava delay, as if the lava had only now noticed the gap
			level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
			ci.cancel();
		}
	}
}
