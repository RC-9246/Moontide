package dev.moontide;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/** Stress two adjoining live chunks with intentionally unequal scheduling, not a fixed water ramp. */
public final class EbbTest implements FabricGameTest {
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void highToLowWhileCrossingSeam(TestContext t) {
        var world = t.getWorld();
        var origin = t.getAbsolutePos(new BlockPos(1,1,1));
        var seam = new BlockPos((origin.getX() >> 4) << 4,world.getSeaLevel(),origin.getZ()+48);
        var high = TideWater.BLOCK.getDefaultState().with(TideWater.DEPTH,TideWater.STEPS);
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        for (int x=-8; x<8; x++) for (int z=-2; z<=2; z++) {
            var pos = seam.add(x,0,z);
            world.setBlockState(pos.down(2),Blocks.WATER.getDefaultState(),flags);
            world.setBlockState(pos.down(),Blocks.WATER.getDefaultState(),flags);
            world.setBlockState(pos,high,flags);
        }
        var boat = new BoatEntity(world,seam.getX()-3,seam.getY()+0.7,seam.getZ()+0.5);
        var mode = new TideMode();
        mode.set(TideMode.Mode.LOW);
        for (int tick=0; tick<240; tick++) {
            // One side is repeatedly prioritized, the other side is queued behind distant chunks.
            if (tick%3==0) drain(world,seam,0,8,mode.target(world));
            if (tick%13==0) drain(world,seam,-8,0,mode.target(world));
            for (int x=-7; x<8; x++) {
                int delta = Math.abs(depth(world,seam.add(x,0,0))-depth(world,seam.add(x-1,0,0)));
                t.assertTrue(delta<=1,"Ebb cliff at x="+x+", tick="+tick+", delta="+delta);
            }
            double offset = Math.abs(tick%48 - 24)*0.25 - 3;
            boat.setPosition(seam.getX()+offset,boat.getY(),seam.getZ()+0.5);
            boat.tick();
            t.assertFalse(boat.isSubmergedInWater(),"Hull submerged during ebb at tick "+tick);
        }
        for (int x=-8;x<8;x++) for (int z=-2;z<=2;z++) {
            var p = seam.add(x,0,z);
            t.assertTrue(world.getBlockState(p).isAir() && world.getBlockState(p.down()).isOf(Blocks.WATER),"Must finish ebb without changing vanilla water");
        }
        boat.discard();
        // Original deep-water sinking must still work in the absence of a tidal layer.
        var submerged = new BoatEntity(world,seam.getX(),seam.getY()-1.7,seam.getZ()+0.5);
        submerged.tick();
        t.assertTrue(submerged.isSubmergedInWater(),"Vanilla submerged boat detection must remain intact");
        submerged.discard();
        t.complete();
    }
    private static int depth(ServerWorld w, BlockPos pos) {
        var state = w.getBlockState(pos);
        return state.isOf(TideWater.BLOCK) ? state.get(TideWater.DEPTH) : 0;
    }
    private static void drain(ServerWorld w, BlockPos seam, int from, int to, int target) {
        for (int x=from;x<to;x++) for (int z=-2;z<=2;z++) {
            var p = seam.add(x,0,z);
            TideColumns.apply(w,w.getWorldChunk(p),p,0,target,false,false);
        }
    }
}
