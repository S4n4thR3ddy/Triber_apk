package com.triberdashboard.obd

/** Standard SAE J1979 mode-01 PIDs only. Nothing here is Car Scanner-specific. */
data class Pid(val id: String, val name: String, val unit: String, val minBytes: Int, val decode: (List<Int>) -> Double)

object PidRegistry {
    val all: List<Pid> = listOf(
        Pid("0C", "Engine RPM", "rpm", 2) { (256 * it[0] + it[1]) / 4.0 },
        Pid("0D", "Vehicle speed", "km/h", 1) { it[0].toDouble() },
        Pid("05", "Coolant temp", "°C", 1) { it[0] - 40.0 },
        Pid("04", "Engine load", "%", 1) { it[0] * 100.0 / 255 },
        Pid("11", "Throttle position", "%", 1) { it[0] * 100.0 / 255 },
        Pid("0F", "Intake air temp", "°C", 1) { it[0] - 40.0 },
        Pid("2F", "Fuel level", "%", 1) { it[0] * 100.0 / 255 },
        Pid("5E", "Fuel rate", "L/h", 2) { (256 * it[0] + it[1]) / 20.0 },
        Pid("31", "Distance since codes cleared", "km", 2) { (256 * it[0] + it[1]).toDouble() },
        Pid("21", "Distance with MIL on", "km", 2) { (256 * it[0] + it[1]).toDouble() },
    )
    val byId = all.associateBy { it.id }
    /** Pids polled for the live view, fastest-changing first. */
    val liveOrder = listOf("0C", "0D", "05", "04", "11", "0F", "2F", "5E")
}
