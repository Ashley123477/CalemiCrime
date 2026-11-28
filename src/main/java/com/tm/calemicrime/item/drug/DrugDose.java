package com.tm.calemicrime.item.drug;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tm.calemicrime.main.CCReference;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/** A bounded, immutable snapshot of one kind of drug incorporated into a product. */
public record DrugDose(ResourceLocation drugId, int quantity, DataComponentPatch sourceComponents) {

    public static final int MAX_DRUG_ID_LENGTH = 128;
    public static final int MAX_COMPONENTS = 8;
    public static final int MAX_QUANTITY = DrugUseContext.MAX_DOSE_COUNT;

    private static final ResourceLocation CONTENTS_COMPONENT_ID =
            ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "drugged_contents");
    private static final Codec<ResourceLocation> DRUG_ID_CODEC = Codec.STRING.comapFlatMap(
            DrugDose::decodeId, ResourceLocation::toString);
    private static final Codec<RawDose> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DRUG_ID_CODEC.fieldOf("drug").forGetter(RawDose::drugId),
            Codec.intRange(1, MAX_QUANTITY).optionalFieldOf("quantity", 1).forGetter(RawDose::quantity),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                    .forGetter(RawDose::sourceComponents)
    ).apply(instance, RawDose::new));
    private static final StreamCodec<ByteBuf, ResourceLocation> DRUG_ID_STREAM_CODEC =
            ByteBufCodecs.stringUtf8(MAX_DRUG_ID_LENGTH).map(DrugDose::decodeNetworkId, ResourceLocation::toString);

    public static final Codec<DrugDose> CODEC = RAW_CODEC.comapFlatMap(
            raw -> decode(raw.drugId(), raw.quantity(), raw.sourceComponents()),
            dose -> new RawDose(dose.drugId(), dose.quantity(), dose.sourceComponents()));

    public static final StreamCodec<RegistryFriendlyByteBuf, DrugDose> STREAM_CODEC = StreamCodec.of(
            (buffer, dose) -> {
                DRUG_ID_STREAM_CODEC.encode(buffer, dose.drugId());
                ByteBufCodecs.VAR_INT.encode(buffer, dose.quantity());
                DataComponentPatch.STREAM_CODEC.encode(buffer, dose.sourceComponents());
            },
            buffer -> {
                ResourceLocation id = DRUG_ID_STREAM_CODEC.decode(buffer);
                int quantity = ByteBufCodecs.VAR_INT.decode(buffer);
                DataComponentPatch components = DataComponentPatch.STREAM_CODEC.decode(buffer);
                try {
                    return new DrugDose(id, quantity, components);
                }
                catch (IllegalArgumentException exception) {
                    throw new DecoderException("Invalid drug dose received from the network: "
                            + exception.getMessage(), exception);
                }
            });

    public DrugDose {
        Objects.requireNonNull(drugId, "drugId");
        Objects.requireNonNull(sourceComponents, "sourceComponents");
        String idError = idError(drugId.toString());
        if (idError != null) throw new IllegalArgumentException(idError);
        Item item = BuiltInRegistries.ITEM.get(drugId);
        if (!(item instanceof IItemDrug drug)) {
            throw new IllegalArgumentException("Drug dose references a missing or non-drug item: " + drugId);
        }
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("Drug dose quantity must be within 1–" + MAX_QUANTITY);
        }
        if (sourceComponents.size() > MAX_COMPONENTS) {
            throw new IllegalArgumentException("Drug source snapshot exceeds " + MAX_COMPONENTS + " components");
        }
        sourceComponents.entrySet().forEach(entry -> {
            if (entry.getValue().isEmpty()) {
                throw new IllegalArgumentException("Drug source snapshots cannot contain removed components");
            }
            if (entry.getKey().isTransient()) {
                throw new IllegalArgumentException("Drug source snapshots cannot contain transient components");
            }
            ResourceLocation componentId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(entry.getKey());
            if (componentId == null) {
                throw new IllegalArgumentException("Drug source snapshot contains an unregistered component");
            }
            if (CONTENTS_COMPONENT_ID.equals(componentId)) {
                throw new IllegalArgumentException("Drug source snapshots cannot recursively contain drugged contents");
            }
        });
        drug.validateSourceComponents(sourceComponents);
    }

    public static DrugDose capture(ItemStack sourceStack) {
        if (sourceStack.isEmpty() || !(sourceStack.getItem() instanceof IItemDrug drug)) {
            throw new IllegalArgumentException("Cannot capture a drug dose from a non-drug stack");
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(sourceStack.getItem());
        if (id == null) throw new IllegalArgumentException("Cannot capture an unregistered drug item");
        return new DrugDose(id, 1, drug.snapshotSourceComponents(sourceStack));
    }

    public ItemStack sourceStack() {
        Item item = BuiltInRegistries.ITEM.get(drugId);
        if (!(item instanceof IItemDrug)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        stack.applyComponents(sourceComponents);
        return stack;
    }

    String sourceSnapshotKey() {
        Item item = BuiltInRegistries.ITEM.get(drugId);
        return ((IItemDrug) item).sourceSnapshotKey(sourceComponents);
    }

    private static DataResult<ResourceLocation> decodeId(String value) {
        String error = idError(value);
        if (error != null) return DataResult.error(() -> error);
        return DataResult.success(ResourceLocation.parse(value));
    }

    private static ResourceLocation decodeNetworkId(String value) {
        String error = idError(value);
        if (error != null) throw new DecoderException(error);
        return ResourceLocation.parse(value);
    }

    private static String idError(String value) {
        if (value == null || value.isBlank()) return "Drug item identifier is blank";
        if (value.length() > MAX_DRUG_ID_LENGTH) {
            return "Drug item identifier exceeds " + MAX_DRUG_ID_LENGTH + " characters";
        }
        ResourceLocation parsed = ResourceLocation.tryParse(value);
        if (parsed == null || !parsed.toString().equals(value)) return "Malformed drug item identifier: " + value;
        return null;
    }

    private static DataResult<DrugDose> decode(ResourceLocation id, int quantity, DataComponentPatch components) {
        try {
            return DataResult.success(new DrugDose(id, quantity, components));
        }
        catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }

    private record RawDose(ResourceLocation drugId, int quantity, DataComponentPatch sourceComponents) {
    }
}
