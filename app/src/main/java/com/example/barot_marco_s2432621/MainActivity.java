package com.example.barot_marco_s2432621;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;

import java.util.List;
import java.util.Map;

/** Hosts the header (search, filters, freshness), the List and Map tabs, and location access. */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_LIST = "list";
    private static final String TAG_MAP = "map";
    private static final String STATE_TAB = "tab";
    private static final long CLOCK_TICK_MS = 30_000;

    private static final double SCOTLAND_LAT = 56.8;
    private static final double SCOTLAND_LON = -4.2;
    private static final double OUTSIDE_SCOTLAND_KM = 350;
    private static final long LAST_LOCATION_MAX_AGE_MS = 10 * 60 * 1000;
    private static final double GLASGOW_LAT = 55.8642;
    private static final double GLASGOW_LON = -4.2518;

    public interface LocationConsumer {
        void accept(double lat, double lon);
    }

    private TrafficViewModel viewModel;

    private TextView summaryText;
    private View offlineBanner;
    private MaterialAutoCompleteTextView searchInput;
    private Chip chipNearMe, chipIncidents, chipRoadworks, chipClosures;
    private BottomNavigationView bottomNav;

    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateSummary();
            clock.postDelayed(this, CLOCK_TICK_MS);
        }
    };

    private LocationConsumer pendingLocationConsumer;
    private final ActivityResultLauncher<String[]> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), this::onPermissionResult);

    // Set while code (not the user) changes chip state, so listeners don't re-trigger work
    private boolean updatingChips;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        viewModel = new ViewModelProvider(this).get(TrafficViewModel.class);

        View header = findViewById(R.id.header);
        summaryText = findViewById(R.id.summaryText);
        offlineBanner = findViewById(R.id.offlineBanner);
        searchInput = findViewById(R.id.searchInput);
        chipNearMe = findViewById(R.id.chipNearMe);
        chipIncidents = findViewById(R.id.chipIncidents);
        chipRoadworks = findViewById(R.id.chipRoadworks);
        chipClosures = findViewById(R.id.chipClosures);
        bottomNav = findViewById(R.id.bottomNav);

        // Edge-to-edge: pad the header below the status bar
        int headerTop = header.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(header, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, headerTop + bars.top, bars.right, v.getPaddingBottom());
            return insets;
        });
        if (findViewById(R.id.sidePanel) != null) {
            // Landscape: the content sits beside the panel, so it needs its own status bar and edge insets
            ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.fragmentContainer), (v, insets) -> {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(0, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        findViewById(R.id.demoLabel).setVisibility(BuildConfig.DEMO_MODE ? View.VISIBLE : View.GONE);
        findViewById(R.id.refreshButton).setOnClickListener(v -> viewModel.refresh());

        setUpSearch();
        setUpChips();
        setUpTabs(savedInstanceState);

        viewModel.getDisplayed().observe(this, list -> updateSummary());
        viewModel.getUpdatedAt().observe(this, t -> updateSummary());
        viewModel.getLoading().observe(this, l -> updateSummary());
        viewModel.getFromCache().observe(this, cached ->
                offlineBanner.setVisibility(Boolean.TRUE.equals(cached) ? View.VISIBLE : View.GONE));
        viewModel.getRoadSuggestions().observe(this, this::setSuggestions);
        viewModel.getError().observe(this, error -> {
            // With data on screen, show errors as a snackbar; the list shows a full error state otherwise
            if (error != null && viewModel.hasData()) {
                Snackbar.make(bottomNav, error, Snackbar.LENGTH_LONG)
                        .setAnchorView(bottomNav)
                        .setAction(R.string.retry, v -> viewModel.refresh())
                        .show();
            }
        });

        viewModel.refreshIfEmpty();
    }

    @Override
    protected void onStart() {
        super.onStart();
        clock.post(tick);
    }

    @Override
    protected void onStop() {
        clock.removeCallbacks(tick);
        super.onStop();
    }

    // ---- Header -------------------------------------------------------------------------

    private void setUpSearch() {
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                viewModel.setQuery(s.toString());
                scrollListToTop();
            }
        });
        searchInput.setOnItemClickListener((parent, view, position, id) -> hideKeyboard());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                return true;
            }
            return false;
        });
    }

    private void setSuggestions(List<String> roads) {
        searchInput.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, roads));
    }

    private void setUpChips() {
        chipIncidents.setOnCheckedChangeListener((c, on) -> {
            if (!updatingChips) viewModel.setIncidentsOnly(on);
        });
        chipRoadworks.setOnCheckedChangeListener((c, on) -> {
            if (!updatingChips) viewModel.setRoadworksOnly(on);
        });
        chipClosures.setOnCheckedChangeListener((c, on) -> {
            if (!updatingChips) viewModel.setClosuresOnly(on);
        });
        chipNearMe.setOnCheckedChangeListener((c, on) -> {
            if (updatingChips) return;
            if (!on) {
                viewModel.setNearMe(null, null);
                return;
            }
            // Leave the chip unchecked until a location actually arrives
            setChipChecked(chipNearMe, false);
            withLocation((lat, lon) -> {
                setChipChecked(chipNearMe, true);
                // The data only covers Scotland: from far away, show what's around Glasgow instead
                if (TrafficFilter.distanceKm(lat, lon, SCOTLAND_LAT, SCOTLAND_LON) > OUTSIDE_SCOTLAND_KM) {
                    lat = GLASGOW_LAT;
                    lon = GLASGOW_LON;
                    Snackbar.make(bottomNav, R.string.near_me_outside_scotland, Snackbar.LENGTH_LONG)
                            .setAnchorView(bottomNav).show();
                }
                viewModel.setNearMe(lat, lon);
                scrollListToTop();
            });
        });
    }

    private void setChipChecked(Chip chip, boolean checked) {
        updatingChips = true;
        chip.setChecked(checked);
        updatingChips = false;
    }

    /** Resets the search box, chips and filters. Called from the empty state. */
    public void clearAllFilters() {
        updatingChips = true;
        chipNearMe.setChecked(false);
        chipIncidents.setChecked(false);
        chipRoadworks.setChecked(false);
        chipClosures.setChecked(false);
        updatingChips = false;
        searchInput.setText("", false);
        viewModel.clearFilters();
    }

    private void updateSummary() {
        List<TrafficSituations> shown = viewModel.getDisplayed().getValue();
        if (!viewModel.hasData()) {
            summaryText.setText(Boolean.TRUE.equals(viewModel.getLoading().getValue())
                    ? "Loading live traffic…" : getString(R.string.app_tagline));
            return;
        }

        int incidents = 0;
        int roadworks = 0;
        if (shown != null) {
            for (TrafficSituations s : shown) {
                if (SituationStyle.isIncident(s)) incidents++;
                else roadworks++;
            }
        }
        StringBuilder text = new StringBuilder();
        text.append(incidents).append(incidents == 1 ? " incident" : " incidents")
                .append(" · ").append(roadworks).append(" roadworks");

        Long updatedAt = viewModel.getUpdatedAt().getValue();
        String fresh = TrafficFormat.updatedAgo(updatedAt == null ? 0 : updatedAt, System.currentTimeMillis());
        if (!fresh.isEmpty()) text.append(" · ").append(fresh);
        summaryText.setText(text);
    }

    // ---- Tabs ---------------------------------------------------------------------------

    private void setUpTabs(Bundle savedInstanceState) {
        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            Fragment map = new TrafficMapFragment();
            fm.beginTransaction()
                    .add(R.id.fragmentContainer, new TrafficListFragment(), TAG_LIST)
                    .add(R.id.fragmentContainer, map, TAG_MAP)
                    .hide(map)
                    .commitNow();
        }

        bottomNav.setOnItemSelectedListener(item -> {
            showTab(item.getItemId() == R.id.nav_map ? TAG_MAP : TAG_LIST);
            return true;
        });
        bottomNav.setOnItemReselectedListener(item -> {
            if (item.getItemId() == R.id.nav_list) scrollListToTop();
        });

        if (savedInstanceState != null) {
            bottomNav.setSelectedItemId(savedInstanceState.getInt(STATE_TAB, R.id.nav_list));
        }
    }

    private void showTab(String tag) {
        FragmentManager fm = getSupportFragmentManager();
        Fragment list = fm.findFragmentByTag(TAG_LIST);
        Fragment map = fm.findFragmentByTag(TAG_MAP);
        if (list == null || map == null) return;
        hideKeyboard();
        fm.beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .show(TAG_MAP.equals(tag) ? map : list)
                .hide(TAG_MAP.equals(tag) ? list : map)
                .commit();
    }

    private void scrollListToTop() {
        Fragment list = getSupportFragmentManager().findFragmentByTag(TAG_LIST);
        if (list instanceof TrafficListFragment) ((TrafficListFragment) list).scrollToTop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, bottomNav.getSelectedItemId());
    }

    private void hideKeyboard() {
        searchInput.clearFocus();
        InputMethodManager imm = ContextCompat.getSystemService(this, InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    // ---- Location -----------------------------------------------------------------------

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Gets the current location, asking for permission first if needed. */
    public void withLocation(LocationConsumer consumer) {
        if (hasLocationPermission()) {
            fetchLocation(consumer);
        } else {
            pendingLocationConsumer = consumer;
            locationPermission.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private void onPermissionResult(Map<String, Boolean> result) {
        LocationConsumer consumer = pendingLocationConsumer;
        pendingLocationConsumer = null;
        if (consumer != null && hasLocationPermission()) {
            fetchLocation(consumer);
        } else {
            Snackbar.make(bottomNav, R.string.near_me_permission, Snackbar.LENGTH_LONG).setAnchorView(bottomNav).show();
        }
    }

    @SuppressLint("MissingPermission") // only called after hasLocationPermission()
    private void fetchLocation(LocationConsumer consumer) {
        // A recent cached fix answers instantly; otherwise ask for a fresh one
        LocationServices.getFusedLocationProviderClient(this).getLastLocation()
                .addOnSuccessListener(this, last -> {
                    long ageMs = last == null ? Long.MAX_VALUE
                            : (android.os.SystemClock.elapsedRealtimeNanos() - last.getElapsedRealtimeNanos()) / 1_000_000;
                    if (ageMs < LAST_LOCATION_MAX_AGE_MS) {
                        consumer.accept(last.getLatitude(), last.getLongitude());
                    } else {
                        fetchCurrentLocation(consumer);
                    }
                })
                .addOnFailureListener(this, e -> fetchCurrentLocation(consumer));
    }

    @SuppressLint("MissingPermission") // only called after hasLocationPermission()
    private void fetchCurrentLocation(LocationConsumer consumer) {
        LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        consumer.accept(location.getLatitude(), location.getLongitude());
                    } else {
                        showLocationError();
                    }
                })
                .addOnFailureListener(this, e -> showLocationError());
    }

    private void showLocationError() {
        Snackbar.make(bottomNav, R.string.near_me_unavailable, Snackbar.LENGTH_LONG).setAnchorView(bottomNav).show();
    }
}
