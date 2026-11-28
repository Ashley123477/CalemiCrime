package com.tm.calemicrime.plots;

/** Bounded, shared browser parameters. Page size is the number of rows the window can show. */
public record PlotsQuery(int page, int pageSize, int tab, String search, String type, int sort) {
    public static final int MAX_ROWS = 16;
    public static final PlotsQuery INITIAL = new PlotsQuery(0, 8, 0, "", "", 0);

    public PlotsQuery {
        if (page < 0 || page > 100000 || pageSize < 1 || pageSize > MAX_ROWS
                || tab < 0 || tab > 3 || sort < 0 || sort > 3
                || search == null || search.length() > 80 || type == null || type.length() > 128) {
            throw new IllegalArgumentException("Invalid plots query");
        }
    }

    public PlotsQuery withPage(int value) {
        return new PlotsQuery(value, pageSize, tab, search, type, sort);
    }
}
