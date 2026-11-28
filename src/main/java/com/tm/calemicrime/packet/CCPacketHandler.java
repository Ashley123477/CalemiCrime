package com.tm.calemicrime.packet;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;

public final class CCPacketHandler {

    private static final Map<Class<?>, CustomPacketPayload.Type<?>> TYPES = new HashMap<>();

    public static final Channel INSTANCE = new Channel();

    private CCPacketHandler() {
    }

    public static void init() {
        // Registration is performed by registerPackets on the mod event bus.
    }

    public static void registerPackets(RegisterPayloadHandlersEvent event) {
        // v14 streams complete scenes and sanitized FramedBlocks appearances.
        var registrar = event.registrar(CCReference.MOD_ID + ":main:14");
        registerClient(registrar,"plot_preview_part",PacketPlotPreviewPart.class,codec(PacketPlotPreviewPart::new,PacketPlotPreviewPart::toBytes));
        registerClient(registrar,"plot_preview",PacketPlotPreview.class,codec(PacketPlotPreview::new,PacketPlotPreview::toBytes));
        registerServer(registrar,"plot_preview_request",PacketPlotPreviewRequest.class,codec(PacketPlotPreviewRequest::new,PacketPlotPreviewRequest::toBytes));
        registerClient(registrar,"plots_overview",PacketPlotsOverview.class,codec(PacketPlotsOverview::new,PacketPlotsOverview::toBytes));
        registerServer(registrar,"plots_request",PacketPlotsRequest.class,codec(PacketPlotsRequest::new,PacketPlotsRequest::toBytes));
        registerClient(registrar,"cannabis_knowledge",PacketCannabisKnowledge.class,codec(PacketCannabisKnowledge::new,PacketCannabisKnowledge::toBytes));
        registerClient(registrar,"cannabis_admin_guide",PacketCannabisAdminGuide.class,codec(PacketCannabisAdminGuide::new,PacketCannabisAdminGuide::toBytes));
        registerServer(registrar,"cannabis_notebook_action",PacketCannabisNotebookAction.class,codec(PacketCannabisNotebookAction::new,PacketCannabisNotebookAction::toBytes));

        registerServer(registrar, "radiation_projector", PacketRadiationProjector.class,
                codec(PacketRadiationProjector::new, PacketRadiationProjector::toBytes));
        registrar.playToClient(remember("loot_options", PacketSendClientLoot.class),
                codec(PacketSendClientLoot::new, PacketSendClientLoot::toBytes), CCPacketHandler::packetHandler);
        registerClient(registrar, "cannabis_catalog", PacketCannabisCatalogSync.class,
                codec(PacketCannabisCatalogSync::new, PacketCannabisCatalogSync::toBytes));
        registerClient(registrar, "guide_book", PacketGuideBookSync.class,
                codec(PacketGuideBookSync::new, PacketGuideBookSync::toBytes));
        registerClient(registrar, "known_players", PacketKnownPlayers.class,
                codec(PacketKnownPlayers::new, PacketKnownPlayers::toBytes));
        registerServer(registrar, "give_loot_reward", PacketGiveLootReward.class,
                codec(PacketGiveLootReward::new, PacketGiveLootReward::toBytes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static <T extends CrimePayload> void registerServer(Object registrarObject, String path,
                                                                 Class<T> typeClass,
                                                                 StreamCodec<FriendlyByteBuf, T> codec) {
        var registrar = (net.neoforged.neoforge.network.registration.PayloadRegistrar) registrarObject;
        CustomPacketPayload.Type<T> type = remember(path, typeClass);
        registrar.commonToServer(type, codec,
                (packet, context) -> packetHandler(packet, context));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static <T extends CrimePayload> void registerClient(Object registrarObject, String path,
                                                                 Class<T> typeClass,
                                                                 StreamCodec<FriendlyByteBuf, T> codec) {
        var registrar = (net.neoforged.neoforge.network.registration.PayloadRegistrar) registrarObject;
        CustomPacketPayload.Type<T> type = remember(path, typeClass);
        registrar.commonToClient(type, codec,
                (packet, context) -> packetHandler(packet, context));
    }

    private static void packetHandler(CrimePayload packet,
                                      net.neoforged.neoforge.network.handling.IPayloadContext context) {
        NetworkEvent.Context legacyContext = new NetworkEvent.Context(context);
        if (packet instanceof PacketRadiationProjector value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketSendClientLoot value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketCannabisCatalogSync value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketGuideBookSync value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketKnownPlayers value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketGiveLootReward value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketCannabisKnowledge value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketCannabisAdminGuide value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketCannabisNotebookAction value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketPlotsOverview value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketPlotsRequest value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketPlotPreview value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketPlotPreviewRequest value) value.handle(() -> legacyContext);
        else if (packet instanceof PacketPlotPreviewPart value) value.handle(() -> legacyContext);
    }

    private static <T extends CrimePayload> CustomPacketPayload.Type<T> remember(String path, Class<T> typeClass) {
        CustomPacketPayload.Type<T> type = new CustomPacketPayload.Type<>(
                ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, path));
        TYPES.put(typeClass, type);
        return type;
    }

    @SuppressWarnings("unchecked")
    static CustomPacketPayload.Type<? extends CustomPacketPayload> typeFor(Class<?> payloadClass) {
        CustomPacketPayload.Type<?> type = TYPES.get(payloadClass);
        if (type == null) {
            throw new IllegalStateException("Unregistered CalemiCrime payload: " + payloadClass.getName());
        }
        return (CustomPacketPayload.Type<? extends CustomPacketPayload>) type;
    }

    private static <T extends CrimePayload> StreamCodec<FriendlyByteBuf, T> codec(
            java.util.function.Function<FriendlyByteBuf, T> decoder,
            java.util.function.BiConsumer<T, FriendlyByteBuf> encoder) {
        return StreamCodec.of((buffer, packet) -> encoder.accept(packet, buffer), decoder::apply);
    }

    public static final class Channel {
        public void sendToServer(CrimePayload payload) {
            PacketDistributor.sendToServer(payload);
        }

        public void sendTo(CrimePayload payload, ServerPlayer player, Object ignoredDirection) {
            if (player != null) {
                if(payload instanceof PacketPlotPreview preview){PlotPreviewTransfer.send(preview,player);return;}
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }
}

