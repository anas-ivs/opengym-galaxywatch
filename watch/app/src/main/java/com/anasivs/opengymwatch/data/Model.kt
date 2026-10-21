package com.anasivs.opengymwatch.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

/** A workout template: `routines[]` in the state document. */
data class Routine(val id: String, val name: String, val emoji: String?, val exerciseCount: Int)

/**
 * What the watch reads out of the state document (api/openapi.yaml, schema `State`).
 * The document is kept whole in [StateCache]; this is the typed view of the parts in use.
 */
data class Snapshot(
    val routines: List<Routine>,
    /** Weekly plan: weekday (0 = Sunday … 6) → routine ids. A day may carry several. */
    val week: Map<Int, List<String>>,
    /** Per-date overrides: ISO date → routine id, or "rest". Wins over [week]. */
    val dayPlan: Map<String, String>,
    val workoutCount: Int,
    /** ISO day of the most recent logged workout, if any. */
    val lastWorkoutDay: String?,
    val restSec: Int,
    val unit: String
) {
    companion object {
        val EMPTY = Snapshot(emptyList(), emptyMap(), emptyMap(), 0, null, 90, "kg")
    }
}

object StateParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String): Snapshot {
        val root = json.parseToJsonElement(text).jsonObject

        val routines = (root["routines"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            Routine(id, o.str("name") ?: "Routine", o.str("emoji"), (o["ex"] as? JsonArray)?.size ?: 0)
        } ?: emptyList()

        val week = (root["week"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            k.toIntOrNull()?.let { it to idsOf(v) }
        }?.toMap() ?: emptyMap()

        val dayPlan = (root["dayPlan"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { k to it }
        }?.toMap() ?: emptyMap()

        val workouts = root["workouts"] as? JsonArray
        val lastDay = workouts?.mapNotNull { (it as? JsonObject)?.str("d") }?.maxOrNull()

        val restSec = (root["restSec"] as? JsonPrimitive)?.doubleOrNull?.toInt()?.takeIf { it > 0 } ?: 90
        val unit = root.str("unit") ?: "kg"

        return Snapshot(routines, week, dayPlan, workouts?.size ?: 0, lastDay, restSec, unit)
    }

    /** `week[day]` is one routine id, or since combined days a list of them. */
    private fun idsOf(v: kotlinx.serialization.json.JsonElement): List<String> = when (v) {
        is JsonPrimitive -> if (v.isString && v.content.isNotEmpty()) listOf(v.content) else emptyList()
        is JsonArray -> v.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        else -> emptyList()
    }
}
