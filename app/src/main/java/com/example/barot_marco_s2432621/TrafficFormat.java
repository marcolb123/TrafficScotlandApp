package com.example.barot_marco_s2432621;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns raw DATEX II values into short, human-readable text.
 * Pure Java (no Android classes) so it can be unit tested on the JVM.
 */
public final class TrafficFormat {

    private TrafficFormat() {}

    public enum RoadKind { MOTORWAY, PRIMARY, OTHER }

    /** A UK road number such as "M8" or "A82", plus the sign style it uses. */
    public static final class RoadBadge {
        public final String text;
        public final RoadKind kind;

        RoadBadge(String text, RoadKind kind) {
            this.text = text;
            this.kind = kind;
        }
    }

    private static final Pattern ROAD_PATTERN =
            Pattern.compile("\\b([MAB])(\\d{1,4})(\\(M\\))?(?![\\w(])", Pattern.CASE_INSENSITIVE);

    private static final DateTimeFormatter DAY_TIME =
            DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.UK);
    private static final DateTimeFormatter FULL_DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK);

    /** First road number found in the road name, then in the description; null if none. */
    public static RoadBadge roadBadge(String roadName, String description) {
        RoadBadge badge = findRoad(roadName);
        return badge != null ? badge : findRoad(description);
    }

    private static RoadBadge findRoad(String text) {
        if (text == null || text.isEmpty()) return null;
        Matcher m = ROAD_PATTERN.matcher(text);
        if (!m.find()) return null;
        String letter = m.group(1).toUpperCase(Locale.ROOT);
        boolean motorwayStandard = m.group(3) != null;
        String label = letter + m.group(2) + (motorwayStandard ? "(M)" : "");
        RoadKind kind;
        if (letter.equals("M") || motorwayStandard) {
            kind = RoadKind.MOTORWAY;
        } else if (letter.equals("A")) {
            kind = RoadKind.PRIMARY;
        } else {
            kind = RoadKind.OTHER;
        }
        return new RoadBadge(label, kind);
    }

    /** "AbnormalTraffic" becomes "Slow traffic", and so on. */
    public static String prettyType(String type, String category) {
        if (type == null || type.trim().isEmpty()) {
            return "ROADWORKS".equals(category) ? "Roadworks" : "Traffic incident";
        }
        switch (type) {
            case "AbnormalTraffic": return "Slow traffic";
            case "Accident": return "Accident";
            case "MaintenanceWorks": return "Roadworks";
            case "ConstructionWorks": return "Construction works";
            case "RoadOrCarriagewayOrLaneManagement": return "Road management";
            case "VehicleObstruction": return "Vehicle obstruction";
            case "GeneralObstruction": return "Obstruction";
            case "AnimalPresenceObstruction": return "Animals on road";
            case "PoorEnvironmentConditions": return "Poor conditions";
            case "WeatherRelatedRoadConditions": return "Weather conditions";
            case "PublicEvent": return "Event";
            default: return sentenceCase(type);
        }
    }

    /** "eastBound" becomes "Eastbound"; unknown values become "". */
    public static String direction(String raw) {
        if (raw == null) return "";
        switch (raw) {
            case "northBound": return "Northbound";
            case "southBound": return "Southbound";
            case "eastBound": return "Eastbound";
            case "westBound": return "Westbound";
            case "clockwise": return "Clockwise";
            case "anticlockwise": return "Anticlockwise";
            case "bothWays":
            case "allDirections": return "Both directions";
            default: return "";
        }
    }

    /** "numberOfLanesRestricted: 2" becomes "2 lanes restricted". Returns "" if nothing useful. */
    public static String impact(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        int colon = raw.indexOf(':');
        if (colon < 0) return sentenceCase(raw.trim());

        String key = raw.substring(0, colon).trim();
        String value = raw.substring(colon + 1).trim();
        Integer count = parseInt(value);

        switch (key) {
            case "numberOfLanesRestricted":
                if (count == null) break;
                return count + (count == 1 ? " lane restricted" : " lanes restricted");
            case "numberOfOperationalLanes":
                if (count == null) break;
                if (count == 0) return "Road closed";
                return count + (count == 1 ? " lane open" : " lanes open");
            case "capacityRemaining":
                try {
                    return Math.round(Double.parseDouble(value)) + "% capacity";
                } catch (NumberFormatException e) {
                    break;
                }
            case "delayTimeValue":
                try {
                    long minutes = Math.round(Double.parseDouble(value) / 60.0);
                    return minutes + " min delay";
                } catch (NumberFormatException e) {
                    break;
                }
            case "trafficConstrictionType":
            case "trafficStatus":
            case "impactOnTraffic":
            case "delays":
                return sentenceCase(value);
            default:
                break;
        }
        return sentenceCase(key) + ": " + value;
    }

    /** True when the situation closes the road or a slip road. */
    public static boolean isClosure(TrafficSituations s) {
        String impact = s.getImpact();
        if (impact != null && impact.replace(" ", "").equals("numberOfOperationalLanes:0")) {
            return true;
        }
        String text = (s.getDescription() == null ? "" : s.getDescription()).toLowerCase(Locale.ROOT);
        return text.matches("(?s).*\\b(closed|closure|closures)\\b.*");
    }

    /** e.g. "Started 2 h ago · Ends in 3 days". Empty if there is no start time. */
    public static String timeline(String start, String end, OffsetDateTime now) {
        OffsetDateTime startTime = parse(start);
        OffsetDateTime endTime = parse(end);
        StringBuilder sb = new StringBuilder();

        if (startTime != null) {
            if (startTime.isAfter(now)) {
                sb.append("Starts in ").append(span(Duration.between(now, startTime)));
            } else {
                Duration ago = Duration.between(startTime, now);
                sb.append(ago.toMinutes() < 1 ? "Started just now" : "Started " + span(ago) + " ago");
            }
        }

        if (endTime != null) {
            if (sb.length() > 0) sb.append(" · ");
            if (endTime.isBefore(now)) {
                sb.append("Ended ").append(span(Duration.between(endTime, now))).append(" ago");
            } else if (Duration.between(now, endTime).toDays() >= 14) {
                sb.append("Until ").append(endTime.format(FULL_DATE));
            } else {
                sb.append("Ends in ").append(span(Duration.between(now, endTime)));
            }
        }
        return sb.toString();
    }

    /** Full local date and time, e.g. "Sat 21 Nov, 14:06"; falls back to the raw text. */
    public static String dateTime(String raw) {
        OffsetDateTime t = parse(raw);
        if (t == null) return raw == null || raw.isEmpty() ? "" : raw;
        return t.format(DAY_TIME);
    }

    /** Compact length of time: "5 min", "3 h", "2 days", "3 weeks", "4 months", "2 years". */
    public static String span(Duration d) {
        long minutes = Math.max(0, d.toMinutes());
        if (minutes < 60) return Math.max(1, minutes) + " min";
        long hours = minutes / 60;
        if (hours < 24) return hours + " h";
        long days = hours / 24;
        if (days < 14) return days + (days == 1 ? " day" : " days");
        if (days < 60) return (days / 7) + " weeks";
        if (days < 730) return (days / 30) + " months";
        return (days / 365) + " years";
    }

    /** "Updated 5 min ago" style freshness text. */
    public static String updatedAgo(long updatedAtMillis, long nowMillis) {
        if (updatedAtMillis <= 0) return "";
        Duration d = Duration.ofMillis(Math.max(0, nowMillis - updatedAtMillis));
        if (d.toMinutes() < 1) return "Updated just now";
        return "Updated " + span(d) + " ago";
    }

    /** "4.2 km" under 10 km, "23 km" above. */
    public static String distance(double km) {
        if (km < 10) return String.format(Locale.UK, "%.1f km", km);
        return Math.round(km) + " km";
    }

    static OffsetDateTime parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return OffsetDateTime.parse(raw.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer parseInt(String value) {
        try {
            return (int) Math.round(Double.parseDouble(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "carriagewayPartiallyObstructed" becomes "Carriageway partially obstructed". */
    static String sentenceCase(String camel) {
        String spaced = camel.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT).trim();
        if (spaced.isEmpty()) return spaced;
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
