package com.lunavista.app

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.io.StringReader
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.MonthDay
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class VistaBackup(val settings: VistaSettings? = null, val book: ProfileBook? = null) {
    init { require(settings != null || book != null) { "The file contains no settings or profiles." } }
}

/** Live weather location, cached readings and published Android colors stay on the device. */
internal object VistaFiles {
    private const val FORMAT = "LunaVista"
    private const val VERSION = 2
    private val colorPattern = Regex("#[0-9a-fA-F]{6}")

    fun encode(data: VistaBackup): String {
        val root = JSONObject().put("format", FORMAT).put("version", VERSION)
        data.settings?.let { root.put("settings", settingsJson(it)) }
        data.book?.let { root.put("book", bookJson(it)) }
        return root.toString(2)
    }

    fun decode(text: String): VistaBackup {
        val root: JSONObject = try {
            JsonReader(StringReader(text)).use { input ->
                val value = input.readValue(0)
                require(value is JSONObject && input.peek() == JsonToken.END_DOCUMENT)
                value
            }
        } catch (e: IOException) {
            throw IllegalArgumentException("Cannot read the JSON file.", e)
        } catch (e: JSONException) {
            throw IllegalArgumentException("Invalid JSON value.", e)
        }
        require(root.field<String>("format") == FORMAT) { "This is not a Luna Vista file." }
        require(root.field<Int>("version") == VERSION) { "Unsupported Luna Vista file version." }
        val settings = if (root.has("settings")) readSettings(root.field("settings")) else null
        val book = if (root.has("book")) readBook(root.field("book")) else null
        root.finish()
        return VistaBackup(settings, book)
    }

    private fun bookJson(book: ProfileBook): JSONObject {
        book.validate()
        val profiles = JSONArray()
        for (p in book.profiles) profiles.put(JSONObject()
            .put("id", p.id).put("name", p.name).put("settings", settingsJson(p.settings)))
        val schedule = book.schedule
        val rules = JSONArray()
        for (rule in schedule.rules) rules.put(JSONObject()
            .put("days", names(rule.days))
            .put("minute", rule.minute)
            .put("profileId", rule.profileId ?: JSONObject.NULL))
        return JSONObject().put("profiles", profiles).put("schedule", JSONObject()
            .put("enabled", schedule.enabled)
            .put("dailyRandom", schedule.dailyRandom)
            .put("dailyMinute", schedule.dailyMinute)
            .put("seed", schedule.seed)
            .put("rules", rules))
    }

    private fun readBook(obj: JSONObject): ProfileBook {
        val profiles = obj.objects("profiles") {
            VistaProfile(field("id"), field("name"), readSettings(field("settings")))
        }
        val schedule = obj.field<JSONObject>("schedule")
        val rules = schedule.objects("rules") {
            val target = field<Any>("profileId")
            val profileId = if (target === JSONObject.NULL) null else target as? String ?: invalid("profileId")
            ScheduleRule(choices<DayOfWeek>("days"), field("minute"), profileId)
        }
        val plan = ProfileSchedule(
            enabled = schedule.field("enabled"), dailyRandom = schedule.field("dailyRandom"),
            dailyMinute = schedule.field("dailyMinute"), rules = rules, seed = schedule.field("seed"))
        schedule.finish()
        obj.finish()
        return ProfileBook(profiles, plan).also { it.validate() }
    }

    private fun settingsJson(s: VistaSettings): JSONObject {
        val edits = JSONObject()
        val amounts = JSONObject()
        for (kind in SceneKind.entries) {
            val scene = s.copy(scene = kind)
            val dim = scene.dimming
            if (dim != Dimming.DEFAULT) amounts.put(kind.name, JSONObject()
                .put("enabled", dim.enabled)
                .put("percent", dim.percent)
                .put("easeAtNight", dim.easeAtNight))
            val art = scene.art
            // Omit unedited scenes so they follow the built-in look.
            if (art == Look.SIGNATURE.art(kind)) continue
            edits.put(kind.name, JSONObject()
                .put("trees", art.trees.name)
                .put("peaks", art.peaks.name)
                .put("stars", art.stars.name)
                .put("clouds", art.clouds.name)
                .put("sky", art.sky.name)
                .put("water", art.water.name)
                .put("details", names(art.details))
                .put("accents", names(art.accents))
                .put("palette", art.palette.name)
                .put("landmarks", art.landmarks))
        }
        return JSONObject()
            .put("scene", s.scene.name)
            .put("edits", edits)
            .put("dimming", amounts)
            .put("seed", s.seed)
            .put("autoTime", s.autoTime)
            .put("minutes", s.minutes)
            .put("occasion", s.occasion.name)
            .put("specialDays", calendarJson(s.specialDays))
            .put("wind", s.wind)
            .put("clouds", s.clouds)
            .put("rain", s.rain)
            .put("snow", s.snow)
            .put("fog", s.fog)
            .put("distantTrees", s.distantTrees)
            .put("nearbyTrees", s.nearbyTrees)
            .put("winterBamboo", s.winterBamboo)
            .put("tilt", s.tilt)
            .put("autoScroll", s.autoScroll)
            .put("animationMode", s.animationMode.name)
            .put("shareDynamicColors", s.shareDynamicColors)
            .put("colorThreshold", s.colorThreshold)
            .put("staticColor", "#" + (s.staticColor and 0xffffff).toString(16).padStart(6, '0').uppercase())
    }

    private fun readSettings(obj: JSONObject): VistaSettings {
        val edits = obj.field<JSONObject>("edits")
        val amounts = obj.field<JSONObject>("dimming")
        val color = obj.field<String>("staticColor")
        require(colorPattern.matches(color)) { "Expected a six-digit color." }
        val scene = obj.option<SceneKind>("scene")
        var value = VistaSettings(
            scene = scene,
            seed = obj.integer("seed", 0..Int.MAX_VALUE),
            autoTime = obj.field("autoTime"),
            minutes = obj.integer("minutes", 0..1439),
            occasion = obj.option("occasion"),
            specialDays = if (obj.has("specialDays")) readCalendar(obj.field("specialDays")) else SpecialDays.DEFAULT,
            wind = obj.amount("wind"),
            clouds = obj.amount("clouds"),
            rain = obj.amount("rain"),
            snow = obj.amount("snow"),
            fog = obj.amount("fog"),
            distantTrees = obj.field("distantTrees"),
            nearbyTrees = obj.field("nearbyTrees"),
            winterBamboo = obj.field("winterBamboo"),
            tilt = obj.field("tilt"),
            autoScroll = obj.field("autoScroll"),
            animationMode = obj.option("animationMode"),
            shareDynamicColors = obj.field("shareDynamicColors"),
            colorThreshold = obj.integer("colorThreshold", 0..50),
            staticColor = rgb(color.substring(1).toInt(16)))
        obj.finish()
        for (kind in SceneKind.entries) {
            if (!amounts.has(kind.name)) continue
            val entry = amounts.field<JSONObject>(kind.name)
            val dim = Dimming(entry.field("enabled"), entry.integer("percent", 1..Dimming.MAX_PERCENT),
                entry.field("easeAtNight"))
            entry.finish()
            value = value.copy(scene = kind).withDimming(dim)
        }
        amounts.finish()
        for (kind in SceneKind.entries) {
            if (!edits.has(kind.name)) continue
            val layer = edits.field<JSONObject>(kind.name)
            val art = Art(
                trees = layer.option("trees"), peaks = layer.option("peaks"),
                stars = layer.option("stars"), clouds = layer.option("clouds"),
                sky = layer.option("sky"), water = layer.option("water"),
                details = layer.choices("details"), accents = layer.choices("accents"),
                palette = layer.option("palette"), landmarks = layer.field("landmarks"))
            layer.finish()
            require(art.accents.all { it.available(kind) } && art.details.all { it.available(kind) }) {
                "A layer is unavailable in ${kind.label}."
            }
            value = value.copy(scene = kind).withArt(art)
        }
        edits.finish()
        return value.copy(scene = scene)
    }

    // A missing calendar follows the defaults. An empty object explicitly selects no dates.
    internal fun calendarJson(days: SpecialDays): JSONObject? {
        if (days == SpecialDays.DEFAULT) return null
        return JSONObject().apply {
            for (day in SpecialDay.entries) days.celebrations[day]?.let { put(day.name, it.name) }
            for ((date, effect) in days.personal.toSortedMap()) put(date.toString(), effect.name)
        }
    }

    internal fun loadCalendar(text: String?): SpecialDays {
        if (text == null) return SpecialDays.DEFAULT
        return try {
            readCalendar(JSONObject(text))
        } catch (_: JSONException) {
            SpecialDays.DEFAULT
        } catch (_: IllegalArgumentException) {
            SpecialDays.DEFAULT
        }
    }

    private fun readCalendar(obj: JSONObject): SpecialDays {
        val celebrations = mutableMapOf<SpecialDay, Occasion>()
        val personal = mutableMapOf<MonthDay, Occasion>()
        for (key in obj.keys().asSequence().toList()) {
            val effect = obj.option<Occasion>(key)
            if (!effect.isEffect) invalid(key)
            if (key.startsWith("--")) {
                val date = try { MonthDay.parse(key) } catch (_: DateTimeException) { invalid(key) }
                if (date.toString() != key) invalid(key)
                personal[date] = effect
            } else {
                celebrations[SpecialDay.valueOf(key)] = effect
            }
        }
        return SpecialDays(celebrations, personal)
    }

    private fun names(values: Set<Enum<*>>) = JSONArray().apply {
        for (value in values.sortedBy { it.ordinal }) put(value.name)
    }

    // Consume each required key exactly once. Android's getInt, getString and
    // getBoolean coerce unrelated types, which would silently alter imports.
    private fun invalid(key: String): Nothing = throw IllegalArgumentException("Invalid or missing $key.")
    private inline fun <reified T : Any> JSONObject.field(key: String) = remove(key) as? T ?: invalid(key)
    private fun JSONObject.finish() = require(length() == 0) { "Unexpected fields in Luna Vista file." }
    private fun JSONObject.integer(key: String, range: IntRange) =
        field<Int>(key).takeIf { it in range } ?: invalid(key)

    private fun JSONObject.amount(key: String): Float {
        val n = field<Number>(key).toDouble()
        if (n !in 0.0..1.0) invalid(key)
        return n.toFloat()
    }

    private inline fun <reified T : Enum<T>> JSONObject.option(key: String): T {
        val name = field<String>(key)
        return enumValues<T>().firstOrNull { it.name == name } ?: invalid(key)
    }

    private inline fun <reified T : Enum<T>> JSONObject.choices(key: String): Set<T> {
        val array = field<JSONArray>(key)
        val options = enumValues<T>()
        val values = linkedSetOf<T>()
        for (i in 0 until array.length()) {
            val name = array.opt(i) as? String ?: invalid(key)
            val option = options.firstOrNull { it.name == name } ?: invalid(key)
            if (!values.add(option)) invalid(key)
        }
        return values
    }

    private inline fun <T> JSONObject.objects(key: String, read: JSONObject.() -> T): List<T> {
        val array = field<JSONArray>(key)
        return List(array.length()) { i ->
            val obj = array.opt(i) as? JSONObject ?: invalid(key)
            obj.read().also { obj.finish() }
        }
    }

    // Use the platform's strict reader to catch duplicate keys and trailing
    // documents. The deepest valid value is a profile's individual accent.
    private fun JsonReader.readValue(depth: Int): Any {
        require(depth <= 8) { "Too many nested values." }
        return when (peek()) {
            JsonToken.BEGIN_OBJECT -> JSONObject().also { obj ->
                beginObject()
                while (hasNext()) {
                    val key = nextName()
                    require(!obj.has(key)) { "Duplicate field." }
                    obj.put(key, readValue(depth + 1))
                }
                endObject()
            }
            JsonToken.BEGIN_ARRAY -> JSONArray().also { array ->
                beginArray()
                while (hasNext()) {
                    require(array.length() < maxOf(PROFILE_LIMIT, SCHEDULE_LIMIT)) { "Too many list entries." }
                    array.put(readValue(depth + 1))
                }
                endArray()
            }
            JsonToken.STRING -> nextString()
            JsonToken.NUMBER -> nextString().let { it.toIntOrNull() ?: it.toDouble() }
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.NULL -> { nextNull(); JSONObject.NULL }
            else -> invalid("JSON")
        }
    }
}
