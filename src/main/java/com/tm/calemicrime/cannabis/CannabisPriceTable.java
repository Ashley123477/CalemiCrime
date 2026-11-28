package com.tm.calemicrime.cannabis;

import com.google.gson.*;
import java.util.*;

/** Immutable domain price interpretation. Currency execution belongs to the economy mod. */
public final class CannabisPriceTable {
    public static final long MAX_UNIT_PRICE=1_000_000_000_000L;
    private final Map<CannabisQuality.Grade,Long> defaults;
    private final Map<String,Map<CannabisQuality.Grade,Long>> strains;
    private final CannabisCatalog catalogue;
    private final int byproductBasisPoints;

    public CannabisPriceTable(CannabisCatalog catalogue,Map<CannabisQuality.Grade,Long> defaults,
                              Map<String,Map<CannabisQuality.Grade,Long>> strains,int byproductBasisPoints) {
        this.catalogue=Objects.requireNonNull(catalogue);this.defaults=validated(defaults,true);
        Map<String,Map<CannabisQuality.Grade,Long>> copy=new HashMap<>();
        if(strains.size()>CannabisCatalog.MAX_STRAINS)throw new IllegalArgumentException("Too many price overrides");
        strains.forEach((id,prices)->{
            if(catalogue.find(id).isEmpty())throw new IllegalArgumentException("Unknown priced strain: "+id);
            copy.put(id,validated(prices,false));
        });
        this.strains=Map.copyOf(copy);
        if(byproductBasisPoints<1 || byproductBasisPoints>10000)throw new IllegalArgumentException("Byproduct basis points must be 1..10000");
        this.byproductBasisPoints=byproductBasisPoints;
    }

    /** Empty means unknown/ineligible identity; no speculative premium or client price is used. */
    public OptionalLong price(CannabisProductData data) {
        return price(data,catalogue);
    }
    /** Retained prices never retain eligibility from an obsolete catalogue. */
    public OptionalLong price(CannabisProductData data,CannabisCatalog activeCatalogue) {
        if(!data.knownIn(activeCatalogue,data.potencyVersion()==0))return OptionalLong.empty();
        long unit=strains.getOrDefault(data.strainId(),Map.of()).getOrDefault(data.grade(),defaults.get(data.grade()));
        if(data.byproduct())unit=Math.max(1,Math.multiplyExact(unit,byproductBasisPoints)/10000);
        return OptionalLong.of(unit);
    }
    private static Map<CannabisQuality.Grade,Long> validated(Map<CannabisQuality.Grade,Long> prices,boolean complete) {
        if(complete && prices.size()!=CannabisQuality.Grade.values().length)throw new IllegalArgumentException("Every default grade needs a price");
        prices.forEach((grade,price)->{
            if(grade==null || price==null || price<1 || price>MAX_UNIT_PRICE)throw new IllegalArgumentException("Invalid cannabis unit price");
        });
        return Map.copyOf(prices);
    }
    public static CannabisPriceTable parse(JsonObject object,CannabisCatalog catalogue) {
        if(!object.has("candidate_prices") || !object.get("candidate_prices").isJsonPrimitive()
                || !object.get("candidate_prices").getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("Specify candidate_prices as true for unbalanced examples or false for operator-balanced prices");
        var defaults=grades(object.getAsJsonObject("defaults"));
        Map<String,Map<CannabisQuality.Grade,Long>> strains=new HashMap<>();
        object.getAsJsonObject("strains").entrySet().forEach(entry->strains.put(entry.getKey(),grades(entry.getValue().getAsJsonObject())));
        int byproduct=object.get("byproduct_basis_points").getAsBigDecimal().intValueExact();
        return new CannabisPriceTable(catalogue,defaults,strains,byproduct);
    }
    private static Map<CannabisQuality.Grade,Long> grades(JsonObject object) {
        Map<CannabisQuality.Grade,Long> prices=new EnumMap<>(CannabisQuality.Grade.class);
        object.entrySet().forEach(entry->prices.put(CannabisQuality.Grade.valueOf(entry.getKey()),entry.getValue().getAsBigDecimal().longValueExact()));
        return prices;
    }
}
