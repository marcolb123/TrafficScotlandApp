package com.example.barot_marco_s2432621;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads traffic situations from the live Traffic Scotland feeds (with an offline cache),
 * or from a bundled snapshot in the demo flavour.
 */
public class TrafficRepository {

    private static final String TAG = "TrafficRepository";

    private static final String UNPLANNED_EVENTS_URL = "https://datex2.trafficscotland.org/rest/2.3/publications/UnplannedEvents/Content.xml";
    private static final String ROADWORKS_URL = "https://datex2.trafficscotland.org/rest/2.3/publications/CurrentRoadworks/Content.xml";

    private static final String INCIDENTS_CACHE = "incidents_cache.xml";
    private static final String ROADWORKS_CACHE = "roadworks_cache.xml";
    private static final String PREFS = "TrafficAppPrefs";
    private static final String PREF_UPDATED_AT = "last_update_millis";

    private static final Pattern PUBLICATION_TIME = Pattern.compile("<publicationTime>([^<]+)</publicationTime>");

    /** Outcome of one load. Exactly one of situations / error is set. */
    public static final class Result {
        public final ArrayList<TrafficSituations> situations;
        public final long updatedAtMillis;
        public final boolean fromCache;
        public final String error;

        private Result(ArrayList<TrafficSituations> situations, long updatedAtMillis, boolean fromCache, String error) {
            this.situations = situations;
            this.updatedAtMillis = updatedAtMillis;
            this.fromCache = fromCache;
            this.error = error;
        }

        static Result success(ArrayList<TrafficSituations> situations, long updatedAtMillis, boolean fromCache) {
            return new Result(situations, updatedAtMillis, fromCache, null);
        }

        static Result failure(String error) {
            return new Result(null, 0, false, error);
        }
    }

    /** Called on a background thread. */
    public interface Callback {
        void onResult(Result result);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Context context;

    public TrafficRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public void fetch(Callback callback) {
        executor.execute(() -> callback.onResult(BuildConfig.DEMO_MODE ? loadDemo() : loadLive()));
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    // ---- Demo flavour -------------------------------------------------------------------

    private Result loadDemo() {
        try {
            // Short pause so the loading state is visible, as it would be on a real network
            Thread.sleep(700);
            String incidentsXml = readAsset("demo/incidents.xml");
            String roadworksXml = readAsset("demo/roadworks.xml");
            ArrayList<TrafficSituations> all = parseBoth(incidentsXml, roadworksXml);

            // Move the snapshot's timestamps forward so "Started 2 h ago" stays realistic
            OffsetDateTime published = publicationTime(incidentsXml);
            if (published != null) {
                Duration offset = Duration.between(published, OffsetDateTime.now());
                for (TrafficSituations s : all) {
                    s.setStartDate(shift(s.getStartDate(), offset));
                    s.setEndDate(shift(s.getEndDate(), offset));
                }
            }
            return Result.success(all, System.currentTimeMillis(), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.failure("Loading was cancelled.");
        } catch (Exception e) {
            Log.e(TAG, "Unable to load demo data", e);
            return Result.failure("Unable to load the demo data.");
        }
    }

    private String readAsset(String path) throws IOException {
        try (InputStream in = context.getAssets().open(path)) {
            return readAll(in);
        }
    }

    static OffsetDateTime publicationTime(String xml) {
        Matcher m = PUBLICATION_TIME.matcher(xml);
        if (!m.find()) return null;
        try {
            return OffsetDateTime.parse(m.group(1).trim());
        } catch (Exception e) {
            return null;
        }
    }

    static String shift(String isoTime, Duration offset) {
        if (isoTime == null || isoTime.isEmpty()) return isoTime;
        try {
            return OffsetDateTime.parse(isoTime).plus(offset).toString();
        } catch (Exception e) {
            return isoTime;
        }
    }

    // ---- Live flavour -------------------------------------------------------------------

    private Result loadLive() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String incidentsXml;
        String roadworksXml;
        long updatedAt;
        boolean fromCache = false;

        try {
            if (BuildConfig.CLIENT_ID.isEmpty() || BuildConfig.CLIENT_KEY.isEmpty()) {
                throw new IllegalStateException("No Traffic Scotland API credentials in secrets.properties");
            }
            incidentsXml = download(UNPLANNED_EVENTS_URL);
            roadworksXml = download(ROADWORKS_URL);
            writeFile(INCIDENTS_CACHE, incidentsXml);
            writeFile(ROADWORKS_CACHE, roadworksXml);
            updatedAt = System.currentTimeMillis();
            prefs.edit().putLong(PREF_UPDATED_AT, updatedAt).apply();
        } catch (Exception networkError) {
            Log.w(TAG, "Download failed, trying offline cache", networkError);
            try {
                incidentsXml = readFile(INCIDENTS_CACHE);
                roadworksXml = readFile(ROADWORKS_CACHE);
                updatedAt = prefs.getLong(PREF_UPDATED_AT, 0);
                fromCache = true;
            } catch (Exception cacheError) {
                return Result.failure("Couldn't reach Traffic Scotland and there's no saved data yet.");
            }
        }

        try {
            return Result.success(parseBoth(incidentsXml, roadworksXml), updatedAt, fromCache);
        } catch (Exception e) {
            Log.e(TAG, "Unable to parse traffic data", e);
            return Result.failure("The traffic data couldn't be read.");
        }
    }

    private String download(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        try {
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            String credentials = BuildConfig.CLIENT_ID + ":" + BuildConfig.CLIENT_KEY;
            connection.setRequestProperty("Authorization",
                    "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));

            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code + " for " + urlString);
            }
            try (InputStream in = connection.getInputStream()) {
                String body = readAll(in);
                if (body.trim().isEmpty()) throw new IOException("Empty response from " + urlString);
                return body;
            }
        } finally {
            connection.disconnect();
        }
    }

    private void writeFile(String name, String data) {
        try (FileOutputStream out = context.openFileOutput(name, Context.MODE_PRIVATE)) {
            out.write(data.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.e(TAG, "Unable to write cache file " + name, e);
        }
    }

    private String readFile(String name) throws IOException {
        if (!new File(context.getFilesDir(), name).exists()) {
            throw new IOException("No cache file " + name);
        }
        try (InputStream in = context.openFileInput(name)) {
            String body = readAll(in);
            if (body.trim().isEmpty()) throw new IOException("Empty cache file " + name);
            return body;
        }
    }

    // ---- Shared -------------------------------------------------------------------------

    private static ArrayList<TrafficSituations> parseBoth(String incidentsXml, String roadworksXml) throws Exception {
        TrafficXmlParser parser = new TrafficXmlParser();
        ArrayList<TrafficSituations> all = new ArrayList<>();
        for (TrafficSituations s : parser.parse(incidentsXml)) {
            s.setCategory("INCIDENT");
            all.add(s);
        }
        for (TrafficSituations s : parser.parse(roadworksXml)) {
            s.setCategory("ROADWORKS");
            all.add(s);
        }
        return all;
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        int n;
        while ((n = in.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
