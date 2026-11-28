package com.tm.calemicrime.effect;

/** Identity-based ownership: a shader with the same name installed elsewhere is still unowned. */
public final class PostEffectOwnership<T> {
    private T owned;
    private String name;

    public boolean owns(T current) { return owned != null && owned == current; }

    public boolean needsInstall(String desired, T current) {
        // Respect a spectator/mod effect already present, including one that replaced our effect.
        return current == null || owns(current) && !desired.equals(name);
    }

    public void installed(String name, T effect) { this.name = name; this.owned = effect; }

    public void forget() { owned = null; name = null; }
}
