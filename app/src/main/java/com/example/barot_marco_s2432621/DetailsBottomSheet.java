package com.example.barot_marco_s2432621;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/** Full details for one situation, opened from the list or the map. */
public class DetailsBottomSheet extends BottomSheetDialogFragment {

    private static final String TAG = "details";
    private static final String ARG_SITUATION = "situation";

    private MapView miniMap;

    public static void show(FragmentManager fm, TrafficSituations situation) {
        if (fm.findFragmentByTag(TAG) != null) return; // ignore double taps
        DetailsBottomSheet sheet = new DetailsBottomSheet();
        Bundle args = new Bundle();
        args.putSerializable(ARG_SITUATION, situation);
        sheet.setArguments(args);
        sheet.show(fm, TAG);
    }

    @SuppressWarnings("deprecation")
    private TrafficSituations situation() {
        Bundle args = requireArguments();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return args.getSerializable(ARG_SITUATION, TrafficSituations.class);
        }
        return (TrafficSituations) args.getSerializable(ARG_SITUATION);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_details, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        TrafficSituations s = situation();
        Context c = requireContext();

        SituationStyle.bindRoadBadge(view.findViewById(R.id.roadBadge), s);
        ((TextView) view.findViewById(R.id.typeText)).setText(TrafficFormat.prettyType(s.getType(), s.getCategory()));

        TextView category = view.findViewById(R.id.categoryPill);
        category.setText(SituationStyle.categoryLabel(c, s));
        category.setBackgroundTintList(ColorStateList.valueOf(SituationStyle.container(c, s)));
        category.setTextColor(SituationStyle.onContainer(c, s));

        TextView location = view.findViewById(R.id.locationText);
        String locationLine = SituationStyle.locationLine(s);
        location.setText(locationLine);
        location.setVisibility(locationLine.isEmpty() ? View.GONE : View.VISIBLE);

        TextView description = view.findViewById(R.id.descriptionText);
        String desc = s.getDescription() == null ? "" : s.getDescription();
        description.setText(desc);
        description.setVisibility(desc.isEmpty() ? View.GONE : View.VISIBLE);

        LinearLayout facts = view.findViewById(R.id.factsContainer);
        addFact(facts, getString(R.string.details_impact), TrafficFormat.impact(s.getImpact()));
        addFact(facts, getString(R.string.details_started), withRelative(s.getStartDate()));
        addFact(facts, getString(R.string.details_ends), withRelative(s.getEndDate()));

        boolean hasPosition = !Double.isNaN(s.getLatitude()) && !Double.isNaN(s.getLongitude());
        View directions = view.findViewById(R.id.directionsButton);
        directions.setEnabled(hasPosition);
        directions.setOnClickListener(v -> openDirections(s));
        view.findViewById(R.id.shareButton).setOnClickListener(v -> share(s));

        if (hasPosition) {
            setUpMiniMap(view, s, savedInstanceState);
        } else {
            view.findViewById(R.id.mapCard).setVisibility(View.GONE);
        }
    }

    /** "Sat 21 Nov, 10:26  ·  2 h ago"; far-off dates show only the date. */
    private String withRelative(String raw) {
        String absolute = TrafficFormat.dateTime(raw);
        if (absolute.isEmpty()) return "";
        OffsetDateTime t = TrafficFormat.parse(raw);
        if (t == null) return absolute;
        OffsetDateTime now = OffsetDateTime.now();
        if (Math.abs(Duration.between(now, t).toDays()) >= 14) return absolute;
        String relative = t.isAfter(now)
                ? "in " + TrafficFormat.span(Duration.between(now, t))
                : TrafficFormat.span(Duration.between(t, now)) + " ago";
        return absolute + "  ·  " + relative;
    }

    private void addFact(LinearLayout container, String label, String value) {
        if (value == null || value.isEmpty()) return;
        View row = getLayoutInflater().inflate(R.layout.row_fact, container, false);
        ((TextView) row.findViewById(R.id.factLabel)).setText(label);
        ((TextView) row.findViewById(R.id.factValue)).setText(value);
        container.addView(row);
    }

    private void setUpMiniMap(View root, TrafficSituations s, @Nullable Bundle savedInstanceState) {
        // Lite mode draws a static image, so the camera is set up front in the options
        GoogleMapOptions options = new GoogleMapOptions()
                .liteMode(true)
                .mapToolbarEnabled(false)
                .camera(miniMapCamera(s));
        miniMap = new MapView(requireContext(), options);
        ((ViewGroup) root.findViewById(R.id.miniMapContainer)).addView(miniMap,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        miniMap.onCreate(savedInstanceState == null ? null : savedInstanceState.getBundle("miniMap"));

        miniMap.getMapAsync(map -> {
            if (!isAdded()) return;
            if (isNight()) {
                map.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(), R.raw.map_style_night));
            }
            map.getUiSettings().setMapToolbarEnabled(false);
            map.setOnMapClickListener(latLng -> { /* keep the preview static */ });

            List<TrafficSituations.Coordinate> coords = s.getCoordinates();
            if (coords.size() >= 2) {
                PolylineOptions line = new PolylineOptions()
                        .width(SituationStyle.dp(requireContext(), 5))
                        .color(SituationStyle.accent(requireContext(), s));
                for (TrafficSituations.Coordinate p : coords) line.add(new LatLng(p.latitude, p.longitude));
                map.addPolyline(line);
            }
            map.addMarker(new MarkerOptions()
                    .position(new LatLng(s.getLatitude(), s.getLongitude()))
                    .anchor(0.5f, 0.5f)
                    .icon(MapMarkers.pin(requireContext(), s)));
        });
    }

    /** Centre on the affected stretch, zoomed so it fits the preview card (zoom 8 to 15). */
    private CameraPosition miniMapCamera(TrafficSituations s) {
        List<TrafficSituations.Coordinate> coords = s.getCoordinates();
        double minLat = s.getLatitude(), maxLat = s.getLatitude();
        double minLon = s.getLongitude(), maxLon = s.getLongitude();
        for (TrafficSituations.Coordinate p : coords) {
            minLat = Math.min(minLat, p.latitude);
            maxLat = Math.max(maxLat, p.latitude);
            minLon = Math.min(minLon, p.longitude);
            maxLon = Math.max(maxLon, p.longitude);
        }
        double centreLat = (minLat + maxLat) / 2;
        double centreLon = (minLon + maxLon) / 2;

        double spanMetres = 1000 * TrafficFilter.distanceKm(minLat, minLon, maxLat, maxLon);
        float zoom = 14f;
        if (spanMetres > 1) {
            // Web Mercator: metres per dp at zoom z is 156543 * cos(lat) / 2^z. Fit the span in ~220dp.
            double z = Math.log(156543.03392 * Math.cos(Math.toRadians(centreLat)) * 220 / spanMetres) / Math.log(2);
            zoom = (float) Math.max(8, Math.min(15, z));
        }
        return CameraPosition.fromLatLngZoom(new LatLng(centreLat, centreLon), zoom);
    }

    private boolean isNight() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private void openDirections(TrafficSituations s) {
        Uri uri = Uri.parse(String.format(Locale.ROOT,
                "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", s.getLatitude(), s.getLongitude()));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException ignored) {
            // No browser or maps app on the device
        }
    }

    private void share(TrafficSituations s) {
        StringBuilder text = new StringBuilder();
        String location = SituationStyle.locationLine(s);
        text.append(TrafficFormat.prettyType(s.getType(), s.getCategory()));
        if (!location.isEmpty()) text.append(" – ").append(location);
        if (s.getDescription() != null && !s.getDescription().isEmpty()) {
            text.append("\n").append(s.getDescription());
        }
        String time = TrafficFormat.timeline(s.getStartDate(), s.getEndDate(), OffsetDateTime.now());
        if (!time.isEmpty()) text.append("\n").append(time);
        if (!Double.isNaN(s.getLatitude())) {
            text.append(String.format(Locale.ROOT, "\nhttps://maps.google.com/?q=%.6f,%.6f", s.getLatitude(), s.getLongitude()));
        }

        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.toString());
        startActivity(Intent.createChooser(send, getString(R.string.share_title)));
    }

    // ---- MapView lifecycle --------------------------------------------------------------

    @Override public void onStart() { super.onStart(); if (miniMap != null) miniMap.onStart(); }
    @Override public void onResume() { super.onResume(); if (miniMap != null) miniMap.onResume(); }
    @Override public void onPause() { if (miniMap != null) miniMap.onPause(); super.onPause(); }
    @Override public void onStop() { if (miniMap != null) miniMap.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); if (miniMap != null) miniMap.onLowMemory(); }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (miniMap != null) {
            Bundle mapState = new Bundle();
            miniMap.onSaveInstanceState(mapState);
            outState.putBundle("miniMap", mapState);
        }
    }

    @Override
    public void onDestroyView() {
        if (miniMap != null) {
            miniMap.onDestroy();
            miniMap = null;
        }
        super.onDestroyView();
    }
}
