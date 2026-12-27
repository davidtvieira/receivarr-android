package tv.receivarr.app.core.data

import androidx.annotation.VisibleForTesting
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import tv.receivarr.app.core.model.Profile
import tv.receivarr.app.core.net.json

private val Context.userStore by preferencesDataStore("users")

enum class PictureSize { FIT, FILL, STRETCH }

/** What the app keeps about one viewer on this TV. */
@Serializable
data class UserData(
    val recents: List<String> = emptyList(),
    val lastWatched: LastWatched? = null,
    val pictureSize: PictureSize = PictureSize.FIT,
    /** Local copy of the synced keys; the only copy when there is no companion server. */
    val profile: Profile = Profile(),
    /** What the companion last said of [SyncedSettings]: what differs from it was changed here since. */
    val agreed: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class LastWatched(val channelId: String, val programmeStart: Long?)

/** One JSON blob per username in a DataStore. */
class UserStore(private val context: Context) {

    private fun key(user: String) = stringPreferencesKey("user:$user")

    fun data(user: String): Flow<UserData> = context.userStore.data.map { p ->
        p[key(user)]?.let { runCatching { json.decodeFromString<UserData>(it) }.getOrNull() } ?: UserData()
    }

    @VisibleForTesting
    suspend fun clear() = context.userStore.edit { it.clear() }

    suspend fun update(user: String, change: (UserData) -> UserData) {
        context.userStore.edit { p ->
            val current = p[key(user)]?.let { runCatching { json.decodeFromString<UserData>(it) }.getOrNull() } ?: UserData()
            p[key(user)] = json.encodeToString(UserData.serializer(), change(current))
        }
    }
}
