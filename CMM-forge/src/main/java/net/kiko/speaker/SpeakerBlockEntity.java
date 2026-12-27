package net.kiko.speaker;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/** What one speaker plays: the MP3 (file or link), how long it waits after Play, the volume and whether it loops. */
public class SpeakerBlockEntity extends BlockEntity {

    /** Client side: the speakers that are loaded around the player (the sound player walks through these). */
    public static final Set<SpeakerBlockEntity> CLIENT = new CopyOnWriteArraySet<>();

    private String url = "";
    /** Wait before the sound starts, in ticks (20 = 1 second), counted from the moment of Play. */
    private int delay;
    private int volume = 100;
    private boolean loop;
    private boolean playing;
    /** Game time of the last Play. */
    private long startTick;
    /** Last redstone state (a rising edge starts the sound). */
    private boolean powered;

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(SpeakerBlock.entityType(), pos, state);
    }

    public String getUrl() { return url; }
    public int getDelay() { return delay; }
    public int getVolume() { return volume; }
    public boolean isLoop() { return loop; }
    public boolean isPlaying() { return playing; }
    public long getStartTick() { return startTick; }
    public boolean wasPowered() { return powered; }

    public void set(String url, int delay, int volume, boolean loop, boolean playing, long startTick) {
        this.url = url;
        this.delay = Math.max(0, Math.min(12000, delay));
        this.volume = Math.max(0, Math.min(100, volume));
        this.loop = loop;
        this.playing = playing && !url.isEmpty();
        this.startTick = startTick;
        sync();
    }

    public void setPowered(boolean powered) {
        if (this.powered == powered) return;
        this.powered = powered;
        setChanged();
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) CLIENT.add(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        CLIENT.remove(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        CLIENT.remove(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Url", url);
        tag.putInt("Delay", delay);
        tag.putInt("Volume", volume);
        tag.putBoolean("Loop", loop);
        tag.putBoolean("Playing", playing);
        tag.putLong("Start", startTick);
        tag.putBoolean("Powered", powered);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        url = tag.getString("Url");
        delay = tag.getInt("Delay");
        volume = tag.contains("Volume") ? tag.getInt("Volume") : 100;
        loop = tag.getBoolean("Loop");
        playing = tag.getBoolean("Playing");
        startTick = tag.getLong("Start");
        powered = tag.getBoolean("Powered");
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
