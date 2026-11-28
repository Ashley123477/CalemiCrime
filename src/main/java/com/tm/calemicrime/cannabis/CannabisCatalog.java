package com.tm.calemicrime.cannabis;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Immutable validated catalogue snapshot; static accessors expose its explicit lifecycle roles.
 *
 * <p>Progression is graph-derived: a foundation strain sits at breeding depth 0 and every other
 * strain sits at {@code max(parent depths) + 1} along its single discovery recipe. The player
 * tier (1–5) is a pure function of that depth, so the catalogue cannot drift out of sync with its
 * recipes. Each strain also owns a deterministic breeding {@link CannabisEnvelope} derived from
 * its canonical statistics.</p>
 */
public final class CannabisCatalog {

    public static final String DATA_DIRECTORY = "cannabis_catalog";
    public static final int NETWORK_SCHEMA_VERSION = 2;
    public static final int MAX_STRAINS = 192;
    public static final int MAX_MUTATIONS = 384;
    public static final int MAX_DISPLAY_NAME_LENGTH = 96;
    public static final int MAX_LINEAGE_NOTE_LENGTH = 256;
    public static final int MAX_GROWTH_TIME = 240;
    public static final float MAX_FLOWER_THC_PERCENT = 36.0F;
    /** Deepest breeding depth a player tier distinguishes; deeper depths share the top tier. */
    public static final int MAX_PLAYER_TIER_DEPTH = 4;
    private static final String BUNDLED_CATALOG = "/data/calemicrime/cannabis_catalog/catalog.json";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create();
    private static final Pattern COLOR_PATTERN = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Comparator<CannabisMutation> MUTATION_ORDER = Comparator
            .comparing((CannabisMutation mutation) -> mutation.pairKey())
            .thenComparing(CannabisMutation::result)
            .thenComparing(CannabisMutation::lineageNote, Comparator.nullsFirst(Comparator.naturalOrder()));

    private static final CannabisCatalogState STATE = new CannabisCatalogState(emergencyFallback());

    private final Map<String, CannabisStrain> strains;
    private final List<CannabisMutation> mutations;
    private final Map<String, CannabisMutation> mutationsByPair;
    private final Map<String, Integer> depth;
    private final Map<String, CannabisEnvelope> envelopes;
    private final CannabisValidationReport validation;
    private final String fingerprint;

    private CannabisCatalog(Collection<CannabisStrain> strainValues, Collection<CannabisMutation> mutationValues,
                            List<String> parseErrors) {
        TreeMap<String, CannabisStrain> strainMap = new TreeMap<>();
        List<String> errors = new ArrayList<>(parseErrors);
        for (CannabisStrain strain : strainValues) {
            if (strain == null || strain.id() == null) {
                errors.add("Encountered a strain with no id");
                continue;
            }
            if (strainMap.putIfAbsent(strain.id(), strain) != null) {
                errors.add("Duplicate strain id: " + strain.id());
            }
        }

        TreeMap<String, CannabisMutation> mutationMap = new TreeMap<>();
        List<CannabisMutation> mutationList = new ArrayList<>();
        for (CannabisMutation mutation : mutationValues) {
            if (mutation == null || mutation.parentA() == null || mutation.parentB() == null || mutation.result() == null) {
                errors.add("Encountered a genetics recipe with missing parents or result");
                continue;
            }
            String key = mutation.pairKey();
            if (mutationMap.putIfAbsent(key, mutation) != null) {
                errors.add("Duplicate unordered parent pair: " + key);
            }
            mutationList.add(mutation);
        }
        mutationList.sort(MUTATION_ORDER);

        this.strains = Collections.unmodifiableMap(strainMap);
        this.mutations = List.copyOf(mutationList);
        this.mutationsByPair = Collections.unmodifiableMap(mutationMap);
        this.depth = computeBreedingDepth();
        this.envelopes = Collections.unmodifiableMap(computeEnvelopes());
        this.validation = validate(errors);
        this.fingerprint = validation.valid() ? calculateFingerprint() : "invalid";
    }

    public static CannabisCatalog server() {
        return STATE.server();
    }

    public static CannabisCatalog client() {
        return STATE.client();
    }

    public static CannabisCatalog bundled() {
        return STATE.bundled();
    }

    /** Resolves presentation-only callbacks that do not receive a logical level. */
    public static CannabisCatalog presentation() {
        return FMLEnvironment.dist == Dist.CLIENT ? client() : server();
    }

    public static CannabisCatalogSource clientSource() {
        return STATE.clientSource();
    }

    public static void bootstrap() {
        try (InputStream stream = CannabisCatalog.class.getResourceAsStream(BUNDLED_CATALOG)) {
            if (stream == null) {
                LOGGER.error("Cannabis catalogue resource {} is missing; using emergency fallback", BUNDLED_CATALOG);
                return;
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                validatedCandidate(List.of(GSON.fromJson(reader, CatalogFile.class)), List.of(), "bundled catalogue")
                        .ifPresent(STATE::installBundled);
            }
        } catch (IOException | JsonParseException exception) {
            LOGGER.error("Could not load bundled cannabis catalogue; using emergency fallback", exception);
        }
    }

    public static boolean reload(Map<ResourceLocation, JsonElement> resources) {
        List<CatalogFile> files = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        resources.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            try {
                files.add(GSON.fromJson(entry.getValue(), CatalogFile.class));
            } catch (JsonParseException exception) {
                errors.add("Could not parse " + entry.getKey() + ": " + exception.getMessage());
            }
        });
        if (files.isEmpty()) {
            LOGGER.error("Cannabis catalogue reload found no definitions; retaining the previous valid catalogue");
            return false;
        }
        Optional<CannabisCatalog> candidate = validatedCandidate(files, errors, "resource reload");
        candidate.ifPresent(STATE::installServer);
        return candidate.isPresent();
    }

    public static DataResult<CannabisCatalog> create(Collection<CannabisStrain> strains,
                                                      Collection<CannabisMutation> mutations) {
        CannabisCatalog candidate = new CannabisCatalog(strains, mutations, List.of());
        if (!candidate.validation.valid()) {
            return DataResult.error(() -> candidate.validation.summary()
                    + ": " + String.join("; ", candidate.validation.errors()));
        }
        return DataResult.success(candidate);
    }

    public static boolean installSynchronizedClient(CannabisCatalog catalogue) {
        return STATE.installClient(catalogue);
    }

    public static boolean resetClientToBundled() {
        return STATE.resetClient();
    }

    private static Optional<CannabisCatalog> validatedCandidate(List<CatalogFile> files,
                                                                 List<String> parseErrors, String source) {
        List<CannabisStrain> strains = new ArrayList<>();
        List<CannabisMutation> mutations = new ArrayList<>();
        List<String> errors = new ArrayList<>(parseErrors);
        for (CatalogFile file : files) {
            if (file == null) {
                errors.add("A catalogue file was empty");
                continue;
            }
            if (file.strains != null) strains.addAll(file.strains);
            if (file.mutations != null) mutations.addAll(file.mutations);
        }
        CannabisCatalog candidate = new CannabisCatalog(strains, mutations, errors);
        if (!candidate.validation.valid()) {
            LOGGER.error("Rejected invalid cannabis {}: {}", source, candidate.validation.summary());
            candidate.validation.errors().forEach(error -> LOGGER.error("Cannabis genetics: {}", error));
            return Optional.empty();
        }
        LOGGER.info("Loaded cannabis {}: {}, schema {}, hash {}", source, candidate.validation.summary(),
                NETWORK_SCHEMA_VERSION, candidate.fingerprint());
        candidate.validation.warnings().forEach(warning -> LOGGER.warn("Cannabis genetics: {}", warning));
        return Optional.of(candidate);
    }

    public Collection<CannabisStrain> strains() {
        return strains.values();
    }

    public List<CannabisMutation> mutations() {
        return mutations;
    }

    public List<CannabisStrain> foundations() {
        return strains.values().stream().filter(CannabisStrain::foundation).toList();
    }

    public Optional<CannabisStrain> find(String id) {
        return Optional.ofNullable(strains.get(id));
    }

    /**
     * Graph-derived breeding depth of a strain: foundations are 0, every recipe child is
     * {@code max(parent depths) + 1}. Unresolvable (cyclic or unbreedable) strains are absent.
     */
    public Optional<Integer> depthOf(String strainId) {
        return Optional.ofNullable(depth.get(strainId));
    }

    /**
     * Player-facing progression tier derived from breeding depth: depth 0 is Tier 1, depth 1 is
     * Tier 2, depth 2 is Tier 3, depth 3 is Tier 4, depths 4 and 5 are Tier 5.
     */
    public static int playerTier(int depth) {
        if (depth < 0) throw new IllegalArgumentException("Breeding depth cannot be negative: " + depth);
        return Math.min(depth, MAX_PLAYER_TIER_DEPTH) + 1;
    }

    /** The player-facing tier label for a strain's graph depth, or empty when unresolvable. */
    public Optional<String> playerTierLabel(String strainId) {
        return depthOf(strainId).map(value -> "Tier " + playerTier(value));
    }

    /** The deterministic breeding envelope of a recognised cultivar. */
    public Optional<CannabisEnvelope> envelopeOf(String strainId) {
        return Optional.ofNullable(envelopes.get(strainId));
    }

    public CannabisGeneticsResolution resolve(CannabisGenetics genetics) {
        if (genetics.hasRecognizedIdentity()) {
            CannabisStrain recognized = strains.get(genetics.strainId());
            return recognized == null
                    ? CannabisGeneticsResolution.unknown(genetics)
                    : CannabisGeneticsResolution.resolved(genetics, recognized);
        }

        CannabisStrain first = strains.get(genetics.primary());
        if (first == null) return CannabisGeneticsResolution.unknown(genetics);
        CannabisStrain second = strains.get(genetics.secondary());
        if (second == null) return CannabisGeneticsResolution.unknown(genetics);
        return CannabisGeneticsResolution.resolved(genetics, blended(first, second, genetics));
    }

    public Optional<CannabisMutation> findMutation(CannabisGenetics first, CannabisGenetics second) {
        if (!first.hasRecognizedIdentity() || !second.hasRecognizedIdentity()
                || !first.isStable() || !second.isStable()
                || !strains.containsKey(first.strainId()) || !strains.containsKey(second.strainId())) {
            return Optional.empty();
        }
        return Optional.ofNullable(mutationsByPair.get(
                CannabisMutation.pairKey(first.strainId(), second.strainId())));
    }

    public List<CannabisMutation> uses(String strainId) {
        return mutations.stream().filter(recipe -> recipe.parentA().equals(strainId) || recipe.parentB().equals(strainId)).toList();
    }

    public CannabisValidationReport validation() {
        return validation;
    }

    public String fingerprint() {
        return fingerprint;
    }

    /**
     * Computes breeding depths by fixpoint over the recipe graph. With at most one recipe per
     * non-foundation result, a strain is unresolvable exactly when it sits on a recipe cycle or
     * cannot be reached from any foundation.
     */
    private Map<String, Integer> computeBreedingDepth() {
        Map<String, Integer> depth = new HashMap<>();
        for (CannabisStrain strain : strains.values()) {
            if (strain.foundation()) depth.put(strain.id(), 0);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (CannabisMutation mutation : mutations) {
                if (strains.containsKey(mutation.result()) && !strains.get(mutation.result()).foundation()
                        && depth.get(mutation.parentA()) != null && depth.get(mutation.parentB()) != null) {
                    int candidate = Math.max(depth.get(mutation.parentA()), depth.get(mutation.parentB())) + 1;
                    if (!depth.containsKey(mutation.result())) {
                        depth.put(mutation.result(), candidate);
                        changed = true;
                    }
                }
            }
        }
        return depth;
    }

    private Map<String, CannabisEnvelope> computeEnvelopes() {
        Map<String, CannabisEnvelope> envelopes = new HashMap<>();
        for (CannabisStrain strain : strains.values()) {
            try {
                envelopes.put(strain.id(), CannabisEnvelope.of(strain));
            } catch (RuntimeException invalid) {
                // A malformed strain simply loses its envelope; validation reports the strain itself.
            }
        }
        return envelopes;
    }

    private CannabisValidationReport validate(List<String> initialErrors) {
        List<String> errors = new ArrayList<>(initialErrors);
        List<String> warnings = new ArrayList<>();
        if (strains.size() > MAX_STRAINS) {
            errors.add("Catalogue exceeds the maximum of " + MAX_STRAINS + " strains");
        }
        if (mutations.size() > MAX_MUTATIONS) {
            errors.add("Catalogue exceeds the maximum of " + MAX_MUTATIONS + " mutations");
        }
        if (strains.size() < 80 || strains.size() > 120) {
            warnings.add("Catalogue size is outside the intended 80–120 range: " + strains.size());
        }
        if (!strains.containsKey(CannabisGenetics.DEFAULT_STRAIN)) {
            errors.add("Catalogue is missing the legacy default strain: " + CannabisGenetics.DEFAULT_STRAIN);
        }

        Set<String> mutationResults = new HashSet<>();
        for (CannabisStrain strain : strains.values()) {
            if (!CannabisGenetics.isCanonicalStrainId(strain.id())) errors.add("Invalid strain id: " + strain.id());
            if (strain.displayName() == null || strain.displayName().isBlank()
                    || strain.displayName().length() > MAX_DISPLAY_NAME_LENGTH) {
                errors.add("Missing or oversized display name: " + strain.id());
            }
            if (strain.growTime() < 3 || strain.growTime() > MAX_GROWTH_TIME
                    || strain.flowerTime() < 3 || strain.flowerTime() > MAX_GROWTH_TIME) {
                errors.add("Growth timing must remain within 3–" + MAX_GROWTH_TIME + ": " + strain.id());
            }
            if (strain.minHeight() < 2 || strain.maxHeight() > 4 || strain.minHeight() > strain.maxHeight()) {
                errors.add("Height must remain within 2–4: " + strain.id());
            }
            if (strain.yield() < 2 || strain.yield() > 8) errors.add("Yield must remain within 2–8: " + strain.id());
            if (!CannabisPotency.isValid(strain.minThc()) || !CannabisPotency.isValid(strain.maxThc())
                    || strain.minThc() > strain.maxThc() || strain.maxThc() > MAX_FLOWER_THC_PERCENT) {
                errors.add("Invalid THC range: " + strain.id());
            }
            if (strain.visualVariant() < 0 || strain.visualVariant() > 2) errors.add("Invalid visual variant: " + strain.id());
            if (strain.foliageTint() == null || !COLOR_PATTERN.matcher(strain.foliageTint()).matches()
                    || strain.budTint() == null || !COLOR_PATTERN.matcher(strain.budTint()).matches()) {
                errors.add("Colours must use #RRGGBB: " + strain.id());
            }
            if (strain.lineageNote() == null || strain.lineageNote().length() > MAX_LINEAGE_NOTE_LENGTH) {
                errors.add("Missing or oversized lineage note: " + strain.id());
            }
            if (!envelopes.containsKey(strain.id())) {
                errors.add("Could not derive a breeding envelope: " + strain.id());
            }
        }

        for (CannabisMutation mutation : mutations) {
            CannabisStrain parentA = strains.get(mutation.parentA());
            CannabisStrain parentB = strains.get(mutation.parentB());
            CannabisStrain result = strains.get(mutation.result());
            if (parentA == null) errors.add("Missing parent strain " + mutation.parentA() + " for " + mutation.result());
            if (parentB == null) errors.add("Missing parent strain " + mutation.parentB() + " for " + mutation.result());
            if (result == null) errors.add("Missing result strain " + mutation.result());
            if (!Float.isFinite(mutation.chance()) || mutation.chance() <= 0 || mutation.chance() > 1) {
                errors.add("Chance must be finite and in (0,1]: " + mutation.result());
            }
            if (!CannabisGenetics.isCanonicalStrainId(mutation.parentA())
                    || !CannabisGenetics.isCanonicalStrainId(mutation.parentB())
                    || !CannabisGenetics.isCanonicalStrainId(mutation.result())) {
                errors.add("Mutation contains a malformed strain identifier: " + mutation.result());
            }
            if (mutation.lineageNote() == null
                    || mutation.lineageNote().length() > MAX_LINEAGE_NOTE_LENGTH) {
                errors.add("Missing or oversized mutation lineage note: " + mutation.result());
            }
            if (!mutationResults.add(mutation.result())) errors.add("Strain has more than one acquisition recipe: " + mutation.result());
            if (result != null && result.foundation()) errors.add("Foundation strain cannot also be a mutation result: " + result.id());
            if (mutation.parentA().equals(mutation.result()) || mutation.parentB().equals(mutation.result())) {
                errors.add("Recipe cycle: " + mutation.result() + " is its own parent");
            }
        }

        for (CannabisStrain strain : strains.values()) {
            if (!strain.foundation() && !mutationResults.contains(strain.id())) {
                errors.add("Non-foundation strain has no acquisition recipe: " + strain.id());
            }
        }

        for (CannabisStrain strain : strains.values()) {
            if (!strain.foundation() && !depth.containsKey(strain.id())) {
                errors.add("Strain sits on a recipe cycle or cannot be bred from foundations: " + strain.id());
            }
        }

        Set<String> reachable = new LinkedHashSet<>();
        strains.values().stream().filter(CannabisStrain::foundation).map(CannabisStrain::id).forEach(reachable::add);
        boolean changed;
        do {
            changed = false;
            for (CannabisMutation mutation : mutations) {
                if (reachable.contains(mutation.parentA()) && reachable.contains(mutation.parentB())) {
                    changed |= reachable.add(mutation.result());
                }
            }
        } while (changed);
        for (String id : strains.keySet()) {
            if (!reachable.contains(id)) errors.add("Unreachable strain: " + id);
        }

        return new CannabisValidationReport(strains.size(), mutations.size(), Set.copyOf(reachable), List.copyOf(errors), List.copyOf(warnings));
    }

    private CannabisStrain blended(CannabisStrain first, CannabisStrain second, CannabisGenetics genetics) {
        return new CannabisStrain(
                genetics.primary() + "_x_" + genetics.secondary(), genetics.displayName(this),
                average(first.growTime(), second.growTime()), average(first.flowerTime(), second.flowerTime()),
                Math.min(first.minHeight(), second.minHeight()), Math.max(first.maxHeight(), second.maxHeight()),
                average(first.yield(), second.yield()), (first.minThc() + second.minThc()) / 2F,
                (first.maxThc() + second.maxThc()) / 2F, first.foliageTint(), second.budTint(),
                Math.floorMod(first.visualVariant() + second.visualVariant(), 3),
                false,
                genetics.consistencyLabel() + " player-bred hybrid line"
        );
    }

    private static int average(int first, int second) {
        return Math.round((first + second) / 2F);
    }

    private String calculateFingerprint() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateInt(digest, NETWORK_SCHEMA_VERSION);
            updateInt(digest, strains.size());
            for (CannabisStrain strain : strains.values()) {
                updateString(digest, strain.id());
                updateString(digest, strain.displayName());
                updateInt(digest, strain.growTime());
                updateInt(digest, strain.flowerTime());
                updateInt(digest, strain.minHeight());
                updateInt(digest, strain.maxHeight());
                updateInt(digest, strain.yield());
                updateInt(digest, Float.floatToRawIntBits(strain.minThc()));
                updateInt(digest, Float.floatToRawIntBits(strain.maxThc()));
                updateString(digest, strain.foliageTint());
                updateString(digest, strain.budTint());
                updateInt(digest, strain.visualVariant());
                digest.update((byte) (strain.foundation() ? 1 : 0));
                updateString(digest, strain.lineageNote());
            }
            updateInt(digest, mutations.size());
            for (CannabisMutation mutation : mutations) {
                String first = mutation.parentA().compareTo(mutation.parentB()) <= 0
                        ? mutation.parentA() : mutation.parentB();
                String second = first.equals(mutation.parentA()) ? mutation.parentB() : mutation.parentA();
                updateString(digest, first);
                updateString(digest, second);
                updateString(digest, mutation.result());
                updateInt(digest, Float.floatToRawIntBits(mutation.chance()));
                updateString(digest, mutation.lineageNote());
            }
            return HexFormat.of().formatHex(digest.digest());
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static void updateInt(MessageDigest digest, int value) {
        digest.update((byte) (value >>> 24));
        digest.update((byte) (value >>> 16));
        digest.update((byte) (value >>> 8));
        digest.update((byte) value);
    }

    private static void updateString(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        updateInt(digest, bytes.length);
        digest.update(bytes);
    }

    private static CannabisCatalog emergencyFallback() {
        return new CannabisCatalog(List.of(emergencyStrain()), List.of(), new ArrayList<>());
    }

    private static CannabisStrain emergencyStrain() {
        return new CannabisStrain(CannabisGenetics.DEFAULT_STRAIN, "Northern Lights #5", 8, 7, 2, 3,
                5, 16, 21, "#6F9855", "#B8D38B", 0, true,
                "Emergency fallback used only when the catalogue cannot load");
    }

    private static final class CatalogFile {
        private List<CannabisStrain> strains = List.of();
        private List<CannabisMutation> mutations = List.of();
    }
}
