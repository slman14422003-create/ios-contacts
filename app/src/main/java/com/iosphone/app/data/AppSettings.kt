package com.iosphone.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The few settings the contacts screens read. Same keys and defaults as the Phone app. */
object AppSettings {
    private var prefs: SharedPreferences? = null

    var appearance by mutableIntStateOf(0)
        private set
    var defaultSim by mutableStateOf("")
        private set
    var roamingAssist by mutableStateOf(true)
        private set
    var hideNoNumber by mutableStateOf(false)
        private set
    var sortBy by mutableIntStateOf(0)
        private set
    var nameFormat by mutableIntStateOf(0)
        private set
    var showFavorites by mutableStateOf(false)
        private set
    var showFrequent by mutableStateOf(false)
        private set
    var hiddenSources by mutableStateOf<Set<String>>(emptySet())
        private set
    var exportPhotos by mutableStateOf(true)
        private set
    var showNumbers by mutableStateOf(false)
        private set
    var confirmCall by mutableStateOf(false)
        private set
    var defaultSource by mutableStateOf("")
        private set

    /** iOS 27 Liquid Glass slider: 0 = clear, 1 = fully tinted. */
    val glassClarity: Float get() = com.iosuite.core.SuiteGlass.clarity
    private var appCtx: Context? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("ios_contacts_settings", Context.MODE_PRIVATE)
        prefs = p
        appCtx = context.applicationContext
        appearance = p.getInt("appearance", 0)
        defaultSim = p.getString("default_sim", "").orEmpty()
        roamingAssist = p.getBoolean("roaming_assist", true)
        hideNoNumber = p.getBoolean("hide_no_number", false)
        sortBy = p.getInt("sort_by", 0)
        nameFormat = p.getInt("name_format", 0)
        showFavorites = p.getBoolean("show_favorites", false)
        showFrequent = p.getBoolean("show_frequent", false)
        hiddenSources = p.getStringSet("hidden_sources", emptySet())?.toSet().orEmpty()
        exportPhotos = p.getBoolean("export_photos", true)
        showNumbers = p.getBoolean("show_numbers", false)
        confirmCall = p.getBoolean("confirm_call", false)
        defaultSource = p.getString("default_source", "").orEmpty()
        com.iosuite.core.SuiteGlass.init(context, p.getFloat("glass_clarity", 0.45f).coerceIn(0f, 1f))
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        val e = prefs?.edit() ?: return
        e.block()
        e.apply()
    }

    fun changeAppearance(value: Int) {
        appearance = value
        edit { putInt("appearance", value) }
    }

    fun changeDefaultSim(value: String) {
        defaultSim = value
        edit { putString("default_sim", value) }
    }

    fun changeRoamingAssist(value: Boolean) {
        roamingAssist = value
        edit { putBoolean("roaming_assist", value) }
    }

    fun changeHideNoNumber(value: Boolean) {
        hideNoNumber = value
        edit { putBoolean("hide_no_number", value) }
    }

    fun changeSortBy(value: Int) {
        sortBy = value
        edit { putInt("sort_by", value) }
    }

    fun changeNameFormat(value: Int) {
        nameFormat = value
        edit { putInt("name_format", value) }
    }

    fun changeShowFavorites(value: Boolean) {
        showFavorites = value
        edit { putBoolean("show_favorites", value) }
    }

    fun changeShowFrequent(value: Boolean) {
        showFrequent = value
        edit { putBoolean("show_frequent", value) }
    }

    fun changeSourceHidden(key: String, hidden: Boolean) {
        val next = if (hidden) hiddenSources + key else hiddenSources - key
        hiddenSources = next
        edit { putStringSet("hidden_sources", HashSet(next)) }
    }

    fun changeExportPhotos(value: Boolean) {
        exportPhotos = value
        edit { putBoolean("export_photos", value) }
    }

    fun changeShowNumbers(value: Boolean) {
        showNumbers = value
        edit { putBoolean("show_numbers", value) }
    }

    fun changeConfirmCall(value: Boolean) {
        confirmCall = value
        edit { putBoolean("confirm_call", value) }
    }

    fun changeDefaultSource(key: String) {
        defaultSource = key
        edit { putString("default_source", key) }
    }

    fun changeGlassClarity(value: Float) {
        appCtx?.let { com.iosuite.core.SuiteGlass.set(it, value) }
    }
}
