package dev.moontide;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;

/** Terrain-only flood paths. Does not depend on a player, on scan order, or on where tide was last placed. */
final class CoastMask {
    static final int DRY = TideWater.REACH + 1;
    private static final int R = TideWater.REACH, W = 16 + 2 * R;
    private static final byte OPEN = 100, WALL = 101;
    final byte[] distance = new byte[256];
    final short[] order; // water first, then connected land; stale owned blocks last
    final boolean missingNeighbor;

    private CoastMask(byte[] grid, boolean[] owned, boolean missing) {
        missingNeighbor = missing;
        int[] counts = new int[DRY + 1];
        for (int i = 0; i < 256; i++) {
            int d = Math.min(DRY, grid[(R + (i >> 4)) * W + R + (i & 15)]);
            distance[i] = (byte)d;
            if (d < DRY || owned[i]) counts[d]++;
        }
        int[] offsets = new int[counts.length];
        int size = 0;
        for (int i = 0; i < counts.length; i++) { offsets[i] = size; size += counts[i]; }
        order = new short[size];
        for (short i = 0; i < 256; i++) if (distance[i] < DRY || owned[i]) order[offsets[distance[i]]++] = i;
    }

    static CoastMask build(ServerWorld world, WorldChunk center, SurfaceSurvey survey) {
        int y = world.getSeaLevel(), x0 = center.getPos().getStartX(), z0 = center.getPos().getStartZ();
        byte[] grid = new byte[W * W];
        Arrays.fill(grid, WALL);
        boolean[] owned = new boolean[256];
        boolean needHalo = false, missing = false;
        var pos = new BlockPos.Mutable();
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4;
            pos.set(x0 + x, y, z0 + z);
            var state = center.getBlockState(pos);
            owned[i] = state.isOf(TideWater.BLOCK);
            byte kind = classify(center, pos, state, survey);
            grid[(z + R) * W + x + R] = kind;
            needHalo |= kind == OPEN;
        }
        if (needHalo) {
            // Each neighbor is looked up once, never requested/generated. The bounded halo makes
            // distances across chunk seams identical to a single flood fill of the whole coast.
            for (int cz = -1; cz <= 1; cz++) for (int cx = -1; cx <= 1; cx++) {
                if (cx == 0 && cz == 0) continue;
                var c = world.getChunkManager().getWorldChunk(center.getPos().x + cx, center.getPos().z + cz);
                if (c == null) { missing = true; continue; }
                for (int z = Math.max(-R, cz * 16); z < Math.min(16 + R, cz * 16 + 16); z++) {
                    for (int x = Math.max(-R, cx * 16); x < Math.min(16 + R, cx * 16 + 16); x++) {
                        pos.set(x0 + x, y, z0 + z);
                        grid[(z + R) * W + x + R] = classify(c, pos, c.getBlockState(pos), survey);
                    }
                }
            }
            int[] queue = new int[grid.length];
            int head = 0, tail = 0;
            for (int i = 0; i < grid.length; i++) if (grid[i] == 0) queue[tail++] = i;
            while (head < tail) {
                int i = queue[head++], d = grid[i] + 1;
                if (d > R) continue;
                if (i % W != 0) tail = visit(grid, queue, tail, i - 1, d);
                if (i % W != W - 1) tail = visit(grid, queue, tail, i + 1, d);
                if (i >= W) tail = visit(grid, queue, tail, i - W, d);
                if (i < grid.length - W) tail = visit(grid, queue, tail, i + W, d);
            }
        }
        return new CoastMask(grid, owned, missing);
    }

    private static int visit(byte[] grid, int[] queue, int tail, int i, int d) {
        if (grid[i] == OPEN) { grid[i] = (byte)d; queue[tail++] = i; }
        return tail;
    }

    private static byte classify(WorldChunk c, BlockPos.Mutable pos, BlockState state, SurfaceSurvey survey) {
        boolean material = !state.isOf(Blocks.AIR) && !state.isOf(TideWater.BLOCK);
        if (material && !Washable.test(c,pos,state)) return WALL;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int top = c.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, x, z);
        if (top > y) {
            // Only a continuous stalk counts as part of this plant, never a roof or a gap.
            if (state.isOf(Blocks.SUGAR_CANE)) {
                for (int h = y + 1; h <= top; h++) {
                    if (!c.getBlockState(pos.setY(h)).isOf(Blocks.SUGAR_CANE)) return WALL;
                }
            } else if (top != y + 1 || !(state.getBlock() instanceof net.minecraft.block.TallPlantBlock)
                    || !c.getBlockState(pos.up()).isOf(state.getBlock())) return WALL;
        }
        pos.setY(y - 1);
        BlockState floor = c.getBlockState(pos);
        // Every eligible water cell is a source. Only crossing land costs a depth step.
        if (SurfaceSurvey.isSurface(floor)) {
            return survey == null || survey.allows(c.getPos(),x,z) ? 0 : WALL;
        }
        // This is an empty sea-level cell, not a block to replace. Test the shape below it:
        // sandstone (including modded terrain) supports a flood exactly as sand does.
        // No path across an unsupported gap or through a wall; roofs were rejected above.
        // Farmland is 15/16 of a block tall, so the generic full-face test would shield crops.
        return floor.isOf(Blocks.FARMLAND) || floor.isOf(Blocks.DIRT_PATH)
                || floor.isSideSolidFullSquare(c, pos, Direction.UP) ? OPEN : WALL;
    }
}
