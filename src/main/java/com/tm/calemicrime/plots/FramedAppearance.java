package com.tm.calemicrime.plots;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;

/** Explicit visual allowlist, shared by saved-chunk and loaded-block paths. Never forwards raw BE data. */
public final class FramedAppearance {
    public static final int MAX_ENTRIES=65536;
    private FramedAppearance() {}
    public static CompoundTag clean(CompoundTag source) {
        var out=new CompoundTag();
        for(String key:new String[]{"camo","camo_two"}) {
            if(!source.contains(key,Tag.TAG_COMPOUND))continue;
            var material=source.getCompound(key);
            if(!material.getString("type").equals("framedblocks:block"))continue;
            var state=material.getCompound("state");String name=state.getString("Name");
            if(name.length()>128 || ResourceLocation.tryParse(name)==null)continue;
            var cleanedState=new CompoundTag();cleanedState.putString("Name",name);
            var properties=new CompoundTag();var original=state.getCompound("Properties");
            if(original.size()>32)throw new IllegalArgumentException("Too many material properties");
            for(String property:original.getAllKeys()) {
                String value=original.getString(property);
                if(property.length()>64 || value.length()>128 || !original.contains(property,Tag.TAG_STRING))throw new IllegalArgumentException("Invalid material property");
                properties.putString(property,value);
            }
            if(!properties.isEmpty())cleanedState.put("Properties",properties);
            var camo=new CompoundTag();camo.putString("type","framedblocks:block");camo.put("state",cleanedState);out.put(key,camo);
        }
        for(String key:new String[]{"glowing","intangible","reinforced"})if(source.contains(key))out.putBoolean(key,source.getBoolean(key));
        // Collapsible/adjustable shapes and potted flowers have visual settings beyond their block state.
        if(source.contains("offsets",Tag.TAG_ANY_NUMERIC))out.putLong("offsets",source.getLong("offsets"));
        if(source.contains("flower",Tag.TAG_STRING)) {
            String flower=source.getString("flower");if(flower.length()<=128 && ResourceLocation.tryParse(flower)!=null)out.putString("flower",flower);
        }
        out.putByte("updated",(byte)3);
        return out;
    }
}
