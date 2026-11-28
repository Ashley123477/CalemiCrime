package com.tm.calemicrime.item.drug;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.init.InitDataComponents;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.*;

/** Canonical drug-dose snapshots stored on a drugged product. */
public record DruggedContents(List<DrugDose> doses) {

    public static final int MAX_DISTINCT_DOSES = 9;
    public static final int MAX_TOTAL_DOSES = 9;
    public static final int MAX_LEGACY_STRING_LENGTH = 2048;
    public static final String LEGACY_KEY = "Drug";

    public static final Codec<DruggedContents> CODEC = DrugDose.CODEC.listOf(1, MAX_DISTINCT_DOSES).comapFlatMap(
            DruggedContents::decode, DruggedContents::doses);
    public static final StreamCodec<RegistryFriendlyByteBuf, DruggedContents> STREAM_CODEC =
            DrugDose.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_DISTINCT_DOSES)).map(
                    DruggedContents::decodeNetwork, DruggedContents::doses);

    public DruggedContents {
        Objects.requireNonNull(doses, "doses");
        if (doses.isEmpty()) throw new IllegalArgumentException("Drugged contents cannot be empty");
        if (doses.size() > MAX_DISTINCT_DOSES) {
            throw new IllegalArgumentException("Drugged contents exceed " + MAX_DISTINCT_DOSES + " entries");
        }

        Map<DoseKey, Integer> quantities = new HashMap<>();
        int total = 0;
        for (DrugDose dose : doses) {
            Objects.requireNonNull(dose, "dose");
            total += dose.quantity();
            if (total > MAX_TOTAL_DOSES) {
                throw new IllegalArgumentException("Drugged contents exceed " + MAX_TOTAL_DOSES + " total doses");
            }
            DoseKey key = new DoseKey(dose.drugId(), dose.sourceComponents());
            quantities.merge(key, dose.quantity(), Integer::sum);
        }

        List<DrugDose> canonical = quantities.entrySet().stream()
                .map(entry -> new DrugDose(entry.getKey().drugId(), entry.getValue(),
                        entry.getKey().sourceComponents()))
                .sorted(Comparator.comparing((DrugDose dose) -> dose.drugId().toString())
                        .thenComparing(DrugDose::sourceSnapshotKey))
                .toList();
        if (canonical.size() > MAX_DISTINCT_DOSES) {
            throw new IllegalArgumentException("Drugged contents exceed " + MAX_DISTINCT_DOSES + " entries");
        }
        doses = canonical;
    }

    public static DruggedContents of(Collection<DrugDose> doses) {
        return new DruggedContents(List.copyOf(doses));
    }

    public static DataResult<Optional<DruggedContents>> read(ItemStack stack) {
        DruggedContents typed = stack.get(InitDataComponents.DRUGGED_CONTENTS.get());
        if (typed != null) return DataResult.success(Optional.of(typed));

        CompoundTag customData = ItemStackData.get(stack);
        if (!customData.contains(LEGACY_KEY, Tag.TAG_STRING)) return DataResult.success(Optional.empty());
        return decodeLegacy(customData.getString(LEGACY_KEY)).map(Optional::of);
    }

    public static void set(ItemStack stack, DruggedContents contents) {
        stack.set(InitDataComponents.DRUGGED_CONTENTS.get(), contents);
        clearLegacy(stack);
    }

    public static int foodAdditiveDuration(ItemStack food) {
        FoodProperties properties = food.get(DataComponents.FOOD);
        if (properties == null) return 0;
        float restored = properties.nutrition() + properties.saturation();
        if (!Float.isFinite(restored) || restored <= 0) return 0;
        return Mth.clamp((int) (restored * 40.0F), 0, DrugUseContext.MAX_ADDITIVE_DURATION);
    }

    private static DataResult<DruggedContents> decodeLegacy(String encoded) {
        if (encoded.length() > MAX_LEGACY_STRING_LENGTH) {
            return DataResult.error(() -> "Legacy drugged-food data exceeds " + MAX_LEGACY_STRING_LENGTH + " characters");
        }

        String[] values = encoded.split("%", -1);
        List<DrugDose> doses = new ArrayList<>();
        for (int index = 0; index < values.length; index++) {
            String value = values[index];
            if (value.isEmpty() && index == values.length - 1) continue;
            if (value.isEmpty()) return DataResult.error(() -> "Legacy drugged-food data contains a blank item id");
            if (doses.size() >= MAX_TOTAL_DOSES) {
                return DataResult.error(() -> "Legacy drugged-food data exceeds " + MAX_TOTAL_DOSES + " doses");
            }
            if (value.length() > DrugDose.MAX_DRUG_ID_LENGTH) {
                return DataResult.error(() -> "Legacy drug item identifier is too long");
            }
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id == null || !id.toString().equals(value)) {
                return DataResult.error(() -> "Malformed legacy drug item identifier: " + value);
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (!(item instanceof IItemDrug)) {
                return DataResult.error(() -> "Legacy drugged-food data references a missing or non-drug item: " + id);
            }
            doses.add(DrugDose.capture(new ItemStack(item)));
        }
        if (doses.isEmpty()) return DataResult.error(() -> "Legacy drugged-food data contains no drugs");
        return decode(doses);
    }

    private static void clearLegacy(ItemStack stack) {
        CompoundTag customData = ItemStackData.get(stack);
        if (!customData.contains(LEGACY_KEY)) return;
        customData.remove(LEGACY_KEY);
        if (customData.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else ItemStackData.set(stack, customData);
    }

    private static DataResult<DruggedContents> decode(List<DrugDose> doses) {
        try {
            return DataResult.success(new DruggedContents(doses));
        }
        catch (IllegalArgumentException | NullPointerException exception) {
            return DataResult.error(exception::getMessage);
        }
    }

    private static DruggedContents decodeNetwork(List<DrugDose> doses) {
        try {
            return new DruggedContents(doses);
        }
        catch (IllegalArgumentException | NullPointerException exception) {
            throw new DecoderException("Invalid drugged contents received from the network: "
                    + exception.getMessage(), exception);
        }
    }

    private record DoseKey(ResourceLocation drugId,
                           net.minecraft.core.component.DataComponentPatch sourceComponents) {
    }
}
