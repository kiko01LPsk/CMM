package net.kiko.photoframe;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The one photo frame item. Its shape (portrait, landscape, square) is changed in the frame's window after placing it. */
public class PhotoFrameItem extends BlockItem {

    public PhotoFrameItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Photo frame");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Click the top of a block: table. Click a side: wall."));
        tooltip.add(Component.literal("Right-click the placed frame: choose its shape and add a picture."));
    }
}
