# Roadwatch

**Live roadworks and incidents across Scotland, on a phone.**
An Android app that turns the Traffic Scotland DATEX II feeds into a searchable list and a clustered map.

<!-- Demo video: drag the MP4 into this README on GitHub to upload it, then paste the generated link here. -->

| List | Map | Details |
|:---:|:---:|:---:|
| <img src="docs/screenshots/light_list.png" width="250" alt="List of incidents and roadworks"> | <img src="docs/screenshots/light_map.png" width="250" alt="Clustered map of Scotland"> | <img src="docs/screenshots/light_details.png" width="250" alt="Details sheet with a map preview"> |
| <img src="docs/screenshots/dark_list.png" width="250" alt="List in dark mode"> | <img src="docs/screenshots/dark_map.png" width="250" alt="Map in dark mode"> | <img src="docs/screenshots/dark_details.png" width="250" alt="Details in dark mode"> |

## Features

- **Search by road**: type `M8` or `A82` and get suggestions taken from the current data. Whole-number matching means `M8` doesn't match `M80`.
- **Filter chips**: Near me, Incidents, Roadworks and Closures. Filters combine, and the list and map always show the same results.
- **Near me**: uses your location, keeps results within 25 km and sorts them by distance. From outside Scotland it falls back to Glasgow, so it still works for anyone trying the app.
- **Readable cards**:
  - Road numbers appear as badges in UK road-sign colours (blue for motorways, green and yellow for primary A roads).
  - Times are relative ("Started 2 h ago · Ends in 3 days").
  - Raw feed values become plain text (`numberOfLanesRestricted: 2` becomes "2 lanes restricted").
- **Map**:
  - Nearby pins are grouped into clusters.
  - Pins are colour-coded with an icon for each type.
  - Short affected stretches of road are drawn as lines.
  - The camera fits the current results.
  - A dark map style is used in dark mode.
- **Details sheet**: a map preview, the full description, impact, start and end times, a **Directions** button that opens Google Maps, and **Share**.
- **Loading, empty and error states**: pull-to-refresh, placeholder cards while loading, a "Nothing matches" screen with *Clear filters*, and an error screen with *Retry*.
- **Offline**: the last successful download is cached and shown with an offline banner. Data refreshes automatically every hour.
- **Material 3**: light and dark themes, edge-to-edge, and a landscape layout with a side panel.

## Run it

The project has two build flavours:

| Flavour | Data | Needs |
|---|---|---|
| `demo` | A real snapshot of the feeds bundled in `app/src/demo/assets`. Its timestamps are shifted to "now", so relative times look current. | A Google Maps key for the map tiles |
| `live` | The live Traffic Scotland feeds, cached for offline use | A Maps key plus Traffic Scotland API credentials |

1. Open the project in Android Studio.
2. Copy `secrets.properties.example` to `secrets.properties` and fill in your keys. This file is gitignored. Without a Maps key the app still builds and runs, but the map is blank.
3. In **Build Variants**, pick `demoDebug` or `liveDebug`, then run.

From the command line:

```bash
./gradlew installDemoDebug       # or installLiveDebug
./gradlew testDemoDebugUnitTest  # unit tests
```

## How it's built

```mermaid
flowchart LR
    Feed["Traffic Scotland<br/>DATEX II XML"] --> Repo
    Snapshot["Bundled snapshot<br/>(demo flavour)"] --> Repo
    Repo["TrafficRepository<br/>download · cache · parse"] --> Parser["TrafficXmlParser<br/>XmlPullParser"]
    Repo --> VM["TrafficViewModel<br/>LiveData + filters"]
    VM --> Filter["TrafficFilter<br/>search · chips · distance · sort"]
    VM --> List["List screen<br/>RecyclerView cards"]
    VM --> Map["Map screen<br/>Google Maps + clustering"]
    List --> Sheet["Details sheet"]
    Map --> Sheet
```

- **Language**: Java 11.
- **Architecture**: MVVM. One `AndroidViewModel` is shared by both tabs, so filters and data survive tab switches and rotation.
- **Data**:
  - `HttpURLConnection` with Basic auth.
  - `XmlPullParser` for the namespaced DATEX II XML.
  - The offline cache lives in app-private storage.
- **UI**: Material Components (Material 3), `RecyclerView` with `ListAdapter` and `DiffUtil`, `SwipeRefreshLayout`, and a `BottomSheetDialogFragment`.
- **Maps and location**:
  - Google Maps SDK, including lite mode for the preview in the details sheet.
  - `android-maps-utils` for clustering.
  - Fused Location Provider for Near me.
- **Tests**: JUnit tests for the parser, filtering and distance maths, and text formatting. These classes are plain Java, so the tests run on the JVM without an emulator.

```
app/src/main/java/.../
├── MainActivity.java         header, search, chips, tabs, location permission
├── TrafficListFragment.java  list with loading / empty / error states
├── TrafficMapFragment.java   clustered map
├── DetailsBottomSheet.java   details, map preview, directions, share
├── TrafficViewModel.java     state shared by both tabs
├── TrafficRepository.java    live feed + cache, or demo snapshot
├── TrafficXmlParser.java     DATEX II → TrafficSituations
├── TrafficFilter.java        filtering, sorting, distance (pure Java)
├── TrafficFormat.java        human-readable text (pure Java)
└── SituationAdapter / SituationStyle / MapMarkers   presentation helpers
```

## Data

Traffic data comes from the [Traffic Scotland](https://www.trafficscotland.org/) DATEX II feeds. This is an independent project and is not affiliated with or endorsed by Traffic Scotland or Transport Scotland.
