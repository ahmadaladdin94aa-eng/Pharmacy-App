package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class Sha256Test {

    @Test
    fun emptyAndNistVectorsMatchStandardSha256() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(""),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc"),
        )
    }

    @Test
    fun utf8ArabicTextHashIsDeterministic() {
        val text = "نموذج استرشادي - ليس استشارة قانونية"
        val first = Sha256.hex(text)
        val second = Sha256.hex(text)
        assertEquals(64, first.length)
        assertEquals(first, second)
    }
}
