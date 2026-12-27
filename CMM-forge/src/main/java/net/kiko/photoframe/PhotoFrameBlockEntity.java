package net.kiko.photoframe;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Remembers which picture a frame shows: the SHA-256 of the picture file, which the server keeps in its world folder. */
public class PhotoFrameBlockEntity extends BlockEntity {

    private String photo = "";

    public PhotoFrameBlockEntity(BlockPos pos, BlockState state) {
        super(PhotoFrame.entityType(), pos, state);
    }

    public String getPhoto() { return photo; }

    public void setPhoto(String hash) {
        this.photo = hash == null ? "" : hash;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Photo", photo);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        photo = tag.getString("Photo");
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
