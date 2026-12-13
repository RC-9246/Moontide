package dev.moontide;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.Fluids;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import java.util.HashMap;

public final class CoastTest implements FabricGameTest {
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void coastCycle(TestContext t) {
        var w = t.getWorld();
        var base = t.getAbsolutePos(new BlockPos(1, 1, 1));
        // Straddle both a chunk boundary and a biome boundary.
        var seed = new BlockPos((base.getX() & ~15) + 15, w.getSeaLevel(), base.getZ());
        biome(w, seed.down(), "ocean"); biome(w, seed.east().down(), "plains");
        int full = TideWater.STEPS;
        for (int i = 0; i <= TideWater.REACH + 2; i++) {
            // Regression: three exposed sandstone cells between water and sand used to stay dry.
            Block floor = i < 2 ? Blocks.WATER : (i <= 4 ? Blocks.SANDSTONE : Blocks.SAND);
            put(w, seed.east(i).down(), floor); put(w, seed.east(i), Blocks.AIR);
        }
        put(w, seed.north().down(), Blocks.SAND); put(w, seed.north(), Blocks.GLASS);
        put(w, seed.north(2).down(), Blocks.SAND); put(w, seed.north(2), Blocks.AIR);
        var masks = new HashMap<ChunkPos,CoastMask>();
        float previous = 0;
        for (int i = 1; i <= full; i++) {
            t.assertTrue(update(w, seed, full, masks), "Visible water should advance by one step");
            var fluid = w.getFluidState(seed);
            t.assertTrue(fluid.isIn(FluidTags.WATER) && !Fluids.WATER.matchesType(fluid.getFluid()), "Not a vanilla source");
            t.assertEquals(i, fluid.get(TideWater.DEPTH), "Physical depth");
            float height = fluid.getHeight(w, seed);
            t.assertTrue(height > previous && height - previous < 0.06f, "No full-block pop"); previous = height;
        }
        for (int pass = 0; pass < full; pass++) for (int i = 1; i <= TideWater.REACH + 1; i++) update(w, seed.east(i), full, masks);
        t.assertEquals(full, w.getFluidState(seed.east()).get(TideWater.DEPTH), "Mask must cross chunk and biome seams");
        for (int i = 2; i <= 4; i++) {
            var p = seed.east(i);
            t.assertTrue(w.getBlockState(p).isOf(TideWater.BLOCK) && w.getFluidState(p).get(TideWater.DEPTH) == full-i+1,
                    "No dry slit over connected sandstone at " + p);
            t.assertTrue(w.getBlockState(p.down()).isOf(Blocks.SANDSTONE), "Never replace the floor");
        }
        t.assertEquals(full - TideWater.REACH, w.getFluidState(seed.east(TideWater.REACH+1)).get(TideWater.DEPTH), "Sloping shore edge");
        t.assertFalse(update(w, seed.east(TideWater.REACH + 2), full,masks), "Bounded shore reach");
        t.assertFalse(update(w, seed.north(), full,masks), "Glass is not a flood path");
        t.assertFalse(update(w, seed.north(2), full,masks), "Isolated ground stays dry");
        put(w, seed.east(), Blocks.STONE); put(w, seed.east(2), Blocks.WATER);
        for (int n = full - 1; n >= 0; n--) {
            for (int i = TideWater.REACH + 1; i >= 0; i--) update(w, seed.east(i), 0,masks);
            if (n > 0) t.assertEquals(n, w.getFluidState(seed).get(TideWater.DEPTH), "Gradual ebb");
        }
        t.assertTrue(w.getBlockState(seed).isAir() && w.getBlockState(seed.east(3)).isAir(), "Complete retreat");
        t.assertTrue(w.getBlockState(seed.down()).isOf(Blocks.WATER), "Original sea must remain");
        t.assertTrue(w.getBlockState(seed.east()).isOf(Blocks.STONE), "Player block must remain");
        t.assertTrue(w.getBlockState(seed.east(2)).isOf(Blocks.WATER), "Unowned water must remain");
        t.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void riverContinuityAndCoastalFarm(TestContext t) {
        var w = t.getWorld();
        var base = t.getAbsolutePos(new BlockPos(1,1,1)).north(32);
        // Ocean seed at the end of a biome cell; the former 8 -> 0 discontinuity crosses a chunk seam.
        var seed = new BlockPos((base.getX() & ~15) + 7, w.getSeaLevel(), base.getZ());
        biome(w, seed.down(), "ocean");
        int full = TideWater.STEPS;
        for (int i = 0; i <= full + 1; i++) {
            var p = seed.east(i);
            if (i % 4 == 1) biome(w,p.down(),"river");
            put(w,p.down(),Blocks.WATER); put(w,p,Blocks.AIR);
        }
        var cropPos = seed.south(); put(w,cropPos.down(),Blocks.SAND); put(w,cropPos,Blocks.AIR);
        // A planted shoreline must be eligible for washout; a dry cell must not drop loot.
        var masks = new HashMap<ChunkPos,CoastMask>();
        var farmChunk = w.getWorldChunk(cropPos);
        var oldMask = CoastMask.build(w,farmChunk,null); masks.put(farmChunk.getPos(),oldMask);
        t.assertTrue(oldMask.distance[index(cropPos)] == 1,"Farm fixture connected to sea");
        put(w,cropPos.down(),Blocks.FARMLAND);
        var wheat = Blocks.WHEAT.getDefaultState().with(net.minecraft.state.property.Properties.AGE_7, 5);
        w.setBlockState(cropPos,wheat,Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        var planted = CoastMask.build(w,farmChunk,null);
        t.assertEquals(1,(int)planted.distance[index(cropPos)],"Farmland and wheat are a flood path");
        TideColumns.apply(w,farmChunk,cropPos,1,1,true,false);
        t.assertTrue(w.getBlockState(cropPos) == wheat, "No washout before tide reaches this cell");
        for (int target : new int[]{2, 8, full, 12, 0}) {
            for (int i = 0; i <= full + 1; i++) {
                var p = seed.east(i); var c = w.getWorldChunk(p);
                var m = masks.computeIfAbsent(c.getPos(), ignored -> CoastMask.build(w,c,null));
                TideColumns.apply(w,c,p,m.distance[index(p)],target,true,false);
                int want = target;
                boolean ok = want == 0 ? w.getBlockState(p).isAir() : w.getBlockState(p).isOf(TideWater.BLOCK)
                        && w.getFluidState(p).get(TideWater.DEPTH) == want;
                t.assertTrue(ok, "River target="+target+" at distance="+i+" must stay level at "+want);
                t.assertTrue(w.getBlockState(p.down()).isOf(Blocks.WATER), "Low tide must not drain river");
            }
            TideColumns.apply(w,farmChunk,cropPos,oldMask.distance[index(cropPos)],target,true,false);
            t.assertTrue((target == 0 ? w.getBlockState(cropPos).isAir() : w.getBlockState(cropPos).isOf(TideWater.BLOCK))
                    && w.getBlockState(cropPos.down()).isOf(Blocks.FARMLAND), "Wash crop only, never restore it on ebb");
        }
        t.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void sugarCaneAtWaterline(TestContext t) {
        var world = t.getWorld();
        var water = t.getAbsolutePos(new BlockPos(1,1,1)).withY(world.getSeaLevel());
        // Put the fixture in the test-ticking area, separate from adjacent test fixtures.
        var root = water.east();
        var sheltered = water.west();
        biome(world,water.down(),"plains");
        // The game-test terrain is far below sea level. Support both sand columns and contain the water.
        for (int x=-2; x<=2; x++) for (int z=-1; z<=1; z++) {
            var p = water.add(x,0,z);
            put(world,p.down(2),Blocks.STONE); put(world,p.down(),Blocks.STONE);
        }
        put(world,water.down(),Blocks.WATER); put(world,water,Blocks.AIR);
        for (var p : java.util.List.of(root,sheltered)) {
            put(world,p.down(),Blocks.SAND);
            for (int h=0;h<3;h++) put(world,p.up(h),Blocks.SUGAR_CANE);
        }
        put(world,sheltered.up(4),Blocks.GLASS);
        var masks = new HashMap<ChunkPos,CoastMask>();
        t.assertTrue(update(world,water,1,masks),"Plains water must rise independently of biome");
        t.assertFalse(update(world,root,1,masks),"Dry cane must remain");
        t.assertTrue(world.getBlockState(root).isOf(Blocks.SUGAR_CANE),"Cane survives until water reaches it");
        t.assertFalse(update(world,sheltered,16,masks),"A real roof still blocks the flood");
        t.assertTrue(update(world,root,2,masks),"Cane base must wash away at first wet step");
        t.assertTrue(world.getBlockState(root).isOf(TideWater.BLOCK),"Tide replaces only the exposed base");
        t.waitAndRun(6, () -> {
            t.assertTrue(world.getBlockState(root.up()).isAir() && world.getBlockState(root.up(2)).isAir(),"Upper segments must fall");
            t.assertTrue(world.getBlockState(sheltered).isOf(Blocks.SUGAR_CANE),"Sheltered cane survives");
            t.assertTrue(world.getBlockState(root.down()).isOf(Blocks.SAND),"Sand stays intact");
            t.complete();
        });
    }

    private static int eligibleArea(java.util.Map<ChunkPos,java.util.BitSet> surface) {
        var components = new SurfaceSurvey.Components();
        surface.forEach((pos,bits) -> components.add(pos,(java.util.BitSet)bits.clone()));
        while (!components.advance(8192)) { /* simulate incremental survey */ }
        return components.qualified().values().stream().mapToInt(java.util.BitSet::cardinality).sum();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void areaThreshold(TestContext t) {
        var surface = new HashMap<ChunkPos,java.util.BitSet>();
        for (int x=-200;x<200;x++) for (int z=-125;z<125;z++) {
            surface.computeIfAbsent(new ChunkPos(x >> 4,z >> 4), ignored -> new java.util.BitSet(256)).set((z & 15)*16 + (x & 15));
        }
        var island = new java.util.BitSet(256); island.set(0,256);
        surface.put(new ChunkPos(40,40),island);
        t.assertEquals(0,eligibleArea(surface),"Exactly 100000 plus isolated pond must not qualify");
        surface.get(new ChunkPos(12,0)).set(8);
        t.assertEquals(100001,eligibleArea(surface),"100001 connected cells qualify, disconnected pond does not");
        t.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void fourWayWashAndBoat(TestContext t) {
        var w = t.getWorld(); var seed = t.getAbsolutePos(new BlockPos(1,1,1)).west(32).withY(w.getSeaLevel());
        biome(w,seed.down(),"ocean"); put(w,seed.down(),Blocks.WATER); put(w,seed,Blocks.AIR);
        var masks = new HashMap<ChunkPos,CoastMask>();
        for (var dir : net.minecraft.util.math.Direction.Type.HORIZONTAL) {
            var p = seed.offset(dir); put(w,p.down(),Blocks.STONE); put(w,p,Blocks.TORCH);
        }
        update(w,seed,3,masks);
        t.assertTrue(w.getFluidState(seed.down()).getHeight(w,seed.down()) == 1f,"No vertical gap below the tide");
        for (var dir : net.minecraft.util.math.Direction.Type.HORIZONTAL) {
            var p = seed.offset(dir); update(w,p,3,masks); update(w,p,3,masks);
            t.assertTrue(w.getBlockState(p).isOf(TideWater.BLOCK) && w.getFluidState(p).get(TideWater.DEPTH)==2,"All directions wash and fill: "+dir);
            put(w,p,Blocks.STONE); update(w,p,3,masks);
            t.assertTrue(w.getBlockState(p).isOf(Blocks.STONE),"No erosion of stone");
            put(w,p,Blocks.AIR); update(w,p,3,masks); update(w,p,3,masks);
            t.assertEquals(2, w.getFluidState(p).get(TideWater.DEPTH),"Refill capped at local height");
        }
        // Move an actual vanilla hull from normal water over a 0..16 ramp and back.
        for (int x=-4;x<23;x++) for (int z=-2;z<=2;z++) {
            BlockPos p=seed.add(x,0,z); put(w,p.down(),Blocks.WATER); put(w,p.down(2),Blocks.WATER);
            int h=Math.clamp(x,0,16);
            w.setBlockState(p,h==0?Blocks.AIR.getDefaultState():TideWater.BLOCK.getDefaultState().with(TideWater.DEPTH,h),Block.FORCE_STATE | Block.NOTIFY_LISTENERS);
        }
        var boat = new net.minecraft.entity.vehicle.BoatEntity(w,seed.getX()-2,seed.getY()-0.2,seed.getZ()+0.5);
        for (int tick=0;tick<168;tick++) {
            double offset = -2.0 + Math.min(tick,167-tick)*0.25;
            boat.setPosition(seed.getX()+offset,boat.getY(),seed.getZ()+0.5); boat.tick();
            t.assertFalse(boat.isSubmergedInWater(),"Vanilla boat submerged at ramp offset "+offset);
            if (offset>=17) t.assertTrue(boat.getY() > seed.getY()+0.3,"Hull should ride the top layer: "+boat.getY());
        }
        boat.discard(); t.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void fixedTideWhileTravelling(TestContext t) {
        var w = t.getWorld(); var seed = t.getAbsolutePos(new BlockPos(1,1,1)).south(32).withY(w.getSeaLevel());
        biome(w, seed.down(), "ocean"); put(w,seed.down(),Blocks.WATER); put(w,seed,Blocks.AIR);
        var c = w.getWorldChunk(seed); var scheduler = TideScheduler.INSTANCE;
        boolean previousScope = TideMode.of(w).largeOnly();
        TideMode.of(w).setLargeOnly(false);
        TideMode.of(w).setDepth(12);
        var a = t.createMockCreativeServerPlayerInWorld();
        a.setPosition(seed.getX(),seed.getY()+1,seed.getZ());
        scheduler.beforeSend(w,c,a);
        t.assertEquals(12, w.getFluidState(seed).get(TideWater.DEPTH), "First snapshot is already at high tide");
        scheduler.tick(w);
        a.setPosition(seed.getX()+96,seed.getY()+40,seed.getZ()); scheduler.tick(w);
        t.assertEquals(12, w.getFluidState(seed).get(TideWater.DEPTH), "Leaving must not drain loaded coast");
        a.setPosition(seed.getX(),seed.getY()+1,seed.getZ()); scheduler.tick(w);
        t.assertEquals(12, w.getFluidState(seed).get(TideWater.DEPTH), "Return trip must not replay flood");
        var b = t.createMockCreativeServerPlayerInWorld();
        TideMode.of(w).setDepth(2); scheduler.beforeSend(w,c,b);
        t.assertEquals(12, w.getFluidState(seed).get(TideWater.DEPTH), "A second recipient must not snap a previously sent chunk");
        scheduler.tick(w);
        t.assertEquals(11, w.getFluidState(seed).get(TideWater.DEPTH), "Existing viewers get one gradual step");
        w.getServer().getPlayerManager().remove(b);
        // Keep the requested level fixed. A roof must drain the cell all the way (not merely to 2),
        // then removing it must restore depth 2. Let the real per-tick budgets/cooldowns advance.
        put(w, seed.up(), Blocks.GLASS);
        t.waitAndRun(40, () -> {
            t.assertTrue(w.getBlockState(seed).isAir(), "Roof must dry the cell despite fixed positive tide: " + scheduler.stats());
            put(w, seed.up(), Blocks.AIR);
            t.waitAndRun(20, () -> {
                t.assertTrue(w.getBlockState(seed).isOf(TideWater.BLOCK) && w.getFluidState(seed).get(TideWater.DEPTH) == 2,
                        "Removing roof must invalidate settled dry mask and restore depth 2: " + scheduler.stats());
                w.getServer().getPlayerManager().remove(a);
                TideMode.of(w).setLargeOnly(previousScope);
                TideMode.of(w).set(TideMode.Mode.AUTO); t.complete();
            });
        });
    }
    private static int index(BlockPos p) { return (p.getZ() & 15)*16 + (p.getX() & 15); }
    private static void biome(ServerWorld w, BlockPos p, String name) {
        String coords = p.getX()+" "+p.getY()+" "+p.getZ();
        w.getServer().getCommandManager().executeWithPrefix(w.getServer().getCommandSource().withWorld(w), "fillbiome "+coords+" "+coords+" minecraft:"+name);
    }
    private static void put(ServerWorld w, BlockPos p, Block b) { w.setBlockState(p,b.getDefaultState(),Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }
    private static boolean update(ServerWorld w, BlockPos p, int target, HashMap<ChunkPos,CoastMask> masks) {
        var c=w.getWorldChunk(p); var m=masks.computeIfAbsent(c.getPos(), ignored -> CoastMask.build(w,c,null));
        return (TideColumns.apply(w,c,p,m.distance[index(p)],target,false,false) & TideColumns.CHANGED) != 0;
    }
}
