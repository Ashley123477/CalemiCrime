package com.tm.calemicrime.init;

import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisPotency;
import com.tm.calemicrime.cannabis.CannabisProductData;
import com.tm.calemicrime.item.drug.DruggedContents;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class InitDataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CCReference.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.tm.calemicrime.cannabis.CannabisRecovery>> CANNABIS_RECOVERY =
            COMPONENTS.registerComponentType("cannabis_recovery",builder->builder
                    .persistent(com.tm.calemicrime.cannabis.CannabisRecovery.CODEC)
                    .networkSynchronized(com.tm.calemicrime.cannabis.CannabisRecovery.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CannabisGenetics>> CANNABIS_GENETICS =
            COMPONENTS.registerComponentType("cannabis_genetics", builder -> builder
                    .persistent(CannabisGenetics.CODEC)
                    .networkSynchronized(CannabisGenetics.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CannabisPotency>> CANNABIS_THC =
            COMPONENTS.registerComponentType("cannabis_thc", builder -> builder
                    .persistent(CannabisPotency.CODEC)
                    .networkSynchronized(CannabisPotency.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CannabisProductData>> CANNABIS_PRODUCT =
            COMPONENTS.registerComponentType("cannabis_product", builder -> builder
                    .persistent(CannabisProductData.CODEC)
                    .networkSynchronized(CannabisProductData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DruggedContents>> DRUGGED_CONTENTS =
            COMPONENTS.registerComponentType("drugged_contents", builder -> builder
                    .persistent(DruggedContents.CODEC)
                    .networkSynchronized(DruggedContents.STREAM_CODEC));

    private InitDataComponents() {
    }

    public static void register(IEventBus eventBus) {
        COMPONENTS.register(eventBus);
    }
}
