package net.kinggregv.mossfarmfix;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.kinggregv.mossfarmfix.mixin.FlowingFluidAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Decides when lava has to wait for water.
 *
 * <p>A stone generator is lava above water: the lava flows down into the water and makes stone. When the
 * stone is moved away the water needs 5 ticks to flow back and the lava 30, so the water normally wins. But
 * a block that already has a fluid tick waiting doesn't get a new one, so if anything updated the lava up to
 * 30 ticks before the stone moved, the lava's old tick comes first: it flows into the empty gap and turns
 * into cobblestone next to the water, which moss can't grow on. The same happens when the water is in a
 * chunk that isn't ticking (yet) and the lava is in one that is.
 *
 * <p>So before lava flows down, this looks for water that can reach the gap and still has its own tick to do.
 */
public final class WaterFirst {
	private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
	/** How far water flows from its source. */
	private static final int REACH = 7;
	/** Water next to a clock always has a tick waiting: lava gives up on water that hasn't come by then. */
	private static final int MAX_WAIT = 100;
	private static final int FORGET_AFTER = 1200;

	private enum Water { NONE, COMING, PAUSED }

	private static final Map<ServerLevel, Long2LongOpenHashMap> WAITING_SINCE = new WeakHashMap<>();

	private WaterFirst() {
	}

	/** Whether the lava at pos has to hold still because water should get to the block below it first. */
	public static boolean shouldWait(ServerLevel level, BlockPos pos, BlockState lava) {
		BlockPos gap = pos.below();
		BlockState below = level.getBlockState(gap);
		FluidState fluid = below.getFluidState();
		if (fluid.is(FluidTags.LAVA) || !canFlow(level, Direction.DOWN, pos, lava, gap, below)) {
			return false;
		}
		Water water = fluid.is(FluidTags.WATER) ? onward(level, gap) : incoming(level, gap, below);

		Long2LongOpenHashMap waiting = WAITING_SINCE.computeIfAbsent(level, l -> new Long2LongOpenHashMap());
		long now = level.getGameTime();
		if (water == Water.COMING) {
			if (waiting.size() > 4096) {
				waiting.values().removeIf(since -> now - since > FORGET_AFTER);
			}
			long since = waiting.getOrDefault(pos.asLong(), now);
			if (now - since > FORGET_AFTER) {
				since = now; // left over from an earlier wait
			}
			waiting.put(pos.asLong(), since);
			return now - since < MAX_WAIT;
		}
		waiting.remove(pos.asLong());
		return water == Water.PAUSED;
	}

	/** Water that is about to flow into the empty gap, through other empty blocks if need be. */
	private static Water incoming(ServerLevel level, BlockPos gap, BlockState gapState) {
		record Step(BlockPos pos, BlockState state, int distance) {
		}
		Water found = Water.NONE;
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<Step> queue = new ArrayDeque<>();
		seen.add(gap);
		queue.add(new Step(gap, gapState, 1));
		while (!queue.isEmpty()) {
			Step step = queue.poll();
			for (Direction side : SIDES) {
				BlockPos next = step.pos.relative(side);
				if (!level.isLoaded(next) || !seen.add(next)) {
					continue;
				}
				BlockState state = level.getBlockState(next);
				FluidState fluid = state.getFluidState();
				if (fluid.is(FluidTags.WATER)) {
					if (fluid.getAmount() > step.distance && canFlow(level, side.getOpposite(), next, state, step.pos, step.state)) {
						Water water = pending(level, next, fluid.getType());
						if (water == Water.PAUSED) {
							return water;
						} else if (water == Water.COMING) {
							found = water;
						}
					}
				} else if (fluid.isEmpty() && step.distance < REACH && canFlow(level, side.getOpposite(), next, state, step.pos, step.state)
						&& FlowingFluidAccessor.mossfarmfix$canHoldAnyFluid(state)) {
					queue.add(new Step(next, state, step.distance + 1));
				}
			}
		}
		return found;
	}

	/**
	 * The gap has its water already, but that water still has to flow on, maybe through more gaps, to an empty
	 * block under more lava: turning it to stone now would cut that block off.
	 */
	private static Water onward(ServerLevel level, BlockPos gap) {
		Water found = Water.NONE;
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		seen.add(gap);
		queue.add(gap);
		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			BlockState state = level.getBlockState(pos);
			FluidState water = state.getFluidState();
			for (Direction side : SIDES) {
				BlockPos next = pos.relative(side);
				if (next.distManhattan(gap) > REACH || !level.isLoaded(next) || seen.contains(next)
						|| !level.getFluidState(next.above()).is(FluidTags.LAVA)) {
					continue;
				}
				BlockState nextState = level.getBlockState(next);
				FluidState nextFluid = nextState.getFluidState();
				if (!canFlow(level, side, pos, state, next, nextState)) {
					continue;
				}
				if (nextFluid.is(FluidTags.WATER)) {
					// downstream only: water that is higher than this doesn't need it
					if (nextFluid.getAmount() < water.getAmount()) {
						seen.add(next);
						queue.add(next);
					}
				} else if (nextFluid.isEmpty() && water.getAmount() > 1) {
					Water pending = pending(level, pos, water.getType());
					if (pending == Water.PAUSED) {
						return pending;
					} else if (pending == Water.COMING) {
						found = pending;
					}
				}
			}
		}
		return found;
	}

	private static Water pending(ServerLevel level, BlockPos pos, Fluid type) {
		if (!level.getFluidTicks().hasScheduledTick(pos, type) && !level.getFluidTicks().willTickThisTick(pos, type)) {
			return Water.NONE;
		}
		return level.shouldTickBlocksAt(chunkKey(pos)) ? Water.COMING : Water.PAUSED;
	}

	private static long chunkKey(BlockPos pos) {
		//? if >=26.1 {
		return ChunkPos.pack(pos);
		//?} else {
		/*return ChunkPos.asLong(pos);
		*///?}
	}

	private static boolean canFlow(ServerLevel level, Direction direction, BlockPos fromPos, BlockState from, BlockPos toPos, BlockState to) {
		return FlowingFluidAccessor.mossfarmfix$canHoldAnyFluid(to)
				&& FlowingFluidAccessor.mossfarmfix$canPassThroughWall(direction, level, fromPos, from, toPos, to);
	}
}
