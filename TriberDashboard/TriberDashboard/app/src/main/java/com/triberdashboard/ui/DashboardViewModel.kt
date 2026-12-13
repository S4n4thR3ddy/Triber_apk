package com.triberdashboard.ui

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.triberdashboard.bt.ElmConnection
import com.triberdashboard.obd.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class Status { DISCONNECTED, CONNECTING, INITIALISING, LIVE, ERROR }
data class Reading(val value: Double, val atMs: Long)
data class UiState(
    val devices: List<Pair<String, String>> = emptyList(), // name, address
    val status: Status = Status.DISCONNECTED,
    val message: String = "",
    val protocol: String = "",
    val adapterVolts: Double? = null,
    val supported: List<String> = emptyList(),
    val readings: Map<String, Reading> = emptyMap(),
    val log: List<String> = emptyList(),
)

class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()
    private val elm = ElmConnection()
    private var job: Job? = null
    private var paired: List<BluetoothDevice> = emptyList()

    @SuppressLint("MissingPermission")
    fun loadPaired() {
        val adapter = getApplication<Application>().getSystemService(BluetoothManager::class.java)?.adapter
        paired = adapter?.bondedDevices?.toList().orEmpty()
        _state.update { it.copy(devices = paired.map { d -> (d.name ?: "Unknown") to d.address }) }
    }

    private fun log(s: String) = _state.update { it.copy(log = (it.log + s).takeLast(80)) }
    private fun set(st: Status, msg: String = "") = _state.update { it.copy(status = st, message = msg) }

    fun connect(address: String) {
        val dev = paired.firstOrNull { it.address == address } ?: return
        job?.cancel()
        job = viewModelScope.launch {
            try {
                set(Status.CONNECTING, "Opening Bluetooth link…")
                elm.open(dev)
                set(Status.INITIALISING, "Initialising ELM327…")
                // ATZ can take ~1s+ and some clones answer slowly
                for (c in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
                    val r = elm.send(c, if (c == "ATZ") 6000 else 3000)
                    log("$c -> ${ObdParser.lines(r).joinToString(" | ")}")
                }
                // First real request makes the ELM search for the protocol (can take several seconds)
                val r0 = elm.send("0100", 12000)
                log("0100 -> ${ObdParser.lines(r0).joinToString(" | ")}")
                val res = ObdParser.parseMode01(r0, "00")
                if (res !is ObdResult.Data) { set(Status.ERROR, "ECU not responding. Ignition ON / engine running?"); return@launch }
                var supported = ObdParser.supportedPids(0x00, res.bytes)
                for (base in listOf(0x20, 0x40)) { // chain only if previous range says it's supported
                    val next = "%02X".format(base)
                    if (next !in supported) break
                    val rr = ObdParser.parseMode01(elm.send("01$next", 5000), next)
                    if (rr is ObdResult.Data) supported = supported + ObdParser.supportedPids(base, rr.bytes) else break
                }
                val proto = ObdParser.lines(elm.send("ATDP")).firstOrNull().orEmpty()
                _state.update { it.copy(supported = supported, protocol = proto) }
                log("Supported: ${supported.joinToString(" ")}")
                set(Status.LIVE, "Live")
                poll(supported)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                log("ERR ${e.javaClass.simpleName}: ${e.message}")
                set(Status.ERROR, e.message ?: "Connection failed")
            } finally { if (_state.value.status != Status.LIVE) elm.close() }
        }
    }

    private suspend fun poll(supported: List<String>) {
        val pids = PidRegistry.liveOrder.filter { it in supported } // never poll unsupported PIDs
        var n = 0
        while (currentCoroutineContext().isActive) {
            for (id in pids) {
                val pid = PidRegistry.byId.getValue(id)
                val r = ObdParser.parseMode01(elm.send("01$id", 2000), id)
                if (r is ObdResult.Data && r.bytes.size >= pid.minBytes) {
                    val v = pid.decode(r.bytes)
                    _state.update { it.copy(readings = it.readings + (id to Reading(v, System.currentTimeMillis()))) }
                }
            }
            if (n++ % 10 == 0) { // adapter supply voltage: NOT ECU battery voltage
                val v = ObdParser.parseVoltage(elm.send("ATRV"))
                _state.update { it.copy(adapterVolts = v) }
            }
            delay(50)
        }
    }

    fun disconnect() {
        job?.cancel(); elm.close()
        _state.update { it.copy(status = Status.DISCONNECTED, message = "", readings = emptyMap(), adapterVolts = null) }
    }

    override fun onCleared() { elm.close() }
}
