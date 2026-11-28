package com.tm.calemicrime.hallucination;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;

/** Only public in-game identity and skin properties are retained. */
public record KnownPlayer(UUID id, String name, String texture, String signature) {
    public static final int MAX_TEXTURE = 4096, MAX_SIGNATURE = 1024;
    public KnownPlayer {
        if (id == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}") || texture == null
                || signature == null || texture.length() > MAX_TEXTURE || signature.length() > MAX_SIGNATURE)
            throw new IllegalArgumentException("Invalid hallucination player profile");
    }
    public static KnownPlayer of(GameProfile profile) {
        Property skin = profile.getProperties().get("textures").stream().findFirst().orElse(null);
        String texture = skin == null ? "" : skin.value();
        String signature = skin == null || skin.signature() == null ? "" : skin.signature();
        if (texture.length() > MAX_TEXTURE || signature.length() > MAX_SIGNATURE) { texture = ""; signature = ""; }
        return new KnownPlayer(profile.getId(), profile.getName(), texture, signature);
    }
    public GameProfile profile() {
        GameProfile profile = new GameProfile(id, name);
        if (!texture.isEmpty()) profile.getProperties().put("textures", signature.isEmpty()
                ? new Property("textures", texture) : new Property("textures", texture, signature));
        return profile;
    }
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag(); tag.putUUID("id",id); tag.putString("name",name);
        tag.putString("texture",texture); tag.putString("signature",signature); return tag;
    }
    public static KnownPlayer load(CompoundTag tag) {
        return new KnownPlayer(tag.getUUID("id"),tag.getString("name"),tag.getString("texture"),tag.getString("signature"));
    }
}
