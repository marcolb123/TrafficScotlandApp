package com.example.barot_marco_s2432621;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import android.util.Log;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

public class TrafficViewModel extends AndroidViewModel {
    
    private final TrafficRepository repository;
    private final Handler handler = new Handler(Looper.getMainLooper());
    
    private final MutableLiveData<ArrayList<TrafficSituations>> allTrafficSituations = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<ArrayList<TrafficSituations>> displayedSituations = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>("Press Start to load traffic incidents");
    private final MutableLiveData<Boolean> isDownloading = new MutableLiveData<>(false);
    private final MutableLiveData<String> lastUpdateTime = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> isCachedData = new MutableLiveData<>(false);
    
    public String searchRoadQuery = "";
    public String distanceQuery = "";
    
    private static final double GLASGOW_LAT = 55.8642;
    private static final double GLASGOW_LON = -4.2518;

    private final long REFRESH_INTERVAL = 60 * 60 * 1000; // 60 minutes
    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            fetchData();
        }
    };

    // Kept as fields so they can be removed in onCleared()
    private final Observer<ArrayList<TrafficSituations>> dataObserver = situations -> applyFilters();
    private final Observer<Boolean> downloadingObserver = downloading -> {
        // Reschedule whenever a download finishes, whether it succeeded or failed,
        // so a single network failure does not stop the hourly auto-refresh.
        if (!Boolean.TRUE.equals(downloading)) {
            scheduleRefresh();
        }
    };

    public TrafficViewModel(@NonNull Application application) {
        super(application);
        repository = new TrafficRepository(application);

        // Observe repository data changes
        allTrafficSituations.observeForever(dataObserver);
        isDownloading.observeForever(downloadingObserver);
    }

    public void fetchData() {
        Log.d("TrafficDebug", "ViewModel fetchData called");
        if (Boolean.TRUE.equals(isDownloading.getValue())) {
            return;
        }
        // Set synchronously (fetchData runs on the main thread) so a second tap
        // before the repository's background work starts is rejected above.
        isDownloading.setValue(true);
        handler.removeCallbacks(refreshRunnable);
        repository.fetchTrafficData(allTrafficSituations, statusMessage, isDownloading, lastUpdateTime, isCachedData);
    }
    
    private void scheduleRefresh() {
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, REFRESH_INTERVAL);
    }
    
    public void applyFilters() {
        Log.d("TrafficDebug", "ViewModel applyFilters triggered");
        ArrayList<TrafficSituations> all = allTrafficSituations.getValue();
        if (all == null) {
            Log.d("TrafficDebug", "applyFilters: allTrafficSituations is null");
            return;
        }
        
        Log.d("TrafficDebug", "applyFilters processing " + all.size() + " situations");
        
        String query = searchRoadQuery.trim().toUpperCase(Locale.ROOT);
        String distanceText = distanceQuery.trim();

        // Parse the radius up front; null means "no distance filter".
        Double radiusKm = null;
        boolean invalidDistance = false;
        if (!distanceText.isEmpty()) {
            try {
                double parsed = Double.parseDouble(distanceText);
                if (parsed > 0 && !Double.isInfinite(parsed)) {
                    radiusKm = parsed;
                } else {
                    invalidDistance = true;
                }
            } catch (NumberFormatException e) {
                invalidDistance = true;
            }
        }

        // Road and distance filters combine: an item must pass every active filter.
        Pattern roadPattern = query.isEmpty() ? null
                : Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(query) + "(?![A-Z0-9])");
        android.location.Location glasgow = null;
        if (radiusKm != null) {
            glasgow = new android.location.Location("");
            glasgow.setLatitude(GLASGOW_LAT);
            glasgow.setLongitude(GLASGOW_LON);
        }

        ArrayList<TrafficSituations> results = new ArrayList<>();
        int incCount = 0;
        int rwCount = 0;
        for (TrafficSituations situation : all) {
            if (roadPattern != null && !matchesRoad(roadPattern, situation)) continue;
            if (glasgow != null && !isWithinRadius(glasgow, situation, radiusKm)) continue;

            results.add(situation);
            if ("INCIDENT".equals(situation.getCategory())) incCount++;
            else if ("ROADWORKS".equals(situation.getCategory())) rwCount++;
        }

        if (invalidDistance) {
            statusMessage.setValue("Invalid distance: enter a positive number of km.");
        } else if (roadPattern != null || radiusKm != null) {
            StringBuilder msg = new StringBuilder("Found " + results.size() + " situations");
            if (roadPattern != null) msg.append(" for ").append(query);
            if (radiusKm != null) msg.append(" within ").append(formatKm(radiusKm)).append(" km of Glasgow");
            statusMessage.setValue(msg + getUpdatedTimeString());
        } else {
            statusMessage.setValue("Incidents: " + incCount + " | Roadworks: " + rwCount + getUpdatedTimeString());
        }
        
        Log.d("TrafficDebug", "applyFilters finished with " + results.size() + " results");
        displayedSituations.setValue(results);
    }

    private static boolean matchesRoad(Pattern pattern, TrafficSituations situation) {
        String roadName = situation.getRoadName();
        String desc = situation.getDescription();
        return (roadName != null && pattern.matcher(roadName.toUpperCase(Locale.ROOT)).find())
                || (desc != null && pattern.matcher(desc.toUpperCase(Locale.ROOT)).find());
    }

    private static boolean isWithinRadius(android.location.Location centre, TrafficSituations situation, double radiusKm) {
        double lat = situation.getLatitude();
        double lng = situation.getLongitude();
        if (Double.isNaN(lat) || Double.isNaN(lng)) return false;

        android.location.Location loc = new android.location.Location("");
        loc.setLatitude(lat);
        loc.setLongitude(lng);
        return centre.distanceTo(loc) / 1000.0 <= radiusKm;
    }

    private static String formatKm(double km) {
        // "20" rather than "20.0", but keep decimals such as "2.5"
        return km == Math.rint(km) ? String.valueOf((long) km) : String.valueOf(km);
    }
    
    private String getUpdatedTimeString() {
        String time = lastUpdateTime.getValue();
        if (time != null && !time.isEmpty()) {
            return " (Updated: " + time + ")";
        }
        return "";
    }
    
    @Override
    protected void onCleared() {
        super.onCleared();
        handler.removeCallbacks(refreshRunnable);
        allTrafficSituations.removeObserver(dataObserver);
        isDownloading.removeObserver(downloadingObserver);
    }

    public boolean hasDownloaded() {
        return allTrafficSituations.getValue() != null && !allTrafficSituations.getValue().isEmpty();
    }
    
    // Getters for LiveData
    public LiveData<ArrayList<TrafficSituations>> getDisplayedSituations() { return displayedSituations; }
    public LiveData<String> getStatusMessage() { return statusMessage; }
    public LiveData<Boolean> getIsDownloading() { return isDownloading; }
    public LiveData<Boolean> getIsCachedData() { return isCachedData; }
}