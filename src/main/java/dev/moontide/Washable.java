package dev.moontide;

import dev.moontide.mixin.WaterFillAccess;
import net.minecraft.block.*;
import net.minecraft.fluid.Fluids;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

final class Washable {
    private static final TagKey<Block> PROTECTED = TagKey.of(RegistryKeys.BLOCK, Identifier.of("moontide", "protected"));
    private static final TagKey<Block> ALLOW = TagKey.of(RegistryKeys.BLOCK, Identifier.of("moontide", "washable"));

    static boolean test(BlockView view, BlockPos pos, BlockState s) {
        if (s.isAir() || s.hasBlockEntity() || !s.getFluidState().isEmpty() || s.getBlock() instanceof FluidFillable
                || s.isIn(PROTECTED) || s.getHardness(view,pos) < 0) return false;
        // Vanilla flowing water excludes sugar cane. Tides wash its base like other crops;
        // the normal neighbor updates detach the upper segments. Protection tags take priority.
        if (s.isOf(Blocks.SUGAR_CANE)) return true;
        // Unknown mod blocks are opt-in; registered crops/flowers follow their vanilla counterparts.
        if (!Registries.BLOCK.getId(s.getBlock()).getNamespace().equals("minecraft") && !s.isIn(BlockTags.CROPS)
                && !s.isIn(BlockTags.FLOWERS) && !s.isIn(ALLOW)) return false;
        return ((WaterFillAccess)Fluids.WATER).moontide$canFill(view,pos,s,Fluids.WATER);
    }
    private Washable() { }
}
