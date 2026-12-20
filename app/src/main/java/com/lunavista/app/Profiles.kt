package com.lunavista.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

internal const val PROFILE_LIMIT = 100
internal const val SCHEDULE_LIMIT = 100
internal const val NAME_LIMIT = 60

private val profileId = Regex("[A-Za-z0-9_-]{1,80}")

internal data class VistaProfile(val id: String, val name: String, val settings: VistaSettings)

internal data class ProfileBook(
    val profiles: List<VistaProfile> = emptyList(),
    val schedule: ProfileSchedule = ProfileSchedule()
) {
    fun validate() {
        require(profiles.size <= PROFILE_LIMIT && schedule.rules.size <= SCHEDULE_LIMIT)
        val ids = HashSet<String>()
        val names = HashSet<String>()
        for (profile in profiles) {
            require(profile.id.matches(profileId) && ids.add(profile.id))
            require(profile.name == profile.name.trim() && profile.name.length in 1..NAME_LIMIT &&
                profile.name.none { it.isISOControl() } && names.add(profile.name.lowercase()))
        }
        schedule.validate(profiles)
    }

    fun save(name: String, settings: VistaSettings, id: String? = null): ProfileBook {
        val profile = VistaProfile(id ?: UUID.randomUUID().toString(), name.trim(), settings)
        val updated = if (id == null) profiles + profile else {
            require(profiles.any { it.id == id })
            profiles.map { if (it.id == id) profile else it }
        }
        return copy(profiles = updated).also { it.validate() }
    }
}

/**
 * The editor and wallpaper engines share preferences on the main thread. Saving the wallpaper
 * and its slot together prevents another engine from applying the same slot over a manual edit.
 */
internal class ProfileStore(context: Context) {
    private val prefs = VistaSettings.prefs(context)
    private var cachedText: String? = null
    private var cachedBook = ProfileBook()

    fun book(): ProfileBook {
        val text = prefs.getString("profiles", null)
        if (text != cachedText) {
            cachedBook = try {
                text?.let { VistaFiles.decode(it).book } ?: ProfileBook()
            } catch (_: IllegalArgumentException) {
                ProfileBook()
            }
            cachedText = text
        }
        return cachedBook
    }

    fun advance(now: LocalDateTime = LocalDateTime.now()): VistaSettings? {
        val slot = book().occurrence(now) ?: return null
        val key = slot.at.toString()
        if (prefs.getString("lastProfileAt", null) == key) return null
        prefs.edit {
            slot.profile.settings.writeTo(this)
            putString("lastProfileAt", key)
        }
        return slot.profile.settings
    }

    // Enabling or editing a schedule selects its current slot immediately.
    // A manual selection, including a restored wallpaper, lasts until the next one.
    fun save(settings: VistaSettings? = null, replacement: ProfileBook? = null,
             now: LocalDateTime = LocalDateTime.now(), applySchedule: Boolean = false): VistaSettings? {
        val previous = book()
        val library = replacement ?: previous
        val slot = library.occurrence(now)
        val starting = !previous.schedule.enabled && library.schedule.enabled
        val selected = settings ?: if (starting || applySchedule) slot?.profile?.settings else null
        val updated = replacement != null && previous != library
        val text = if (updated) VistaFiles.encode(VistaBackup(book = library)) else null
        prefs.edit {
            if (text != null) putString("profiles", text)
            selected?.writeTo(this)
            if (selected != null || previous.schedule != library.schedule) putString("lastProfileAt", slot?.at?.toString())
        }
        if (text != null) {
            cachedBook = library
            cachedText = text
        }
        return selected
    }
}

internal class ProfileSession(private val context: Context, val editor: VistaEditor) {
    private val store = ProfileStore(context)
    var book by mutableStateOf(ProfileBook())
        private set
    private var initial = editor.current

    private fun show(settings: VistaSettings) {
        editor.current = settings
        initial = settings
    }

    fun resume(now: LocalDateTime = LocalDateTime.now()) {
        book = store.book()
        show(store.advance(now) ?: VistaSettings.load(context))
    }

    private fun changedSinceEdit(now: LocalDateTime): Boolean {
        val at = book.occurrence(now)?.at ?: return false
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() > editor.editedAt
    }

    fun checkpoint(now: LocalDateTime = LocalDateTime.now()) {
        val draft = editor.current
        if (initial != draft) {
            if (changedSinceEdit(now)) return resume(now)
            store.save(draft, now = now)
            initial = draft
        }
    }

    fun refresh(now: LocalDateTime = LocalDateTime.now()) {
        // The clock can cross a slot while the editor is open. A later manual
        // adjustment wins even when a wallpaper engine got to that slot first.
        if (editor.seeking < 0 && (editor.current == initial || changedSinceEdit(now))) resume(now)
    }

    fun apply(settings: VistaSettings? = null, replacement: ProfileBook? = null, applySchedule: Boolean = false) {
        val selected = store.save(settings, replacement, applySchedule = applySchedule)
        if (replacement != null) book = replacement
        if (selected != null) show(selected)
    }
}
