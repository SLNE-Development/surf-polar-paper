package dev.slne.surf.polarpaper.runtime.paper

import dev.slne.surf.core.i18n.TranslationFiles
import dev.slne.surf.polarpaper.runtime.paper.commands.TRANSLATION_NAMESPACE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TranslationFilesTest {
    @Test
    fun `translation files are valid`() {
        assertEquals(
            emptyList<String>(),
            TranslationFiles.problems(listOf(TRANSLATION_NAMESPACE), javaClass.classLoader)
        )
    }
}
