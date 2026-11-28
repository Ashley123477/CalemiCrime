package com.tm.calemicrime.packet;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Minimal adapter for the context shape used by the original packet handlers. */
public final class NetworkEvent {

    private NetworkEvent() {
    }

    public static final class Context {
        private final IPayloadContext context;

        Context(IPayloadContext context) {
            this.context = context;
        }

        public void enqueueWork(Runnable work) {
            context.enqueueWork(work);
        }

        public ServerPlayer getSender() {
            return context.player() instanceof ServerPlayer player ? player : null;
        }

        public ServerPlayer getNetworkManager() {
            return getSender();
        }
        public net.minecraft.network.Connection getConnection(){return context.connection();}

        public void setPacketHandled(boolean handled) {
            // NeoForge 1.21 payload handlers are handled when the callback returns.
        }
    }
}
