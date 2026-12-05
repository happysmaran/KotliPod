package com.smaran.kotlipod.library

import com.smaran.kotlipod.core.Contact
import kotlin.test.Test
import kotlin.test.assertEquals

class VCardTest {
    @Test
    fun readsNamePhonesAndEmailsFromSeveralCards() {
        val text = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Ada Lovelace
            TEL;TYPE=CELL:555-0100
            TEL:555-0101
            EMAIL;TYPE=INTERNET:ada@example.com
            END:VCARD
            BEGIN:VCARD
            N:Turing;Alan;;;
            item1.EMAIL:alan@example.com
            END:VCARD
        """.trimIndent()
        assertEquals(
            listOf(
                Contact("Ada Lovelace", listOf("555-0100", "555-0101"), listOf("ada@example.com")),
                Contact("Alan Turing", emptyList(), listOf("alan@example.com")),
            ),
            parseVCards(text),
        )
    }

    @Test
    fun skipsCardsWithoutANameAndTextOutsideCards() {
        val text = "junk\r\nBEGIN:VCARD\r\nTEL:1\r\nEND:VCARD\r\nBEGIN:VCARD\r\nFN:Kept\r\nEND:VCARD\r\n"
        assertEquals(listOf("Kept"), parseVCards(text).map { it.name })
    }

    @Test
    fun joinsFoldedLinesAndUnescapesValues() {
        val text = "BEGIN:VCARD\nFN:Grace\n  Hopper\\, Rear Adm.\nEND:VCARD"
        assertEquals("Grace Hopper, Rear Adm.", parseVCards(text).single().name)
    }
}
