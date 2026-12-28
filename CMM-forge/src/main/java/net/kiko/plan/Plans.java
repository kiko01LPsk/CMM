package net.kiko.plan;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Wall / floor / ceiling "plans": thin pictures with no frame. One block, one item per picture.
 * To add a picture: put its PNG in textures/plan/<id>.png (+ a .mcmeta with blur), a small icon item/plan_<id>.png,
 * an item model, and add a line to DEFS below with the picture's pixel size.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Plans {

    public record Def(String id, String name, int width, int height, int size) {}

    public static final Map<String, Def> DEFS = new LinkedHashMap<>();
    static {
        add(new Def("pivnica", "Pivnica", 1427, 1102, 1));
        add(new Def("pracovna", "Pracovňa", 1426, 1103, 1));
        add(new Def("zaznam", "Záznam", 1309, 818, 2));
        add(new Def("mawhenna_symbol", "Mawhenna symbol", 512, 512, 2));
        add(new Def("mawhenna_symbol_small", "Mawhenna symbol (small)", 256, 256, 1));
        add(new Def("mawhenna_logo", "Mawhenna logo", 512, 512, 2));
        add(new Def("newspaper_1", "Newspaper 1 (house)", 1024, 1024, 1));
        add(new Def("newspaper_2", "Newspaper 2", 1024, 1024, 1));
        add(new Def("newspaper_3", "Newspaper 3", 1024, 1024, 1));
        add(new Def("newspaper_4", "Newspaper 4", 1024, 1024, 1));
        add(new Def("newspaper_5", "Newspaper 5", 1024, 1024, 1));
        add(new Def("newspaper_6", "Newspaper 6", 1024, 1024, 1));
        add(new Def("newspaper_7", "Newspaper 7", 1024, 1024, 1));
        add(new Def("newspaper_8", "Newspaper 8", 1024, 1024, 1));
        add(new Def("newspaper_9", "Newspaper 9", 1024, 1024, 1));
        add(new Def("newspaper_10", "Newspaper 10", 1024, 1024, 1));
    }

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static Block block;
    private static BlockEntityType<PlanBlockEntity> type;

    private Plans() {}

    private static void add(Def d) { DEFS.put(d.id, d); }

    public static Def def(String id) { return id == null ? null : DEFS.get(id); }

    public static BlockEntityType<PlanBlockEntity> blockEntityType() { return type; }

    public static ItemStack stack(String id) {
        Item i = ITEMS.get(id);
        return i == null ? ItemStack.EMPTY : new ItemStack(i);
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new PlanBlock(BlockBehaviour.Properties.of().strength(0.1F).sound(SoundType.WOOL).noOcclusion().noCollission());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "plan"), block);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            for (Def d : DEFS.values()) {
                Item item = new PlanItem(block, d, new Item.Properties());
                ITEMS.put(d.id, item);
                helper.register(new ResourceLocation(KikoMod.MOD_ID, "plan_" + d.id), item);
            }
        });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            type = BlockEntityType.Builder.of(PlanBlockEntity::new, block).build(null);
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "plan"), type);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey())) for (Item i : ITEMS.values()) event.accept(i);
    }

    static Component nameOf(Def d) { return Component.literal("Plan: " + d.name); }
}
