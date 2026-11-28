package com.tm.calemicrime.guide;

public final class GuideBookState {
    private volatile GuideBook server = GuideBook.EMPTY;
    private volatile GuideBook client = GuideBook.EMPTY;

    public GuideBook server() { return server; }
    public GuideBook client() { return client; }
    public void installServer(GuideBook book) { server = book; }
    public void installClient(GuideBook book) { client = book; }
    public void resetClient() { client = GuideBook.EMPTY; }
}
