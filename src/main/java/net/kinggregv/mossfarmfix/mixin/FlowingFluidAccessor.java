package net.kinggregv.mossfarmfix.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FlowingFluid.class)
public interface FlowingFluidAccessor {
	@Invoker("canPassThroughWall")
	static boolean mossfarmfix$canPassThroughWall(Direction direction, BlockGetter level, BlockPos fromPos, BlockState from,
			BlockPos toPos, BlockState to) {
		throw new AssertionError();
	}

	@Invoker("canHoldAnyFluid")
	static boolean mossfarmfix$canHoldAnyFluid(BlockState state) {
		throw new AssertionError();
	}
}
