package net.prototux.aare.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DtcCodesTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun decodesAllFourCodeFamilies() {
        assertEquals(listOf("P0128"), DtcCodes.decode(bytes(0x01, 0x28)))
        assertEquals(listOf("U0100"), DtcCodes.decode(bytes(0xC1, 0x00)))
        assertEquals(listOf("C0035"), DtcCodes.decode(bytes(0x40, 0x35)))
        assertEquals(listOf("B0001"), DtcCodes.decode(bytes(0x80, 0x01)))
    }

    @Test fun dropsPaddingAndMalformedTrailingByte() {
        assertEquals(listOf("P0128"), DtcCodes.decode(bytes(0x01, 0x28, 0, 0, 0x55)))
        assertTrue(DtcCodes.decode(ByteArray(0)).isEmpty())
    }

    @Test fun classifiesGenericAndManufacturerSpecificRanges() {
        for (code in listOf("P0128", "P2201", "P3400", "C0035", "B3000", "U0100")) assertTrue(code, DtcCodes.isGeneric(code))
        for (code in listOf("P1300", "P3000", "P3300", "C1000", "B2000", "U2000")) assertFalse(code, DtcCodes.isGeneric(code))
        assertFalse(DtcCodes.isGeneric("X0000"))
        assertFalse(DtcCodes.isGeneric(""))
    }

    @Test fun catalogueContainsWellFormedGenericCodes() {
        val catalogueFile = listOf(
            File("src/main/assets/dtc/generic.json"),
            File("app/src/main/assets/dtc/generic.json"),
        ).firstOrNull { it.isFile }
            ?: error("Cannot find ${DtcCodes.Catalogue.ASSET_PATH} from ${File(".").absolutePath}")
        val catalogue = DtcCodes.Catalogue.parse(catalogueFile.readText())
        assertTrue("Expected a useful generic DTC catalogue, found ${catalogue.size}", catalogue.size in 250..450)
        catalogue.forEach { (code, description) ->
            assertTrue(code, DtcCodes.isGeneric(code))
            assertTrue(description.isNotBlank())
        }
    }

    @Test fun describeKeepsRawBytesAndFamily() {
        val decoded = DtcCodes.describeAll(bytes(0x01, 0x28), mapOf("P0128" to "Coolant thermostat"))
        assertEquals("P0128", decoded.single().code)
        assertEquals("01 28", decoded.single().raw)
        assertEquals("powertrain", decoded.single().family)
        assertEquals("Coolant thermostat", decoded.single().description)
    }
}
