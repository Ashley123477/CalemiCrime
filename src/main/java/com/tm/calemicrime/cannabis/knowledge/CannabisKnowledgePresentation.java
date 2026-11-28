package com.tm.calemicrime.cannabis.knowledge;

/** Client-installed, fail-closed tooltip view, without referencing client classes on a server. */
public final class CannabisKnowledgePresentation {
    private static CannabisKnowledgeView view=CannabisKnowledgeView.EMPTY;
    public static CannabisKnowledgeView view(){return view;}
    public static void install(CannabisKnowledgeView snapshot){view=snapshot;}
    public static boolean knows(String a,String b,String result){return view.routes().containsKey(CannabisAttempt.routeKey(a,b,result));}
}
