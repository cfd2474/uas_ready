package com.taksolutions.uasready.data.repository

import android.content.SharedPreferences
import com.taksolutions.uasready.domain.model.Aircraft
import org.junit.Assert.*
import org.junit.Test

/** Custom aircraft must survive an app restart (they were silently dropped on every restart before v1.5.5). */
class CustomAircraftPersistenceTest {

    @Test
    fun customAircraftAndSelectionReloadAfterRestart() {
        val prefs = InMemoryPrefs()
        val custom = Aircraft.getDefault().copy(id = "custom_test_1", displayName = "Test Custom", isCustom = true)

        PersistentAircraftRepository(prefs).saveCustomAircraft(custom)

        val restarted = PersistentAircraftRepository(prefs)
        assertTrue(restarted.aircraftListState.value.any { it.id == "custom_test_1" && it.displayName == "Test Custom" })
        assertEquals("custom_test_1", restarted.selectedAircraftState.value.id)
        assertEquals(Aircraft.PRESETS.size + 1, restarted.aircraftListState.value.size)
    }

    @Test
    fun corruptStoredListFallsBackToPresets() {
        val prefs = InMemoryPrefs().apply { edit().putString("custom_aircraft_list", "{not json").apply() }
        val repo = PersistentAircraftRepository(prefs)
        assertEquals(Aircraft.PRESETS.size, repo.aircraftListState.value.size)
    }

    /** Minimal synchronous SharedPreferences for JVM tests. */
    private class InMemoryPrefs : SharedPreferences {
        private val map = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String, defValue: String?) = map[key] as String? ?: defValue
        override fun getStringSet(key: String, defValues: MutableSet<String>?) =
            @Suppress("UNCHECKED_CAST") (map[key] as MutableSet<String>? ?: defValues)
        override fun getInt(key: String, defValue: Int) = map[key] as Int? ?: defValue
        override fun getLong(key: String, defValue: Long) = map[key] as Long? ?: defValue
        override fun getFloat(key: String, defValue: Float) = map[key] as Float? ?: defValue
        override fun getBoolean(key: String, defValue: Boolean) = map[key] as Boolean? ?: defValue
        override fun contains(key: String) = key in map
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removed = mutableSetOf<String>()
            private var clear = false
            override fun putString(k: String, v: String?) = apply { pending[k] = v }
            override fun putStringSet(k: String, v: MutableSet<String>?) = apply { pending[k] = v }
            override fun putInt(k: String, v: Int) = apply { pending[k] = v }
            override fun putLong(k: String, v: Long) = apply { pending[k] = v }
            override fun putFloat(k: String, v: Float) = apply { pending[k] = v }
            override fun putBoolean(k: String, v: Boolean) = apply { pending[k] = v }
            override fun remove(k: String) = apply { removed += k }
            override fun clear() = apply { clear = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (clear) map.clear()
                removed.forEach { map.remove(it) }
                map.putAll(pending)
            }
        }
    }
}
