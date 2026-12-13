package com.triberdashboard.obd

/** Pure-Kotlin ELM327/OBD-II parsing. No Android deps, so it is unit-testable. */
sealed class ObdResult {
    data class Data(val bytes: List<Int>) : ObdResult()
    object NoData : ObdResult()
    data class Error(val message: String) : ObdResult()
}

object ObdParser {
    private val errors = listOf("UNABLE TO CONNECT", "BUS INIT", "CAN ERROR", "BUFFER FULL", "BUS BUSY",
        "DATA ERROR", "FB ERROR", "LV RESET", "STOPPED", "ACT ALERT")

    /** Strip prompt, echo noise and whitespace; returns upper-case lines. */
    fun lines(raw: String): List<String> =
        raw.replace(">", "").split('\r', '\n').map { it.trim().uppercase() }
            .filter { it.isNotEmpty() && it != "SEARCHING..." }

    /** Parse a mode-01 response for [pid] (e.g. "0C"). Picks the first ECU line that matches. */
    fun parseMode01(raw: String, pid: String): ObdResult {
        val ls = lines(raw)
        if (ls.any { it.startsWith("NO DATA") }) return ObdResult.NoData
        ls.firstOrNull { l -> errors.any { l.contains(it) } }?.let { return ObdResult.Error(it) }
        if (ls.any { it == "?" }) return ObdResult.Error("Unsupported command (?)")
        val prefix = "41$pid"
        for (l in ls) {
            val hex = l.replace(" ", "")
            if (hex.startsWith(prefix) && hex.length >= prefix.length + 2 && hex.length % 2 == 0 &&
                hex.all { it in "0123456789ABCDEF" }) {
                val b = hex.substring(prefix.length).chunked(2).map { it.toInt(16) }
                return ObdResult.Data(b)
            }
        }
        return ObdResult.Error("Unparseable: ${ls.joinToString("|")}")
    }

    /** Decode a supported-PID bitmask reply (0100/0120/...) into PID strings, e.g. ["01","03","04"]. */
    fun supportedPids(base: Int, bytes: List<Int>): List<String> {
        if (bytes.size < 4) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until 32) {
            val byte = bytes[i / 8]
            if ((byte shr (7 - i % 8)) and 1 == 1) out += "%02X".format(base + i + 1)
        }
        return out
    }

    /** ATRV reply such as "12.6V" -> 12.6 */
    fun parseVoltage(raw: String): Double? =
        lines(raw).firstNotNullOfOrNull { Regex("""(\d+(\.\d+)?)\s*V""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
}
