package com.tm.calemicrime.cannabis;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Shared deterministic helpers for cannabis genetics GameTests. */
final class CannabisGeneticsTestUtil {

    private CannabisGeneticsTestUtil() {
    }

    /**
     * Snapshots the UUIDs of every tracked item entity in the test level.
     *
     * <p>Drop assertions in these GameTests must use the level's tracked-entity query
     * ({@code level.getEntities(type, predicate)}) rather than a bounds AABB query
     * ({@code helper.getEntities(type, pos, range)}). In the game-test world the test
     * chunk's entity sections can momentarily report a non-accessible visibility status,
     * which makes the section-storage AABB path skip freshly spawned item entities that
     * the tracked-entity path still reports. A UUID diff against a pre-action snapshot
     * additionally excludes item entities left behind by other tests in the same batch.
     */
    public static Set<UUID> trackedItemUuids(GameTestHelper helper) {
        Set<UUID> uuids = new HashSet<>();
        for (ItemEntity entity : helper.getLevel().getEntities(EntityType.ITEM, e -> true)) {
            uuids.add(entity.getUUID());
        }
        return uuids;
    }

    /** Item entities spawned after the given snapshot. */
    public static List<ItemEntity> newTrackedItems(GameTestHelper helper, Set<UUID> before) {
        List<ItemEntity> spawned = new ArrayList<>();
        for (ItemEntity entity : helper.getLevel().getEntities(EntityType.ITEM, e -> true)) {
            if (!before.contains(entity.getUUID())) {
                spawned.add(entity);
            }
        }
        return spawned;
    }

    /** Total count of the given item among the item entities spawned after the snapshot. */
    public static int countTrackedItem(GameTestHelper helper, Item item, Set<UUID> before) {
        int count = 0;
        for (ItemEntity entity : newTrackedItems(helper, before)) {
            if (entity.getItem().is(item)) {
                count += entity.getItem().getCount();
            }
        }
        return count;
    }

    /** Controlled recombination random with a stable, documented draw sequence per seed. */
    public static RandomSource recombinationRandom(long seed) {
        return new TestRandomSource(seed);
    }

    /** True when every offspring allele lies within the range spanned by the parents' alleles. */
    public static boolean genomeWithinParentBounds(CannabisGenetics offspring,
                                                    CannabisGenetics parentA, CannabisGenetics parentB) {
        for (CannabisTrait trait : CannabisTrait.values()) {
            int[] a = parentA.genome().alleles(trait);
            int[] b = parentB.genome().alleles(trait);
            int[] child = offspring.genome().alleles(trait);
            int lower = Math.min(Math.min(a[0], a[1]), Math.min(b[0], b[1]));
            int upper = Math.max(Math.max(a[0], a[1]), Math.max(b[0], b[1]));
            if (child[0] < lower || child[0] > upper || child[1] < lower || child[1] > upper) {
                return false;
            }
        }
        return true;
    }

    /** True when every allele of the genome lies within its trait's validated bounds. */
    public static boolean genomeWithinBounds(CannabisGenome genome) {
        for (CannabisTrait trait : CannabisTrait.values()) {
            for (int allele : genome.alleles(trait)) {
                if (allele < trait.min() || allele > trait.max()) return false;
            }
        }
        return true;
    }

    public static List<String> contributors(CannabisGenetics genetics) {
        return genetics.contributors();
    }

    /**
     * Clears the horizontal neighbours directly outside the given plant cluster so the cluster's
     * plants can only pair with each other. All GameTests share one persistent level, and earlier
     * tests leave flowering plants behind at random positions (the test layout changes per run);
     * a stray flowering neighbour at the same height would otherwise steal a pair and change the
     * test's outcome. Call this at the very start of a test, before any item-entity snapshot.
     */
    public static void isolateCluster(GameTestHelper helper, List<BlockPos> roots) {
        Set<BlockPos> cluster = new HashSet<>(roots);
        for (BlockPos root : roots) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos neighbour = root.relative(direction);
                if (!cluster.contains(neighbour)) {
                    helper.setBlock(neighbour, Blocks.AIR);
                }
            }
        }
    }

    /** Deterministic RandomSource so GameTests can reproduce exact recombination outcomes. */
    static final class TestRandomSource implements RandomSource {
        private final Random random;

        TestRandomSource(long seed) {
            this.random = new Random(seed);
        }

        @Override
        public int nextInt() {
            return random.nextInt();
        }

        @Override
        public int nextInt(int bound) {
            return random.nextInt(bound);
        }

        @Override
        public long nextLong() {
            return random.nextLong();
        }

        @Override
        public boolean nextBoolean() {
            return random.nextBoolean();
        }

        @Override
        public float nextFloat() {
            return random.nextFloat();
        }

        @Override
        public double nextDouble() {
            return random.nextDouble();
        }

        @Override
        public double nextGaussian() {
            return random.nextGaussian();
        }

        @Override
        public void setSeed(long seed) {
            random.setSeed(seed);
        }

        @Override
        public RandomSource fork() {
            return new TestRandomSource(random.nextLong());
        }

        @Override
        public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() {
            throw new UnsupportedOperationException("Positional forking is not needed by deterministic genetics tests");
        }
    }
}
