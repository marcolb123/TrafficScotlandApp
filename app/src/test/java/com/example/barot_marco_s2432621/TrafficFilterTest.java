package com.example.barot_marco_s2432621;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class TrafficFilterTest {

    private static final double GLASGOW_LAT = 55.8642;
    private static final double GLASGOW_LON = -4.2518;

    private TrafficSituations m8Glasgow;
    private TrafficSituations m8Edinburgh;
    private TrafficSituations a82Works;
    private List<TrafficSituations> all;

    private static TrafficSituations situation(String id, String category, String road, String desc,
                                               String start, double lat, double lon) {
        TrafficSituations s = new TrafficSituations(id, "", desc, road);
        s.setCategory(category);
        s.setStartDate(start);
        s.addCoordinate(lat, lon);
        return s;
    }

    @Before
    public void setUp() {
        m8Glasgow = situation("1", "INCIDENT", "M8", "Queue at J18", "2026-11-21T10:00:00Z", 55.866, -4.271);
        m8Edinburgh = situation("2", "ROADWORKS", "M8", "M8 Hermiston Gait - Closure", "2026-11-20T10:00:00Z", 55.93, -3.30);
        a82Works = situation("3", "ROADWORKS", "A82", "Resurfacing near Loch Lomond", "2026-11-21T08:00:00Z", 56.10, -4.62);
        all = Arrays.asList(a82Works, m8Edinburgh, m8Glasgow);
    }

    @Test
    public void noFiltersShowsIncidentsFirstThenNewest() {
        ArrayList<TrafficSituations> result = TrafficFilter.apply(all, new TrafficFilter.Criteria());
        assertEquals(Arrays.asList(m8Glasgow, a82Works, m8Edinburgh), result);
    }

    @Test
    public void queryMatchesWholeRoadNumbersOnly() {
        TrafficFilter.Criteria c = new TrafficFilter.Criteria();
        c.query = "m8";
        assertEquals(2, TrafficFilter.apply(all, c).size());

        c.query = "M";
        assertEquals(0, TrafficFilter.apply(all, c).size());
    }

    @Test
    public void categoryChipsFilterAndBothOnMeansAll() {
        TrafficFilter.Criteria c = new TrafficFilter.Criteria();
        c.roadworksOnly = true;
        assertEquals(2, TrafficFilter.apply(all, c).size());

        c.incidentsOnly = true;
        assertEquals(3, TrafficFilter.apply(all, c).size());
    }

    @Test
    public void closuresOnly() {
        TrafficFilter.Criteria c = new TrafficFilter.Criteria();
        c.closuresOnly = true;
        assertEquals(Arrays.asList(m8Edinburgh), TrafficFilter.apply(all, c));
    }

    @Test
    public void nearMeFiltersByRadiusAndSortsByDistance() {
        TrafficFilter.Criteria c = new TrafficFilter.Criteria();
        c.centreLat = GLASGOW_LAT;
        c.centreLon = GLASGOW_LON;
        c.radiusKm = 40;
        assertEquals(Arrays.asList(m8Glasgow, a82Works), TrafficFilter.apply(all, c));
    }

    @Test
    public void filtersCombine() {
        TrafficFilter.Criteria c = new TrafficFilter.Criteria();
        c.query = "M8";
        c.centreLat = GLASGOW_LAT;
        c.centreLon = GLASGOW_LON;
        assertEquals(Arrays.asList(m8Glasgow), TrafficFilter.apply(all, c));
    }

    @Test
    public void distanceGlasgowToEdinburghIsAbout67Km() {
        double km = TrafficFilter.distanceKm(GLASGOW_LAT, GLASGOW_LON, 55.9533, -3.1883);
        assertEquals(67, km, 2);
    }

    @Test
    public void roadSuggestionsAreDistinctAndOrdered() {
        TrafficSituations a9 = situation("4", "INCIDENT", "A9", "", "", 56.4, -3.4);
        TrafficSituations m74 = situation("5", "INCIDENT", "M74", "", "", 55.8, -4.1);
        List<String> roads = TrafficFilter.roadSuggestions(Arrays.asList(a82Works, m8Glasgow, a9, m74, m8Edinburgh));
        assertEquals(Arrays.asList("M8", "M74", "A9", "A82"), roads);
    }
}
