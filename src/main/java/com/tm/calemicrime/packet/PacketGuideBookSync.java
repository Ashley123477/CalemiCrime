package com.tm.calemicrime.packet;

import com.tm.calemicrime.guide.GuideBook;
import com.tm.calemicrime.guide.GuideBookData;
import com.tm.calemicrime.guide.GuideBookNetworkCodec;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.util.function.Supplier;

/** Immutable validated snapshot. No client-only classes are resolved by the dedicated server. */
public final class PacketGuideBookSync implements CrimePayload {
    private final GuideBook book;
    private final byte[] snapshot;

    public PacketGuideBookSync(GuideBook book) {
        this.snapshot = GuideBookNetworkCodec.snapshot(book);
        this.book = book;
    }

    public PacketGuideBookSync(FriendlyByteBuf buffer) {
        this.snapshot = buffer.readByteArray(GuideBookNetworkCodec.MAX_SNAPSHOT_BYTES);
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.wrappedBuffer(snapshot));
        try { this.book = GuideBookNetworkCodec.read(data); }
        finally { data.release(); }
    }

    public void toBytes(FriendlyByteBuf buffer) { buffer.writeByteArray(snapshot); }
    public GuideBook book() { return book; }
    public void handle(Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> GuideBookData.installClient(book));
        context.get().setPacketHandled(true);
    }
}
