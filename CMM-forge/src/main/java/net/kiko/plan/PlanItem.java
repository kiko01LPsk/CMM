package net.kiko.plan;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** One picture. Places the plan block on the clicked wall, floor or ceiling. */
public class PlanItem extends BlockItem {

    private final Plans.Def def;

    public PlanItem(Block block, Plans.Def def, Properties props) {
        super(block, props);
        this.def = def;
    }

    @Override
    public Component getName(ItemStack stack) { return Plans.nameOf(def); }

    @Override
    protected boolean placeBlock(BlockPlaceContext ctx, BlockState state) {
        boolean ok = super.placeBlock(ctx, state);
        if (ok && ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof PlanBlockEntity be) be.setPlan(def.id());
        return ok;
    }
}
