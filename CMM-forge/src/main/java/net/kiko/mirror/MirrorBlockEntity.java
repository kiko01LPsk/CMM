package net.kiko.mirror;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** What a mirror shows: players and / or other creatures. */
public class MirrorBlockEntity extends BlockEntity {

    private boolean showPlayers = true;
    private boolean showOthers = true;
    private boolean room = true;

    /** Mirrors currently loaded on this client (used by the room reflection). */
    public static final java.util.Set<MirrorBlockEntity> CLIENT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) CLIENT.add(this);
    }

    @Override
    public void setRemoved() {
        CLIENT.remove(this);
        super.setRemoved();
    }

    public MirrorBlockEntity(BlockPos pos, BlockState state) {
        super(Mirror.entityType(), pos, state);
    }

    public boolean showPlayers() { return showPlayers; }
    public boolean showOthers() { return showOthers; }
    public boolean showRoom() { return room; }

    public void set(boolean players, boolean others, boolean room) {
        this.showPlayers = players;
        this.showOthers = others;
        this.room = room;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("Players", showPlayers);
        tag.putBoolean("Others", showOthers);
        tag.putBoolean("Room", room);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        showPlayers = !tag.contains("Players") || tag.getBoolean("Players");
        showOthers = !tag.contains("Others") || tag.getBoolean("Others");
        room = !tag.contains("Room") || tag.getBoolean("Room");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) load(tag);
    }
}
