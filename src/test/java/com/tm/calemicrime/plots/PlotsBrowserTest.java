package com.tm.calemicrime.plots;

import com.tm.calemicrime.plots.PlotsOverview.Row;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlotsBrowserTest {
    private static Row row(String name, String type, int x, int state, boolean mine) {
        return new Row(name, type, "minecraft:overworld", x, 64, 0, state == 1 ? "Blue Team" : "", 7200 - x, 1000 - x, 168, state, mine);
    }
    private static PlotsBrowser.Result select(List<Row> rows, PlotsQuery q) {
        return PlotsBrowser.select(rows, q, "minecraft:overworld", 0, 0);
    }

    @Test void banksAreOnlyBrowsableThroughTheirExplicitTypeAndKeepTheirRealCounts() {
        var bank=row("Vault", "Bank",0,0,false);
        var rented=row("Rented vault", "bAnK",1,1,true);
        var shop=row("Bank Street Shop", "Commercial",2,0,false);
        var rows=List.of(bank,rented,shop);
        var available=select(rows,new PlotsQuery(99,1,1,"","",0));
        assertEquals(List.of(shop),available.rows());assertEquals(1,available.matched());
        assertEquals(1,available.pages());assertEquals(0,available.page());
        assertTrue(select(rows,new PlotsQuery(0,4,1,"vault","",0)).rows().isEmpty());
        assertTrue(select(rows,new PlotsQuery(0,4,0,"","",0)).rows().isEmpty());
        assertTrue(select(rows,new PlotsQuery(0,4,2,"","",0)).rows().isEmpty());
        var types=select(rows,new PlotsQuery(0,4,3,"","",0));
        var count=types.counts().stream().filter(c->c.type().equalsIgnoreCase("Bank")).findFirst().orElseThrow();
        assertEquals(2,count.total());assertEquals(1,count.available());assertEquals(1,count.rented());
        assertEquals(List.of(bank),select(rows,new PlotsQuery(0,4,1,"","bank",0)).rows());
        assertEquals(List.of(rented),select(rows,new PlotsQuery(0,4,2,"","Bank",0)).rows());
        assertEquals(List.of(rented),select(rows,new PlotsQuery(0,4,0,"","Bank",0)).rows());
    }

    @Test void everyPlotIsReachableExactlyOnceAtEverySupportedWindowSize() {
        var rows = IntStream.range(0, 517).mapToObj(i -> row("Plot " + i, "Commercial", i, 0, false)).toList();
        for (int size = 1; size <= PlotsQuery.MAX_ROWS; size++) {
            Set<Row> seen = new HashSet<>();
            int pages = (517 + size - 1) / size;
            for (int page = 0; page < pages; page++) {
                var result = select(rows, new PlotsQuery(page, size, 1, "", "", 0));
                assertEquals(pages, result.pages()); assertEquals(517, result.matched());
                assertTrue(result.rows().size() <= size);
                for (var r : result.rows()) assertTrue(seen.add(r), "Plot repeated between pages");
            }
            assertEquals(new HashSet<>(rows), seen);
        }
    }

    @Test void shrunkAndEmptyResultsClampToAValidPage() {
        var one = List.of(row("House", "Residential", 2, 0, false));
        var result = select(one, new PlotsQuery(65, 4, 1, "", "", 0));
        assertEquals(0, result.page()); assertEquals(1, result.pages()); assertEquals(one, result.rows());
        result = select(one, new PlotsQuery(65, 4, 0, "", "", 0));
        assertEquals(0, result.page()); assertEquals(1, result.pages()); assertEquals(0, result.matched()); assertTrue(result.rows().isEmpty());
    }

    @Test void searchSupportsWordsInAnyOrderAndCoordinatesWhileKeepingExactTypeFilter() {
        var house = row("House", "Residential", -138, 1, true);
        var rows = List.of(house, row("Shop", "Commercial", 7, 0, false), row("Other", "Residential Annex", 8, 0, false));
        var result = select(rows, new PlotsQuery(0, 4, 0, "  BLUE  -138 overworld ", "residential", 0));
        assertEquals(List.of(house), result.rows());
        assertEquals(1, select(rows, new PlotsQuery(0, 4, 3, "BLUE -138 overworld", "", 0)).counts().size());
        assertEquals(List.of(house), select(rows, new PlotsQuery(0, 4, 0, "-138, 64, 0", "", 0)).rows());
        assertEquals(List.of(house), select(rows, new PlotsQuery(0, 4, 2, "", "Residential", 0)).rows());
        assertTrue(select(rows, new PlotsQuery(0, 4, 1, "", "Residential", 0)).rows().isEmpty());
    }

    @Test void typeCountsRespectSearchAcrossAllRentalTabsAndExcludeUnavailableFromAvailability() {
        var rows = List.of(row("City House", "Residential", 0, 1, true), row("City Shop", "Commercial", 1, 0, false),
                row("City Broken", "Commercial", 2, 3, false), row("Country House", "Residential", 3, 0, false));
        var result = select(rows, new PlotsQuery(0, 4, 0, "city", "Residential", 0));
        assertEquals(1, result.matched());
        result = select(rows, new PlotsQuery(0, 4, 3, "city", "Residential", 0));
        assertEquals(2, result.matched()); // Type counts ignore the exact rental filter.
        var commercial = result.counts().stream().filter(c -> c.type().equals("Commercial")).findFirst().orElseThrow();
        assertEquals(2, commercial.total()); assertEquals(1, commercial.available()); assertEquals(0, commercial.rented());
    }

    @Test void nearestSortPutsOtherDimensionsLastAndRentAndExpirySortWork() {
        var near = row("Z Near", "Commercial", 3, 1, true);
        var far = row("A Far", "Commercial", 90, 1, false);
        var other = new Row("Other", "Commercial", "minecraft:the_nether", 0, 64, 0, "Team", 1, 1, 168, 1, false);
        var rows = List.of(far, other, near);
        assertEquals(List.of(near, far, other), select(rows, new PlotsQuery(0, 4, 2, "", "", 1)).rows());
        assertEquals(List.of(other, far, near), select(rows, new PlotsQuery(0, 4, 2, "", "", 2)).rows());
        assertEquals(List.of(other, far, near), select(rows, new PlotsQuery(0, 4, 2, "", "", 3)).rows());
    }

    @Test void invalidNetworkQueryBoundsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 0, 0, "", "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 17, 0, "", "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(-1, 4, 0, "", "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 4, 4, "", "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 4, 0, "x".repeat(81), "", 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 4, 0, "", "x".repeat(129), 0));
        assertThrows(IllegalArgumentException.class, () -> new PlotsQuery(0, 4, 0, "", "", 4));
    }

    @Test void everyTypeIsReachableExactlyOnceBeyondSixtyFourAtEveryWindowSize() {
        var rows = IntStream.range(0, 517).mapToObj(i -> row("Plot " + i, String.format("Type %03d", i), i, 0, false)).toList();
        for (int size = 1; size <= PlotsQuery.MAX_ROWS; size++) {
            Set<String> seen = new HashSet<>();
            int pages = (rows.size() + size - 1) / size;
            for (int page = 0; page < pages; page++) {
                var result = select(rows, new PlotsQuery(page, size, 3, "", "", 0));
                assertEquals(pages, result.pages()); assertEquals(517, result.matched());
                assertTrue(result.rows().isEmpty()); assertTrue(result.counts().size() <= size);
                for (var type : result.counts()) {
                    assertTrue(seen.add(type.type()), "Type repeated between pages");
                    var selected = select(rows, new PlotsQuery(0, size, 1, "", type.type(), 0));
                    assertEquals(1, selected.matched()); assertEquals(type.type(), selected.rows().getFirst().type());
                }
            }
            assertEquals(517, seen.size());
        }
    }

    @Test void typePagesClampAfterSearchOrRemovalAndGroupCaseInsensitively() {
        var rows = List.of(row("City A", "Shop", 0, 0, false), row("City B", "sHOP", 1, 1, true),
                row("Country", "House", 2, 3, false));
        var result = select(rows, new PlotsQuery(99, 1, 3, "city", "House", 0));
        assertEquals(0, result.page()); assertEquals(1, result.pages()); assertEquals(1, result.matched());
        var type = result.counts().getFirst();
        assertEquals(2, type.total()); assertEquals(1, type.rented()); assertEquals(1, type.available());
        result = select(rows, new PlotsQuery(99, 1, 3, "missing", "", 0));
        assertEquals(0, result.page()); assertEquals(1, result.pages()); assertEquals(0, result.matched());
        assertTrue(result.counts().isEmpty());
    }
}
