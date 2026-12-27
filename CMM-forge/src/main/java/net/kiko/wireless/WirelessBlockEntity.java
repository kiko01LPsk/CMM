package net.kiko.wireless;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The number (0 = not paired) of a wireless button or receiver. */
public class WirelessBlockEntity extends BlockEntity {

    public static final int MAX_CHANNEL = 9999;

    private int channel;

    public WirelessBlockEntity(BlockPos pos, BlockState state) {
        super(WirelessRedstone.entityType(), pos, state);
    }

    public int getChannel() { return channel; }

    public boolean isReceiver() { return getBlockState().getBlock() instanceof WirelessReceiverBlock; }

    public void setChannel(int value) {
        int next = Math.max(0, Math.min(MAX_CHANNEL, value));
        if (level instanceof ServerLevel sl) WirelessRegistry.get(sl).move(isReceiver(), worldPosition, channel, next);
        channel = next;
        syncReceiver();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) WirelessRegistry.get(sl).add(isReceiver(), worldPosition, channel);
        syncReceiver();
    }

    /** A receiver takes over the on / off state of its channel a moment later (on load, on placing, when re-paired). */
    private void syncReceiver() {
        if (level instanceof ServerLevel sl && isReceiver()) sl.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Channel", channel);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        channel = tag.getInt("Channel");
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
