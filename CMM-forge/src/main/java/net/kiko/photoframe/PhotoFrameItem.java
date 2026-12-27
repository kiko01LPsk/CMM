package net.kiko.photoframe;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The one photo frame item: right-click in the air to switch between portrait, landscape and square. */
public class PhotoFrameItem extends BlockItem {

    public PhotoFrameItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Photo frame (" + PhotoFrameBlock.SHAPE_NAMES[PhotoFrameBlock.shapeOf(stack)] + ")");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            int next = (PhotoFrameBlock.shapeOf(stack) + 1) % PhotoFrameBlock.SHAPE_NAMES.length;
            CompoundTag tag = stack.getOrCreateTag();
            tag.putInt("Shape", next);
            player.displayClientMessage(Component.literal("Photo frame shape: " + PhotoFrameBlock.SHAPE_NAMES[next]), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-click in the air: change the shape"));
        tooltip.add(Component.literal("Click the top of a block: table. Click a side: wall."));
        tooltip.add(Component.literal("Right-click the placed frame to add a picture."));
    }
}
