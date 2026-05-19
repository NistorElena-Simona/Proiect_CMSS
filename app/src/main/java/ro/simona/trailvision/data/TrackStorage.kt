package ro.simona.trailvision.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import ro.simona.trailvision.model.SavedTrack

class TrackStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadTracks(): List<SavedTrack> {
        val raw = prefs.getString(KEY_TRACKS, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SavedTrack>>() {}.type
            gson.fromJson<List<SavedTrack>>(raw, type)
        }.getOrDefault(emptyList())
    }

    fun saveTracks(tracks: List<SavedTrack>) {
        val raw = gson.toJson(tracks)
        prefs.edit().putString(KEY_TRACKS, raw).apply()
    }

    companion object {
        private const val PREF_NAME = "trailvision_prefs"
        private const val KEY_TRACKS = "saved_tracks"
    }
}
