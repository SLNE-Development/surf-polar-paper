package dev.slne.surf.polarpaper.runtime.paper.commands

import dev.jorel.commandapi.CommandAPIPaper
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/** The translation namespace of this plugin, the folder `i18n/polar-paper` and the first part of every key. */
const val TRANSLATION_NAMESPACE = "polar-paper"

/**
 * Renders the texts of the world commands in the language of their receiver through surf-core. The functions are
 * replaceable because the unit tests run without surf-core and without a CommandAPI server.
 */
internal object WorldTexts {
    @Volatile
    var language: (Audience) -> String = { SurfCoreApi.language(it) }

    @Volatile
    var translator: (String, String, Array<out Pair<String, Any?>>) -> Component =
        { language, key, placeholders -> SurfTranslationsApi.translate(language, key, *placeholders) }

    @Volatile
    var failure: (Component) -> WrapperCommandSyntaxException = { CommandAPIPaper.failWithAdventureComponent(it) }

    fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        translator(language, key, placeholders)

    fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component =
        translator(language(audience), key, placeholders)

    fun send(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>) =
        audience.sendMessage(translator(language(audience), key, placeholders))

    /** The command error showing the text [key] to [audience]; throw it to abort the command. */
    fun fail(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): WrapperCommandSyntaxException =
        failure(translator(language(audience), key, placeholders))
}
