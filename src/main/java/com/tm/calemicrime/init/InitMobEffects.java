package com.tm.calemicrime.init;

import com.tm.calemicrime.effect.DrugHighEffect;
import com.tm.calemicrime.effect.IrradiatedEffect;
import com.tm.calemicrime.item.drug.IItemDrug;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class InitMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, CCReference.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> TANIUN_HIGH = MOB_EFFECTS
            .register("taniun_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.CRACKED_TANIUN.get(), "phosphor"));
    public static final DeferredHolder<MobEffect, MobEffect> KUSH_HIGH = MOB_EFFECTS
            .register("kush_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.KUSH.get(), "desaturate"));
    public static final DeferredHolder<MobEffect, MobEffect> LSD_HIGH = MOB_EFFECTS
            .register("lsd_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.LSD.get(), "wobble"));
    public static final DeferredHolder<MobEffect, MobEffect> MUSHROOM_HIGH = MOB_EFFECTS
            .register("mushroom_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.PSILOCYBIN_MUSHROOM_ITEM.get(), "color_convolve"));

    public static final DeferredHolder<MobEffect, MobEffect> METH_HIGH = MOB_EFFECTS
            .register("meth_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.METH.get(), "ntsc"));
    public static final DeferredHolder<MobEffect, MobEffect> BIKER_METH_HIGH = MOB_EFFECTS
            .register("biker_meth_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.P2P_METH.get(), "spider"));
    public static final DeferredHolder<MobEffect, MobEffect> KETAMINE_HIGH = MOB_EFFECTS
            .register("ketamine_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.KETAMINE.get(), "invert"));

    public static final DeferredHolder<MobEffect, MobEffect> COCAINE_HIGH = MOB_EFFECTS
            .register("cocaine_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.COCAINE.get(), "blobs2"));
    public static final DeferredHolder<MobEffect, MobEffect> HEROIN_HIGH = MOB_EFFECTS
            .register("heroin_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.HEROIN.get(), "flip"));
    public static final DeferredHolder<MobEffect, MobEffect> BLACK_TAR_HEROIN_HIGH = MOB_EFFECTS
            .register("black_tar_heroin_high", () -> new DrugHighEffect(() -> (IItemDrug) InitItems.BLACK_TAR_HEROIN.get(), "sobel"));

    public static final DeferredHolder<MobEffect, MobEffect> IRRADIATED = MOB_EFFECTS
            .register("irradiated", IrradiatedEffect::new);
}

