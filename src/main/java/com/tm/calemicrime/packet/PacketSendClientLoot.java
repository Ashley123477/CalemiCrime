package com.tm.calemicrime.packet;

import com.tm.calemicrime.client.ClientLootRewardPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import com.tm.calemicrime.loot.LootRewardSessions;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.UUID;
import java.util.Objects;
import java.util.function.Supplier;

public final class PacketSendClientLoot implements CrimePayload {

    public static final int MAX_STACK_BYTES = 16 * 1024;
    private final ItemStack[] stacks = new ItemStack[LootRewardSessions.OPTION_COUNT];
    private final byte[][] encoded = new byte[LootRewardSessions.OPTION_COUNT][];
    private final int[] rarities;
    private final UUID sessionId;

    /** Encode before creating the pending reward, so an unencodable preview cannot consume a box. */
    public PacketSendClientLoot(UUID sessionId, ItemStack[] options, int[] rarities, RegistryAccess registries) {
        this.sessionId = Objects.requireNonNull(sessionId);
        if (options.length != stacks.length || rarities.length != stacks.length)
            throw new IllegalArgumentException("Expected 32 loot options");
        this.rarities = rarities.clone();
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = options[i].copy();
            validate(stacks[i], rarities[i]);
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_STACK_BYTES), registries);
            try {
                ItemStack.STREAM_CODEC.encode(buffer, stacks[i]);
                encoded[i] = new byte[buffer.readableBytes()];
                buffer.readBytes(encoded[i]);
            } finally { buffer.release(); }
        }
    }

    public PacketSendClientLoot(FriendlyByteBuf input) {
        if (!(input instanceof RegistryFriendlyByteBuf buffer))
            throw new IllegalArgumentException("Loot options require play-phase registries");
        sessionId = buffer.readUUID();
        rarities = new int[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            encoded[i] = buffer.readByteArray(MAX_STACK_BYTES);
            var stackBuffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(encoded[i]), buffer.registryAccess());
            try {
                stacks[i] = ItemStack.STREAM_CODEC.decode(stackBuffer);
                if (stackBuffer.isReadable()) throw new IllegalArgumentException("Trailing loot stack data");
            } finally { stackBuffer.release(); }
            rarities[i] = buffer.readVarInt();
            validate(stacks[i], rarities[i]);
        }
    }

    private static void validate(ItemStack stack, int rarity) {
        if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize() || rarity < 0 || rarity > 4)
            throw new IllegalArgumentException("Invalid loot option");
    }

    public UUID sessionId() { return sessionId; }
    public ItemStack option(int index) { return stacks[index].copy(); }
    public int rarity(int index) { return rarities[index]; }

    public void toBytes (FriendlyByteBuf buf) {
        buf.writeUUID(sessionId);

        for (int i = 0; i < stacks.length; i++) {
            buf.writeByteArray(encoded[i]);
            buf.writeVarInt(rarities[i]);
        }
    }

    public void handle (Supplier<NetworkEvent.Context> ctx) {

        ctx.get().enqueueWork(() -> {

            if (FMLEnvironment.dist == Dist.CLIENT) {
                ItemStack[] previews = new ItemStack[stacks.length];
                for (int i = 0; i < previews.length; i++) previews[i] = option(i);
                ClientLootRewardPacketHandler.openLootScreen(sessionId, previews, rarities.clone());
            }
        });

        ctx.get().setPacketHandled(true);
    }
}
