package com.taksolutions.uasready.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.taksolutions.uasready.data.location.DeviceLocationManager
import com.taksolutions.uasready.data.repository.*
import com.taksolutions.uasready.domain.engine.AssessmentContext
import com.taksolutions.uasready.domain.engine.AssessmentEngine
import com.taksolutions.uasready.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.taksolutions.uasready.data.repository.PersistentAircraftRepository
import com.taksolutions.uasready.domain.model.PilotAuthorityType
import com.taksolutions.uasready.ui.presentation.TelemetryFreshness
import com.taksolutions.uasready.ui.presentation.FetchFailureText
import com.taksolutions.uasready.ui.theme.AppThemeMode

data class MainUiState(
    val selectedAircraft: Aircraft = Aircraft.getDefault(),
    val allAircraft: List<Aircraft> = Aircraft.PRESETS,
    val currentPilot: Pilot = Pilot.getDefault(),
    val isPilotSelectionPending: Boolean = true,
    val showFirstTimeFleetSetup: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.AUTO,
    val currentLocation: LocationInfo = LocationInfo.unknown(),
    /** The last refresh found no GPS fix, so nothing was assessed. */
    val locationUnavailable: Boolean = false,
    val flightWindow: FlightWindow = FlightWindow.defaultTwoHours(),
    val plannedAltitudeAglFt: Double = 400.0,
    val isLiveLoading: Boolean = false,
    val liveErrorMessage: String? = null,
    /** Short reason the last live weather fetch failed (e.g. "timed out"); null when it succeeded. */
    val weatherFailureReason: String? = null,
    val assessmentResult: AssessmentResult? = null,
    val weatherObservation: WeatherObservation? = null,
    val weatherForecast: WeatherForecast? = null,
    val airspaceInfo: AirspaceInfo? = null,
    val estimatedGnss: GnssEstimation? = null,
    val selectedCategoryFilter: AssessmentCategory? = null,
    val scrollToForecastOnDetail: Boolean = false,
    /** When a refresh last brought live (not cached) data; null until one has. Drives the header age. */
    val lastLiveDataEpochMs: Long? = null,
    /** When a refresh last completed, successful or not. Drives the 10-minute auto-refresh. */
    val lastRefreshAttemptEpochMs: Long = System.currentTimeMillis(),
    /** How much of the last refresh was live; null before the first refresh completes. */
    val telemetryFreshness: TelemetryFreshness? = null,
    val spaceWeather: SpaceWeather? = null,
    val nearbyAirports: List<AirportCtafResult> = emptyList(),
    val airportWarningZones: List<AirportWarningZone> = emptyList(),
    /** UAS Facility Map (LAANC grid) around the launch point for the map layer; null until loaded. */
    val uasfmGrid: com.taksolutions.uasready.domain.geo.UasfmGrid? = null,
    /** The last refresh hit the FAA ArcGIS org-wide quota (airspace, national security or LAANC grid). */
    val faaQuotaLimited: Boolean = false,
    /** When the automatic quota retry will run; null when none is scheduled. */
    val faaRetryAtEpochMs: Long? = null
)

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val weatherRepo: WeatherRepository = CachingWeatherRepository(
        delegate = RetryingWeatherRepository(LiveWeatherRepository()),
        store = FileWeatherSnapshotStore(java.io.File(application.filesDir, "weather_cache.json"))
    ),
    private val spaceWeatherRepo: SpaceWeatherRepository = LiveSpaceWeatherRepository(),
    private val solarRepo: SolarRepository = AstronomicalSolarRepository(),
    private val airspaceRepo: AirspaceRepository = CachingAirspaceRepository(
        delegate = LiveAirspaceRepository(),
        store = FileAirspaceSnapshotStore(java.io.File(application.filesDir, "airspace_cache.json"))
    ),
    private val airspaceClassifier: com.taksolutions.uasready.domain.engine.AirspaceClassifier =
        com.taksolutions.uasready.domain.engine.AirspaceClassifier(),
    private val terrainRepo: TerrainRepository = LiveTerrainRepository(),
    private val tfrRepo: TfrRepository = LiveTfrRepository(
        store = FileTfrDetailStore(java.io.File(application.filesDir, "tfr_cache.json"))
    ),
    private val tfrEvaluator: com.taksolutions.uasready.domain.engine.TfrEvaluator =
        com.taksolutions.uasready.domain.engine.TfrEvaluator(),
    private val securityRepo: SecurityAirspaceRepository = CachingSecurityAirspaceRepository(
        delegate = LiveSecurityAirspaceRepository(),
        store = FileSecuritySnapshotStore(java.io.File(application.filesDir, "security_cache.json"))
    ),
    private val securityEvaluator: com.taksolutions.uasready.domain.engine.SecurityAirspaceEvaluator =
        com.taksolutions.uasready.domain.engine.SecurityAirspaceEvaluator(),
    private val uasfmRepo: UasFacilityMapRepository = CachingUasFacilityMapRepository(
        delegate = LiveUasFacilityMapRepository(),
        store = FileUasfmSnapshotStore(java.io.File(application.filesDir, "uasfm_cache.json"))
    ),
    private val aircraftRepo: AircraftRepository = PersistentAircraftRepository(application),
    private val pilotRepo: PilotRepository = PersistentPilotRepository(SharedPreferencesPilotAuthorityStore(application)),
    private val assessmentEngine: AssessmentEngine = AssessmentEngine(),
    private val locationManager: DeviceLocationManager = DeviceLocationManager(application),
    private val airportWarningRepo: AirportWarningZoneRepository = LiveAirportWarningZoneRepository(application)
) : AndroidViewModel(application) {

    private val setupPrefs = application.getSharedPreferences("uas_ready_setup_prefs", android.content.Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        MainUiState(
            showFirstTimeFleetSetup = !setupPrefs.getBoolean("has_completed_initial_setup", false),
            // A pilot authority chosen on an earlier launch is remembered; ask only the first time.
            isPilotSelectionPending = !pilotRepo.hasConfirmedSelection,
            currentPilot = pilotRepo.pilotState.value
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    companion object {
        private const val TAG = "MainViewModel"
        private const val NEARBY_RADIUS_NM = 30.0
        private const val WARNING_ZONE_RADIUS_DEG = 0.55
    }

    /** The in-flight telemetry refresh. A newer refresh cancels it so stale results never overwrite fresh ones. */
    private var refreshJob: Job? = null

    /** Retry after an FAA quota rejection (server hint: 60 s); reset by a refresh the user starts. */
    private val quotaRetryPolicy = FaaQuotaRetryPolicy()
    private var quotaRetryJob: Job? = null
    private var quotaRetryAttempt = 0

    /** The in-flight nearby-airport lookup (used when no full refresh follows a location change). */
    private var nearbyJob: Job? = null

    private data class NearbyAviation(
        val airports: List<AirportCtafResult>,
        val warningZones: List<AirportWarningZone>
    )

    private data class FetchedTelemetry(
        val weather: Result<Pair<WeatherObservation, WeatherForecast>>,
        val space: Result<SpaceWeather>,
        val airspace: Result<AirspaceSnapshot>,
        val terrain: Result<TerrainObstructionProfile>,
        val tfr: Result<TfrSnapshot>,
        val security: Result<SecurityAirspaceSnapshot>,
        val uasfm: Result<com.taksolutions.uasready.domain.model.UasfmSnapshot>
    )

    /** CTAF spatial scan + SQLite warning-zone query. Disk/CPU bound, so never on the main thread. */
    private suspend fun lookupNearbyAviation(lat: Double, lon: Double): NearbyAviation = withContext(Dispatchers.IO) {
        NearbyAviation(
            airports = CtafLookupHelper.findAirportsWithinRadius(lat, lon, NEARBY_RADIUS_NM),
            warningZones = airportWarningRepo.getWarningZones(lat, lon, WARNING_ZONE_RADIUS_DEG)
        )
    }

    private fun refreshNearbyAviation(lat: Double, lon: Double) {
        nearbyJob?.cancel()
        nearbyJob = viewModelScope.launch {
            val nearby = lookupNearbyAviation(lat, lon)
            _uiState.update { it.copy(nearbyAirports = nearby.airports, airportWarningZones = nearby.warningZones) }
        }
    }

    init {
        // Collect aircraft and pilot state
        viewModelScope.launch {
            aircraftRepo.aircraftListState.collect { list ->
                _uiState.update { it.copy(allAircraft = list) }
            }
        }
        viewModelScope.launch {
            aircraftRepo.selectedAircraftState.collect { selected ->
                _uiState.update { it.copy(selectedAircraft = selected) }
                if (!_uiState.value.isPilotSelectionPending && !_uiState.value.showFirstTimeFleetSetup) {
                    reevaluateAssessment()
                }
            }
        }
        viewModelScope.launch {
            pilotRepo.pilotState.collect { pilot ->
                _uiState.update { it.copy(currentPilot = pilot) }
                if (!_uiState.value.isPilotSelectionPending && !_uiState.value.showFirstTimeFleetSetup) {
                    reevaluateAssessment()
                }
            }
        }

        // Auto-refresh telemetry when age reaches >= 10 minutes
        viewModelScope.launch {
            while (isActive) {
                delay(10_000L)
                val state = _uiState.value
                if (!state.isPilotSelectionPending && !state.showFirstTimeFleetSetup && !state.isLiveLoading) {
                    val elapsed = System.currentTimeMillis() - state.lastRefreshAttemptEpochMs
                    if (elapsed >= 10 * 60 * 1000L) {
                        Log.i(TAG, "Telemetry age exceeded 10m ($elapsed ms). Performing auto-refresh.")
                        fetchLiveData()
                    }
                }
            }
        }

        // Try to obtain initial GPS location silently if permission is already granted
        val defaultLoc = _uiState.value.currentLocation
        refreshNearbyAviation(defaultLoc.latitude, defaultLoc.longitude)
        if (isReadyToAssess()) {
            fetchLiveData() // pilot authority remembered: start the evaluation straight away (includes a GPS fix)
        } else {
            refreshGpsLocation(silent = true)
        }
    }

    private fun isReadyToAssess(): Boolean =
        !_uiState.value.isPilotSelectionPending && !_uiState.value.showFirstTimeFleetSetup

    fun refreshGpsLocation(silent: Boolean = false) {
        viewModelScope.launch {
            try {
                val gpsLoc = locationManager.getCurrentLocation()
                if (gpsLoc != null) {
                    Log.i(TAG, "GPS location acquired: ${gpsLoc.formattedCoordinates} (${gpsLoc.displayName})")
                    _uiState.update { it.copy(currentLocation = gpsLoc) }
                    if (!_uiState.value.isPilotSelectionPending) {
                        fetchLiveData() // also refreshes nearby airports / warning zones
                    } else {
                        refreshNearbyAviation(gpsLoc.latitude, gpsLoc.longitude)
                    }
                } else if (!silent) {
                    Log.w(TAG, "Could not acquire GPS fix (permission not granted or no GPS signal)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error acquiring GPS location: ${e.message}", e)
            }
        }
    }

    /** [fromQuotaRetry]: started by the automatic FAA-quota retry, so its attempt counter continues. */
    fun fetchLiveData(fromQuotaRetry: Boolean = false) {
        if (!fromQuotaRetry) {
            quotaRetryJob?.cancel()
            quotaRetryAttempt = 0
        }
        refreshJob?.cancel()
        nearbyJob?.cancel() // the refresh below recomputes nearby data for the latest location
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLiveLoading = true, liveErrorMessage = null) }

            // Check if we can get fresh GPS location first
            val gpsLoc = locationManager.getCurrentLocation()
            if (gpsLoc != null) {
                _uiState.update { it.copy(currentLocation = gpsLoc) }
            }

            val state = _uiState.value
            if (!state.currentLocation.hasFix) {
                // Never assess a place the user is not at (chunk 15): wait for a real fix.
                Log.w(TAG, "No GPS fix: not assessing")
                _uiState.update {
                    it.copy(
                        isLiveLoading = false,
                        locationUnavailable = true,
                        assessmentResult = null,
                        weatherObservation = null,
                        weatherForecast = null,
                        airspaceInfo = null,
                        uasfmGrid = null,
                        estimatedGnss = null,
                        telemetryFreshness = null,
                        lastRefreshAttemptEpochMs = System.currentTimeMillis()
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(locationUnavailable = false) }
            val lat = state.currentLocation.latitude
            val lon = state.currentLocation.longitude

            // Independent sources: fetch concurrently so latency is the slowest source, not the sum.
            val fetched = coroutineScope {
                // Local lookups publish immediately; they must not wait on the slowest network source.
                launch {
                    val nearby = lookupNearbyAviation(lat, lon)
                    _uiState.update { it.copy(nearbyAirports = nearby.airports, airportWarningZones = nearby.warningZones) }
                }
                val weather = async { weatherRepo.getWeatherData(lat, lon) }
                val space = async { spaceWeatherRepo.getSpaceWeather() }
                val airspaceAsync = async { airspaceRepo.getAirspaceSnapshot(lat, lon) }
                val terrain = async { terrainRepo.getTerrainProfile(lat, lon) }
                val tfr = async { tfrRepo.getTfrSnapshot() }
                val security = async { securityRepo.getSecurityAirspace(lat, lon) }
                val uasfm = async { uasfmRepo.getFacilityMap(lat, lon) }
                FetchedTelemetry(weather.await(), space.await(), airspaceAsync.await(), terrain.await(), tfr.await(), security.await(), uasfm.await())
            }
            val weatherResult = fetched.weather
            val spaceResult = fetched.space
            val airspaceResult = fetched.airspace
            val terrainResult = fetched.terrain
            val sunData = solarRepo.calculateSunData(lat, lon, System.currentTimeMillis())

            val weatherPair = weatherResult.getOrNull()
            val weatherLive = weatherPair?.first?.isStale == false
            weatherResult.exceptionOrNull()?.let { Log.w(TAG, "Weather unavailable: ${it::class.java.simpleName}: ${it.message}") }
            if (weatherPair != null && !weatherLive) Log.w(TAG, "Weather served from cache (observed ${weatherPair.first.timestampEpochMs})")
            val spaceWeather = spaceResult.getOrNull()
            val terrainProfile = terrainResult.getOrNull()
            // Decide what airspace applies at the launch point. MSL floors need ground elevation
            // (DEM from the terrain lookup); without it the classifier is conservative.
            val now = System.currentTimeMillis()
            val activeFlightWindow = if (state.flightWindow.startEpochMs < now - 60_000L) {
                FlightWindow.defaultTwoHours(now)
            } else {
                state.flightWindow
            }
            val classified = airspaceResult.getOrNull()?.let { snapshot ->
                airspaceClassifier.classify(
                    snapshot = snapshot,
                    latitude = lat,
                    longitude = lon,
                    groundElevationFt = terrainProfile?.launchElevationFt,
                    plannedAltitudeAglFt = state.plannedAltitudeAglFt
                )
            }
            // National-security UAS layers: only a full answer may set securityAirspaceSourced.
            val security = fetched.security.getOrNull()?.let { securityEvaluator.evaluate(it, lat, lon) }
            val classifiedWithSecurity = if (classified != null && security != null) {
                Log.i(TAG, "National security evaluated: inside=${security.sitesAtLaunchPoint.map { it.faaId }} " +
                    "nearby=${security.sitesNearby.map { it.faaId }} dc=${security.dcSfraZone} mapZones=${security.mapZones.size}")
                classified.copy(
                    securityAirspaceSourced = true,
                    nationalSecuritySitesAtLaunch = security.sitesAtLaunchPoint,
                    nationalSecuritySitesNearby = security.sitesNearby,
                    dcSfraZone = security.dcSfraZone,
                    securityAirspaceCachedAtEpochMs = fetched.security.getOrNull()?.takeIf { it.isCached }?.fetchedEpochMs,
                    zones = classified.zones + security.mapZones
                )
            } else {
                if (security == null) Log.w(TAG, "National security unverified: ${fetched.security.exceptionOrNull()?.message}")
                classified
            }
            // LAANC grid: only a snapshot whose box covers the launch point may set uasFacilityMapSourced.
            val uasfmGrid = fetched.uasfm.getOrNull()?.let { com.taksolutions.uasready.domain.geo.UasfmGrid(it) }
            val classifiedWithGrid = if (classifiedWithSecurity != null && uasfmGrid != null && uasfmGrid.covers(lat, lon)) {
                val cell = uasfmGrid.cellAt(lat, lon)
                Log.i(TAG, "UAS Facility Map evaluated: cells=${uasfmGrid.cellCount} cached=${uasfmGrid.snapshot.isCached} " +
                    "effective=${uasfmGrid.snapshot.effectiveDate} launchCell=${cell?.let { "${it.ceilingFt} ft laanc=${it.laancAvailable} ${it.facilities.map { f -> f.displayId }}" } ?: "none"}")
                classifiedWithSecurity.copy(
                    uasFacilityMapSourced = true,
                    uasFacilityMapCell = cell,
                    uasFacilityMapEffectiveDate = uasfmGrid.snapshot.effectiveDate
                )
            } else {
                if (uasfmGrid == null) Log.w(TAG, "UAS Facility Map unverified: ${fetched.uasfm.exceptionOrNull()?.message}")
                classifiedWithSecurity
            }
            // TFRs: only an answer from the live FAA feed may set tfrDataSourced.
            val tfrSnapshot = fetched.tfr.getOrNull()
            val airspace = if (classifiedWithGrid != null && tfrSnapshot != null) {
                val tfr = tfrEvaluator.evaluate(
                    snapshot = tfrSnapshot,
                    latitude = lat,
                    longitude = lon,
                    groundElevationFt = terrainProfile?.launchElevationFt,
                    plannedAltitudeAglFt = state.plannedAltitudeAglFt,
                    window = activeFlightWindow,
                    launchStateCode = state.currentLocation.stateCode,
                    securityLayersSourced = security != null
                )
                Log.i(TAG, "TFRs evaluated: active=${tfr.active.map { it.id }} scheduled=${tfr.scheduledOutsideWindow.map { it.id }} " +
                    "unmappedRegional=${tfr.unmappedRegional.map { it.id }} nationwide=${tfr.unmappedNationwideCount} mapZones=${tfr.mapZones.size} state=${state.currentLocation.stateCode}")
                classifiedWithGrid.copy(
                    activeTfrs = tfr.active,
                    tfrDataSourced = true,
                    scheduledTfrsOutsideWindow = tfr.scheduledOutsideWindow,
                    unmappedRegionalTfrs = tfr.unmappedRegional,
                    unmappedNationwideTfrCount = tfr.unmappedNationwideCount,
                    zones = classifiedWithGrid.zones + tfr.mapZones
                )
            } else {
                if (tfrSnapshot == null) Log.w(TAG, "TFRs unverified: ${fetched.tfr.exceptionOrNull()?.message}")
                classifiedWithGrid
            }
            if (airspace != null) {
                Log.i(TAG, "Airspace classified: primary=${airspace.primaryClass} auth=${airspace.controlledAirspaceAuthorizationRequired} " +
                    "specialUse=${airspace.specialUseType} zones=${airspace.zones.size} groundFt=${airspace.groundElevationFt?.toInt()} cached=${airspace.isStale}")
            } else {
                Log.w(TAG, "Airspace unavailable: ${airspaceResult.exceptionOrNull()?.message}")
            }

            val gnss = spaceWeather?.let {
                GnssEstimation.estimate(
                    latitude = lat,
                    elevationFt = state.currentLocation.elevationFt,
                    kpIndex = it.currentKpIndex,
                    terrainProfile = terrainProfile
                )
            }

            val freshness = TelemetryFreshness.of(
                listOf(
                    weatherLive, // cached weather is not live
                    spaceResult.isSuccess,
                    airspace != null && !airspace.isStale, // cached airspace is not live
                    terrainResult.isSuccess,
                    fetched.tfr.isSuccess,
                    fetched.security.getOrNull()?.isCached == false, // a cached national-security check is not live
                    fetched.uasfm.isSuccess
                )
            )

            val context = AssessmentContext(
                aircraft = state.selectedAircraft,
                pilot = state.currentPilot,
                weather = weatherPair?.first,
                forecast = weatherPair?.second,
                spaceWeather = spaceWeather,
                airspace = airspace,
                sunData = sunData,
                flightWindow = activeFlightWindow,
                location = state.currentLocation,
                gnss = gnss,
                terrainProfile = terrainProfile,
                plannedAltitudeAglFt = state.plannedAltitudeAglFt,
                hasInternetConnection = weatherLive || spaceResult.isSuccess
            )

            val assessment = assessmentEngine.assess(context)
            val quotaHit = listOf(fetched.airspace, fetched.security, fetched.uasfm)
                .any { FaaQuotaRetryPolicy.isQuotaFailure(it.exceptionOrNull()) }
            _uiState.update {
                it.copy(
                    isLiveLoading = false,
                    assessmentResult = assessment,
                    weatherObservation = weatherPair?.first,
                    weatherForecast = weatherPair?.second,
                    airspaceInfo = airspace,
                    uasfmGrid = uasfmGrid ?: it.uasfmGrid?.takeIf { g -> g.covers(lat, lon) },
                    estimatedGnss = gnss,
                    spaceWeather = spaceWeather,
                    telemetryFreshness = freshness,
                    lastRefreshAttemptEpochMs = now,
                    lastLiveDataEpochMs = if (freshness == TelemetryFreshness.OFFLINE) it.lastLiveDataEpochMs else now,
                    liveErrorMessage = if (weatherResult.isFailure) "Live Weather Fetch Failed" else null,
                    weatherFailureReason = FetchFailureText.reason(weatherResult.exceptionOrNull()),
                    faaQuotaLimited = quotaHit
                )
            }
            scheduleQuotaRetry(quotaHit)
        }
    }

    private fun scheduleQuotaRetry(quotaHit: Boolean) {
        if (!quotaHit) {
            quotaRetryAttempt = 0
            _uiState.update { it.copy(faaRetryAtEpochMs = null) }
            return
        }
        val delayMs = quotaRetryPolicy.delayBefore(++quotaRetryAttempt)
        if (delayMs == null) {
            Log.w(TAG, "FAA ArcGIS quota still exceeded after ${quotaRetryPolicy.maxAttempts} retries; waiting for the next refresh")
            _uiState.update { it.copy(faaRetryAtEpochMs = null) }
            return
        }
        Log.w(TAG, "FAA ArcGIS quota exceeded; retry $quotaRetryAttempt/${quotaRetryPolicy.maxAttempts} in ${delayMs / 1000} s")
        _uiState.update { it.copy(faaRetryAtEpochMs = System.currentTimeMillis() + delayMs) }
        quotaRetryJob?.cancel()
        quotaRetryJob = viewModelScope.launch {
            delay(delayMs)
            fetchLiveData(fromQuotaRetry = true)
        }
    }

    fun reevaluateAssessment() {
        fetchLiveData()
    }

    fun navigateToForecastDetail() {
        _uiState.update {
            it.copy(
                selectedCategoryFilter = null,
                scrollToForecastOnDetail = true
            )
        }
    }

    fun clearScrollToForecast() {
        _uiState.update {
            it.copy(scrollToForecastOnDetail = false)
        }
    }

    fun selectAircraft(aircraftId: String) {
        aircraftRepo.selectAircraft(aircraftId)
    }

    fun saveCustomAircraft(aircraft: Aircraft) {
        aircraftRepo.saveCustomAircraft(aircraft)
    }

    fun deleteCustomAircraft(aircraftId: String) {
        aircraftRepo.deleteCustomAircraft(aircraftId)
    }

    fun updateLocation(location: LocationInfo) {
        viewModelScope.launch {
            val updatedLoc = if (location.ctafFrequency == null) {
                val ctafResult = withContext(Dispatchers.IO) {
                    CtafLookupHelper.findNearestCtaf(location.latitude, location.longitude)
                }
                if (ctafResult != null) {
                    location.copy(
                        ctafFrequency = ctafResult.frequencyMhz,
                        ctafType = ctafResult.type,
                        nearestAirportIdent = ctafResult.ident,
                        nearestAirportName = ctafResult.name,
                        nearestAirportDistanceNm = ctafResult.distanceNm
                    )
                } else {
                    location
                }
            } else {
                location
            }
            _uiState.update { it.copy(currentLocation = updatedLoc) }
            if (!_uiState.value.isPilotSelectionPending) {
                fetchLiveData() // also refreshes nearby airports / warning zones
            } else {
                refreshNearbyAviation(updatedLoc.latitude, updatedLoc.longitude)
            }
        }
    }

    fun updateFlightWindow(startMs: Long, endMs: Long) {
        _uiState.update { it.copy(flightWindow = FlightWindow(startMs, endMs)) }
        if (!_uiState.value.isPilotSelectionPending) {
            fetchLiveData()
        }
    }

    fun completeFirstTimeFleetSetup() {
        _uiState.update { it.copy(showFirstTimeFleetSetup = false) }
        if (isReadyToAssess()) fetchLiveData()
    }

    fun setPilotAuthority(authority: PilotAuthorityType) {
        pilotRepo.setAuthority(authority)
        setupPrefs.edit().putBoolean("has_completed_initial_setup", true).apply()
        _uiState.update {
            it.copy(
                currentPilot = Pilot(activeAuthority = authority),
                isPilotSelectionPending = false,
                showFirstTimeFleetSetup = false
            )
        }
        fetchLiveData()
    }

    fun setCategoryFilter(category: AssessmentCategory?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
    }
}
