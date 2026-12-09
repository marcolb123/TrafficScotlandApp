package com.example.barot_marco_s2432621;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Holds the loaded data and filter state, shared by the list and map screens. */
public class TrafficViewModel extends AndroidViewModel {

    private static final long REFRESH_INTERVAL_MS = 60 * 60 * 1000; // 60 minutes

    private final TrafficRepository repository;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = this::refresh;

    private List<TrafficSituations> all = Collections.emptyList();
    private final TrafficFilter.Criteria criteria = new TrafficFilter.Criteria();

    private final MutableLiveData<List<TrafficSituations>> displayed = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>(null);
    private final MutableLiveData<Long> updatedAt = new MutableLiveData<>(0L);
    private final MutableLiveData<Boolean> fromCache = new MutableLiveData<>(false);
    private final MutableLiveData<List<String>> roadSuggestions = new MutableLiveData<>(Collections.emptyList());

    public TrafficViewModel(@NonNull Application application) {
        super(application);
        repository = new TrafficRepository(application);
    }

    /** Loads data unless a load is already running. Must be called on the main thread. */
    public void refresh() {
        if (Boolean.TRUE.equals(loading.getValue())) return;
        loading.setValue(true);
        error.setValue(null);
        handler.removeCallbacks(refreshRunnable);

        repository.fetch(result -> handler.post(() -> onResult(result)));
    }

    public void refreshIfEmpty() {
        if (all.isEmpty()) refresh();
    }

    private void onResult(TrafficRepository.Result result) {
        if (result.error != null) {
            error.setValue(result.error);
        } else {
            all = result.situations;
            updatedAt.setValue(result.updatedAtMillis);
            fromCache.setValue(result.fromCache);
            roadSuggestions.setValue(TrafficFilter.roadSuggestions(all));
            applyFilters();
        }
        loading.setValue(false);
        // Reschedule after every load, successful or not, so one failure doesn't stop auto-refresh
        handler.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS);
    }

    private void applyFilters() {
        ArrayList<TrafficSituations> results = TrafficFilter.apply(all, criteria);
        displayed.setValue(results);
    }

    // ---- Filter controls ----------------------------------------------------------------

    public void setQuery(String query) {
        criteria.query = query == null ? "" : query;
        applyFilters();
    }

    public void setIncidentsOnly(boolean on) {
        criteria.incidentsOnly = on;
        applyFilters();
    }

    public void setRoadworksOnly(boolean on) {
        criteria.roadworksOnly = on;
        applyFilters();
    }

    public void setClosuresOnly(boolean on) {
        criteria.closuresOnly = on;
        applyFilters();
    }

    /** Turns "Near me" on around the given point, or off when lat/lon are null. */
    public void setNearMe(@Nullable Double lat, @Nullable Double lon) {
        criteria.centreLat = lat;
        criteria.centreLon = lon;
        applyFilters();
    }

    public void clearFilters() {
        criteria.query = "";
        criteria.incidentsOnly = false;
        criteria.roadworksOnly = false;
        criteria.closuresOnly = false;
        criteria.centreLat = null;
        criteria.centreLon = null;
        applyFilters();
    }

    /** The live filter state; read-only use. */
    public TrafficFilter.Criteria getCriteria() {
        return criteria;
    }

    public boolean hasData() {
        return !all.isEmpty();
    }

    public int totalCount() {
        return all.size();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        handler.removeCallbacksAndMessages(null);
        repository.shutdown();
    }

    public LiveData<List<TrafficSituations>> getDisplayed() { return displayed; }
    public LiveData<Boolean> getLoading() { return loading; }
    public LiveData<String> getError() { return error; }
    public LiveData<Long> getUpdatedAt() { return updatedAt; }
    public LiveData<Boolean> getFromCache() { return fromCache; }
    public LiveData<List<String>> getRoadSuggestions() { return roadSuggestions; }
}
