package com.lunavista.app

import java.time.DayOfWeek
import java.time.MonthDay
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VistaFilesTest {
    private fun custom(): VistaSettings {
        var s = VistaSettings(
            autoTime = false, minutes = 1439, shareDynamicColors = false, colorThreshold = 50,
            staticColor = 0xff0035ab.toInt(), wind = .53f, clouds = 1f, rain = .48f, snow = .73f,
            fog = .012345678f, occasion = Occasion.FIREWORKS, seed = Int.MAX_VALUE,
            specialDays = SpecialDays(mapOf(SpecialDay.LUNAR_NEW_YEAR to Occasion.KITE,
                SpecialDay.HANUKKAH to Occasion.HANUKKIAH), mapOf(MonthDay.of(2, 29) to Occasion.DOVE)),
            nearbyTrees = false, distantTrees = false, tilt = true, autoScroll = true,
            animationMode = AnimationMode.ECO, winterBamboo = true)
        for (kind in SceneKind.entries) {
            s = s.copy(scene = kind)
            val art = Look.GRAPHIC.art(kind)
            s = s.withArt(art.copy(
                details = DetailStyle.entries.filterTo(mutableSetOf()) { it.available(kind) },
                accents = AccentStyle.entries.filterTo(mutableSetOf()) { it.available(kind) },
                landmarks = kind.landmarkLabel == null))
        }
        return s.copy(scene = SceneKind.BAMBOO)
    }

    private fun book() = ProfileBook(listOf(
        VistaProfile("bamboo-1", "冬の竹林 ✨", custom()),
        VistaProfile("garden_2", "Garden at dusk", VistaSettings(scene = SceneKind.GARDEN))),
        ProfileSchedule(enabled = true, dailyMinute = 1234, seed = Int.MIN_VALUE, rules = listOf(
            ScheduleRule(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY), 0, "bamboo-1"),
            ScheduleRule(setOf(DayOfWeek.SUNDAY), 1439, null))))

    private fun rejected(text: String) {
        assertThrows(IllegalArgumentException::class.java) { VistaFiles.decode(text) }
    }

    @Test fun dimmingRoundTripsForInactiveScenesAndProfiles() {
        val plain = custom()
        val dimmed = plain.withDimming(Dimming(true, 80, true))
            .copy(scene = SceneKind.FOREST).withDimming(Dimming(false, 1, false))
            .copy(scene = SceneKind.BEACH)
        val collection = book().save("Dusk", dimmed)
        for (data in listOf(VistaBackup(dimmed), VistaBackup(dimmed, book()),
            VistaBackup(book = collection), VistaBackup(plain, collection))) {
            val text = VistaFiles.encode(data)
            assertEquals(data, VistaFiles.decode(text))
        }

        val map = JSONObject(VistaFiles.encode(VistaBackup(dimmed))).getJSONObject("settings")
            .getJSONObject("dimming")
        assertEquals(2, map.length())
        assertFalse(map.getJSONObject("FOREST").getBoolean("enabled"))
        assertEquals(80, map.getJSONObject("BAMBOO").getInt("percent"))
        val reverted = dimmed.copy(scene = SceneKind.FOREST).withDimming(Dimming())
            .copy(scene = SceneKind.BAMBOO).withDimming(Dimming())
        assertEquals(plain, reverted)
    }

    @Test fun dimmingRejectsInvalidValuesAndMissingProfileData() {
        val base = VistaSettings().withDimming(Dimming(enabled = true))
        val valid = VistaFiles.encode(VistaBackup(base, book()))
        fun reject(change: JSONObject.() -> Unit) {
            val root = JSONObject(valid)
            root.getJSONObject("settings").getJSONObject("dimming").change()
            rejected(root.toString())
        }
        reject { put("UNKNOWN", getJSONObject("BEACH")) }
        reject { put("BEACH", JSONObject.NULL) }
        for (bad in listOf(0, 81, 1.5, "10", true)) reject { getJSONObject("BEACH").put("percent", bad) }
        reject { getJSONObject("BEACH").remove("percent") }
        reject { getJSONObject("BEACH").put("enabled", 1) }
        reject { getJSONObject("BEACH").put("easeAtNight", "false") }
        reject { getJSONObject("BEACH").put("extra", true) }

        val root = JSONObject(valid)
        root.getJSONObject("book").getJSONArray("profiles").getJSONObject(0)
            .getJSONObject("settings").remove("dimming")
        rejected(root.toString())
    }

    @Test fun settingsAndProfilesTravelIndependentlyAndTogether() {
        val wallpaper = custom()
        val collection = book()
        for (data in listOf(VistaBackup(wallpaper), VistaBackup(book = collection),
            VistaBackup(wallpaper, collection), VistaBackup(book = ProfileBook()),
            VistaBackup(book = collection.copy(schedule = collection.schedule.copy(dailyRandom = true))))) {
            val text = VistaFiles.encode(data)
            val json = JSONObject(text)
            assertEquals("LunaVista", json.getString("format"))
            assertEquals(2, json.getInt("version"))
            assertEquals(data.settings != null, json.has("settings"))
            assertEquals(data.book != null, json.has("book"))
            assertFalse(text.contains("latitude"))
            assertFalse(text.contains("longitude"))
            assertEquals(data, VistaFiles.decode(text))
        }
        val stored = JSONObject(VistaFiles.encode(VistaBackup(wallpaper))).getJSONObject("settings")
        assertEquals("#0035AB", stored.getString("staticColor"))
        assertEquals(SceneKind.entries.size, stored.getJSONObject("edits").length())
    }

    @Test fun clearedLayersAndUnmodifiedPresetsStayDistinct() {
        val base = VistaSettings(scene = SceneKind.BEACH, seed = 0)
        val blank = base.withArt(base.art.copy(details = emptySet(), accents = emptySet()))
        val text = VistaFiles.encode(VistaBackup(blank))
        assertEquals(1, JSONObject(text).getJSONObject("settings").getJSONObject("edits").length())
        val restored = VistaFiles.decode(text).settings!!
        assertEquals(blank, restored)
        assertEquals(Look.SIGNATURE, restored.copy(scene = SceneKind.GARDEN).look)
    }

    @Test fun malformedOrAmbiguousDocumentsAndWrongFormatsFail() {
        assertThrows(IllegalArgumentException::class.java) { VistaBackup() }
        val valid = VistaFiles.encode(VistaBackup(VistaSettings()))
        for (text in listOf("", "[]", "{}", "{", valid.dropLast(1), valid + "{}", valid + " garbage",
            "[".repeat(512) + "]".repeat(512), valid.replaceFirst("{", "{\"format\":\"LunaVista\","),
            JSONObject(valid).put("format", "Other").toString(),
            JSONObject(valid).put("version", 1).toString(),
            JSONObject(valid).put("version", 3).toString(),
            JSONObject(valid).put("version", "2").toString(),
            JSONObject(valid).put("book", JSONObject.NULL).toString(),
            JSONObject(valid).put("location", "unknown").toString(),
            JSONObject().put("format", "LunaVista").put("version", 2).toString())) rejected(text)
    }

    @Test fun invalidSettingsAreRejectedWithoutCoercionOrClamping() {
        val valid = VistaFiles.encode(VistaBackup(custom()))
        fun reject(edit: JSONObject.() -> Unit) {
            val root = JSONObject(valid)
            root.getJSONObject("settings").edit()
            rejected(root.toString())
        }
        for ((key, value) in listOf(
            "minutes" to -1, "minutes" to 1440, "minutes" to 1.5, "minutes" to "120",
            "seed" to -1, "seed" to 2147483648L, "colorThreshold" to 51,
            "wind" to -.001, "clouds" to 1.00000001, "snow" to "0.25", "fog" to false,
            "rain" to JSONObject.NULL, "autoTime" to "false", "tilt" to 1, "winterBamboo" to 0,
            "occasion" to "NEVER", "scene" to "INVALID", "animationMode" to "FAST",
            "staticColor" to "#12345678", "staticColor" to "#-01234", "staticColor" to 123456
        )) reject { put(key, value) }
        reject { remove("seed") }
        reject { put("specialDays", JSONObject.NULL) }
        reject { getJSONObject("specialDays").put("--02-30", "STAR") }
        reject { getJSONObject("specialDays").put("UNKNOWN", "STAR") }
        reject { getJSONObject("specialDays").put("CHRISTMAS", "AUTO") }
        reject { getJSONObject("specialDays").put("EID_AL_ADHA", "NONE") }
        reject { getJSONObject("edits").put("UNKNOWN", JSONObject()) }
        fun forest(edit: JSONObject.() -> Unit) = reject {
            getJSONObject("edits").getJSONObject("FOREST").edit()
        }
        forest { put("accents", JSONArray().put("TORO_NAGASHI")) }
        forest { put("accents", JSONArray().put("BIRDS").put("BIRDS")) }
        forest { put("details", JSONArray().put("SHELLS")) }
        forest { put("trees", "UNKNOWN") }
        forest { remove("stars") }
    }

    @Test fun invalidProfileOrScheduleRejectsTheWholeDocument() {
        val valid = VistaFiles.encode(VistaBackup(VistaSettings(), book()))
        fun reject(edit: JSONObject.() -> Unit) {
            val root = JSONObject(valid)
            root.getJSONObject("book").edit()
            rejected(root.toString())
        }
        reject { getJSONArray("profiles").getJSONObject(0).put("name", "   ") }
        reject { getJSONArray("profiles").getJSONObject(1).put("id", "bamboo-1") }
        reject { getJSONArray("profiles").getJSONObject(0).getJSONObject("settings").put("rain", -1) }
        reject { getJSONObject("schedule").put("dailyMinute", 1440) }
        reject { getJSONObject("schedule").put("dailyRandom", "false") }
        fun rule(edit: JSONObject.() -> Unit) = reject {
            getJSONObject("schedule").getJSONArray("rules").getJSONObject(0).edit()
        }
        rule { put("minute", 1440) }
        rule { put("days", JSONArray()) }
        rule { put("days", JSONArray().put("TUESDAY").put("TUESDAY")) }
        rule { put("days", JSONArray().put("HOLIDAY")) }
        rule { put("profileId", "missing") }
        rule { put("profileId", 0) }
        rule { remove("profileId") }
    }
}
