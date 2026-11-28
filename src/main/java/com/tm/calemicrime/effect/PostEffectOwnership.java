package com.tm.calemicrime.effect;

public final class PostEffectOwnership<T> {
    private T owned;
    private String name;

    public boolean owns(T current) { return owned != null && owned == current; }

    public boolean needsInstall(String desired, T current) {
        return current == null || owns(current) && !desired.equals(name);
    }

    public void installed(String name, T effect) { this.name = name; this.owned = effect; }

    public void forget() { owned = null; name = null; }
}
