package fr.meteoverif

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    @Test fun copyAndSha256CopiesAndHashesInOnePass() {
        val body = "MeteoVerif update verification".repeat(100)
        val output = ByteArrayOutputStream()
        val (copied, digest) = BoundedIo.copyAndSha256(
            ByteArrayInputStream(body.toByteArray()), output, 100_000L
        )
        val file = java.io.File.createTempFile("meteoverif-copy", ".bin")
        try {
            file.writeBytes(output.toByteArray())
            assertEquals(body.toByteArray().size.toLong(), copied)
            assertEquals(body, output.toString("UTF-8"))
            assertTrue(UpdateSecurity.matchesSha256(digest, UpdateSecurity.sha256File(file)))
        } finally {
            file.delete()
        }
    }

    @Test fun copyAndSha256RejectsOversizedInput() {
        val output = ByteArrayOutputStream()
        val input = ByteArrayInputStream("abcdefgh".toByteArray())
        assertThrows(IOException::class.java) {
            BoundedIo.copyAndSha256(input, output, 4L)
        }
    }

    @Test fun copyRejectsOversizedInputWithoutWritingBeyondLimit() {
        val output = ByteArrayOutputStream()
        val input = ByteArrayInputStream("abcdefgh".toByteArray())
        assertThrows(IOException::class.java) { BoundedIo.copy(input, output, 4L) }
        assertEquals("", output.toString("UTF-8"))
    }
}
