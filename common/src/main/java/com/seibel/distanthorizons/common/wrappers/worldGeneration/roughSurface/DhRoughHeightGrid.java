package com.seibel.distanthorizons.common.wrappers.worldGeneration.roughSurface;

#if MC_VER <= MC_1_18_2

/** this only works for MC 1.19.2 and newer */
public class DhRoughHeightGrid { }

#else

import com.seibel.distanthorizons.common.wrappers.worldGeneration.mimicObject.RoughWorldGenLevel;
import com.seibel.distanthorizons.core.util.objects.posMap.Dh2DPosIntMap;

/** 
 * Finds the terrain height every few blocks and interpolates the rest,
 * since structures need the height for thousands of columns. <br>
 * Not thread safe.
 */
public final class DhRoughHeightGrid implements RoughWorldGenLevel.IHeightGetter
{
	/** MC's terrain noise is also interpolated every 4 blocks, so this doesn't lose much detail */
	private static final int SPACING = 4;
	private static final int HEIGHT_NOT_FOUND = Integer.MIN_VALUE;
	
	private final RoughWorldGenLevel.IHeightGetter parent;
	private final int levelMinHeight;
	/** only contains positions on the grid, IE multiples of {@link DhRoughHeightGrid#SPACING} */
	private final Dh2DPosIntMap heightByGridPos = new Dh2DPosIntMap(HEIGHT_NOT_FOUND);
	
	
	
	public DhRoughHeightGrid(RoughWorldGenLevel.IHeightGetter parent, int levelMinHeight)
	{
		this.parent = parent;
		this.levelMinHeight = levelMinHeight;
	}
	
	
	
	@Override
	public int getHeight(int blockX, int blockZ)
	{
		int gridX = Math.floorDiv(blockX, SPACING) * SPACING;
		int gridZ = Math.floorDiv(blockZ, SPACING) * SPACING;
		if (gridX == blockX && gridZ == blockZ)
		{
			return this.getGridHeight(gridX, gridZ);
		}
		
		int h00 = this.getGridHeight(gridX, gridZ);
		int h10 = this.getGridHeight(gridX + SPACING, gridZ);
		int h01 = this.getGridHeight(gridX, gridZ + SPACING);
		int h11 = this.getGridHeight(gridX + SPACING, gridZ + SPACING);
		
		double percentX = (blockX - gridX) / (double) SPACING;
		double percentZ = (blockZ - gridZ) / (double) SPACING;
		
		if (h00 <= this.levelMinHeight || h10 <= this.levelMinHeight 
			|| h01 <= this.levelMinHeight || h11 <= this.levelMinHeight)
		{
			// don't create a slope between floating islands and the void
			return (percentX < 0.5)
				? ((percentZ < 0.5) ? h00 : h01)
				: ((percentZ < 0.5) ? h10 : h11);
		}
		
		double north = h00 + (h10 - h00) * percentX;
		double south = h01 + (h11 - h01) * percentX;
		return (int) Math.round(north + (south - north) * percentZ);
	}
	private int getGridHeight(int gridX, int gridZ)
	{
		int height = this.heightByGridPos.get(gridX, gridZ);
		if (height == HEIGHT_NOT_FOUND)
		{
			height = this.parent.getHeight(gridX, gridZ);
			this.heightByGridPos.put(gridX, gridZ, height);
		}
		return height;
	}
}
#endif
