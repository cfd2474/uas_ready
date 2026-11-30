# Platform Reference

External contracts UASReady depends on. Each entry names its source and what has been
verified against the real service. ✅ = verified by direct observation (date noted).
Where official documentation and observation disagree, both are kept.

---

## FAA Class Airspace — ArcGIS FeatureServer

- **Endpoint:** `https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/Class_Airspace/FeatureServer/0/query`
- **Publisher:** FAA Aeronautical Information Services (ADDS / FAA Open Data). Source data is the
  NASR 28-day cycle.
- **Used by:** `LiveAirspaceRepository.fetchClassAirspace`.

| Fact | Status |
|---|---|
| `maxRecordCount` = 2000 per query. Responses over the limit set `exceededTransferLimit`. | ✅ 2026-11-04 (layer metadata) |
| `CLASS` values: `A, B, C, D, E, G, Other`, null | ✅ 2026-11-04 |
| `LOCAL_TYPE` values: `CLASS_A, CLASS_B, CLASS_C, CLASS_D, CLASS_E, CLASS_E2, CLASS_E3, CLASS_E4, CLASS_E5, CLASS_E6, MODE C`, null | ✅ 2026-11-04 |
| `LOWER_CODE` values: **only** `MSL`, `SFC`, `STD`. There is no `AGL` and no `FL` code. | ✅ 2026-11-04 |
| `LOWER_UOM` values: `FT`, `FL`. **Flight-level floors are in `LOWER_UOM='FL'`** with `LOWER_CODE='STD'` and `LOWER_VAL` in hundreds of feet (for example 180 = FL180). | ✅ 2026-11-04 |
| **`LOWER_CODE='SFC'` means the value is height above the surface (AGL), not that the floor is the surface.** For example, Class E5 transition areas are stored as `SFC` with value 700 or 1200. Surface areas are `SFC` with value 0. | ✅ 2026-11-04 (point queries at Baker City OR and Bozeman MT) |
| `LOWER_CODE='MSL'` values are feet above mean sea level. Compare them with ground elevation, not with an AGL limit. | ✅ 2026-11-04 |
| Surface Class E (E2/E3/E4) all have `LOWER_CODE='SFC'` and value 0. Counts with floor below 500: E2 502, E3 69, E4 272, generic `CLASS_E` 1. E5/E6 have none below 500. | ✅ 2026-11-04 |
| No Class B–E feature has an FL floor. | ✅ 2026-11-04 |
| Supports server-side point intersection (`geometryType=esriGeometryPoint`, `spatialRel=esriSpatialRelIntersects`) on full-resolution geometry. The accuracy survey uses this as its truth source. | ✅ 2026-11-04 |

## FAA Special Use Airspace — ArcGIS FeatureServer

- **Endpoint:** `https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/Special_Use_Airspace/FeatureServer/0/query`
- **Used by:** `LiveAirspaceRepository.fetchSpecialUseAirspace`.

| Fact | Status |
|---|---|
| `TYPE_CODE` values: `A` (Alert), `D` (Danger), `MOA`, `P` (Prohibited), `R` (Restricted), `W` (Warning) | ✅ 2026-11-04 |
| `LOWER_CODE` values: `MSL, SFC, STD`. `LOWER_UOM` values: `FT, FL`. Same semantics as Class Airspace. | ✅ 2026-11-04 |
| **37 SUA features have FL floors with `LOWER_VAL` < 500** (FL180–FL310). Examples: R-3702C KY (FL220), R-4008 MD (FL250), R-4401D MS (FL180), W-147B TX (FL230). A filter on raw `LOWER_VAL < 500` treats them as low-level airspace. | ✅ 2026-11-04 |
| Stacked areas are common: an FL-floor "C" or "B" sub-area usually has a surface "A" sub-area beneath it (for example R-3801C over R-3801A). | ✅ 2026-11-04 |
| Points under an FL-floor restricted area with no low-level P/R beneath: R-5002G NJ 39.6741,-74.3048; R-4008 MD 37.9400,-76.3564; R-5107F NM 32.8683,-105.7970. Used as regression points in the survey. | ✅ 2026-11-04 |

### How the app interprets these fields (v1.3.50+)

- `LiveAirspaceRepository` keeps each zone's floor with its reference. `LOWER_UOM=FL` or `LOWER_CODE=STD` becomes MSL feet (value × 100). `MSL` stays MSL. `SFC` becomes AGL. AGL floors ≥ 400 ft are dropped at the source.
- `AirspaceClassifier` counts a zone when floor AGL < planned altitude. An MSL floor is converted to AGL by subtracting the Open-Meteo DEM ground elevation at the launch point. If the ground elevation is unknown, MSL floors are assumed to be low (conservative) and the `AIR-ELEV-001` caution is raised.
- Verified: the nationwide survey agrees 30/30 with FAA full-resolution point intersection (`docs/airspace-survey-2026-11-04-postfix.md`). ✅ 2026-11-04

## ArcGIS Online quota and error behaviour (both services)

| Fact | Status |
|---|---|
| The org enforces **6000 request units per minute**. When exceeded, the service returns a JSON body `{"error":{"code":429,"message":"Unable to perform query. Too many requests.", "details":["API calls quota exceeded ... Retry after 60 sec."]}}`. | ✅ 2026-11-04 (observed while surveying) |
| The app retries once (after 3 s) on a quota error. If that also fails, `CachingAirspaceRepository` serves the last snapshot taken within 5 NM and 28 days, marked cached (`AIR-CACHE-001` caution, "Cached:" on the Home card). Verified offline on the emulator. | ✅ 2026-11-04 |
| Query errors in general come back as an `error` object in the JSON body. A client that only checks for HTTP 200 and then reads `features` gets an empty list and would wrongly conclude "no airspace". The app treats any `error` object as a failure (v1.3.50+). | ✅ behaviour observed. Exact HTTP status on quota errors not yet captured. |
| **The quota is org-wide: one budget shared by every client of the FAA's ArcGIS organization worldwide, not one per client.** Evidence: each query reports `x-esri-query-request-units: 2`, while `x-esri-org-request-units-per-min` read `usage=4243;max=6000` and fell to 2223 over about 20 s of our own 2-unit calls. Other users' traffic set the usage. Consequence: UASReady lookups can be throttled at any time by traffic outside our control. | ✅ 2026-11-04 (response headers) |
| Quota-exceeded responses observed with an `error.code` of 429 inside the JSON body. Normal responses are HTTP 200. | ✅ 2026-11-04 |
| **Sustained saturation observed 2026-11-28, 19:45–19:50 UTC (≥ 5 min): every query answered 429, org usage 6,035–8,323 units/min.** Seen at once from the owner's LAN (PC and two Android 16 test devices) and from an unrelated network (Anthropic's fetcher, 6,343 units), so it is org-wide, not per IP. Body: "API calls quota exceeded (N request units)! maximum allowed request units (6000) per Minute. Retry after 60 sec." On a fresh install (no cache) the app shows Airspace "DATA_UNAVAILABLE", national-security and LAANC grid unverified; TFR (tfr.faa.gov), weather and NOAA were unaffected. A UASFM page costs 3 units, a point query 2. | ✅ 2026-11-28 |
| App behaviour (chunk 11): class/SUA snapshots < 24 h old within 5 NM are served without a query (as current data); on a 429 for airspace, national security or the LAANC grid the app re-runs the refresh after the server's 60 s hint, up to 3 times, and the Home card says "FAA service busy / Retrying automatically" instead of "Airspace Unavailable". National-security / DC SFRA: live first, then a fallback cache (chunk 12, owner 2026-11-28): a check ≤ 24 h old made within 0.1 NM of the launch point, shown as CAUTION `AIR-NSUAS-005` "National-Security Check From Cache" (never GO; inside stays NO-GO). A fresh install during saturation still has no airspace until a retry succeeds. | ✅ cache-first verified on the emulator 2026-11-28; retry path covered by unit tests only (a real 429 cannot be injected on the device) |
| Query cost: 2 request units for the app's 30 NM envelope query with geometry (SFO: 62 features, 44 KB) and 2 units for a point query. The cost does not grow with payload size. | ✅ 2026-11-04 |
| Adding `LOWER_CODE='SFC' AND LOWER_VAL<500` server-side cuts the SFO class payload from 62 features / 44 KB to 22 features / 15 KB. Correct only for SFC floors (see the MSL floor caveat). | ✅ 2026-11-04 |

### Whole-dataset downloads (FAA Open Data hub) — researched 2026-11-28, not used
| Fact | Status |
|---|---|
| Hub download API: `https://hub.arcgis.com/api/download/v1/items/<itemId>/geojson?redirect=false&layers=0` → `{"status":"Completed","cacheStatus":"ready","resultUrl":"https://hub.arcgis.com/api/v3/datasets/<itemId>_0/downloads/data?format=geojson&spatialRefId=4326&where=1%3D1"}`; the file is a pre-generated S3 object (gzip, `Last-Modified`, `ETag`). Items: Class_Airspace `c6a62360338e408cb1512366ad61559e`, Special_Use_Airspace `dd0d1b726e504137ab3c41b21835d05b`. | ✅ 2026-11-28 |
| Freshness: both files `Last-Modified` 2026-10-29 = the live layers' `lastEditDate` (Class 11:47 UTC, SUA 12:02 UTC), same counts (6,041 / 1,545). | ✅ 2026-11-28 |
| Size (full resolution, no simplification option): Class 192.5 MB gzip / 569 MB raw; SUA 10.7 MB gzip / 34 MB raw. App-relevant class subset (SFC floor < 500 ft + MSL floors) is 2,664 features, 314 MB raw / ~101 MB gzip. → too large to download per cycle on a controller; not used. | ✅ 2026-11-28 |
| Not proven quota-exempt: the download URLs answered while the query quota was saturated (19:5x UTC), but the query service recovered within the same minute, so this is not a clean test. A custom `where` makes the hub regenerate the file from the service (quota applies). | ⚠️ unverified |
| The org also publishes a Class_Airspace **Shapefile** item `d740e8bd9b1f46e496f509149c986c77` (147 MB, modified 2026-07-09) — stale, do not use. | ✅ 2026-11-28 |

## FAA TFR feed — tfr.faa.gov (no key)

- **Endpoints (undocumented; they back the official "Graphic TFRs" page https://tfr.faa.gov/tfr3/):**
  - List: `GET https://tfr.faa.gov/tfrapi/getTfrList` (JSON array). `exportTfrList` is the same without `mod_abs_time`/`gid`.
  - Detail: `GET https://tfr.faa.gov/download/detail_<yr>_<seq>.xml` for NOTAM `<yr>/<seq>` (XNOTAM-Update XML).
  - WFS `https://tfr.faa.gov/geoserver/TFR/ows?...typeName=TFR:V_TFR_LOC` — polygons only. **Not used** by the app.
- **Used by:** `LiveTfrRepository` + `TfrXmlParser` (fetch/parse), `TfrEvaluator` (what applies at the launch point).
- The FAA NOTAM API (`external-api.faa.gov/notamapi/v1`) returns HTTP 401 without client credentials. Not used.

| Fact | Status |
|---|---|
| No API key or special headers. HTTP 200 with a generic User-Agent, a Dalvik User-Agent, or none. Akamai sends `Cache-Control: no-cache, no-store`. No rate-limit headers; about 80 requests produced no throttling (not stress-tested). | ✅ 2026-11-05 |
| The list holds **all current TFRs including future ones** (20 of 65 start later) and permanent ones with no expiry. Fields: `notam_id`, `type` (SECURITY, HAZARDS, VIP, AIR SHOWS/SPORTS, UAS PUBLIC GATHERING, SPECIAL), `state` (2-letter or `USA`), `description`, `mod_abs_time` (yyyyMMddHHmm). | ✅ 2026-11-05 |
| Detail XML starts with a **UTF-8 BOM**. Path: `XNOTAM-Update/Group/Add/Not`. NOTAM id is `NotUid/txtLocalName`; CFR section is `TfrNot/codeType`. | ✅ 2026-11-05 |
| **`dateEffective` / `dateExpire` are UTC, even when `codeTimeZone` says EST/CDT.** Checked against the NOTAM text for 6/5574 and 6/0100. Either may be missing for permanent or "until further notice" TFRs. | ✅ 2026-11-05 (2 cross-checks) |
| Per area (`TFRAreaGroup/aseTFRArea`): `codeDistVerLower/Upper` HEI = AGL, ALT = MSL. `uomDistVer*` FT or FL (FL = ×100 ft MSL). Many floors sit above the surface (ALT4100, ALT2500), so MSL floors need ground elevation. | ✅ 2026-11-05 |
| Per-area timing: one or more `ScheduleGroup` `dateEffective`/`dateExpire` windows. 6/4140 had three separate daily windows, so the NOTAM-level period alone over-reports. Daily time-of-day schedules use `isScheduledTfrArea=TRUE`, `dayCode=Daily` and `ScheduleGroup/isTimeSeparate=TRUE` with `startTime`/`endTime` (only the time part is meaningful). 6/5538 has 1400–2359, matching "DLY 1400-2359" in its text. Other `dayCode` values seen: Saturday, Thursday, Tuesday. | ✅ 2026-11-05 |
| Geometry: an `abdMergedArea` whose `AbdUid/AseUid/codeId` equals the area's `AseUid/codeId` holds `Avx` vertices, e.g. `geoLat` "26.7214855N" and `geoLong` "080.10472222W" (WGS84, circles already polygonized). These match the WFS vertices exactly. | ✅ 2026-11-05 |
| **15 of 65 NOTAMs have no geometry**: 11 nationwide `USA` notices (e.g. 6/3366, the 14 CFR 99.7 national-security UAS sites) and 4 regional (US–Mexico border TX/AZ "WI 1NM INLAND"; DC 5/7224). | ✅ 2026-11-05 |
| Live run: 65 notices, 50 mapped. A probe at the centroid of active surface TFR 6/5156 (NH) is detected as active, on the JVM and on the emulator (NO-GO). | ✅ 2026-11-05 |
| Download cost: all 65 details took about 37 s on the emulator on first refresh. With the on-device cache keyed by `mod_abs_time`, later refreshes fetch the list only (about 2 s). | ✅ 2026-11-05 (emulator) |
| Not verified: how fast cancellations leave the list; whether expired TFRs ever linger; rate limits or terms beyond the GeoServer `Fees NONE / AccessConstraints NONE`; `startTime`/`endTime` semantics for windows that cross midnight. | ⚠️ unverified |

### How the app interprets these fields (chunk 5, next release)

- **All-or-nothing:** if the list or any changed detail fails to load or parse, TFRs are reported as *unverified* (`AIR-TFR-003`, CAUTION). The app never shows a partial "No TFRs".
- **NO-GO (`AIR-TFR-001`):** the launch point is inside a mapped area that is in effect during the flight window and whose floor is below the planned altitude AGL. An MSL floor is converted to AGL using DEM ground elevation; if ground elevation is unknown, the floor is treated as at the surface.
- **Daily schedules:** only `dayCode=Daily` time-of-day schedules are interpreted. A window crossing midnight is taken as end ≤ start → next day (unverified). Inside the area but outside its hours → `AIR-TFR-004` CAUTION. Any other `dayCode` is treated as active for the whole window, so it over-reports.
- **Regional TFRs without a boundary:** CAUTION `AIR-TFR-005` when the launch state matches, or when the launch state is unknown. ⚠️ Chunk 5 matched only the list's single state; chunk 6 uses the NOTAM text states (see below). Nationwide notices are counted and named in the GO explanation; they are not evaluated.

### TFR list `state` is a single code — do not trust it for multi-state TFRs

| Fact | Status |
|---|---|
| The list gives each NOTAM **one** state. 6/9954 (text: "SECURITY CA, AZ") is listed `AZ`; 6/9978 ("AZ, NM, TX") is listed `TX`; 5/7224 (DC SFRA, which covers parts of MD and VA) is listed `DC`. Matching only the list state misses California, New Mexico, Maryland and Virginia. The states in the `txtDescrUSNS` header (`!FDC 6/9954 ZLA SECURITY CA, AZ..AIRSPACE …`) are complete for the border notices. | ✅ 2026-11-05 |

## US–Mexico border UAS TFRs (FDC 6/9954, 6/9978, 6/9956)

- **Source:** NOTAM text from tfr.faa.gov detail XML; FAA newsroom "DOT, DoW, DHS Join Forces to Protect Southern Border Airspace" (2026-10-16).

| Fact | Status |
|---|---|
| "ALL UNMANNED ACFT SYSTEM - UAS FLT OPS ARE PROHIBITED: WI 1NM INLAND FROM THE U.S. SIDE OF THE U.S./MEXICO BORDER … EXCLUDING MEXICAN AIRSPACE SFC-400FT AGL", under 14 CFR 99.7 (national defense airspace). | ✅ 2026-11-05 (NOTAM text) |
| Segments: 6/9954 ZLA 323202N1170832W → 320619N1133034W (CA, AZ); 6/9978 ZAB 320619N1133035W → 294543N1023336W (AZ, NM, TX); 6/9956 ZHU 294543N1023336W → 255737N0970833W (TX). Together they cover the whole border. | ✅ 2026-11-05 |
| Effective **2026-10-20 0000 UTC until 2027-10-19 2359 UTC**. Issued 2026-10-16 (press reports give the issue date as the start). | ✅ 2026-11-05 |
| The detail XML has **no geometry**, and its vertical limits read `HEI 0 – HEI 0` (wrong; the text says SFC–400 ft AGL). The geometry is published in the FAA National Security UAS layer below. | ✅ 2026-11-05 |

## FAA National Security UAS Flight Restrictions — ArcGIS FeatureServer

- **Endpoint:** `https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/DoD_Mar_13/FeatureServer/0` (FAA org; same quota as the airspace services — see "ArcGIS Online quota").
- **Used by:** `LiveSecurityAirspaceRepository` → `SecurityAirspaceEvaluator`.

| Fact | Status |
|---|---|
| 2,291 polygons. Fields: `OBJECTID, Proponent, Branch, Base, Facility, Airspace, Reason, State, FAA_ID, POC, Floor, Ceiling, County`. Floor/Ceiling are text; **every feature is `Surface` / `400' AGL`** (group-by on 2026-11-05). | ✅ 2026-11-05 |
| Layer last edited 2026-10-27. It now contains the three border strips: `20261016-DHS-ZLA-1` (CA, AZ), `20261016-DHS-ZAB-2` (AZ, NM, TX), `20261016-DHS-ZHU-3` (TX), proponent DHS/CBP, POC `SWBDRONEZONEWAIVERS@CBP.DHS.GOV`. Width from area/perimeter ≈ 0.9 NM, consistent with the 1 NM NOTAM. | ✅ 2026-11-05 |
| Also: CBP ports of entry (`LPOE-…`), JTF Southern Border National Defense Areas (`NDA 2`, `NDA 3`), military bases, DNI/DOE sites. Point probes (verified interior points below): San Ysidro, Nogales, El Paso, Brownsville each lie in a border strip. | ✅ 2026-11-05 |
| ⚠️ **Disagreement: polygon width vs NOTAM text.** The NOTAMs say "WI 1NM INLAND". Measured north–south strip widths along a meridian: San Ysidro −117.03 → 32.54242–32.55701 (0.875 NM); Nogales −110.94 → 31.33301–31.34753 (0.871 NM); El Paso −106.45 → 31.76338–31.77893 (0.93 NM); Brownsville −97.5 → 25.89705–25.91350 (0.99 NM). In CA/AZ the polygon is about one *statute* mile. Both kept: the app treats a point within 0.15 NM of a border strip as inside (NO-GO), so the NOTAM's 1 NM is honoured. | ✅ 2026-11-05 (measured) |
| Server point intersection is exact (no buffer). An earlier probe used `distance=3000` and wrongly reported San Ysidro 32.535,-117.03 as inside; it is ≈ 0.45 NM south of the strip's southern edge (the border), i.e. in Mexico. Verified interior points: 32.550,-117.03; 31.340,-110.94; 31.771,-106.45; 25.905,-97.5. | ✅ 2026-11-05 (live test) |
| Payload: a 0.55° envelope at Nogales returns 4 features — 303 KB / 9,709 vertices at full resolution, 57 KB / 2,662 vertices with `maxAllowableOffset=0.0005`. | ✅ 2026-11-05 |
| Does **not** contain the DC SFRA/FRZ boundaries (only individual sites inside them). | ✅ 2026-11-05 |

## DC SFRA / FRZ — FAA Boundary_Airspace FeatureServer + FDC 5/7224

- **Endpoint:** `https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/Boundary_Airspace/FeatureServer/0`.

| Fact | Status |
|---|---|
| Two features named "WASHINGTON, DC METROPOLITAN AREA SPECIAL FLIGHT RULES AREA", `TYPE_CODE=SATA`, `LOCAL_TYPE=SFRA`, distinguished by `SECTOR`: `DC SFRA` (OBJECTID 51) and `DC FRZ` (OBJECTID 52). Both SFC–FL180, H24. A point at DCA is in both; 39.00,-77.10 is in both; 39.25,-77.45 in neither. | ✅ 2026-11-05 |
| `LOCAL_TYPE=SFRA` is also used for other SFRAs, so the app filters on `SECTOR IN ('DC SFRA','DC FRZ')`. | ✅ 2026-11-05 |
| FDC 5/7224 (permanent): "UAS OPERATIONS ARE PROHIBITED IN THE DC FRZ UNLESS SPECIFICALLY AUTHORIZED VIA THE TSA/FAA AIRSPACE WAIVER PROCESS." Recreational UAS in the SFRA: registered and marked, < 55 lb, ≤ 400 ft AGL, VLOS, VMC, not at night, no SVFR. Civil/commercial: Part 107 or exemption + COA. Public: COA or Part 107. | ✅ 2026-11-05 (NOTAM text) |

### How the app interprets these (chunk 6, next release)

- **NO-GO** (`AIR-NSUAS-001`): the launch point is inside a national-security polygon (server-side point intersection, full resolution), or within 0.15 NM of a border strip (see the width disagreement). **NO-GO** (`AIR-DC-001`): inside the DC FRZ.
- **CAUTION** (`AIR-NSUAS-004`): a national-security polygon lies within 1 NM of the launch point (the aircraft can fly into it). **CAUTION** (`AIR-DC-002`): inside the DC SFRA outside the FRZ, with the 5/7224 conditions.
- **CAUTION** (`AIR-NSUAS-002`): either query failed. Not cached: these restrictions change at short notice.
- The border notices and 5/7224 are evaluated through these layers, so they no longer give the statewide "TFR without mapped boundary" caution while the layers answer. If the layers fail, that caution returns, matched on the states in the NOTAM text (plus MD/VA for 5/7224).

## FAA UAS Facility Maps (UASFM / LAANC grid) — ArcGIS FeatureServer

- **Endpoint (current):** `https://services6.arcgis.com/ssFJjBXIUyZDrSYZ/arcgis/rest/services/FAA_UAS_FacilityMap_Data/FeatureServer/0` (item `4254d2f81e5241cc8ba5883b63ae397c`, owner `UAS_FAA`; FAA org, same quota as the airspace services — see "ArcGIS Online quota").
- **Do not use** `FAA_UAS_FacilityMap_Data_V5` (the layer queried until v1.3.34; frozen at `MAP_EFF` 10/6/2022), `_Primary` / `_Secondary` (1/26/2023), or the `_Test` / `_AppTest` / `_Dev` / `_UUID` variants.
- **Used by:** `LiveUasFacilityMapRepository` (wrapped by `CachingUasFacilityMapRepository`) → `UasfmGrid` → `UasFacilityMapRules` and the map's `UasfmGridOverlay` (chunk 10).

| Fact | Status |
|---|---|
| 380,999 polygons, all `MAP_EFF` = 11/26/2026; layer and item last edited 2026-11-27/28 (follows the FAA 56-day cycle). `maxRecordCount` 2000; JSON, GeoJSON and PBF; pagination supported. | ✅ 2026-11-28 |
| Fields: `OBJECTID, CEILING (int), UNIT, MAP_EFF, LAST_EDIT, LATITUDE, LONGITUDE, GLOBALID, ARPT_COUNT, APT1..5_FAAID / _ICAO / _NAME / _LAANC (0/1) / _Enabled (text), AIRS_COUNT, AIRSPACE_1..5, REGION, Shape__*`. `UNIT` is always `Feet`. | ✅ 2026-11-28 |
| `CEILING` values: 0, 50, 100, …, 400 only (counts: 400 176,593; 0 70,826; 200 57,149; 100 39,695; 300 20,041; 50 7,543; 150 4,639; 250 3,551; 350 962). | ✅ 2026-11-28 |
| **Every cell is an axis-aligned 1/120° × 1/120° square (30″ × 30″).** `Shape__Area_2` min/max 6.9444459e-5 / 6.9444481e-5 deg² (expected 6.9444444e-5), perimeter 0.0333333 deg. `LATITUDE`/`LONGITUDE` are the cell centre (KSAN cell: ring −117.175015…−117.166681 / 32.725005…32.733339, centre −117.170848 / 32.729172). So the grid can be rebuilt from centres: query with `returnGeometry=false`. | ✅ 2026-11-28 |
| `ARPT_COUNT`: 1 → 377,350 cells, 2 → 2,957, 3 → 692 (none with 4–5). Each airport slot has its own `_LAANC` flag and `_Enabled` list. | ✅ 2026-11-28 |
| `APT1_LAANC`: 1 → 342,019, 0 → 38,980. `APT1_Enabled`: `107-AA,107-FC,44809-AA` 340,373; empty 38,980 (= the LAANC 0 cells); `107-AA,44809-AA` 1,644; `107-AA,107-FC` 2. LAANC 0 occurs at every ceiling, not just 0 ft; largest LAANC-0 facilities include KAOO, PABI, PACD, KLAS, KGUS, KCVS. | ✅ 2026-11-28 |
| Volume: cells intersecting a ±0.0833° / ±0.1667° / ±0.5° box — KSAN 393 / 1,025 / 2,005; KLAX 398 / 1,229 / 3,345. | ✅ 2026-11-28 |
| Sample: 32.73, −117.17 (KSAN, Class B) → `CEILING` 0, `APT1_LAANC` 0, `AIRSPACE_1` `B`, `LAST_EDIT` 12/7/2017. | ✅ 2026-11-28 |
| Meaning (FAA item text): the maps show the AGL altitudes at which Part 107 operations can be authorized in the surface areas of controlled airspace; requests above them need a lengthy coordination process; "not updated in real time … reliance … constitutes neither FAA authorization to operate nor evidence of compliance". | ✅ 2026-11-28 (item description) |
| LAANC (FAA LAANC CONOPS and LAANC page, via search excerpts): at or below the grid ceiling is automatically approved; above it up to 400 ft, Part 107 needs further coordination, filed at least 72 h before the start; altitudes are in 50 ft steps from 0 to 400 ft AGL (JO 7400.2). | ⚠️ search excerpts only — faa.gov returns HTTP 403 to automated fetches (2026-11-28) |
| `_Enabled` codes: `107-AA` = Part 107 automatic approval, `107-FC` = Part 107 further coordination, `44809-AA` = recreational (49 USC 44809) automatic approval. The LAANC performance rules v9 also define a `44809-FC` value, which no cell uses. | ⚠️ inferred from the data and search excerpts; not read in the official rules |
| Disagreement: the LAANC CONOPS says further coordination is for Part 107 only; the v9 performance rules list `44809-FC`. The data (no `44809-FC`) matches the CONOPS. | ⚠️ unresolved |
| App query (0.55° lat box, `returnGeometry=false`, 35 fields, 2,000 per page): KSAN area 2,096 cells in 2 pages, ~1 s on the JVM; National City (32.679, −117.079) 2,005 cells; KLAX (33.955, −118.395) 4,050 cells (3 pages) on the emulator. | ✅ 2026-11-28 |
| Emulator end-to-end: 32.67917, −117.07918 → 200 ft KSAN cell with LAANC (CAUTION "LAANC up to 200 ft (KSAN)"); 33.955, −118.395 → 0 ft KLAX cell, LAANC 0 (NO-GO "0 ft LAANC grid (KLAX)"). Map cells line up with the launch pin and the FAA values. | ✅ 2026-11-28 |

### How the app interprets these fields (chunk 10, next release)
- Owner rules (2026-11-28): launch cell ceiling > 0 → CAUTION "Get LAANC authorization up to X ft from <airport>" (`AIR-UASFM-001`); if no facility offers LAANC for the cell, same CAUTION through FAADroneZone (`AIR-UASFM-003`); ceiling 0 → NO-GO (`AIR-UASFM-002`); grid not loaded → CAUTION "LAANC grid unverified" (`AIR-UASFM-004`), only when the launch point is in B/C/D/E-surface; outside every cell → no rule. The planned altitude does not change the status.
- A cell counts as "LAANC available" when any of its facilities has `APTn_LAANC` = 1. At 0 ft the map card says "no automatic approval at 0 ft" (automatic approval is up to the ceiling, so it authorizes nothing there).
- Cache: a snapshot fetched < 24 h ago whose box still surrounds the point (≥ 0.45° inside its edge) is used without a network call; after a live failure, snapshots up to 56 days old (one FAA cycle) are used. Both are marked cached.

## Open-Meteo Forecast API (weather)

- **Endpoint:** `https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..&current=..&hourly=..`
- **Source:** https://open-meteo.com/en/docs
- **Used by:** `LiveWeatherRepository`.

| Fact | Status |
|---|---|
| `cloud_cover` is the total cloud cover as an area fraction, in %. | 📄 docs; ✅ returned for current and hourly, 2026-11-29 |
| `cloud_cover_low` is "low level clouds and fog up to 3 km altitude", in %. `cloud_cover_mid` covers 3–8 km and `cloud_cover_high` from 8 km. | 📄 docs; ✅ returned, 2026-11-29 |
| There is **no cloud base or ceiling height** variable, so the app reports no ceiling height. A ceiling is judged from `cloud_cover_low` ≥ 50 % (broken/overcast), and its height is unknown. | 📄 docs (no such variable listed) |
| The app's request (current and 2 days hourly) returns 200 in about 0.25 s from a home LAN. No auth is needed. | ✅ 2026-11-29 |
| An MDM policy on a Knox tablet (ATLAS) silently broke both Open-Meteo calls: weather failed with no log, and elevation gave "Read timed out". TCP 443 still connected. Removing the policies fixed it. Which policy was responsible is unknown. | ✅ 2026-11-29 (Tab S10 FE) |

## Open-Meteo Elevation API

- **Endpoint:** `https://api.open-meteo.com/v1/elevation?latitude=..&longitude=..` (up to 100 coordinates per call, metres)
- **Used by:** `LiveTerrainRepository`, and the accuracy survey for the terrain floor.

| Fact | Status |
|---|---|
| Returns HTTP 429 "Too Many Requests" under bursty use (seen at about 1 call every 2–3 s of 100-point batches). | ✅ 2026-11-04 |
