package com.tm.calemicrime.packet;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Common marker for CalemiCrime's NeoForge custom payloads. */
public interface CrimePayload extends CustomPacketPayload {

    @Override
    default Type<? extends CustomPacketPayload> type() {
        return CCPacketHandler.typeFor(getClass());
    }
}
