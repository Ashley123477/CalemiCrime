package com.tm.calemicrime.cannabis;

import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.item.drug.DrugDose;
import com.tm.calemicrime.main.CCReference;
import com.tm.calemicrime.packet.PacketCannabisCatalogSync;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@GameTestHolder(CCReference.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CannabisCatalogSyncGameTests {

    private static final String SERVER_ONLY_ID = "server_only_sync";

    private CannabisCatalogSyncGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void snapshotIsImmutableAndFingerprintIsDeterministic(GameTestHelper helper) {
        CannabisCatalog first = alteredCatalogue("Server Blueberry", true);
        List<CannabisStrain> reversedStrains = new ArrayList<>(first.strains());
        List<CannabisMutation> reversedMutations = new ArrayList<>(first.mutations());
        Collections.reverse(reversedStrains);
        Collections.reverse(reversedMutations);
        CannabisCatalog reconstructed = CannabisCatalog.create(reversedStrains, reversedMutations).getOrThrow();

        helper.assertValueEqual(reconstructed.fingerprint(), first.fingerprint(),
                "Catalogue hash depended on collection iteration order");
        helper.assertValueEqual(first.fingerprint().length(), 64,
                "Catalogue did not expose a SHA-256 fingerprint");
        helper.assertTrue(rejected(first.strains()::clear), "Strain collection escaped as mutable state");
        helper.assertTrue(rejected(() -> first.mutations().add(first.mutations().getFirst())),
                "Mutation collection escaped as mutable state");
        helper.assertTrue(rejected(() -> first.validation().errors().add("mutation")),
                "Validation report escaped as mutable state");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void networkRoundTripPreservesAuthoritativeDefinitionsAndRejectsBounds(GameTestHelper helper) {
        CannabisCatalog server = alteredCatalogue("Authoritative Blueberry", true);
        PacketCannabisCatalogSync decoded;
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new PacketCannabisCatalogSync(server).toBytes(buffer);
            decoded = new PacketCannabisCatalogSync(buffer);
        }
        finally {
            buffer.release();
        }

        CannabisCatalog client = decoded.catalogue();
        helper.assertValueEqual(client.fingerprint(), server.fingerprint(),
                "Network round-trip changed the catalogue hash");
        helper.assertValueEqual(client.strains().size(), server.strains().size(),
                "Network round-trip changed the strain count");
        helper.assertValueEqual(client.mutations(), server.mutations(),
                "Network round-trip changed mutation definitions");
        helper.assertValueEqual(client.find("blueberry").orElseThrow().displayName(),
                "Authoritative Blueberry", "Client did not receive the changed server definition");
        helper.assertTrue(client.resolve(CannabisGenetics.pure(SERVER_ONLY_ID)).hasStatistics(),
                "A server-only strain remained unknown after synchronization");
        helper.assertValueEqual(client.resolve(CannabisGenetics.pure("absent_after_sync")).status(),
                CannabisGeneticsResolution.Status.UNKNOWN,
                "A genuinely absent strain did not remain explicitly unknown");

        FriendlyByteBuf oversized = new FriendlyByteBuf(Unpooled.buffer());
        try {
            oversized.writeVarInt(CannabisCatalog.NETWORK_SCHEMA_VERSION);
            oversized.writeUtf("0".repeat(64), 64);
            oversized.writeVarInt(CannabisCatalog.MAX_STRAINS + 1);
            helper.assertTrue(rejected(() -> new PacketCannabisCatalogSync(oversized)),
                    "Network decoder accepted an oversized strain collection");
        }
        finally {
            oversized.release();
        }

        FriendlyByteBuf tampered = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new PacketCannabisCatalogSync(server).toBytes(tampered);
            tampered.setByte(2, tampered.getByte(2) == '0' ? '1' : '0');
            helper.assertTrue(rejected(() -> new PacketCannabisCatalogSync(tampered)),
                    "Network decoder accepted content with a mismatched fingerprint");
        }
        finally {
            tampered.release();
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void serverClientReloadFailureAndDisconnectLifecycleIsIsolated(GameTestHelper helper) {
        CannabisCatalog bundled = CannabisCatalog.bundled();
        CannabisCatalogState state = new CannabisCatalogState(bundled);
        CannabisCatalog serverA = alteredCatalogue("Server A Blueberry", true);
        CannabisCatalog serverB = alteredCatalogue("Server B Blueberry", false);

        state.installServer(serverA);
        helper.assertTrue(state.client() == bundled,
                "Installing a server snapshot silently overwrote the client before synchronization");
        state.installClient(serverA);
        helper.assertValueEqual(state.clientSource(), CannabisCatalogSource.SERVER,
                "Synchronized client state did not identify its server source");
        helper.assertValueEqual(state.client().find("blueberry").orElseThrow().displayName(),
                "Server A Blueberry", "Client did not install Server A's definition");

        helper.assertFalse(state.installServerCandidate(CannabisCatalog.create(List.of(), List.of())),
                "An invalid reload candidate was installed");
        helper.assertTrue(state.server() == serverA,
                "A failed reload destroyed the last valid server snapshot");

        state.installServer(serverB);
        helper.assertTrue(state.client() == serverA,
                "Server reload mutated the client snapshot before its sync packet arrived");
        state.installClient(serverB);
        helper.assertValueEqual(state.client().find("blueberry").orElseThrow().displayName(),
                "Server B Blueberry", "A second server snapshot did not atomically replace the first");
        helper.assertValueEqual(state.client().resolve(CannabisGenetics.pure(SERVER_ONLY_ID)).status(),
                CannabisGeneticsResolution.Status.UNKNOWN,
                "Server A's custom strain leaked into Server B's snapshot");

        state.resetClient();
        helper.assertTrue(state.client() == bundled, "Disconnect did not restore the bundled catalogue");
        helper.assertValueEqual(state.clientSource(), CannabisCatalogSource.BUNDLED,
                "Disconnect retained a server-specific client source");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void productIdentityDoesNotFollowCatalogueReplacement(GameTestHelper helper) {
        CannabisProductData identity = new CannabisProductData("blueberry", CannabisQuality.Grade.SELECTED);
        ItemStack product = CannabisStacks.product(InitItems.KUSH.get(), identity, 1);
        DrugDose snapshottedDose = DrugDose.capture(product);
        CannabisCatalogState state = new CannabisCatalogState(CannabisCatalog.bundled());

        state.installClient(alteredCatalogue("Server A Blueberry", true));
        String before = snapshottedDose.sourceStack().get(InitDataComponents.CANNABIS_PRODUCT.get()).displayName(state.client());
        state.installClient(alteredCatalogue("Server B Blueberry", false));
        String after = snapshottedDose.sourceStack().get(InitDataComponents.CANNABIS_PRODUCT.get()).displayName(state.client());

        helper.assertValueEqual(product.get(InitDataComponents.CANNABIS_PRODUCT.get()), identity,
                "Catalogue replacement rewrote the product's stored identity");
        helper.assertValueEqual(before, "Server A Blueberry",
                "Product identity display did not track the first client catalogue");
        helper.assertValueEqual(after, "Server B Blueberry",
                "Product identity display did not track the replaced client catalogue");
        helper.assertValueEqual(snapshottedDose.sourceStack().get(InitDataComponents.CANNABIS_PRODUCT.get()), identity,
                "Catalogue replacement changed the identity preserved inside a drugged-product dose");
        helper.succeed();
    }

    private static CannabisCatalog alteredCatalogue(String blueberryName, boolean includeServerOnly) {
        CannabisCatalog bundled = CannabisCatalog.bundled();
        List<CannabisStrain> strains = bundled.strains().stream()
                .map(strain -> strain.id().equals("blueberry") ? renamed(strain, blueberryName) : strain)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (includeServerOnly) {
            strains.add(new CannabisStrain(SERVER_ONLY_ID, "Server-Only Sync", 8, 7, 2, 3,
                    5, 12.0F, 18.0F, "#669955", "#AACCAA", 0, true,
                    "Definition present only in the synchronized server snapshot"));
        }
        return CannabisCatalog.create(strains, bundled.mutations()).getOrThrow();
    }

    private static CannabisStrain renamed(CannabisStrain strain, String displayName) {
        return new CannabisStrain(strain.id(), displayName, strain.growTime(), strain.flowerTime(),
                strain.minHeight(), strain.maxHeight(), strain.yield(), strain.minThc(), strain.maxThc(),
                strain.foliageTint(), strain.budTint(), strain.visualVariant(),
                strain.foundation(), strain.lineageNote());
    }

    private static boolean rejected(Runnable action) {
        try {
            action.run();
            return false;
        }
        catch (RuntimeException ignored) {
            return true;
        }
    }
}
