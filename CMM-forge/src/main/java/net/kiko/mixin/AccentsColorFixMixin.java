package net.kiko.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Fix for Accents cosmetics turning brown on Mohist servers.
 *
 * Mohist's Bukkit layer rebuilds modded items through a generic ItemMeta that only
 * understands display.Name/Lore, so the vanilla dye tag display.color is dropped and
 * the item falls back to the default leather brown. Unknown root tags survive, so the
 * colour is also kept in a root tag "kiko_color" and read from there when needed.
 *
 * The DECLARED method names are SRG names (production runtime; remap = false, so no refmap is needed):
 * m_41113_ hasCustomColor, m_41121_ getColor, m_41115_ setColor, m_41123_ clearColor, m_6883_ inventoryTick.
 * The Minecraft calls inside the bodies use the normal (official) names; the build's reobf step turns those into SRG.
 */
@Pseudo
@Mixin(targets = "dev.obscuria.accents.content.item.VanityItem", remap = false)
public abstract class AccentsColorFixMixin {

    private static final String KIKO_COLOR = "kiko_color";
    private static final int DEFAULT_LEATHER = 10511680;

    private static Integer kiko$display(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("display")) return null;
        Tag c = tag.getCompound("display").get("color");
        return c instanceof NumericTag ? ((NumericTag) c).getAsInt() : null;
    }

    private static Integer kiko$backup(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        Tag c = tag.get(KIKO_COLOR);
        return c instanceof NumericTag ? ((NumericTag) c).getAsInt() : null;
    }

    /** hasCustomColor */
    public boolean m_41113_(ItemStack stack) {
        return kiko$display(stack) != null || kiko$backup(stack) != null;
    }

    /** getColor */
    public int m_41121_(ItemStack stack) {
        Integer c = kiko$display(stack);
        if (c == null) c = kiko$backup(stack);
        return c != null ? c : DEFAULT_LEATHER;
    }

    /** setColor */
    public void m_41115_(ItemStack stack, int color) {
        stack.getOrCreateTagElement("display").putInt("color", color);
        stack.getOrCreateTag().putInt(KIKO_COLOR, color);
    }

    /** clearColor */
    public void m_41123_(ItemStack stack) {
        CompoundTag display = stack.getTagElement("display");
        if (display != null && display.contains("color")) display.remove("color");
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.contains(KIKO_COLOR)) tag.remove(KIKO_COLOR);
    }

    /** inventoryTick */
    public void m_6883_(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level == null || level.isClientSide) return;
        Integer shown = kiko$display(stack);
        Integer backup = kiko$backup(stack);
        if (shown != null) {
            if (!shown.equals(backup)) stack.getOrCreateTag().putInt(KIKO_COLOR, shown);
        } else if (backup != null) {
            stack.getOrCreateTagElement("display").putInt("color", backup);
        }
    }
}
