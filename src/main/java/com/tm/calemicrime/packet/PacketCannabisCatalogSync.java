package com.tm.calemicrime.packet;

import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisMutation;
import com.tm.calemicrime.cannabis.CannabisStrain;
import com.tm.calemicrime.client.ClientCannabisCatalogHandler;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Complete, bounded server-to-client snapshot of the authoritative cannabis catalogue. */
public final class PacketCannabisCatalogSync implements CrimePayload {

    private static final int FINGERPRINT_LENGTH = 64;
    private static final int MAX_COLOR_LENGTH = 7;
    private static final Pattern FINGERPRINT_PATTERN = Pattern.compile("[0-9a-f]{64}");

    private final CannabisCatalog catalogue;

    public PacketCannabisCatalogSync(CannabisCatalog catalogue) {
        Objects.requireNonNull(catalogue, "catalogue");
        if (!catalogue.validation().valid()) {
            throw new IllegalArgumentException("Cannot synchronize an invalid cannabis catalogue");
        }
        this.catalogue = catalogue;
    }

    public PacketCannabisCatalogSync(FriendlyByteBuf buffer) {
        try {
            int schemaVersion = buffer.readVarInt();
            if (schemaVersion != CannabisCatalog.NETWORK_SCHEMA_VERSION) {
                throw new DecoderException("Unsupported cannabis catalogue schema: " + schemaVersion);
            }
            String expectedFingerprint = buffer.readUtf(FINGERPRINT_LENGTH);
            if (!FINGERPRINT_PATTERN.matcher(expectedFingerprint).matches()) {
                throw new DecoderException("Malformed cannabis catalogue fingerprint");
            }

            int strainCount = readCount(buffer, 1, CannabisCatalog.MAX_STRAINS, "strains");
            List<CannabisStrain> strains = new ArrayList<>(strainCount);
            for (int index = 0; index < strainCount; index++) {
                strains.add(readStrain(buffer));
            }

            int mutationCount = readCount(buffer, 0, CannabisCatalog.MAX_MUTATIONS, "mutations");
            List<CannabisMutation> mutations = new ArrayList<>(mutationCount);
            for (int index = 0; index < mutationCount; index++) {
                mutations.add(readMutation(buffer));
            }

            CannabisCatalog decoded = CannabisCatalog.create(strains, mutations).getOrThrow(DecoderException::new);
            if (!decoded.fingerprint().equals(expectedFingerprint)) {
                throw new DecoderException("Cannabis catalogue fingerprint does not match its decoded content");
            }
            this.catalogue = decoded;
        }
        catch (DecoderException exception) {
            throw exception;
        }
        catch (RuntimeException exception) {
            throw new DecoderException("Malformed cannabis catalogue payload: " + exception.getMessage(), exception);
        }
    }

    public void toBytes(FriendlyByteBuf buffer) {
        buffer.writeVarInt(CannabisCatalog.NETWORK_SCHEMA_VERSION);
        buffer.writeUtf(catalogue.fingerprint(), FINGERPRINT_LENGTH);
        buffer.writeVarInt(catalogue.strains().size());
        catalogue.strains().forEach(strain -> writeStrain(buffer, strain));
        buffer.writeVarInt(catalogue.mutations().size());
        catalogue.mutations().forEach(mutation -> writeMutation(buffer, mutation));
    }

    public CannabisCatalog catalogue() {
        return catalogue;
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        var context=contextSupplier.get();var connection=context.getConnection();context.enqueueWork(() -> {
            if (FMLEnvironment.dist == Dist.CLIENT && com.tm.calemicrime.client.ClientCannabisKnowledge.activeConnection(connection)) {
                ClientCannabisCatalogHandler.install(catalogue);
            }
        });
        context.setPacketHandled(true);
    }

    private static CannabisStrain readStrain(FriendlyByteBuf buffer) {
        return new CannabisStrain(
                buffer.readUtf(CannabisGenetics.MAX_STRAIN_ID_LENGTH),
                buffer.readUtf(CannabisCatalog.MAX_DISPLAY_NAME_LENGTH),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(),
                buffer.readUtf(MAX_COLOR_LENGTH), buffer.readUtf(MAX_COLOR_LENGTH),
                buffer.readVarInt(), buffer.readBoolean(),
                buffer.readUtf(CannabisCatalog.MAX_LINEAGE_NOTE_LENGTH));
    }

    private static void writeStrain(FriendlyByteBuf buffer, CannabisStrain strain) {
        buffer.writeUtf(strain.id(), CannabisGenetics.MAX_STRAIN_ID_LENGTH);
        buffer.writeUtf(strain.displayName(), CannabisCatalog.MAX_DISPLAY_NAME_LENGTH);
        buffer.writeVarInt(strain.growTime());
        buffer.writeVarInt(strain.flowerTime());
        buffer.writeVarInt(strain.minHeight());
        buffer.writeVarInt(strain.maxHeight());
        buffer.writeVarInt(strain.yield());
        buffer.writeFloat(strain.minThc());
        buffer.writeFloat(strain.maxThc());
        buffer.writeUtf(strain.foliageTint(), MAX_COLOR_LENGTH);
        buffer.writeUtf(strain.budTint(), MAX_COLOR_LENGTH);
        buffer.writeVarInt(strain.visualVariant());
        buffer.writeBoolean(strain.foundation());
        buffer.writeUtf(strain.lineageNote(), CannabisCatalog.MAX_LINEAGE_NOTE_LENGTH);
    }

    private static CannabisMutation readMutation(FriendlyByteBuf buffer) {
        return new CannabisMutation(
                buffer.readUtf(CannabisGenetics.MAX_STRAIN_ID_LENGTH),
                buffer.readUtf(CannabisGenetics.MAX_STRAIN_ID_LENGTH),
                buffer.readUtf(CannabisGenetics.MAX_STRAIN_ID_LENGTH),
                buffer.readFloat(),
                buffer.readUtf(CannabisCatalog.MAX_LINEAGE_NOTE_LENGTH));
    }

    private static void writeMutation(FriendlyByteBuf buffer, CannabisMutation mutation) {
        buffer.writeUtf(mutation.parentA(), CannabisGenetics.MAX_STRAIN_ID_LENGTH);
        buffer.writeUtf(mutation.parentB(), CannabisGenetics.MAX_STRAIN_ID_LENGTH);
        buffer.writeUtf(mutation.result(), CannabisGenetics.MAX_STRAIN_ID_LENGTH);
        buffer.writeFloat(mutation.chance());
        buffer.writeUtf(mutation.lineageNote(), CannabisCatalog.MAX_LINEAGE_NOTE_LENGTH);
    }

    private static int readCount(FriendlyByteBuf buffer, int minimum, int maximum, String name) {
        int count = buffer.readVarInt();
        if (count < minimum || count > maximum) {
            throw new DecoderException("Cannabis catalogue " + name + " count must be within "
                    + minimum + "–" + maximum);
        }
        return count;
    }
}
