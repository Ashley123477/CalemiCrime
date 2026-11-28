package com.tm.calemicrime.guide;

/** Server reloads never overwrite the client before its authoritative snapshot arrives. */
public final class GuideBookState {
    private volatile GuideBook server = GuideBook.EMPTY;
    private volatile GuideBook client = GuideBook.EMPTY;

    public GuideBook server() { return server; }
    public GuideBook client() { return client; }
    public void installServer(GuideBook book) { server = book; }
    public void installClient(GuideBook book) { client = book; }
    public void resetClient() { client = GuideBook.EMPTY; }
}
