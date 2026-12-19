package com.nothinghapp.core
import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nothinghapp.model.AppSettings
import com.nothinghapp.model.ServerProfile
import com.nothinghapp.model.SubscriptionInfo
object AppStorage {
private const val PREF_NAME = "nothinghapp_state_v3"
private val gson = Gson()
fun saveProfiles(context: Context, list: List<ServerProfile>) {
context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.edit().putString("profiles", gson.toJson(list)).apply()
}
fun loadProfiles(context: Context): List<ServerProfile> {
val json = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.getString("profiles", null) ?: return ProxyParser.defaults()
return try {
val type = object : TypeToken<List<ServerProfile>>() {}.type
gson.fromJson<List<ServerProfile>>(json, type).ifEmpty { ProxyParser.defaults() }
} catch (_: Exception) { ProxyParser.defaults() }
}
fun saveSubscriptions(context: Context, list: List<SubscriptionInfo>) {
context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.edit().putString("subs", gson.toJson(list)).apply()
}
fun loadSubscriptions(context: Context): List<SubscriptionInfo> {
val json = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.getString("subs", null) ?: return emptyList()
return try {
val type = object : TypeToken<List<SubscriptionInfo>>() {}.type
gson.fromJson(json, type) ?: emptyList()
} catch (_: Exception) { emptyList() }
}
fun saveSettings(context: Context, settings: AppSettings) {
context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.edit().putString("settings", gson.toJson(settings)).apply()
}
fun loadSettings(context: Context): AppSettings {
val json = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
.getString("settings", null) ?: return AppSettings()
return try {
gson.fromJson(json, AppSettings::class.java) ?: AppSettings()
} catch (_: Exception) { AppSettings() }
}
}
