package com.tm.calemicrime.plots;

import com.tm.calemicrime.plots.PlotsOverview.*;
import java.util.*;

/** Pure filtering and paging over a ledger snapshot, without chunk access. */
public final class PlotsBrowser {
    public record Result(int page, int pages, int matched, List<Row> rows, List<Count> counts) {}
    private PlotsBrowser() {}

    /** Banks are discoverable through By type and its explicit Bank filter. */
    public static boolean inScope(Row row, PlotsQuery query) {
        return query.tab()==3 || !row.type().strip().equalsIgnoreCase("Bank")
                || query.type().strip().equalsIgnoreCase("Bank");
    }

    public static Result select(List<Row> all, PlotsQuery query, String dimension, double x, double z) {
        String[] words = query.search().replace(',', ' ').strip().toLowerCase(Locale.ROOT).split("\\s+");
        var searched = all.stream().filter(row -> inScope(row,query)).filter(row -> {
            String text = (row.name() + " " + row.type() + " " + row.dimension() + " " + row.tenant()
                    + " " + row.x() + " " + row.y() + " " + row.z()).toLowerCase(Locale.ROOT);
            return Arrays.stream(words).allMatch(text::contains);
        }).toList();
        Map<String, int[]> counts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (var row : searched) {
            var count = counts.computeIfAbsent(row.type(), ignored -> new int[3]);
            count[0]++;
            if (row.state() == 1) count[1]++;
            if (row.state() == 0) count[2]++;
        }
        if (query.tab() == 3) {
            var types = counts.entrySet().stream()
                    .map(e -> new Count(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2])).toList();
            int pages = Math.max(1, (types.size() + query.pageSize() - 1) / query.pageSize());
            int page = Math.min(query.page(), pages - 1);
            return new Result(page, pages, types.size(), List.of(), List.copyOf(types.subList(
                    page * query.pageSize(), Math.min(types.size(), (page + 1) * query.pageSize()))));
        }
        Comparator<Row> names = Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Row::dimension).thenComparingInt(Row::x).thenComparingInt(Row::y).thenComparingInt(Row::z);
        Comparator<Row> order = switch (query.sort()) {
            case 1 -> Comparator.comparingDouble(row -> row.dimension().equals(dimension)
                    ? Math.hypot(row.x() - x, row.z() - z) : Double.POSITIVE_INFINITY);
            case 2 -> Comparator.comparingLong(Row::cost);
            case 3 -> Comparator.comparingLong(row -> row.state() == 1 ? row.remaining() : Long.MAX_VALUE);
            default -> names;
        };
        var filtered = searched.stream()
                .filter(row -> query.tab() == 0 ? row.mine() : query.tab() == 1 ? row.state() == 0 : row.state() == 1)
                .filter(row -> query.type().isEmpty() || row.type().equalsIgnoreCase(query.type()))
                .sorted(order.thenComparing(names)).toList();
        int pages = Math.max(1, (filtered.size() + query.pageSize() - 1) / query.pageSize());
        int page = Math.min(query.page(), pages - 1);
        return new Result(page, pages, filtered.size(),
                List.copyOf(filtered.subList(page * query.pageSize(), Math.min(filtered.size(), (page + 1) * query.pageSize()))),
                List.of());
    }
}
