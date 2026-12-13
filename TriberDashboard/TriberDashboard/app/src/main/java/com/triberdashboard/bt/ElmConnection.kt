package com.triberdashboard.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Bluetooth Classic SPP link to an ELM327. One command at a time (Mutex = command queue). */
class ElmConnection {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val lock = Mutex()
    val isOpen get() = socket?.isConnected == true

    @SuppressLint("MissingPermission") // caller checks BLUETOOTH_CONNECT first
    suspend fun open(device: BluetoothDevice) = withContext(Dispatchers.IO) {
        val s = device.createRfcommSocketToServiceRecord(SPP)
        s.connect()
        socket = s; input = s.inputStream; output = s.outputStream
    }

    /** Send [cmd], read until the '>' prompt or [timeoutMs]. Returns raw text. */
    suspend fun send(cmd: String, timeoutMs: Long = 3000): String = lock.withLock {
        withContext(Dispatchers.IO) {
            val out = output ?: error("Not connected")
            val inp = input ?: error("Not connected")
            while (inp.available() > 0) inp.read() // drop stale bytes
            out.write((cmd + "\r").toByteArray()); out.flush()
            val sb = StringBuilder()
            val end = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < end) {
                if (inp.available() > 0) {
                    val c = inp.read().toChar(); sb.append(c)
                    if (c == '>') return@withContext sb.toString()
                } else delay(10)
            }
            throw java.util.concurrent.TimeoutException("No reply to $cmd")
        }
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }

    companion object { val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB") }
}
