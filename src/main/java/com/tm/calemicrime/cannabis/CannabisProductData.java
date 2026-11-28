package com.tm.calemicrime.cannabis;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Optional;

/**
 * Compact commercial identity of harvested cannabis products (fresh bud, fresh/dried leaf, kush).
 *
 * <p>The plant-to-product boundary retains the commercial cultivar and a grade derived from
 * one harvest THC draw, plus a schema marker and leaf provenance. Nothing genetically
 * individual — genome, alleles, exact THC draw, lineage, Breeding Attempts, Consistency — is
 * stored on commercial products, so two products of one cultivar and one grade always share one
 * stack identity within the same potency schema and provenance.</p>
 *
 * <p>A recognized line keeps its catalogue strain id. A player-bred hybrid line has no catalogue
 * cultivar; its commercial cultivar is its sorted anchor pair. Existing short {@code a_x_b}
 * identities are retained; otherwise {@code @a|b} separates arbitrary valid anchor ids, so the
 * genome — and any later lineage or Breeding Attempts history — can never split commercial
 * stacks.</p>
 */
public record CannabisProductData(String strainId, CannabisQuality.Grade grade, int potencyVersion, boolean byproduct) {

    public CannabisProductData(String strainId, CannabisQuality.Grade grade) { this(strainId,grade,1,false); }
    public CannabisProductData(String strainId, CannabisQuality.Grade grade,int version) { this(strainId,grade,version,false); }

    public static final int MAX_STRAIN_ID_LENGTH = 2 * CannabisGenetics.MAX_STRAIN_ID_LENGTH + 2;
    private static final String HYBRID_SEPARATOR = "_x_";
    private static final int MAX_GRADE_LENGTH = 16;

    private static final Codec<RawProduct> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("strain_id").forGetter(RawProduct::strainId),
            Codec.STRING.fieldOf("grade").forGetter(RawProduct::grade),
            Codec.intRange(0,1).optionalFieldOf("potency_version",0).forGetter(RawProduct::potencyVersion),
            Codec.BOOL.optionalFieldOf("byproduct",false).forGetter(RawProduct::byproduct)
    ).apply(instance, RawProduct::new));

    public static final Codec<CannabisProductData> CODEC = RAW_CODEC.comapFlatMap(
            raw -> decode(raw.strainId(), raw.grade(),raw.potencyVersion(),raw.byproduct()),
            data -> new RawProduct(data.strainId(), data.grade().name(),data.potencyVersion(),data.byproduct()));

    public static final StreamCodec<RegistryFriendlyByteBuf, CannabisProductData> STREAM_CODEC = StreamCodec.of(
            (buffer, data) -> {
                ByteBufCodecs.stringUtf8(MAX_STRAIN_ID_LENGTH).encode(buffer, data.strainId());
                ByteBufCodecs.stringUtf8(MAX_GRADE_LENGTH).encode(buffer, data.grade().name());
                buffer.writeByte(data.potencyVersion());
                buffer.writeBoolean(data.byproduct());
            },
            buffer -> {
                String strainId = ByteBufCodecs.stringUtf8(MAX_STRAIN_ID_LENGTH).decode(buffer);
                String grade = ByteBufCodecs.stringUtf8(MAX_GRADE_LENGTH).decode(buffer);
                return decode(strainId, grade,buffer.readUnsignedByte(),buffer.readBoolean())
                        .resultOrPartial(error -> new DecoderException(
                                "Invalid cannabis product data received from the network: " + error))
                        .orElseThrow(() -> new DecoderException(
                                "Invalid cannabis product data received from the network"));
            });

    public CannabisProductData {
        if (grade==null || potencyVersion<0 || potencyVersion>1) throw new IllegalArgumentException("Invalid potency identity");
        if(byproduct && grade!=CannabisQuality.Grade.STANDARD)throw new IllegalArgumentException("Byproducts cannot be premium buds");
        strainId = normalizeIdentifier(strainId);
        String error = identifierError(strainId);
        if (error != null) throw new IllegalArgumentException(error);
    }

    /**
     * Derives the commercial identity of a harvested product from its source line, exactly once:
     * the named cultivar (or legacy hybrid anchor pair) and the central THC band's grade.
     * Authoritative harvesting supplies its single THC draw to the three-argument overload.
     */
    public static CannabisProductData of(CannabisGenetics genetics, CannabisCatalog catalogue) {
        if(genetics==null)throw new IllegalArgumentException("Cannabis source genetics required");
        return of(genetics,catalogue,genetics.phenotype().thcCentral());
    }

    public static CannabisProductData of(CannabisGenetics genetics, CannabisCatalog catalogue, float harvestedThc) {
        if (genetics == null) throw new IllegalArgumentException("Cannabis product source genetics are required");
        if (catalogue == null) throw new IllegalArgumentException("Cannabis product derivation requires the active catalogue");
        String strainId = genetics.hasRecognizedIdentity()
                ? genetics.strainId()
                : hybridStrainId(genetics.primary(), genetics.secondary());
        return new CannabisProductData(strainId, CannabisPotencyGrades.of(harvestedThc));
    }

    /**
     * Commercial cultivar id of a player-bred hybrid line: its two anchors, sorted, so the same
     * cross always yields the same commercial cultivar regardless of which parent planted where.
     */
    public static String hybridStrainId(String primary, String secondary) {
        String first = normalizeIdentifier(primary);
        String second = normalizeIdentifier(secondary);
        if (!validAnchor(first) || !validAnchor(second)) throw new IllegalArgumentException("Invalid hybrid anchors");
        if (first.compareTo(second) > 0) { String swap = first; first = second; second = swap; }
        String legacy = first + HYBRID_SEPARATOR + second;
        if (!first.contains(HYBRID_SEPARATOR) && !second.contains(HYBRID_SEPARATOR)
                && validAnchor(legacy)) return legacy;
        // Neither delimiter is legal in a catalogue ResourceLocation, so this cannot collide
        // with named cultivars or confuse namespaces and separator-containing anchor names.
        return "@" + first + "|" + second;
    }

    public boolean knownIn(CannabisCatalog catalogue, boolean allowHybrid) {
        if (catalogue.find(strainId).isPresent()) return true;
        String[] parts = allowHybrid ? hybridParts() : null;
        return parts != null && catalogue.find(parts[0]).isPresent() && catalogue.find(parts[1]).isPresent();
    }

    /** Named products use their cultivar; hybrids use the same foliage/bud anchors as the catalogue. */
    public int color(CannabisCatalog catalogue, boolean bud) {
        var strain = catalogue.find(strainId);
        if (strain.isPresent()) return bud ? strain.get().budColor() : strain.get().foliageColor();
        String[] parts = hybridParts();
        if (parts != null && catalogue.find(parts[0]).isPresent() && catalogue.find(parts[1]).isPresent()) {
            return bud ? catalogue.find(parts[1]).orElseThrow().budColor()
                    : catalogue.find(parts[0]).orElseThrow().foliageColor();
        }
        return bud ? 0xFFB8D38B : 0xFF77A85A;
    }

    /** Player-facing cultivar name from the active catalogue; unknown ids stay explicit. */
    public String displayName(CannabisCatalog catalogue) {
        if (catalogue != null) {
            Optional<CannabisStrain> strain = catalogue.find(strainId);
            if (strain.isPresent()) return strain.get().displayName();
            String[] parts = hybridParts();
            if (parts != null) {
                Optional<CannabisStrain> first = catalogue.find(parts[0]);
                Optional<CannabisStrain> second = catalogue.find(parts[1]);
                if (first.isPresent() && second.isPresent()) {
                    return first.get().displayName() + " \u00D7 " + second.get().displayName() + " Hybrid Line";
                }
            }
        }
        return "Unknown cannabis strain [" + strainId + "]";
    }

    private static DataResult<CannabisProductData> decode(String rawStrainId, String rawGrade, int version, boolean byproduct) {
        if(version<0 || version>1) return DataResult.error(()->"Unknown cannabis potency version");
        String strainId = normalizeIdentifier(rawStrainId);
        String error = identifierError(strainId);
        if (error != null) return DataResult.error(() -> error);
        DataResult<CannabisQuality.Grade> grade = parseGrade(rawGrade);
        if (grade.isError()) return DataResult.error(() -> "Invalid cannabis product grade: " + rawGrade);
        if(byproduct && grade.result().orElseThrow()!=CannabisQuality.Grade.STANDARD)
            return DataResult.error(()->"Byproducts cannot be premium buds");
        return DataResult.success(new CannabisProductData(strainId, grade.result().orElseThrow(),version,byproduct));
    }

    private static DataResult<CannabisQuality.Grade> parseGrade(String raw) {
        if (raw == null) return DataResult.error(() -> "Cannabis product grade is blank");
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) return DataResult.error(() -> "Cannabis product grade is blank");
        try {
            return DataResult.success(CannabisQuality.Grade.valueOf(normalized));
        }
        catch (IllegalArgumentException ignored) {
            return DataResult.error(() -> "Unknown cannabis product grade: " + raw);
        }
    }

    /** The two anchor ids when this is a hybrid commercial cultivar, else null. */
    @Nullable
    private String[] hybridParts() {
        if (strainId.startsWith("@")) return encodedParts(strainId);
        int index = strainId.indexOf(HYBRID_SEPARATOR);
        if (index <= 0 || index == strainId.length() - HYBRID_SEPARATOR.length()
                || strainId.indexOf(HYBRID_SEPARATOR, index + 1) != -1) {
            return null;
        }
        return new String[]{strainId.substring(0, index), strainId.substring(index + HYBRID_SEPARATOR.length())};
    }

    private static String normalizeIdentifier(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    private static String identifierError(String value) {
        if (value.isEmpty()) return "Cannabis product cultivar identifier is blank";
        if (value.length() > MAX_STRAIN_ID_LENGTH) {
            return "Cannabis product cultivar identifier exceeds " + MAX_STRAIN_ID_LENGTH + " characters";
        }
        if (!validAnchor(value) && encodedParts(value) == null) {
            return "Malformed cannabis product cultivar identifier: " + value;
        }
        return null;
    }

    private static boolean validAnchor(String value) {
        return !value.isEmpty() && value.length() <= CannabisGenetics.MAX_STRAIN_ID_LENGTH
                && ResourceLocation.tryParse(value) != null;
    }

    @Nullable
    private static String[] encodedParts(String value) {
        if (!value.startsWith("@")) return null;
        int split = value.indexOf('|');
        if (split < 2 || value.indexOf('|', split + 1) != -1) return null;
        String first = value.substring(1, split), second = value.substring(split + 1);
        if (!validAnchor(first) || !validAnchor(second)
                || !value.equals(hybridStrainId(first, second))) return null;
        return new String[]{first, second};
    }

    private record RawProduct(String strainId, String grade, int potencyVersion, boolean byproduct) {
    }

    public String potencyLabel() {
        if(byproduct)return "Made from leaves — THC not tested; standard quality";
        return potencyVersion==0 ? "Legacy grade: THC unverified" : CannabisPotencyGrades.range(grade);
    }
}
