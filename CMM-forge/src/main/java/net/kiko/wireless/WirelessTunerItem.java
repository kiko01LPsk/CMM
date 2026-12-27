package net.kiko.wireless;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** The tuner: use it on a wireless button or receiver to give it a number. */
public class WirelessTunerItem extends Item {

    public WirelessTunerItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Wireless tuner");
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        var level = ctx.getLevel();
        if (!(level.getBlockEntity(ctx.getClickedPos()) instanceof WirelessBlockEntity)) return InteractionResult.PASS;
        if (level.isClientSide) {
            var pos = ctx.getClickedPos();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.kiko.client.wireless.WirelessClient.open(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
