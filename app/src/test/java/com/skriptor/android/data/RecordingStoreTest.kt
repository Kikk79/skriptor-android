package com.skriptor.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecordingStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun root() = File(tmp.root, "files/recordings")
    private fun legacy() = File(tmp.root, "cache/recordings")

    private fun write(dir: File, name: String, bytes: Int = 4096): File {
        dir.mkdirs()
        return File(dir, name).apply { writeBytes(ByteArray(bytes) { 1 }) }
    }

    @Test
    fun `neue Aufnahme landet im dauerhaften Ordner als aac`() {
        val file = RecordingStore(root()).newFile(now = 1_700_000_000_000)
        assertEquals(root(), file.parentFile)
        assertEquals("aufnahme_1700000000000.aac", file.name)
    }

    @Test
    fun `liegengebliebene Aufnahme erscheint nach Neustart in der Liste`() {
        write(root(), "aufnahme_1700000000000.aac")
        // Neuer Store = neuer App-Start: es gibt keinen Zustand ausser dem Ordner.
        val list = RecordingStore(root()).list()
        assertEquals(1, list.size)
        assertEquals("aufnahme_1700000000000", list[0].id)
        assertEquals(1_700_000_000_000, list[0].createdAt)
        assertEquals(4096, list[0].sizeBytes)
    }

    @Test
    fun `zwei Formate derselben Aufnahme sind ein Eintrag und m4a hat Vorrang`() {
        write(root(), "aufnahme_1.aac")
        write(root(), "aufnahme_1.m4a", bytes = 5000)
        val list = RecordingStore(root()).list()
        assertEquals(1, list.size)
        assertEquals("m4a", list[0].file.extension)
        assertEquals(5000, list[0].sizeBytes)
    }

    @Test
    fun `ohne m4a wird die aac transkribiert`() {
        write(root(), "aufnahme_1.aac")
        assertEquals("aac", RecordingStore(root()).list().single().file.extension)
    }

    @Test
    fun `neueste Aufnahme steht oben`() {
        write(root(), "aufnahme_100.aac")
        write(root(), "aufnahme_300.aac")
        write(root(), "aufnahme_200.m4a")
        assertEquals(listOf("aufnahme_300", "aufnahme_200", "aufnahme_100"), RecordingStore(root()).list().map { it.id })
    }

    @Test
    fun `leere und fremde Dateien zaehlen nicht`() {
        write(root(), "aufnahme_1.aac", bytes = 0)
        write(root(), "notiz.txt")
        assertTrue(RecordingStore(root()).list().isEmpty())
    }

    @Test
    fun `auflisten und suchen loeschen nichts`() {
        val aac = write(root(), "aufnahme_1.aac")
        val m4a = write(root(), "aufnahme_1.m4a")
        val store = RecordingStore(root())
        repeat(3) { store.list() }
        store.find("aufnahme_1")
        store.find("gibt-es-nicht")
        assertTrue(aac.exists())
        assertTrue(m4a.exists())
    }

    @Test
    fun `loeschen entfernt beide Formate und nur diese Aufnahme`() {
        val aac = write(root(), "aufnahme_1.aac")
        val m4a = write(root(), "aufnahme_1.m4a")
        val other = write(root(), "aufnahme_11.aac")
        val store = RecordingStore(root())
        store.delete("aufnahme_1")
        assertFalse(aac.exists())
        assertFalse(m4a.exists())
        assertTrue("aufnahme_11 darf nicht mitgeloescht werden", other.exists())
        assertNull(store.find("aufnahme_1"))
    }

    @Test
    fun `Aufnahmen der alten Version werden aus dem Cache uebernommen`() {
        val old = write(legacy(), "aufnahme_1699999999999.m4a", bytes = 9000)
        val list = RecordingStore(root(), legacy()).list()
        assertEquals(1, list.size)
        assertEquals(root(), list[0].file.parentFile)
        assertEquals(9000, list[0].sizeBytes)
        assertFalse("im Cache darf sie nicht zurueckbleiben", old.exists())
    }

    @Test
    fun `Uebernahme ueberschreibt keine vorhandene Aufnahme`() {
        write(root(), "aufnahme_1.m4a", bytes = 7000)
        val old = write(legacy(), "aufnahme_1.m4a", bytes = 3000)
        val list = RecordingStore(root(), legacy()).list()
        assertEquals(7000, list.single().sizeBytes)
        assertTrue("die Cache-Datei bleibt dann unangetastet", old.exists())
    }

    @Test
    fun `halbfertige Remux-Datei wird beim Start entfernt, die Aufnahme bleibt`() {
        val aac = write(root(), "aufnahme_1.aac")
        val partial = write(root(), "aufnahme_1.m4a.tmp")
        val store = RecordingStore(root())
        assertFalse(partial.exists())
        assertTrue(aac.exists())
        assertEquals("aac", store.list().single().file.extension)
    }

    @Test
    fun `Ziel und Temp-Datei des Remux liegen neben der Quelle`() {
        val store = RecordingStore(root())
        val live = store.newFile(now = 5)
        assertEquals("aufnahme_5.m4a", store.finalFileFor(live).name)
        assertEquals("aufnahme_5.m4a.tmp", store.tmpFileFor(live).name)
        assertEquals(root(), store.finalFileFor(live).parentFile)
    }
}
