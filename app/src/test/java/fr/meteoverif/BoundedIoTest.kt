package fr.meteoverif

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedIoTest {
    @Test fun readTextAcceptsResponseWithinLimit() {
        val body = """{"status":"ok"}"""
        assertEquals(body, BoundedIo.readText(ByteArrayInputStream(body.toByteArray()), 64L))
    }

    @Test fun readTextRejectsResponseAboveLimit() {
        val input = ByteArrayInputStream("123456".toByteArray())
        assertThrows(IOException::class.java) { BoundedIo.readText(input, 5L) }
    }

    @Test fun copyRejectsOversizedInputWithoutWritingBeyondLimit() {
        val output = ByteArrayOutputStream()
        val input = ByteArrayInputStream("abcdefgh".toByteArray())
        assertThrows(IOException::class.java) { BoundedIo.copy(input, output, 4L) }
        assertEquals("", output.toString("UTF-8"))
    }
}
