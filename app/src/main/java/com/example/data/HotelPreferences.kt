package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hotelPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "bagus_hotel_prefs")

data class HotelSettings(
    val hotelName: String = "Bagus Hotel Operasional",
    val defaultReporter: String = "Duty Inspector",
    val defaultDepartment: String = DefectDepartment.ENGINEERING.label
)

class HotelPreferences(private val context: Context) {
    private object Keys {
        val HOTEL_NAME = stringPreferencesKey("hotel_name")
        val DEFAULT_REPORTER = stringPreferencesKey("default_reporter")
        val DEFAULT_DEPARTMENT = stringPreferencesKey("default_department")
    }

    val settingsFlow: Flow<HotelSettings> = context.hotelPrefsDataStore.data.map { prefs ->
        HotelSettings(
            hotelName = prefs[Keys.HOTEL_NAME] ?: "Bagus Hotel Operasional",
            defaultReporter = prefs[Keys.DEFAULT_REPORTER] ?: "Duty Inspector",
            defaultDepartment = prefs[Keys.DEFAULT_DEPARTMENT] ?: DefectDepartment.ENGINEERING.label
        )
    }

    suspend fun updateSettings(hotelName: String, defaultReporter: String, defaultDepartment: String) {
        context.hotelPrefsDataStore.edit { prefs ->
            prefs[Keys.HOTEL_NAME] = hotelName.ifBlank { "Bagus Hotel Operasional" }
            prefs[Keys.DEFAULT_REPORTER] = defaultReporter.ifBlank { "Duty Inspector" }
            prefs[Keys.DEFAULT_DEPARTMENT] = defaultDepartment
        }
    }
}
