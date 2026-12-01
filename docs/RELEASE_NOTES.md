# UASReady Release Notes

Newest first. Each release has one `## vX.Y.Z — YYYY-MM-DD` section, written for pilots.
`ReleaseNotesTest` fails if the newest section is not the version in `version.properties`.

## v1.5.5 — 2026-12-01

### Google Play "What's new" (≤ 500 characters)

```
• Fixed: custom aircraft profiles disappeared when the app restarted. They now stay, along with your selection. Profiles you built earlier come back after this update
• Smaller download: the app is now about 6 MB, down from 16 MB
```

### Fixed
- **Custom aircraft now survive a restart.** Profiles made with "Build custom" were saved but never read back, so after the app restarted they were gone and the default aircraft was selected. They now load at startup. Profiles saved by earlier versions are still on the device and reappear after this update.

### Improved
- **Smaller and faster to install.** The app is optimized for release (Google Play code optimization): the download is about 6 MB, down from 16 MB.

## v1.5.4 — 2026-11-29

### Google Play "What's new" (≤ 500 characters)

```
• Fixed: without a GPS fix, UASReady assessed a built-in default location instead of yours. It now waits for a fix and says "No GPS fix • Not assessed"
• The map no longer shows a launch point until your location is known
```

### Fixed
- **Never assesses a place you're not at.** If the device couldn't get a GPS fix (location off, no permission, or no satellites), UASReady still ran a full check, with airspace, weather and daylight for a fixed built-in location, and showed it as your location. It now checks nothing until it has your location. The banner says "No GPS fix • Not assessed", with what to do, and the cards say "Waiting for GPS fix".
- **No made-up location details.** Before a fix, the Location card says "Searching for satellites…" and "CTAF: no location yet" instead of a default frequency, and the map shows the whole US without a launch-point marker.

## v1.5.3 — 2026-11-29

### Google Play "What's new" (≤ 500 characters)

```
• Cloud cover now comes from the forecast instead of being estimated
• Cloud ceiling is no longer guessed: low cloud with no reported height is shown as a caution, never as "Unlimited"
• Status labels read "NO-GO" and "DATA UNAVAILABLE"
• Clearer explanation of what works offline
```

### Fixed
- **Real cloud cover.** Cloud cover was estimated from the weather type (20% or 75%). It now comes from the forecast, for the current hour and each forecast block, and says "Cover not reported" when the forecast has none.
- **No guessed cloud ceiling.** The weather service reports cloud cover but not cloud height. UASReady used to assume a 1,200 ft ceiling in rain and "Unlimited" otherwise, which was marked GO even in fog. Now:
  - when low cloud or fog (below about 10,000 ft) covers less than half the sky, the ceiling check is GO ("No low ceiling");
  - when it covers half or more, the check is CAUTION: "Low cloud, ceiling height not reported". Confirm the ceiling at the nearest airport or visually;
  - when the forecast has no cloud data, the check is CAUTION too.
- **Readable labels.** Status badges read "NO-GO" and "DATA UNAVAILABLE", and precipitation types read "Freezing rain", without underscores.
- **Accurate offline message.** The "No Internet Connection" check no longer says offline data is disabled. It now explains that recently downloaded data may be shown, marked as cached, and never makes a flight GO.

## v1.5.2 — 2026-11-29

### Google Play "What's new" (≤ 500 characters)

```
• Fixed: with no weather data, the 120-minute forecast showed placeholder values marked GO. It now says "No forecast data"
• The Weather card says why weather is missing (e.g. "no connection")
• Weather is retried once, and weather from the last 30 min at your spot is shown as a caution if the service drops
```

### Fixed
- **No more placeholder forecast.** When weather couldn't be downloaded, the Detailed Report's 120-minute forecast filled in made-up conditions (72°F, light wind, clear) and marked them GO. Each block now says "No forecast data" and is marked DATA UNAVAILABLE until real weather arrives.

### Improved
- **Says why weather is missing.** The Weather & Wind card now gives the reason, such as "Weather service: no connection" or "timed out".
- **Rides out short weather outages.** A failed weather download is retried once. If it still fails, the weather downloaded at the same spot (within 5 km) in the last 30 minutes is shown, labelled "Cached N min" and marked CAUTION, never GO.
- **More patient ground-elevation lookup** on slow connections.

## v1.5.1 — 2026-11-28

### Google Play "What's new" (≤ 500 characters)

```
• Keeps working when the FAA airspace service is overloaded: recent airspace is reused and the app retries automatically
• "FAA service busy" instead of "Airspace unavailable" while it retries
• National-security checks are kept for 24 h at your launch spot as a backup, shown as a caution, never as clear
```

### Improved
- **Rides out FAA service overloads.** The FAA's airspace service is shared by every app that uses it and sometimes turns all requests away for minutes at a time. UASReady now reuses the class and special-use airspace it downloaded for your area in the last 24 hours instead of asking again, and when the FAA turns a request away it tries again automatically after a minute (up to three times). Meanwhile the Airspace card says "FAA service busy — Retrying automatically".
- **National-security backup check.** UASReady always asks the FAA first. If it can't get an answer, it uses the national-security check made at the same launch spot within the last 24 hours. That result is shown as a caution with the time of the check, never as clear; if the check found a no-drone zone, it stays NO-GO.

## v1.5.0 — 2026-11-28

### Google Play "What's new" (≤ 500 characters)

```
• LAANC grid on the map: FAA UAS Facility Map ceilings appear when you zoom in; tap a cell for its airport, ceiling and LAANC options
• Launch check names the LAANC ceiling and airport (e.g. "LAANC up to 200 ft (KSAN)"); a 0 ft grid cell is NO-GO
• The grid is cached for offline use in the field
• Map legend no longer hides behind the location bar
```

### New
- **LAANC grid (FAA UAS Facility Maps).** The map shows the FAA's UAS Facility Map grid: the altitude, from 0 to 400 ft, up to which ATC pre-approves authorization in each square around controlled airports. The grid is on by default and appears once you zoom in far enough to read the numbers. Tap a square to see its airport, ceiling, LAANC options and the FAA effective date. Squares where LAANC is not available are grey.
- **LAANC at your launch point.** Inside a grid square with a ceiling above 0 ft, the result is a caution that tells you to get LAANC authorization up to that ceiling from the named airport (or through FAADroneZone where LAANC is not offered). A 0 ft square is NO-GO. If the grid can't be loaded in controlled airspace, the result is "LAANC grid unverified".

### Improved
- **Works offline.** The LAANC grid for your area is kept on the device and refreshed daily, so the check and the map still work without a connection.
- **Map legend.** The layer list no longer runs under the location bar, and it shows the grid's colour key and FAA effective date.

## v1.4.0 — 2026-11-05

### Google Play "What's new" (≤ 500 characters)

```
• Live FAA TFR check for your launch point, altitude and flight window
• National-security no-drone zones, incl. the new US–Mexico border zone and the DC FRZ/SFRA
• Never shows "clear" when a source is unreachable: offline cards say "No live data"
• Your pilot type is remembered between launches
• Faster, cleaner airspace map; cards no longer cover map buttons
• More accurate airspace floors and restricted-area guidance
```

### New
- **Temporary Flight Restrictions (TFRs).** UASReady now checks every current FAA TFR against your launch point, your planned altitude and your flight window. Inside an active TFR is NO-GO; a scheduled TFR that is inactive during your window is a caution. TFR areas appear on the map.
- **National-security no-drone zones.** The app checks the FAA's national-security UAS restrictions (14 CFR § 99.7): military and other protected sites, ports of entry, and the 1 NM zone along the US–Mexico border in effect since October 20, 2026. Inside one is NO-GO and the waiver contact is shown; within 1 NM is a caution.
- **Washington DC.** Inside the DC Flight Restricted Zone is NO-GO (TSA/FAA waiver required). Elsewhere in the DC SFRA, the app shows the conditions of FAA NOTAM 5/7224.

### Improved
- **Honest when offline.** Home cards and the map show "No live data" instead of placeholder values, and the header shows "Offline" or "Partial data" instead of a green "Last update".
- **Never "clear" by default.** If the TFR feed or the national-security check can't be reached, the result is "unverified" (caution) — never "no restrictions".
- **Pilot type remembered.** You choose Licensed / Non-licensed once; change it any time in Settings.
- **Airspace accuracy.** Airspace floors defined above sea level are compared with the ground elevation at your launch point. Prohibited areas are NO-GO; restricted areas are a caution with the controlling-agency guidance. Failed airspace lookups are reported as unavailable, never as Class G.
- **Map.** Smoother interaction: layers are only redrawn when their data changes. The airspace and airport cards and the location bar no longer cover the layers and location buttons, and those buttons are larger.

### Sources
- Added to Settings → Government Sources: FAA Temporary Flight Restrictions (tfr.faa.gov) and the FAA UAS Data Delivery System.
