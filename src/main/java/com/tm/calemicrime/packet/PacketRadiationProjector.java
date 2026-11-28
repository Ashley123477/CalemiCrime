package com.tm.calemicrime.packet;

import com.tm.calemicrime.blockentity.RadiationProjectorAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Supplier;

public class PacketRadiationProjector implements CrimePayload {

    private String command;
    private BlockPos pos;
    private BlockPos regionOffset;
    private BlockPos regionEdge;
    private float radiationStrength;

    public PacketRadiationProjector() {}

    public PacketRadiationProjector(String command, BlockPos pos, BlockPos regionOffset, BlockPos regionEdge, float radiationStrength) {
        this.command = command;
        this.pos = pos;
        this.regionOffset = regionOffset;
        this.regionEdge = regionEdge;
        this.radiationStrength = radiationStrength;
    }

    public PacketRadiationProjector(FriendlyByteBuf buf) {
        command = buf.readUtf(13).trim();
        pos = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
        regionOffset = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
        regionEdge = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
        radiationStrength = buf.readFloat();
    }

    public void toBytes (FriendlyByteBuf buf) {
        buf.writeUtf(command, 13);
        buf.writeInt(pos.getX());
        buf.writeInt(pos.getY());
        buf.writeInt(pos.getZ());
        buf.writeInt(regionOffset.getX());
        buf.writeInt(regionOffset.getY());
        buf.writeInt(regionOffset.getZ());
        buf.writeInt(regionEdge.getX());
        buf.writeInt(regionEdge.getY());
        buf.writeInt(regionEdge.getZ());
        buf.writeFloat(radiationStrength);
    }

    public void handle (Supplier<NetworkEvent.Context> ctx) {

        ctx.get().enqueueWork(() -> {

            ServerPlayer player = ctx.get().getSender();

            RadiationProjectorAccess.applyPacket(player, command, pos, regionOffset, regionEdge, radiationStrength);
        });

        ctx.get().setPacketHandled(true);
    }
}
