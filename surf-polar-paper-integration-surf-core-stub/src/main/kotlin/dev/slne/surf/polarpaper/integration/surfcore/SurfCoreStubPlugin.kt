package dev.slne.surf.polarpaper.integration.surfcore

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.bukkit.plugin.java.JavaPlugin
import java.lang.reflect.Proxy
import java.util.*

/** Stands in for surf-core-paper on the integration test server; see the build file. */
class SurfCoreStubPlugin : JavaPlugin()

/** The server name the scenarios run under, the same as SURF_POLAR_PAPER_SERVER_NAME of the test server. */
private const val SERVER_NAME = "integration-test"

/** Fails every call this stub does not answer, so a scenario that starts to need more of surf-core shows it. */
private inline fun <reified T : Any> unsupported(): T = Proxy.newProxyInstance(
    T::class.java.classLoader,
    arrayOf(T::class.java)
) { _, method, _ ->
    throw UnsupportedOperationException("The surf-core stub of the integration test does not provide ${method.name}")
} as T

/** Answers only what the runtime plugin asks: the server name for world locks. */
class StubSurfCoreApi : SurfCoreApi by unsupported() {
    override fun getCurrentServerName(): String = SERVER_NAME
}

/** Accepts every namespace and renders keys as they are, in German. */
class StubSurfTranslationsApi : SurfTranslationsApi {
    private val namespaces = Collections.synchronizedSet(mutableSetOf<String>())

    override fun registerTranslations(namespace: String, classLoader: ClassLoader): TranslationRegistration {
        namespaces += namespace
        return TranslationRegistration.Registered(namespace, 0, emptyList())
    }

    override fun registeredNamespaces(): Set<String> = namespaces.toSet()

    override val languages: List<String> = listOf("de", "en")

    override fun language(audience: Audience): String = "de"

    override fun language(uuid: UUID): String = "de"

    override fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component =
        Component.text(key)

    override fun translate(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>): Component =
        Component.text(key)

    override fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        Component.text(key)
}
