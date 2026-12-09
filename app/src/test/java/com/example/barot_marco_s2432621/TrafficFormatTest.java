package com.example.barot_marco_s2432621;

import org.junit.Test;

import java.time.Duration;
import java.time.OffsetDateTime;

import static org.junit.Assert.*;

public class TrafficFormatTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-21T14:00:00Z");

    @Test
    public void roadBadgeDetectsMotorwayPrimaryAndOther() {
        assertEquals("M8", TrafficFormat.roadBadge("M8", null).text);
        assertEquals(TrafficFormat.RoadKind.MOTORWAY, TrafficFormat.roadBadge("M8", null).kind);
        assertEquals(TrafficFormat.RoadKind.PRIMARY, TrafficFormat.roadBadge("A82", null).kind);
        assertEquals(TrafficFormat.RoadKind.OTHER, TrafficFormat.roadBadge("B7078", null).kind);

        TrafficFormat.RoadBadge aM = TrafficFormat.roadBadge("A74(M)", null);
        assertEquals("A74(M)", aM.text);
        assertEquals(TrafficFormat.RoadKind.MOTORWAY, aM.kind);
    }

    @Test
    public void roadBadgeFallsBackToDescription() {
        TrafficFormat.RoadBadge badge = TrafficFormat.roadBadge("", "Closure on the a9 near Perth");
        assertNotNull(badge);
        assertEquals("A9", badge.text);
        assertNull(TrafficFormat.roadBadge("Not available", "Queue near the bridge"));
    }

    @Test
    public void impactIsReadable() {
        assertEquals("2 lanes restricted", TrafficFormat.impact("numberOfLanesRestricted: 2"));
        assertEquals("1 lane restricted", TrafficFormat.impact("numberOfLanesRestricted: 1"));
        assertEquals("Road closed", TrafficFormat.impact("numberOfOperationalLanes: 0"));
        assertEquals("2 lanes open", TrafficFormat.impact("numberOfOperationalLanes: 2"));
        assertEquals("15 min delay", TrafficFormat.impact("delayTimeValue: 900"));
        assertEquals("Carriageway blocked", TrafficFormat.impact("trafficConstrictionType: carriagewayBlocked"));
        assertEquals("", TrafficFormat.impact(null));
    }

    @Test
    public void prettyTypeAndDirection() {
        assertEquals("Slow traffic", TrafficFormat.prettyType("AbnormalTraffic", "INCIDENT"));
        assertEquals("Roadworks", TrafficFormat.prettyType("", "ROADWORKS"));
        assertEquals("Some new type", TrafficFormat.prettyType("SomeNewType", "INCIDENT"));
        assertEquals("Eastbound", TrafficFormat.direction("eastBound"));
        assertEquals("", TrafficFormat.direction("unknown"));
    }

    @Test
    public void spanUsesSensibleUnits() {
        assertEquals("1 min", TrafficFormat.span(Duration.ofSeconds(20)));
        assertEquals("45 min", TrafficFormat.span(Duration.ofMinutes(45)));
        assertEquals("3 h", TrafficFormat.span(Duration.ofMinutes(200)));
        assertEquals("1 day", TrafficFormat.span(Duration.ofHours(30)));
        assertEquals("3 weeks", TrafficFormat.span(Duration.ofDays(21)));
        assertEquals("4 months", TrafficFormat.span(Duration.ofDays(125)));
        assertEquals("2 years", TrafficFormat.span(Duration.ofDays(800)));
    }

    @Test
    public void timelineDescribesStartAndEnd() {
        assertEquals("Started 2 h ago · Ends in 3 h",
                TrafficFormat.timeline("2026-11-21T12:00:00Z", "2026-11-21T17:00:00Z", NOW));
        assertEquals("Starts in 1 day",
                TrafficFormat.timeline("2026-11-22T15:00:00Z", null, NOW));
        assertEquals("Started 3 days ago · Until 31 Dec 2027",
                TrafficFormat.timeline("2026-11-18T14:00:00Z", "2027-12-31T23:59:00Z", NOW));
        assertEquals("Ended 1 h ago",
                TrafficFormat.timeline(null, "2026-11-21T13:00:00Z", NOW));
        assertEquals("", TrafficFormat.timeline("not a date", "", NOW));
    }

    @Test
    public void closureDetection() {
        TrafficSituations closed = new TrafficSituations("1", "", "M8 WB Woodside - Closure", "M8");
        TrafficSituations lanes = new TrafficSituations("2", "", "2 lanes restricted", "M8");
        TrafficSituations noLanes = new TrafficSituations("3", "", "Bridge works", "A6091");
        noLanes.setImpact("numberOfOperationalLanes: 0");

        assertTrue(TrafficFormat.isClosure(closed));
        assertFalse(TrafficFormat.isClosure(lanes));
        assertTrue(TrafficFormat.isClosure(noLanes));
    }

    @Test
    public void updatedAgoAndDistance() {
        assertEquals("Updated just now", TrafficFormat.updatedAgo(1_000, 20_000));
        assertEquals("Updated 5 min ago", TrafficFormat.updatedAgo(0 + 1, 5 * 60_000 + 1));
        assertEquals("", TrafficFormat.updatedAgo(0, 5_000));
        assertEquals("4.2 km", TrafficFormat.distance(4.24));
        assertEquals("23 km", TrafficFormat.distance(23.4));
    }
}
