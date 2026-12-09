package com.example.barot_marco_s2432621;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

/** Shared visual styling for a situation: colours, icon and road badge. Used by list, map and details. */
public final class SituationStyle {

    private SituationStyle() {}

    public static boolean isIncident(TrafficSituations s) {
        return "INCIDENT".equals(s.getCategory());
    }

    @ColorInt
    public static int accent(Context c, TrafficSituations s) {
        return ContextCompat.getColor(c, isIncident(s) ? R.color.incident : R.color.roadworks);
    }

    @ColorInt
    public static int container(Context c, TrafficSituations s) {
        return ContextCompat.getColor(c, isIncident(s) ? R.color.incident_container : R.color.roadworks_container);
    }

    @ColorInt
    public static int onContainer(Context c, TrafficSituations s) {
        return ContextCompat.getColor(c, isIncident(s) ? R.color.on_incident_container : R.color.on_roadworks_container);
    }

    @DrawableRes
    public static int icon(TrafficSituations s) {
        String type = s.getType() == null ? "" : s.getType();
        if (type.contains("Accident")) return R.drawable.ic_car_crash;
        if (type.contains("Obstruction")) return R.drawable.ic_warning;
        if (TrafficFormat.isClosure(s) || type.contains("Management")) return R.drawable.ic_block;
        if (!isIncident(s) || type.contains("Works")) return R.drawable.ic_construction;
        return R.drawable.ic_traffic;
    }

    public static String categoryLabel(Context c, TrafficSituations s) {
        return c.getString(isIncident(s) ? R.string.legend_incident : R.string.legend_roadworks);
    }

    /** "M8 J18 Charing Cross · Eastbound", falling back to the road name. */
    public static String locationLine(TrafficSituations s) {
        String place = s.getLocationName();
        if (place == null || place.isEmpty()) {
            String road = s.getRoadName();
            place = road == null || road.equals("Not available") ? "" : road;
        }
        String direction = TrafficFormat.direction(s.getDirection());
        if (place.isEmpty()) return direction;
        if (direction.isEmpty()) return place;
        return place + " · " + direction;
    }

    /** Styles a TextView as a UK road sign badge, or hides it when there is no road number. */
    public static void bindRoadBadge(TextView view, TrafficSituations s) {
        TrafficFormat.RoadBadge badge = TrafficFormat.roadBadge(s.getRoadName(), s.getDescription());
        if (badge == null) {
            view.setVisibility(View.GONE);
            return;
        }
        Context c = view.getContext();
        view.setVisibility(View.VISIBLE);
        view.setText(badge.text);
        view.setContentDescription(c.getString(R.string.road_badge_description, badge.text));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 6));
        switch (badge.kind) {
            case MOTORWAY:
                bg.setColor(ContextCompat.getColor(c, R.color.sign_motorway));
                view.setTextColor(Color.WHITE);
                break;
            case PRIMARY:
                bg.setColor(ContextCompat.getColor(c, R.color.sign_primary));
                view.setTextColor(ContextCompat.getColor(c, R.color.sign_primary_text));
                break;
            default:
                // Non-primary routes: white sign with a black border, inverted in dark mode
                int surface = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerLowest);
                int onSurface = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnSurface);
                bg.setColor(surface);
                bg.setStroke((int) dp(c, 1.5f), onSurface);
                view.setTextColor(onSurface);
                break;
        }
        view.setBackground(bg);
    }

    public static float dp(Context c, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics());
    }
}
