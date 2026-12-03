package digital.lumvero.strike.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import digital.lumvero.strike.core.save.ProfileSnapshot
import digital.lumvero.strike.core.save.SaveException
import digital.lumvero.strike.core.save.SaveMigration
import kotlinx.coroutines.flow.first
import java.security.SecureRandom

private val Context.profileStore by preferencesDataStore(name = "lumvero_profile")

/**
 * Spec 17. One versioned JSON envelope in DataStore.
 * [ASSUMPTION] A missing file becomes schema 1 with a SecureRandom seed.
 * A newer schema is refused and the stored text is not rewritten.
 */
class ProfileRepository(private val context: Context) {
    private val key = stringPreferencesKey("envelope")

    suspend fun load(): LoadedProfile {
        val raw = context.profileStore.data.first()[key]
        if (raw == null) {
            val fresh = ProfileSnapshot.fresh(randomSeed())
            save(fresh)
            return LoadedProfile(fresh, refused = false)
        }
        return try {
            LoadedProfile(SaveMigration.migrate(raw.toByteArray(Charsets.UTF_8), randomSeed()), false)
        } catch (error: SaveException.UnknownVersion) {
            LoadedProfile(ProfileSnapshot.fresh(1uL), refused = true)
        } catch (error: SaveException) {
            val fresh = ProfileSnapshot.fresh(randomSeed())
            save(fresh)
            return LoadedProfile(fresh, refused = false)
        }
    }

    suspend fun save(profile: ProfileSnapshot) {
        val text = SaveMigration.encode(profile).toString(Charsets.UTF_8)
        context.profileStore.edit { prefs -> prefs[key] = text }
    }

    private fun randomSeed(): ULong {
        val seed = SecureRandom().nextLong().toULong()
        return if (seed == 0uL) 1uL else seed
    }
}

data class LoadedProfile(val profile: ProfileSnapshot, val refused: Boolean)
