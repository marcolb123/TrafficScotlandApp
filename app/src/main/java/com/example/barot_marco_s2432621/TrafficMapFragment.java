package com.example.barot_marco_s2432621;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.material.color.MaterialColors;
import com.google.maps.android.clustering.Cluster;
import com.google.maps.android.clustering.ClusterItem;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.clustering.view.DefaultClusterRenderer;

import java.util.ArrayList;
import java.util.List;

/** Map of the filtered situations: clustered pins plus a line for each affected stretch of road. */
public class TrafficMapFragment extends Fragment {

    private static final LatLng SCOTLAND = new LatLng(56.80, -4.20);
    private static final double MAX_LINE_KM = 20.0;

    private static double spanKm(List<TrafficSituations.Coordinate> coords) {
        TrafficSituations.Coordinate first = coords.get(0);
        TrafficSituations.Coordinate last = coords.get(coords.size() - 1);
        return TrafficFilter.distanceKm(first.latitude, first.longitude, last.latitude, last.longitude);
    }

    private TrafficViewModel viewModel;
    private GoogleMap map;
    private ClusterManager<SituationItem> clusterManager;
    private final List<Polyline> polylines = new ArrayList<>();

    /** Set when the data changes; the camera is fitted once the map is visible and laid out. */
    private boolean pendingFit = true;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(TrafficViewModel.class);

        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.map);
        if (mapFragment != null) mapFragment.getMapAsync(this::onMapReady);

        view.findViewById(R.id.myLocationFab).setOnClickListener(v ->
                ((MainActivity) requireActivity()).withLocation((lat, lon) -> {
                    enableMyLocationLayer();
                    if (map != null) {
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(lat, lon), 11f));
                    }
                }));
    }

    private void onMapReady(GoogleMap googleMap) {
        map = googleMap;
        Context c = requireContext();

        if (isNight()) {
            map.setMapStyle(MapStyleOptions.loadRawResourceStyle(c, R.raw.map_style_night));
        }
        int pad = (int) SituationStyle.dp(c, 8);
        map.setPadding(pad, (int) SituationStyle.dp(c, 48), pad, pad);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setMyLocationButtonEnabled(false);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(SCOTLAND, 6f));
        enableMyLocationLayer();

        clusterManager = new ClusterManager<>(c, map);
        clusterManager.setRenderer(new Renderer(c, map, clusterManager));
        clusterManager.setOnClusterItemClickListener(item -> {
            DetailsBottomSheet.show(getParentFragmentManager(), item.situation);
            return true;
        });
        clusterManager.setOnClusterClickListener(this::zoomInto);
        map.setOnCameraIdleListener(clusterManager);
        map.setOnMarkerClickListener(clusterManager);
        map.setOnPolylineClickListener(line -> {
            Object tag = line.getTag();
            if (tag instanceof TrafficSituations) {
                DetailsBottomSheet.show(getParentFragmentManager(), (TrafficSituations) tag);
            }
        });

        map.setOnMapLoadedCallback(this::fitIfPending);
        viewModel.getDisplayed().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(List<TrafficSituations> situations) {
        if (map == null || clusterManager == null) return;
        Context c = requireContext();

        clusterManager.clearItems();
        for (Polyline p : polylines) p.remove();
        polylines.clear();

        for (TrafficSituations s : situations) {
            if (Double.isNaN(s.getLatitude()) || Double.isNaN(s.getLongitude())) continue;
            clusterManager.addItem(new SituationItem(s));

            // The feed only gives the ends of a stretch, so the line is straight; skip long ones
            // where a straight line would cut across the countryside instead of following the road.
            List<TrafficSituations.Coordinate> coords = s.getCoordinates();
            if (coords.size() >= 2 && spanKm(coords) <= MAX_LINE_KM) {
                PolylineOptions line = new PolylineOptions()
                        .color(SituationStyle.accent(c, s))
                        .width(SituationStyle.dp(c, 4))
                        .clickable(true);
                for (TrafficSituations.Coordinate p : coords) line.add(new LatLng(p.latitude, p.longitude));
                Polyline polyline = map.addPolyline(line);
                polyline.setTag(s);
                polylines.add(polyline);
            }
        }
        clusterManager.cluster();

        pendingFit = true;
        fitIfPending();
    }

    /** Fits the camera around the current results, once the map is visible and has a size. */
    private void fitIfPending() {
        View mapView = getView();
        if (!pendingFit || map == null || mapView == null || isHidden()
                || mapView.getWidth() == 0 || mapView.getHeight() == 0) {
            return;
        }
        pendingFit = false;

        List<TrafficSituations> situations = viewModel.getDisplayed().getValue();
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        int count = 0;
        LatLng last = null;
        if (situations != null) {
            for (TrafficSituations s : situations) {
                if (Double.isNaN(s.getLatitude())) continue;
                last = new LatLng(s.getLatitude(), s.getLongitude());
                bounds.include(last);
                count++;
            }
        }

        if (count == 0) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(SCOTLAND, 6f));
        } else if (count == 1) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(last, 12f));
        } else {
            int padding = (int) SituationStyle.dp(requireContext(), 48);
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), padding));
        }
    }

    private boolean zoomInto(Cluster<SituationItem> cluster) {
        LatLngBounds.Builder bounds = new LatLngBounds.Builder();
        for (SituationItem item : cluster.getItems()) bounds.include(item.getPosition());
        int padding = (int) SituationStyle.dp(requireContext(), 64);
        map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), padding));
        return true;
    }

    @SuppressLint("MissingPermission") // checked by MainActivity.hasLocationPermission()
    private void enableMyLocationLayer() {
        if (map != null && ((MainActivity) requireActivity()).hasLocationPermission()) {
            map.setMyLocationEnabled(true);
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            View v = getView();
            // Wait for layout so the map has a size before fitting the camera
            if (v != null) v.post(this::fitIfPending);
        }
    }

    private boolean isNight() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    // ---- Clustering ---------------------------------------------------------------------

    static final class SituationItem implements ClusterItem {
        final TrafficSituations situation;
        private final LatLng position;

        SituationItem(TrafficSituations situation) {
            this.situation = situation;
            this.position = new LatLng(situation.getLatitude(), situation.getLongitude());
        }

        @NonNull @Override public LatLng getPosition() { return position; }
        @Nullable @Override public String getTitle() { return null; }
        @Nullable @Override public String getSnippet() { return null; }
        @Nullable @Override public Float getZIndex() {
            return SituationStyle.isIncident(situation) ? 1f : 0f; // incidents above roadworks
        }
    }

    private static final class Renderer extends DefaultClusterRenderer<SituationItem> {
        private final Context context;
        private final int clusterColor;

        Renderer(Context context, GoogleMap map, ClusterManager<SituationItem> manager) {
            super(context, map, manager);
            this.context = context;
            this.clusterColor = androidx.core.content.ContextCompat.getColor(context, R.color.map_cluster);
            setMinClusterSize(4);
        }

        @Override
        protected void onBeforeClusterItemRendered(@NonNull SituationItem item, @NonNull MarkerOptions options) {
            options.icon(MapMarkers.pin(context, item.situation)).anchor(0.5f, 0.5f);
        }

        @Override
        protected void onClusterItemUpdated(@NonNull SituationItem item, @NonNull Marker marker) {
            marker.setIcon(MapMarkers.pin(context, item.situation));
        }

        @Override
        public int getColor(int clusterSize) {
            return clusterColor;
        }
    }
}
