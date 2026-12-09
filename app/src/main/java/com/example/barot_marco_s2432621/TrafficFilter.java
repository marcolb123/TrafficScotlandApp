package com.example.barot_marco_s2432621;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Filtering, sorting and distance maths for traffic situations.
 * Pure Java (no Android classes) so it can be unit tested on the JVM.
 */
public final class TrafficFilter {

    private TrafficFilter() {}

    public static final double DEFAULT_RADIUS_KM = 25.0;

    /** The active filters. An unchecked category chip means "no filter on category". */
    public static final class Criteria {
        public String query = "";
        public boolean incidentsOnly;
        public boolean roadworksOnly;
        public boolean closuresOnly;
        /** Centre for "Near me"; null when the distance filter is off. */
        public Double centreLat;
        public Double centreLon;
        public double radiusKm = DEFAULT_RADIUS_KM;

        public boolean hasCentre() {
            return centreLat != null && centreLon != null;
        }

        public boolean isActive() {
            return !query.trim().isEmpty() || incidentsOnly || roadworksOnly || closuresOnly || hasCentre();
        }
    }

    /**
     * Returns the situations that pass every active filter.
     * Sorted by distance when a centre is set, otherwise incidents first and newest first.
     */
    public static ArrayList<TrafficSituations> apply(List<TrafficSituations> all, Criteria c) {
        ArrayList<TrafficSituations> results = new ArrayList<>();
        if (all == null) return results;

        String query = c.query.trim().toUpperCase(Locale.ROOT);
        Pattern pattern = query.isEmpty() ? null
                : Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(query) + "(?![A-Z0-9])");

        // Both category chips on is the same as neither: show everything
        boolean filterCategory = c.incidentsOnly != c.roadworksOnly;

        Map<TrafficSituations, Double> distances = new HashMap<>();
        for (TrafficSituations s : all) {
            if (filterCategory) {
                String wanted = c.incidentsOnly ? "INCIDENT" : "ROADWORKS";
                if (!wanted.equals(s.getCategory())) continue;
            }
            if (c.closuresOnly && !TrafficFormat.isClosure(s)) continue;
            if (pattern != null && !matches(pattern, s)) continue;
            if (c.hasCentre()) {
                if (Double.isNaN(s.getLatitude()) || Double.isNaN(s.getLongitude())) continue;
                double km = distanceKm(c.centreLat, c.centreLon, s.getLatitude(), s.getLongitude());
                if (km > c.radiusKm) continue;
                distances.put(s, km);
            }
            results.add(s);
        }

        if (c.hasCentre()) {
            results.sort(Comparator.comparingDouble(distances::get));
        } else {
            Map<TrafficSituations, Long> starts = new HashMap<>();
            for (TrafficSituations s : results) {
                OffsetDateTime t = TrafficFormat.parse(s.getStartDate());
                starts.put(s, t == null ? Long.MIN_VALUE : t.toEpochSecond());
            }
            results.sort(Comparator
                    .comparing((TrafficSituations s) -> "INCIDENT".equals(s.getCategory()) ? 0 : 1)
                    .thenComparing(starts::get, Comparator.reverseOrder()));
        }
        return results;
    }

    private static boolean matches(Pattern pattern, TrafficSituations s) {
        return find(pattern, s.getRoadName())
                || find(pattern, s.getDescription())
                || find(pattern, s.getLocationName());
    }

    private static boolean find(Pattern pattern, String text) {
        return text != null && pattern.matcher(text.toUpperCase(Locale.ROOT)).find();
    }

    /** Great-circle distance in kilometres (haversine formula). */
    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusKm = 6371.0088;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * earthRadiusKm * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** Distinct road numbers in the data, motorways first, then A and B roads, in numeric order. */
    public static ArrayList<String> roadSuggestions(List<TrafficSituations> all) {
        TreeSet<String> roads = new TreeSet<>(Comparator
                .comparing((String r) -> "MAB".indexOf(r.charAt(0)))
                .thenComparingInt(TrafficFilter::roadNumber)
                .thenComparing(Comparator.naturalOrder()));
        if (all != null) {
            for (TrafficSituations s : all) {
                TrafficFormat.RoadBadge badge = TrafficFormat.roadBadge(s.getRoadName(), s.getDescription());
                if (badge != null) roads.add(badge.text);
            }
        }
        return new ArrayList<>(roads);
    }

    private static int roadNumber(String road) {
        StringBuilder digits = new StringBuilder();
        for (int i = 1; i < road.length() && Character.isDigit(road.charAt(i)); i++) {
            digits.append(road.charAt(i));
        }
        return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
    }
}
