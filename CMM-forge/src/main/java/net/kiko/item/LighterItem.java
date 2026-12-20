package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * A lighter. It lights fires like flint and steel. It is a BlockItem of a hidden light-emitting block (never placed),
 * so it gives off light level 14 in the hand like a torch, which is what shader packs and dynamic-light mods look at.
 * It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class LighterItem extends BlockItem {

    private static final SoundEvent USE = SoundEvent.createVariableRangeEvent(new ResourceLocation("kikolighter", "use"));
    private static Block block;
    private static Item item;

    public LighterItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Lighter");
    }

    /** Never places its block: it lights things instead (same rules as flint and steel). */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = ctx.getItemInHand();
        if (!CampfireBlock.canLight(state) && !CandleBlock.canLight(state) && !CandleCakeBlock.canLight(state)) {
            BlockPos firePos = pos.relative(ctx.getClickedFace());
            if (!BaseFireBlock.canBePlacedAt(level, firePos, ctx.getHorizontalDirection())) return InteractionResult.FAIL;
            level.playSound(player, firePos, USE, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.4F + 0.8F);
            level.setBlock(firePos, BaseFireBlock.getState(level, firePos), 11);
            level.gameEvent(player, GameEvent.BLOCK_PLACE, pos);
            if (player instanceof ServerPlayer sp) {
                CriteriaTriggers.PLACED_BLOCK.trigger(sp, firePos, stack);
                stack.hurtAndBreak(1, sp, p -> p.broadcastBreakEvent(ctx.getHand()));
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        level.playSound(player, pos, USE, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.4F + 0.8F);
        level.setBlock(pos, state.setValue(BlockStateProperties.LIT, Boolean.TRUE), 11);
        level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
        if (player != null) stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(ctx.getHand()));
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new Block(BlockBehaviour.Properties.of().lightLevel(s -> 14).noCollission().noOcclusion().instabreak());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "lighter_light"), block);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            item = new LighterItem(block, new Item.Properties().stacksTo(1).durability(256));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "lighter"), item);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && item != null) event.accept(item);
    }
}
