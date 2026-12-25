package io.github.tledkov.hikelists.data.csv

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvUtilTest {

    @Test
    fun `plain fields round trip`() {
        val rows = listOf(listOf("1", "Tent", "2600"), listOf("2", "Mat", "550"))
        val csv = rows.joinToString("") { CsvUtil.line(it) }
        assertEquals(rows, CsvUtil.rows(csv))
    }

    @Test
    fun `field with comma is quoted`() {
        assertEquals("1,\"Red, green\"\n", CsvUtil.line(listOf("1", "Red, green")))
    }

    @Test
    fun `quotes are escaped`() {
        assertEquals("\"He said \"\"hi\"\"\"\n", CsvUtil.line(listOf("He said \"hi\"")))
    }

    @Test
    fun `multiline field round trip`() {
        val rows = listOf(listOf("1", "line1\nline2"))
        val csv = rows.joinToString("") { CsvUtil.line(it) }
        assertEquals(rows, CsvUtil.rows(csv))
    }

    @Test
    fun `header row survives round trip`() {
        val header = listOf("id", "name", "description", "color")
        val csv = CsvUtil.line(header)
        assertEquals(listOf(header), CsvUtil.rows(csv))
    }
}
