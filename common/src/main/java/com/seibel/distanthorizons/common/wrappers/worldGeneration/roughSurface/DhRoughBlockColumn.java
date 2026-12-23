package com.seibel.distanthorizons.common.wrappers.worldGeneration.roughSurface;

#if MC_VER <= MC_1_18_2

/** this only works for MC 1.19.2 and newer */
public class DhRoughBlockColumn { }

#else

import com.seibel.distanthorizons.common.wrappers.worldGeneration.mimicObject.RoughWorldGenLevel;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** 
 * A single X/Z position's structure or tree blocks, sorted bottom to top. <br>
 * Doesn't include terrain blocks.
 */
public final class DhRoughBlockColumn
{
	/** 
	 * Blocks deeper than this aren't visible so they aren't stored. 
	 * Slightly below the surface is kept to handle small differences in LOD height.
	 */
	private static final int MAX_BLOCKS_BELOW_SURFACE = 4;
	
	
	/** 
	 * The block position directly above the surface when these blocks were placed. 
	 * Should be used instead of the LOD's height, otherwise paths may be buried or floating.
	 */
	public final int terrainHeight;
	/** in block positions, there can be gaps */
	public final int[] heights;
	public final BlockState[] blockStates;
	
	
	
	//=============//
	// constructor //
	//=============//
	//region constructor
	
	private DhRoughBlockColumn(int terrainHeight, int[] heights, BlockState[] blockStates)
	{
		this.terrainHeight = terrainHeight;
		this.heights = heights;
		this.blockStates = blockStates;
	}
	
	//endregion constructor
	
	
	
	//==========//
	// populate //
	//==========//
	//region populate
	
	/**
	 * Groups every block placed in the given level by its column. 
	 *
	 * @return keys are from {@link RoughWorldGenLevel#encodeColumnPos(int, int)} using block positions
	 */
	public static Long2ObjectOpenHashMap<DhRoughBlockColumn> createColumnByEncodedBlockPos(RoughWorldGenLevel level)
	{
		// group by column
		Long2ObjectOpenHashMap<LongArrayList> positionsByColumn = new Long2ObjectOpenHashMap<>();
		for (Long2ObjectMap.Entry<BlockState> pair : level.getBlockByEncodedBlockPos().long2ObjectEntrySet())
		{
			long encodedBlockPos = pair.getLongKey();
			BlockState block = pair.getValue();
			
			
			int blockX = BlockPos.getX(encodedBlockPos);
			int blockY = BlockPos.getY(encodedBlockPos);
			int blockZ = BlockPos.getZ(encodedBlockPos);
			
			int terrainHeight = level.getTerrainHeight(blockX, blockZ);
			if (blockY < terrainHeight - MAX_BLOCKS_BELOW_SURFACE)
			{
				// ignore blocks that are below the surface
				continue;
			}
			else if (blockY >= terrainHeight
				&& blockY >= level.getSeaLevel()
				&& block.isAir())
			{
				// ignore blocks that are already air
				continue;
			}
			
			positionsByColumn
				.computeIfAbsent(RoughWorldGenLevel.encodeColumnPos(blockX, blockZ), (key) -> new LongArrayList())
				.add(encodedBlockPos);
		}
		
		// sort and compress
		Long2ObjectOpenHashMap<DhRoughBlockColumn> columnByBlockPos = new Long2ObjectOpenHashMap<>(positionsByColumn.size());
		for (Long2ObjectMap.Entry<LongArrayList> pair : positionsByColumn.long2ObjectEntrySet())
		{
			long encodedBlockPos = pair.getLongKey();
			LongArrayList encodedBlockPosList = pair.getValue();
			
			
			// sort from bottom to top
			encodedBlockPosList.sort((a, b) -> Integer.compare(BlockPos.getY(a), BlockPos.getY(b)));
			
			int[] heights = new int[encodedBlockPosList.size()];
			BlockState[] blockStates = new BlockState[encodedBlockPosList.size()];
			for (int i = 0; i < heights.length; i++)
			{
				long blockPos = encodedBlockPosList.getLong(i);
				heights[i] = BlockPos.getY(blockPos);
				blockStates[i] = level.getBlockByEncodedBlockPos().get(blockPos);
			}
			
			int terrainHeight = level.getTerrainHeight(
				ChunkPos.getX(encodedBlockPos), // TODO why is this using ChunkPos?
				ChunkPos.getZ(encodedBlockPos)
			);
			columnByBlockPos.put(encodedBlockPos, new DhRoughBlockColumn(terrainHeight, heights, blockStates));
		}
		return columnByBlockPos;
	}
	
	//endregion populate
	
	
	
}
#endif
