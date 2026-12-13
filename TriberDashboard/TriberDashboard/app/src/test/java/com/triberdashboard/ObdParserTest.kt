package com.triberdashboard

import com.triberdashboard.obd.*
import org.junit.Assert.*
import org.junit.Test

class ObdParserTest {
    @Test fun rpm() {
        val r = ObdParser.parseMode01("41 0C 1A F8 \r\r>", "0C") as ObdResult.Data
        assertEquals(1726.0, PidRegistry.byId["0C"]!!.decode(r.bytes), 0.001) // (256*26+248)/4
    }
    @Test fun noData() = assertTrue(ObdParser.parseMode01("NO DATA\r\r>", "0C") is ObdResult.NoData)
    @Test fun searchingIgnored() {
        val r = ObdParser.parseMode01("SEARCHING...\r41 0D 32\r\r>", "0D") as ObdResult.Data
        assertEquals(50.0, PidRegistry.byId["0D"]!!.decode(r.bytes), 0.001)
    }
    @Test fun unsupported() = assertTrue(ObdParser.parseMode01("?\r\r>", "5E") is ObdResult.Error)
    @Test fun supportedMask() {
        val s = ObdParser.supportedPids(0x00, listOf(0xBE, 0x1F, 0xA8, 0x13))
        assertTrue("0C" in s && "0D" in s && "05" in s)
    }
    @Test fun voltage() = assertEquals(12.6, ObdParser.parseVoltage("12.6V\r\r>")!!, 0.001)
}
