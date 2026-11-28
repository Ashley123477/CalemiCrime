package com.tm.calemicrime.blockentity;

import com.mojang.logging.LogUtils;
import com.tm.calemicrime.api.blockentity.BlockEntityBase;
import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.InitBlockEntityTypes;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Authoritative state machine for one complete cannabis organism. Only section zero owns a block entity;
 * every structural mutation and reward is coordinated here.
 *
 * <p>Breeding is automatic and spatial: an unpaired flowering or ready plant attempts to lock exactly
 * one horizontally adjacent flowering or ready partner (fixed scan order WEST, EAST, NORTH, SOUTH). Locking is
 * atomic and two-way; the shared {@link CannabisBreeding.PairOutcome} is generated exactly once and
 * persisted on both plants, so reloads, partial harvests, and one-parent destruction never reroll.
 * Immature removal returns one parent recovery seed carrying the locked sibling and remaining
 * flowering time. Only reproductive maturity releases usable offspring. An unpaired plant returns
 * an identical replacement seed.</p>
 */
public class BlockEntityCannabis extends BlockEntityBase {

    public static final int MIN_HEIGHT = 1;
    public static final int MAX_HEIGHT = 4;

    /** Fixed deterministic partner scan order: horizontal neighbours only, no vertical pairing. */
    public static final Direction[] PAIR_SCAN_ORDER = {
            Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH
    };

    private static final Logger LOGGER = LogUtils.getLogger();

    private CannabisGenetics genetics = CannabisGenetics.defaultGenetics();
    /** Committed partner position of the locked pair; null while unpaired. */
    @Nullable private BlockPos pairPartner;
    /** The single shared pair outcome, generated once at lock and persisted on both plants. */
    @Nullable private CannabisBreeding.PairOutcome pairOutcome;
    private CannabisStage stage = CannabisStage.SEEDLING;
    private int progress;
    @Nullable private CannabisGenetics recoveredOffspring;
    private int recoveredRemaining;
    private int stepTicks;
    private long poorConditionTicks;
    private int selectedHeight = 2;
    private int currentHeight = MIN_HEIGHT;
    private int visualVariant;
    private long visualSeed;
    @Nullable private java.util.UUID grower;
    @Nullable private com.tm.calemicrime.cannabis.knowledge.CannabisAttempt knowledgeAttempt;
    private boolean knowledgeCredited;

    /** Only an actual planter or a stationary deployer's recorded human owner earns progress. */
    public void attributePlanter(@Nullable net.minecraft.world.entity.LivingEntity placer) {
        if(placer instanceof com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer deployer){
            if(!deployer.onMinecartContraption && !deployer.getUUID().equals(com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer.fallbackID))grower=deployer.getUUID();
        }else if(placer instanceof net.minecraft.server.level.ServerPlayer player && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer))grower=player.getUUID();
        if(grower!=null && level instanceof ServerLevel server){var k=com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(server.getServer());if(k.acquire(grower,genetics.strainId()))k.syncOnline(server.getServer(),grower);}
        markUpdated();
    }
    public java.util.UUID grower(){return grower;}
    public void assignGrower(java.util.UUID owner){if(grower==null)knowledgeCredited=false;grower=owner;markUpdated();}
    public com.tm.calemicrime.cannabis.knowledge.CannabisAttempt knowledgeAttempt(){return knowledgeAttempt;}

    private void creditMaturity(ServerLevel level){
        if(knowledgeCredited || stage!=CannabisStage.READY)return;
        if(grower!=null){var knowledge=com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(level.getServer());
            if(knowledge.complete(grower,genetics.strainId(),knowledgeAttempt))knowledge.syncOnline(level.getServer(),grower);}
        knowledgeCredited=true;setChanged();
    }

    /** Prevents callbacks caused by our own top-down block writes from starting a second lifecycle operation. */
    private boolean structureMutationInProgress;

    public BlockEntityCannabis(BlockPos pos, BlockState state) {
        super(InitBlockEntityTypes.CANNABIS.get(), pos, state);
    }

    public void initialize(CannabisGenetics genetics, RandomSource random) {
        this.genetics = genetics;
        visualSeed = random.nextLong();
        CannabisStrain strain = CannabisCatalog.server().resolve(genetics).strain().orElse(null);
        selectedHeight = strain == null ? 2 : CannabisStacks.chooseHeight(random, genetics.phenotype());
        // Choose a phenotype that fits the space available at planting, without changing genetics.
        // A ceiling below the genetic minimum still prevents maturity; recovery keeps its locked height.
        if (level != null && strain != null) {
            int available=1;
            while(available<MAX_HEIGHT && level.getBlockState(worldPosition.above(available)).canBeReplaced())available++;
            selectedHeight=Math.min(selectedHeight,Math.max(genetics.phenotype().heightMin(),available));
        }
        visualVariant = Math.floorMod((strain == null ? 0 : strain.visualVariant()) + (int) visualSeed, 3);
        stage = CannabisStage.SEEDLING;
        progress = 0;
        currentHeight = MIN_HEIGHT;
        pairPartner = null;
        pairOutcome = null;
        recoveredOffspring=null;
        recoveredRemaining=0;
        stepTicks=0;
        poorConditionTicks=0;
        grower=null;knowledgeAttempt=null;knowledgeCredited=false;
        markUpdated();
    }

    public void restoreRecovery(ServerLevel level, CannabisRecovery recovery) {
        grower=recovery.grower().orElse(null);
        knowledgeAttempt=recovery.attempt().orElse(null);
        knowledgeCredited=false;
        recoveredOffspring=recovery.offspring();
        recoveredRemaining=recovery.remainingFlowerSteps();
        selectedHeight=recovery.height();
        stepTicks=recovery.stepTicks();
        poorConditionTicks=recovery.poorConditionTicks();
        growTo(level,selectedHeight);
        if(currentHeight>=selectedHeight) transitionTo(level,CannabisStage.FLOWERING,
                Math.max(0,genetics.phenotype().flowerTime()-recoveredRemaining));
        else transitionTo(level,CannabisStage.GROWING,genetics.phenotype().growTime());
    }

    public static void tick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, BlockEntityCannabis plant) {
        if(!(level instanceof ServerLevel server))return;
        if(!server.isAreaLoaded(pos,4))return;
        boolean good=plant.goodGrowingConditions(server);
        if(!good)plant.accumulateHarvestStress();
        if(plant.stage==CannabisStage.READY){
            // Ready plants keep their first pairing opportunity while waiting for a slower neighbour.
            if(good && !plant.hasCommitment() && ++plant.stepTicks>=20){
                plant.stepTicks=0;
                plant.attemptPairing(server);
            }
            plant.creditMaturity(server);return;
        }
        if(!good)return;
        int interval=com.tm.calemicrime.main.CCConfig.cannabis.growthStepSeconds.get()*20;
        if(++plant.stepTicks>=interval) { plant.stepTicks=0; plant.advance(server); }
        // Persist partial time without sending a block update every tick.
        plant.setChanged();
    }

    public boolean goodGrowingConditions(ServerLevel level) {
        return growingConditionProblems(level)==0;
    }

    public static final int MISSING_FARMLAND=1, INSUFFICIENT_LIGHT=2, BLOCKED_HEADROOM=4;

    /** Shared assessment for growth, new pair eligibility and the optional Jade display. */
    public int growingConditionProblems(ServerLevel level) {
        int problems=0;
        if(!level.getBlockState(worldPosition.below()).is(Blocks.FARMLAND))problems|=MISSING_FARMLAND;
        if(level.getRawBrightness(worldPosition,0)<9)problems|=INSUFFICIENT_LIGHT;
        for(int section=1;section<selectedHeight;section++) {
            BlockState state=level.getBlockState(worldPosition.above(section));
            // Must match growTo: replaceable plants/snow are cleared as the plant grows, fluids are not.
            if(!isUpperSection(state) && (!state.canBeReplaced() || !state.getFluidState().isEmpty()))problems|=BLOCKED_HEADROOM;
        }
        return problems;
    }
    private void accumulateHarvestStress() {
        var settings=com.tm.calemicrime.main.CCConfig.cannabis;
        if(!settings.poorConditionsQualityLoss.get() || poorConditionTicks>=CannabisRecovery.MAX_POOR_CONDITION_TICKS)return;
        int before=harvestGradePenalty();poorConditionTicks++;
        if(harvestGradePenalty()!=before)markUpdated();
        // Every increment must dirty a previously saved chunk. Batching this at
        // twenty ticks lets intervening exposure disappear on save/unload/restart.
        // Only grade changes above need a client block update.
        else setChanged();
    }
    public long poorConditionTicks(){return poorConditionTicks;}
    public int harvestGradePenalty() {
        var settings=com.tm.calemicrime.main.CCConfig.cannabis;
        if(!settings.poorConditionsQualityLoss.get())return 0;
        long exposure=Math.max(0,poorConditionTicks-stressGraceTicks());
        return (int)Math.min(CannabisQuality.Grade.values().length-1,exposure/stressTicksPerGrade());
    }

    /** Full genetic lifecycle, not the remaining phase: tolerance does not shrink as a plant ages. */
    public long fullGrowthTicks() {
        var phenotype=genetics.phenotype();
        // One seedling step and two mature steps accompany genetic growth and flowering.
        return (phenotype.growTime()+(long)phenotype.flowerTime()+3)
                *com.tm.calemicrime.main.CCConfig.cannabis.growthStepSeconds.get()*20L;
    }

    public long stressGraceTicks() {
        return Math.ceilDiv(fullGrowthTicks()*com.tm.calemicrime.main.CCConfig.cannabis.poorConditionsGracePercent.get(),100L);
    }

    public long stressTicksPerGrade() {
        return Math.max(1,Math.ceilDiv(fullGrowthTicks()*com.tm.calemicrime.main.CCConfig.cannabis.poorConditionsPercentPerGrade.get(),100L));
    }

    /** Remaining loaded ticks in poor conditions, not a wall-clock countdown. Negative means disabled/capped. */
    public long ticksUntilNextHarvestPenalty() {
        var settings=com.tm.calemicrime.main.CCConfig.cannabis;
        int penalty=harvestGradePenalty();
        if(!settings.poorConditionsQualityLoss.get() || penalty>=CannabisQuality.Grade.values().length-1)return -1;
        long threshold=stressGraceTicks()+(penalty+1L)*stressTicksPerGrade();
        return Math.max(0,threshold-poorConditionTicks);
    }

    /** Phase-only display snapshot: no strain, genome, parent, breeding chance or committed offspring data. */
    public record GrowthDisplay(int percent, long remainingPhaseTicks) {}

    @Nullable
    public GrowthDisplay growthDisplay() {
        if(strain()==null)return null;
        if(stage==CannabisStage.READY)return new GrowthDisplay(100,0);
        var phenotype=genetics.phenotype();
        int total=switch(stage) {
            case SEEDLING -> 1;
            case GROWING -> phenotype.growTime();
            case MATURE -> 2;
            case FLOWERING -> recoveredOffspring==null?phenotype.flowerTime():Math.max(phenotype.flowerTime(),recoveredRemaining);
            case READY -> 1;
        };
        total=Math.max(1,total);
        int remaining=stage==CannabisStage.FLOWERING && recoveredOffspring!=null
                ?Math.clamp(recoveredRemaining,0,total):total-Math.clamp(progress,0,total);
        long interval=com.tm.calemicrime.main.CCConfig.cannabis.growthStepSeconds.get()*20L;
        long totalTicks=total*interval;
        long remainingTicks=Math.max(0,remaining*interval-Math.clamp((long)stepTicks,0,interval-1));
        return new GrowthDisplay((int)((totalTicks-remainingTicks)*100/totalTicks),remainingTicks);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel && getBlockState().getBlock() instanceof BlockCannabis) {
            serverLevel.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    /** Advances one loaded growth step after reconciling the bounded four-block structure. */
    public void advance(ServerLevel level) {
        if (!reconcile(level)) return;
        CannabisStrain strain = strain();
        if (strain == null) return;
        CannabisPhenotype phenotype = genetics.phenotype();

        switch (stage) {
            case SEEDLING -> transitionTo(level, CannabisStage.GROWING, 0);
            case GROWING -> {
                int oldProgress = progress;
                int oldHeight = currentHeight;
                progress = Math.min(progress + 1, phenotype.growTime());
                growTo(level, targetHeight(phenotype));
                if (progress >= phenotype.growTime() && currentHeight >= selectedHeight) {
                    transitionTo(level,recoveredOffspring==null?CannabisStage.MATURE:CannabisStage.FLOWERING,
                            recoveredOffspring==null?0:Math.max(0,phenotype.flowerTime()-recoveredRemaining));
                }
                else if (progress != oldProgress || currentHeight != oldHeight) {
                    publishStructure(level);
                }
            }
            case MATURE -> {
                if (++progress >= 2) transitionTo(level, CannabisStage.FLOWERING, 0);
                else markUpdated();
            }
            case FLOWERING -> {
                if (!hasCommitment()) attemptPairing(level);
                progress++;
                if(recoveredOffspring!=null) recoveredRemaining=Math.max(0,recoveredRemaining-1);
                if (recoveredOffspring!=null ? recoveredRemaining==0 : progress>=phenotype.flowerTime()) {
                    transitionTo(level, CannabisStage.READY, phenotype.flowerTime());
                }
                else markUpdated();
            }
            case READY -> {
                if (!hasCommitment()) attemptPairing(level);
                creditMaturity(level);
            }
        }
    }

    /**
     * Rebuilds the stored view from the real bounded structure. Contiguous upper sections are adopted and
     * canonicalized; sections above a gap that cannot belong to another valid root are removed as orphans.
     */
    public boolean reconcile(ServerLevel level) {
        if (structureMutationInProgress || !hasAuthoritativeRoot(level)) return false;

        int oldHeight = currentHeight;
        int oldSelectedHeight = selectedHeight;
        int oldProgress = progress;
        CannabisStage oldStage = stage;

        int actualHeight = MIN_HEIGHT;
        boolean gap = false;
        structureMutationInProgress = true;
        try {
            for (int section = 1; section < MAX_HEIGHT; section++) {
                BlockPos sectionPos = worldPosition.above(section);
                BlockState sectionState = level.getBlockState(sectionPos);
                if (!gap && isUpperSection(sectionState)) {
                    actualHeight++;
                    continue;
                }

                gap = true;
                if (isOrphanedFromThisColumn(level, sectionPos, sectionState, section)) {
                    level.setBlock(sectionPos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        finally {
            structureMutationInProgress = false;
        }

        currentHeight = actualHeight;
        selectedHeight = Mth.clamp(Math.max(selectedHeight, currentHeight), 2, MAX_HEIGHT);
        normalizeLifecycleAfterReconciliation(level);
        boolean blockStatesChanged = synchronizeSectionStates(level);
        boolean stateChanged = oldHeight != currentHeight || oldSelectedHeight != selectedHeight
                || oldProgress != progress || oldStage != stage;
        if (stateChanged || blockStatesChanged) markUpdated();
        return true;
    }

    /** True only when the next structurally required section is currently blocked. */
    public boolean isGrowthObstructed(ServerLevel level) {
        if (!reconcile(level) || stage != CannabisStage.GROWING || currentHeight >= selectedHeight) return false;
        return strain() != null && targetHeight(genetics.phenotype()) > currentHeight
                && !level.isEmptyBlock(worldPosition.above(currentHeight));
    }

    /**
     * Debug transition which preserves structural invariants. Later stages require full height; when blocked,
     * the plant remains growing at completed progress so it can continue as soon as the obstruction is removed.
     */
    public boolean forceStage(ServerLevel level, CannabisStage newStage) {
        if (!reconcile(level)) return false;
        CannabisStrain strain = strain();
        if (strain == null) return false;
        CannabisPhenotype phenotype = genetics.phenotype();

        if (newStage == CannabisStage.SEEDLING || newStage == CannabisStage.GROWING) {
            removeSectionsFrom(level, 1);
            currentHeight = MIN_HEIGHT;
            transitionTo(level, newStage, 0);
            return true;
        }

        progress = phenotype.growTime();
        growTo(level, selectedHeight);
        if (currentHeight < selectedHeight) {
            transitionTo(level, CannabisStage.GROWING, phenotype.growTime());
            return false;
        }

        int forcedProgress = newStage == CannabisStage.READY ? phenotype.flowerTime() : 0;
        transitionTo(level, newStage, forcedProgress);
        return true;
    }

    /** Prepares rewards before removing the reconciled organism, then emits each exactly once. */
    public boolean harvest(ServerLevel level, Player player, ItemStack shears, InteractionHand hand) {
        if (!reconcile(level) || stage != CannabisStage.READY) return false;
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisStrain strain = catalogue.resolve(genetics).strain().orElse(null);
        CannabisGenetics harvestedGenetics = genetics;
        // Seed conservation: an unpaired plant replants its own line; a pair-locked plant
        // replants its assigned sibling offspring. Exactly one seed either way.
        CannabisGenetics replacement = committedSeed();
        ItemStack replacementSeed = CannabisStacks.seed(replacement);

        int harvestedHeight = currentHeight;

        if (strain == null) {
            if (!removeOrganism(level)) return false;
            drop(level, replacementSeed);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "This plant's genetics are not present in the active cannabis catalogue"), true);
            return true;
        }

        CannabisPhenotype phenotype = genetics.phenotype();
        int heightBonus = Math.max(0, harvestedHeight - phenotype.heightMin());
        int budCount = Math.max(2, phenotype.yield() + heightBonus + level.getRandom().nextInt(3) - 1);
        int leafCount = Math.max(1, 1 + harvestedHeight / 2 + level.getRandom().nextInt(2));
        // Draw THC once and retain only its potency band, cultivar and provenance.
        CannabisProductData productData = CannabisProductData.of(harvestedGenetics, catalogue,
                CannabisStacks.rollThc(level.getRandom(),phenotype));
        int downgraded=Math.max(0,productData.grade().ordinal()-harvestGradePenalty());
        productData=new CannabisProductData(productData.strainId(),CannabisQuality.Grade.values()[downgraded],productData.potencyVersion(),productData.byproduct());
        ItemStack buds = CannabisStacks.product(InitItems.FRESH_CANNABIS_BUD.get(), productData, budCount);
        // Leaves retain origin, but never inherit premium bud potency.
        ItemStack leaves = CannabisStacks.product(InitItems.CANNABIS_LEAF.get(),
                new CannabisProductData(productData.strainId(),CannabisQuality.Grade.STANDARD,1,true),leafCount);
        if (!removeOrganism(level)) return false;
        drop(level, buds);
        drop(level, leaves);
        drop(level, replacementSeed);
        level.playSound(null, worldPosition, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS,
                1, 0.9F + level.getRandom().nextFloat() * 0.2F);
        level.playSound(null, worldPosition, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.BLOCKS,
                1, 0.9F + level.getRandom().nextFloat() * 0.2F);
        shears.hurtAndBreak(1, player,
                hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return true;
    }

    /** Player destruction of any owned section removes the organism and returns at most one seed. */
    public boolean destroyByPlayer(ServerLevel level, Player player) {
        if (!reconcile(level)) return false;
        ItemStack committed = recoverySeed();
        if (!removeOrganism(level)) return false;
        if (!player.isCreative()) drop(level, committed);
        return true;
    }

    /** Explosion callbacks may arrive for several sections; only the first valid root operation can drop. */
    public boolean destroyFromExplosion(ServerLevel level) {
        return destroyAndReturnSeed(level);
    }

    /** Loss of farmland follows the committed-outcome recovery behaviour: one seed, no duplication. */
    public boolean destroyFromSupportLoss(ServerLevel level) {
        return destroyAndReturnSeed(level);
    }

    /** Called when a command/world edit replaces an upper section without using normal player destruction. */
    public void onSectionReplaced(ServerLevel level, int removedSection) {
        if (structureMutationInProgress || removedSection <= 0 || removedSection >= MAX_HEIGHT) return;
        reconcile(level);
    }

    /** Called before an externally replaced root block entity is discarded. External edits do not create drops. */
    public void onRootReplaced(ServerLevel level) {
        if (structureMutationInProgress) return;
        structureMutationInProgress = true;
        try {
            for (int section = MAX_HEIGHT - 1; section >= 1; section--) {
                BlockPos sectionPos = worldPosition.above(section);
                BlockState sectionState = level.getBlockState(sectionPos);
                if (isOrphanedFromThisColumn(level, sectionPos, sectionState, section)) {
                    level.setBlock(sectionPos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        finally {
            structureMutationInProgress = false;
        }
    }

    public boolean isStructureMutationInProgress() {
        return structureMutationInProgress;
    }

    /** Compatibility entry point retained for placement and existing focused tests. */
    public void syncSections(ServerLevel level) {
        reconcile(level);
    }

    // ---------------------------------------------------------------------
    // Automatic adjacent pairing
    // ---------------------------------------------------------------------

    /** True when this plant is locked into a breeding pair. */
    public boolean hasPair() {
        return pairOutcome != null && pairPartner != null;
    }

    @Nullable
    public BlockPos pairPartner() {
        return hasPair() ? pairPartner : null;
    }

    @Nullable
    public CannabisBreeding.PairOutcome pairOutcome() {
        return hasPair() ? pairOutcome : null;
    }

    /**
     * Internal assigned outcome. Use recoverySeed for item rewards: immature offspring remain
     * locked until flowering completes. Sibling 0 belongs to the smaller position.
     */
    public CannabisGenetics committedSeed() {
        if(recoveredOffspring!=null)return recoveredOffspring;
        if (!hasPair()) return genetics;
        return worldPosition.compareTo(pairPartner) <= 0 ? pairOutcome.sibling0() : pairOutcome.sibling1();
    }

    /**
     * Attempts to lock this unpaired flowering or ready plant with the first eligible unpaired
     * flowering or ready horizontal neighbour in fixed scan order. Eligibility: cannabis ROOT block at the same
     * height, FLOWERING or READY stage, resolvable catalogue stats, no existing pair commitment, and
     * loaded, suitable growing conditions on BOTH plants. Existing commitments are never revisited.
     * The lock is atomic: the shared outcome is generated once and written to both plants.
     */
    public boolean attemptPairing(ServerLevel level) {
        if (!isPairingCandidate(level)) return false;

        for (Direction direction : PAIR_SCAN_ORDER) {
            BlockPos candidatePos = worldPosition.relative(direction);
            BlockState state = level.getBlockState(candidatePos);
            if (!(state.getBlock() instanceof BlockCannabis) || !state.getValue(BlockCannabis.ROOT)) continue;
            if (!(level.getBlockEntity(candidatePos) instanceof BlockEntityCannabis candidate)) continue;
            if (!candidate.isPairingCandidate(level)) continue;
            if (lockPair(level, candidate, candidatePos)) return true;
        }
        return false;
    }

    /** Eligibility check evaluated on the candidate side (avoids a race between two attempts). */
    private boolean isPairingCandidate(ServerLevel level) {
        return (stage == CannabisStage.FLOWERING || stage == CannabisStage.READY)
                && !hasCommitment() && strain() != null
                && level.isAreaLoaded(worldPosition,4) && goodGrowingConditions(level);
    }

    public boolean hasCommitment() { return hasPair() || recoveredOffspring!=null; }

    /** Exactly one parent recovery item, never a usable immature offspring plus a refund. */
    public ItemStack recoverySeed() {
        if(!hasCommitment() || stage==CannabisStage.READY) return CannabisStacks.seed(committedSeed());
        int remaining=recoveredOffspring!=null?recoveredRemaining:
                stage==CannabisStage.FLOWERING?Math.max(1,genetics.phenotype().flowerTime()-progress):genetics.phenotype().flowerTime();
        ItemStack seed=CannabisStacks.seed(genetics);
        seed.set(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get(),
                new CannabisRecovery(committedSeed(),Math.max(1,remaining),selectedHeight,stepTicks,Optional.ofNullable(grower),Optional.ofNullable(knowledgeAttempt),poorConditionTicks));
        return seed;
    }

    /**
     * Atomically locks both plants into one pair: the shared outcome is generated exactly once in
     * canonical pair order (smaller position first) and persisted on both plants in the same tick.
     */
    private boolean lockPair(ServerLevel level, BlockEntityCannabis candidate, BlockPos candidatePos) {
        boolean iAmFirst = worldPosition.compareTo(candidatePos) <= 0;
        CannabisGenetics first = iAmFirst ? genetics : candidate.genetics;
        CannabisGenetics second = iAmFirst ? candidate.genetics : genetics;
        // Capacity must use the same parent order as generation: old histories may
        // contain repeated steps, which are merged asymmetrically to preserve order.
        if (!CannabisBreeding.canPreserveLineage(CannabisCatalog.server(), first, second)) return false;
        CannabisBreeding.PairOutcome outcome = CannabisBreeding.generatePairOutcome(
                level.getRandom(), CannabisCatalog.server(), first, second);
        float chance=outcome.discoverySucceeded()?CannabisCatalog.server().findMutation(first,second).map(CannabisMutation::chance).orElse(0F):0F;
        var attempt=com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.validId(first.strainId())&&com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.validId(second.strainId())?com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(level.getServer()).newAttempt(first.strainId(),second.strainId(),outcome.discoverySucceeded()?outcome.discoveredStrainId():"",chance,grower,candidate.grower):null;
        this.knowledgeAttempt=attempt;candidate.knowledgeAttempt=attempt;

        this.pairPartner = candidatePos.immutable();
        this.pairOutcome = outcome;
        candidate.pairPartner = worldPosition.immutable();
        candidate.pairOutcome = outcome;
        // A ready parent may already have received unpaired cultivation credit. Complete its new
        // breeding receipt now; the ledger deduplicates siblings and previously earned cultivation.
        this.knowledgeCredited = false;
        candidate.knowledgeCredited = false;
        creditMaturity(level);
        candidate.creditMaturity(level);
        markUpdated();
        candidate.markUpdated();
        return true;
    }

    // ---------------------------------------------------------------------
    // Structure maintenance
    // ---------------------------------------------------------------------

    private boolean destroyAndReturnSeed(ServerLevel level) {
        if (!reconcile(level)) return false;
        ItemStack committed = recoverySeed();
        if (!removeOrganism(level)) return false;
        drop(level, committed);
        return true;
    }

    private boolean removeOrganism(ServerLevel level) {
        if (structureMutationInProgress || !hasAuthoritativeRoot(level)) return false;
        structureMutationInProgress = true;
        try {
            for (int section = MAX_HEIGHT - 1; section >= 1; section--) {
                BlockPos sectionPos = worldPosition.above(section);
                BlockState sectionState = level.getBlockState(sectionPos);
                if (isOrphanedFromThisColumn(level, sectionPos, sectionState, section)) {
                    level.setBlock(sectionPos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
            currentHeight = 0;
            return !(level.getBlockState(worldPosition).getBlock() instanceof BlockCannabis);
        }
        finally {
            structureMutationInProgress = false;
        }
    }

    private void normalizeLifecycleAfterReconciliation(ServerLevel level) {
        CannabisStrain strain = strain();
        if (strain == null) {
            progress = Math.max(0, progress);
            return;
        }
        CannabisPhenotype phenotype = genetics.phenotype();

        if (stage == CannabisStage.SEEDLING && currentHeight > MIN_HEIGHT) {
            removeSectionsFrom(level, 1);
            currentHeight = MIN_HEIGHT;
        }
        if (stage.ordinal() >= CannabisStage.MATURE.ordinal() && currentHeight < selectedHeight) {
            stage = CannabisStage.GROWING;
            progress = phenotype.growTime();
        }

        progress = switch (stage) {
            case SEEDLING -> 0;
            case GROWING -> Mth.clamp(progress, 0, phenotype.growTime());
            case MATURE -> Mth.clamp(progress, 0, 1);
            case FLOWERING -> Mth.clamp(progress, 0, Math.max(0, phenotype.flowerTime() - 1));
            case READY -> phenotype.flowerTime();
        };
    }

    private int targetHeight(CannabisPhenotype phenotype) {
        return Mth.clamp(1 + (progress * selectedHeight) / Math.max(1, phenotype.growTime()),
                MIN_HEIGHT, selectedHeight);
    }

    private void growTo(ServerLevel level, int targetHeight) {
        while (currentHeight < targetHeight && currentHeight < MAX_HEIGHT) {
            BlockPos nextPos = worldPosition.above(currentHeight);
            if (!level.isEmptyBlock(nextPos)) {
                BlockState occupant = level.getBlockState(nextPos);
                if (!occupant.canBeReplaced() || !occupant.getFluidState().isEmpty()) return;
                level.destroyBlock(nextPos, true);
                if (!level.isEmptyBlock(nextPos)) return;
            }
            BlockState section = canonicalState(getBlockState(), currentHeight, false);
            structureMutationInProgress = true;
            try {
                if (!level.setBlock(nextPos, section, 3)) return;
            }
            finally {
                structureMutationInProgress = false;
            }
            if (!level.getBlockState(nextPos).is(section.getBlock())) return;
            currentHeight++;
        }
    }

    private void removeSectionsFrom(ServerLevel level, int firstSection) {
        structureMutationInProgress = true;
        try {
            for (int section = MAX_HEIGHT - 1; section >= firstSection; section--) {
                BlockPos sectionPos = worldPosition.above(section);
                BlockState sectionState = level.getBlockState(sectionPos);
                if (isOwnedUpperSection(sectionState, section)
                        || section < currentHeight && isUpperSection(sectionState)) {
                    level.setBlock(sectionPos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        finally {
            structureMutationInProgress = false;
        }
        currentHeight = Math.max(MIN_HEIGHT, Math.min(currentHeight, firstSection));
    }

    private void transitionTo(ServerLevel level, CannabisStage newStage, int newProgress) {
        stage = newStage;
        progress = Math.max(0, newProgress);
        publishStructure(level);
        if (newStage == CannabisStage.FLOWERING || newStage == CannabisStage.READY) {
            attemptPairing(level);
        }
        if(newStage==CannabisStage.READY)creditMaturity(level);
    }

    private void publishStructure(ServerLevel level) {
        synchronizeSectionStates(level);
        markUpdated();
    }

    private boolean synchronizeSectionStates(ServerLevel level) {
        boolean changed = false;
        structureMutationInProgress = true;
        try {
            for (int section = 0; section < currentHeight; section++) {
                BlockPos sectionPos = worldPosition.above(section);
                BlockState oldState = level.getBlockState(sectionPos);
                if (!(oldState.getBlock() instanceof BlockCannabis)) continue;
                BlockState updated = canonicalState(oldState, section, section == 0);
                if (!updated.equals(oldState)) {
                    level.setBlock(sectionPos, updated, 3);
                    changed = true;
                }
            }
        }
        finally {
            structureMutationInProgress = false;
        }
        return changed;
    }

    private BlockState canonicalState(BlockState state, int section, boolean root) {
        return state.setValue(BlockCannabis.ROOT, root)
                .setValue(BlockCannabis.SECTION, section)
                .setValue(BlockCannabis.STAGE, stage)
                .setValue(BlockCannabis.SHAPE, visualVariant);
    }

    private boolean hasAuthoritativeRoot(ServerLevel level) {
        BlockState rootState = level.getBlockState(worldPosition);
        return rootState.getBlock() instanceof BlockCannabis
                && rootState.getValue(BlockCannabis.ROOT)
                && level.getBlockEntity(worldPosition) == this;
    }

    private static boolean isUpperSection(BlockState state) {
        return state.getBlock() instanceof BlockCannabis && !state.getValue(BlockCannabis.ROOT);
    }

    private static boolean isOwnedUpperSection(BlockState state, int section) {
        return isUpperSection(state) && state.getValue(BlockCannabis.SECTION) == section;
    }

    private boolean isOrphanedFromThisColumn(ServerLevel level, BlockPos pos, BlockState state, int section) {
        if (!isUpperSection(state)) return false;
        int storedSection = state.getValue(BlockCannabis.SECTION);
        BlockPos claimedRoot = pos.below(storedSection);
        BlockState claimedRootState = level.getBlockState(claimedRoot);
        boolean hasOtherRoot = !claimedRoot.equals(worldPosition)
                && claimedRootState.getBlock() instanceof BlockCannabis
                && claimedRootState.getValue(BlockCannabis.ROOT);
        return !hasOtherRoot || storedSection == section;
    }

    @Nullable
    private CannabisStrain strain() {
        return CannabisCatalog.server().resolve(genetics).strain().orElse(null);
    }

    private void drop(ServerLevel level, ItemStack stack) {
        Block.popResource(level, worldPosition, stack);
    }

    public CannabisGenetics genetics() {
        return genetics;
    }

    public CannabisStage stage() {
        return stage;
    }

    public int progress() {
        return progress;
    }

    public int selectedHeight() {
        return selectedHeight;
    }

    public int currentHeight() {
        return currentHeight;
    }

    public int visualVariant() {
        return visualVariant;
    }

    public long visualSeed() {
        return visualSeed;
    }

    // ---------------------------------------------------------------------
    // Persistence
    // ---------------------------------------------------------------------

    @Override
    protected void loadWithRegistries(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadWithRegistries(tag, registries);
        genetics = readGenetics(tag, "Genetics", CannabisGenetics.defaultGenetics());
        loadPairState(tag);
        stage = parseStage(tag.getString("Stage"));
        progress = Math.max(0, tag.getInt("Progress"));
        selectedHeight = Mth.clamp(tag.getInt("SelectedHeight"), 2, MAX_HEIGHT);
        currentHeight = Mth.clamp(tag.getInt("CurrentHeight"), MIN_HEIGHT, selectedHeight);
        visualVariant = Mth.clamp(tag.getInt("VisualVariant"), 0, 2);
        visualSeed = tag.getLong("VisualSeed");
        stepTicks=Mth.clamp(tag.getInt("StepTicks"),0,72000);
        poorConditionTicks=Math.clamp(tag.getLong("PoorConditionTicks"),0L,CannabisRecovery.MAX_POOR_CONDITION_TICKS);
        recoveredOffspring=readGenetics(tag,"RecoveredOffspring",null);
        recoveredRemaining=0;
        if (recoveredOffspring!=null && stage!=CannabisStage.READY) {
            int remaining=tag.getInt("RecoveredRemaining");
            recoveredRemaining=tag.contains("RecoveredRemaining",Tag.TAG_INT)
                    && remaining>=1 && remaining<=CannabisCatalog.MAX_GROWTH_TIME
                    ? remaining : genetics.phenotype().flowerTime();
        }
        grower=tag.hasUUID("Grower")?tag.getUUID("Grower"):null;
        knowledgeAttempt=tag.contains("KnowledgeAttempt",Tag.TAG_COMPOUND)?com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.load(tag.getCompound("KnowledgeAttempt")):null;
        knowledgeCredited=tag.getBoolean("KnowledgeCredited");
    }

    private void loadPairState(CompoundTag tag) {
        pairPartner = null;
        pairOutcome = null;
        if (!tag.contains("PairPartner", Tag.TAG_STRING) || tag.getString("PairPartner").isEmpty()) return;
        BlockPos partner = parsePos(tag.getString("PairPartner"));
        CompoundTag outcomeTag = tag.getCompound("PairOutcome");
        if (partner == null
                || !outcomeTag.contains("Sibling0", Tag.TAG_COMPOUND)
                || !outcomeTag.contains("Sibling1", Tag.TAG_COMPOUND)) {
            LOGGER.warn("Discarding incomplete cannabis pair state at {}", worldPosition);
            return;
        }
        CannabisGenetics sibling0 = readGenetics(outcomeTag, "Sibling0", null);
        CannabisGenetics sibling1 = readGenetics(outcomeTag, "Sibling1", null);
        if (sibling0 == null || sibling1 == null) {
            LOGGER.warn("Discarding malformed cannabis pair outcome at {}", worldPosition);
            return;
        }
        pairPartner = partner;
        pairOutcome = new CannabisBreeding.PairOutcome(
                parseOutcomeKind(outcomeTag.getString("Kind")),
                outcomeTag.getString("DiscoveredStrainId"), sibling0, sibling1);
    }

    @Override
    protected void saveWithRegistries(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveWithRegistries(tag, registries);
        writeGenetics(tag, "Genetics", genetics);
        if(grower!=null)tag.putUUID("Grower",grower);
        if(knowledgeAttempt!=null)tag.put("KnowledgeAttempt",knowledgeAttempt.save());
        tag.putBoolean("KnowledgeCredited",knowledgeCredited);
        if (hasPair()) {
            tag.putString("PairPartner", pairPartner.toShortString());
            CompoundTag outcomeTag = new CompoundTag();
            outcomeTag.putString("Kind", pairOutcome.kind().getSerializedName());
            outcomeTag.putString("DiscoveredStrainId", pairOutcome.discoveredStrainId());
            writeGenetics(outcomeTag, "Sibling0", pairOutcome.sibling0());
            writeGenetics(outcomeTag, "Sibling1", pairOutcome.sibling1());
            tag.put("PairOutcome", outcomeTag);
        }
        tag.putString("Stage", stage.getSerializedName());
        tag.putInt("Progress", progress);
        tag.putInt("SelectedHeight", selectedHeight);
        tag.putInt("CurrentHeight", currentHeight);
        tag.putInt("VisualVariant", visualVariant);
        tag.putLong("VisualSeed", visualSeed);
        tag.putInt("StepTicks",stepTicks);
        tag.putLong("PoorConditionTicks",poorConditionTicks);
        if(recoveredOffspring!=null) {
            writeGenetics(tag,"RecoveredOffspring",recoveredOffspring);
            tag.putInt("RecoveredRemaining",recoveredRemaining);
        }
    }

    /**
     * Clients only render the plant (stage, heights, visual variant, strain colours). Breeding secrets — the
     * pre-rolled pair outcome, recovered offspring, knowledge attempt, grower and the full genome/lineage —
     * stay on the server so a modified client cannot read a cross before it finishes flowering.
     */
    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        for (String key : CLIENT_HIDDEN_KEYS) tag.remove(key);
        if (tag.contains("Genetics", Tag.TAG_COMPOUND)) {
            CompoundTag genetics = tag.getCompound("Genetics");
            for (String key : CLIENT_HIDDEN_GENETICS_KEYS) genetics.remove(key);
        }
        return tag;
    }

    static final List<String> CLIENT_HIDDEN_KEYS = List.of("PairPartner", "PairOutcome", "RecoveredOffspring",
            "RecoveredRemaining", "KnowledgeAttempt", "KnowledgeCredited", "Grower");
    static final List<String> CLIENT_HIDDEN_GENETICS_KEYS = List.of("Genome", "Lineage", "Contributors",
            "Stability", "BreedingAttempts");

    @Nullable
    private static BlockPos parsePos(String value) {
        String[] parts = value.split(",");
        if (parts.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()));
        }
        catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static CannabisBreeding.OutcomeKind parseOutcomeKind(String value) {
        for (CannabisBreeding.OutcomeKind kind : CannabisBreeding.OutcomeKind.values()) {
            if (kind.getSerializedName().equals(value)) return kind;
        }
        // Legacy saves recorded the removed "Hybrid" kind; the parental fallback is the
        // closest surviving meaning.
        return CannabisBreeding.OutcomeKind.PARENTAL;
    }

    private static void writeGenetics(CompoundTag root, String key, CannabisGenetics value) {
        CompoundTag tag = new CompoundTag();
        tag.putString("StrainId", value.strainId());
        tag.putString("Primary", value.primary());
        tag.putString("Secondary", value.secondary());
        tag.putInt("Stability", value.stability());
        tag.putInt("BreedingAttempts", value.breedingAttempts());
        ListTag contributors = new ListTag();
        value.contributors().forEach(contributor -> contributors.add(StringTag.valueOf(contributor)));
        tag.put("Contributors", contributors);
        tag.putIntArray("Genome", value.genome().toArray());
        ListTag lineage = new ListTag();
        for (CannabisLineageStep step : value.lineage()) {
            CompoundTag stepTag = new CompoundTag();
            stepTag.putString("A", step.parentA());
            stepTag.putString("B", step.parentB());
            stepTag.putString("R", step.result());
            lineage.add(stepTag);
        }
        tag.put("Lineage", lineage);
        root.put(key, tag);
    }

    @Nullable
    private CannabisGenetics readGenetics(CompoundTag root, String key, @Nullable CannabisGenetics fallback) {
        if (!root.contains(key, Tag.TAG_COMPOUND)) return fallback;
        CompoundTag tag = root.getCompound(key);
        Optional<Integer> stability = tag.contains("Stability", Tag.TAG_INT)
                ? Optional.of(tag.getInt("Stability")) : Optional.empty();
        Optional<Integer> breedingAttempts = tag.contains("BreedingAttempts", Tag.TAG_INT)
                ? Optional.of(tag.getInt("BreedingAttempts")) : Optional.empty();
        List<String> contributors = tag.contains("Contributors", Tag.TAG_LIST)
                ? tag.getList("Contributors", Tag.TAG_STRING).stream().map(Tag::getAsString).toList()
                : null;
        List<CannabisLineageStep> lineage = null;
        if (tag.contains("Lineage", Tag.TAG_LIST)) {
            lineage = new java.util.ArrayList<>();
            for (Tag entry : tag.getList("Lineage", Tag.TAG_COMPOUND)) {
                if (!(entry instanceof CompoundTag stepTag)) continue;
                try {
                    lineage.add(new CannabisLineageStep(stepTag.getString("A"),
                            stepTag.getString("B"), stepTag.getString("R")));
                }
                catch (IllegalArgumentException malformed) {
                    LOGGER.warn("Discarding malformed cannabis lineage step in {} at {}: {}",
                            key, worldPosition, malformed.getMessage());
                }
            }
        }
        CannabisGenome genome = null;
        if (tag.contains("Genome", Tag.TAG_INT_ARRAY)) {
            int[] alleles = tag.getIntArray("Genome");
            try {
                genome = CannabisGenome.fromArray(alleles);
            }
            catch (IllegalArgumentException malformed) {
                LOGGER.warn("Discarding malformed cannabis {} genome at {}; migrating from identity",
                        key, worldPosition);
            }
        }
        // Legacy keys (Generation, BackcrossTarget) are read by the codec and discarded safely.
        return CannabisGenetics.decode(tag.getString("StrainId"),
                        tag.getString("Primary"), tag.getString("Secondary"),
                        stability, contributors, genome, lineage, breedingAttempts)
                .resultOrPartial(error -> LOGGER.warn(
                        "Discarding malformed cannabis {} at {}: {}", key, worldPosition, error))
                .orElse(fallback);
    }

    private static CannabisStage parseStage(String value) {
        for (CannabisStage candidate : CannabisStage.values()) {
            if (candidate.getSerializedName().equals(value)) return candidate;
        }
        return CannabisStage.SEEDLING;
    }
}
