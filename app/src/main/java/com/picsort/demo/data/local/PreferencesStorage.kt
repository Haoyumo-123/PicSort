package com.picsort.demo.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.picsort.demo.domain.Sort
import com.picsort.demo.navigation.Appearance
import kotlinx.coroutines.flow.map

private val Context.picSortPreferences by preferencesDataStore("appearance_settings")

data class PicSortPreferences(
    val appearance: Appearance = Appearance.SYSTEM,
    val haptics: Boolean = true,
    val sort: Sort = Sort.NEWEST,
    val photoPreset: String = "均衡",
    val videoPreset: String = "高清 1080P",
)

class PreferencesStorage(context: Context) {
    private val store = context.picSortPreferences
    private val appearance = stringPreferencesKey("appearance")
    private val haptics = booleanPreferencesKey("haptics")
    private val sort = stringPreferencesKey("sort")
    private val photoPreset = stringPreferencesKey("photo_preset")
    private val videoPreset = stringPreferencesKey("video_preset")

    val values = store.data.map {
        PicSortPreferences(enumValueOr(it[appearance], Appearance.SYSTEM), it[haptics] ?: true,
            enumValueOr(it[sort], Sort.NEWEST), it[photoPreset] ?: "均衡", it[videoPreset] ?: "高清 1080P")
    }

    suspend fun appearance(value: Appearance) = write(appearance, value.name)
    suspend fun haptics(value: Boolean) = write(haptics, value)
    suspend fun sort(value: Sort) = write(sort, value.name)
    suspend fun preset(photo: Boolean, value: String) = write(if (photo) photoPreset else videoPreset, value)

    private suspend fun <T> write(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }
}
