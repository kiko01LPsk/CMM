package net.kiko.wireless;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Which wireless buttons and receivers sit on which number (per dimension), so a button can find its receivers anywhere. */
public final class WirelessRegistry extends SavedData {

    private final Map<Integer, Set<Long>> receivers = new HashMap<>();
    private final Map<Integer, Set<Long>> buttons = new HashMap<>();
    /** Channels that are switched on right now (the buttons work like levers). */
    private final Set<Integer> active = new HashSet<>();

    public boolean isActive(int channel) { return active.contains(channel); }

    public void setActive(int channel, boolean on) {
        if (on ? active.add(channel) : active.remove(channel)) setDirty();
    }

    public static WirelessRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(WirelessRegistry::load, WirelessRegistry::new, "kiko_wireless");
    }

    private Map<Integer, Set<Long>> map(boolean receiver) { return receiver ? receivers : buttons; }

    public void add(boolean receiver, BlockPos pos, int channel) {
        if (channel <= 0) return;
        if (map(receiver).computeIfAbsent(channel, k -> new HashSet<>()).add(pos.asLong())) setDirty();
    }

    public void remove(boolean receiver, BlockPos pos, int channel) {
        if (channel <= 0) return;
        Set<Long> set = map(receiver).get(channel);
        if (set != null && set.remove(pos.asLong())) {
            if (set.isEmpty()) map(receiver).remove(channel);
            setDirty();
        }
    }

    public void move(boolean receiver, BlockPos pos, int from, int to) {
        remove(receiver, pos, from);
        add(receiver, pos, to);
    }

    public Set<Long> receivers(int channel) {
        return new HashSet<>(receivers.getOrDefault(channel, Set.of()));
    }

    /** Buttons and receivers together that sit on this number. */
    public int count(int channel) {
        return receivers.getOrDefault(channel, Set.of()).size() + buttons.getOrDefault(channel, Set.of()).size();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        write(list, receivers, true);
        write(list, buttons, false);
        tag.put("Devices", list);
        tag.putIntArray("Active", active.stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }

    private static void write(ListTag list, Map<Integer, Set<Long>> map, boolean receiver) {
        for (var e : map.entrySet()) {
            for (long pos : e.getValue()) {
                CompoundTag c = new CompoundTag();
                c.putBoolean("R", receiver);
                c.putInt("Ch", e.getKey());
                c.putLong("Pos", pos);
                list.add(c);
            }
        }
    }

    public static WirelessRegistry load(CompoundTag tag) {
        WirelessRegistry reg = new WirelessRegistry();
        ListTag list = tag.getList("Devices", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            reg.add(c.getBoolean("R"), BlockPos.of(c.getLong("Pos")), c.getInt("Ch"));
        }
        for (int ch : tag.getIntArray("Active")) reg.active.add(ch);
        reg.setDirty(false);
        return reg;
    }
}
