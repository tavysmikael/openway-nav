package org.openway.nav

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import org.json.JSONArray
import org.json.JSONObject

internal data class SavedPlan(val origin: Point, val destination: Point, val route: Route)

internal class SavedRouteStore(directory: File) {
    private val file = AtomicFile(File(directory, "saved-route.json"))

    fun exists(): Boolean = try {
        file.openRead().use { true }
    } catch (_: FileNotFoundException) {
        false
    }
    fun read(): SavedPlan = SavedRouteCodec.decode(file.readFully().decodeToString())

    fun save(plan: SavedPlan) {
        val bytes = SavedRouteCodec.encode(plan).encodeToByteArray()
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    fun delete() {
        file.delete()
        check(!exists())
    }
}

internal object SavedRouteCodec {
    fun encode(plan: SavedPlan): String = JSONObject()
        .put("version", 1)
        .put("origin", point(plan.origin))
        .put("destination", point(plan.destination))
        .put("kilometers", plan.route.kilometers)
        .put("seconds", plan.route.seconds)
        .put("shape", JSONArray(plan.route.shape.map(::point)))
        .put("maneuvers", JSONArray(plan.route.maneuvers.map { step ->
            JSONObject().put("instruction", step.instruction).put("start", step.start)
                .put("end", step.end).put("seconds", step.seconds)
        })).toString()

    fun decode(value: String): SavedPlan {
        val json = JSONObject(value)
        require(json.getInt("version") == 1)
        val shape = json.getJSONArray("shape")
        val steps = json.getJSONArray("maneuvers")
        return SavedPlan(
            origin = point(json.getJSONArray("origin")),
            destination = point(json.getJSONArray("destination")),
            route = Route(
                shape = List(shape.length()) { point(shape.getJSONArray(it)) },
                kilometers = json.getDouble("kilometers"),
                seconds = json.getDouble("seconds"),
                maneuvers = List(steps.length()) {
                    val step = steps.getJSONObject(it)
                    Maneuver(step.getString("instruction"), step.getInt("start"), step.getInt("end"), step.getDouble("seconds"))
                },
            ),
        )
    }

    private fun point(value: Point) = JSONArray(listOf(value.lat, value.lon))
    private fun point(value: JSONArray): Point {
        require(value.length() == 2)
        return Point(value.getDouble(0), value.getDouble(1))
    }
}
