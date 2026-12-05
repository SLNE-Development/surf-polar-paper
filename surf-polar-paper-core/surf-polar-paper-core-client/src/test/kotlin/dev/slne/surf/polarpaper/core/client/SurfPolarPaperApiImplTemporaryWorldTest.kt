package dev.slne.surf.polarpaper.core.client

import dev.slne.surf.polarpaper.api.migration.WorldMigration
import dev.slne.surf.polarpaper.api.settings.PolarPaperSettings
import dev.slne.surf.polarpaper.api.settings.polarPaperSettings
import dev.slne.surf.polarpaper.api.world.WorldVersionTooNewException
import dev.slne.surf.polarpaper.core.client.fakes.FakeLocks
import dev.slne.surf.polarpaper.core.client.fakes.FakePlatformWorldBridge
import dev.slne.surf.polarpaper.core.client.fakes.InMemoryStorageProvider
import dev.slne.surf.polarpaper.core.client.utils.WorldStorageCodec
import dev.slne.surf.polarpaper.core.client.world.SurfWorldImpl
import dev.slne.surf.polarpaper.core.common.world.WorldCacheKey
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.bukkit.plugin.Plugin
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.*
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SurfPolarPaperApiImplTemporaryWorldTest {
    private val storage = InMemoryStorageProvider()
    private val bridge = FakePlatformWorldBridge()
    private val locks = FakeLocks()
    private val plugin = mockk<Plugin> { every { name } returns "TestPlugin" }

    private fun migration(to: Int) = object : WorldMigration(to) {}

    private fun settings(autosave: Boolean = false): PolarPaperSettings = polarPaperSettings {
        gameMode("duels") {
            version = 3
            (2..3).forEach { migration(migration(it)) }
        }
        if (autosave) autosave(10.seconds)
    }

    private val api = SurfPolarPaperApiImpl(plugin, settings(), { storage }, { bridge }, { locks })

    @AfterEach
    fun cleanRegistry() {
        ApiInstances.all.forEach { ApiInstances.unregister(it) }
    }

    private fun store(uuid: UUID, worldBytes: ByteArray, version: Int = 3) {
        storage.stored[WorldCacheKey(uuid, "duels")] = WorldStorageCodec.encode(version, worldBytes)
    }

    @Test
    fun `a temporary world is loaded from the template without lock or storage`() = runTest {
        val world = api.createTemporaryWorld("duels", byteArrayOf(1, 2))

        assertTrue(world.temporary)
        assertEquals(3, world.version)
        assertEquals(listOf("load:${world.uuid}:[]"), bridge.calls)
        assertArrayEquals(byteArrayOf(1, 2), bridge.platformWorlds[world as SurfWorldImpl])
        assertSame(world, api.findWorld(world.uuid, "duels"))
        assertTrue(world in api.loadedWorlds)
        assertEquals(0, storage.writes)
        assertEquals(0, storage.loads)
        assertTrue(locks.held.isEmpty())
    }

    @Test
    fun `copies of the same template get their own random uuids`() = runTest {
        val first = api.createTemporaryWorld("duels", byteArrayOf(1))
        val second = api.createTemporaryWorld("duels", byteArrayOf(1))

        assertNotEquals(first.uuid, second.uuid)
        assertEquals(2, api.loadedWorlds.size)
    }

    @Test
    fun `an older template runs the migrations above its version in memory`() = runTest {
        val world = api.createTemporaryWorld("duels", byteArrayOf(1), worldVersion = 1)

        assertEquals(listOf("load:${world.uuid}:[2, 3]"), bridge.calls)
        assertEquals(3, world.version)
        assertEquals(0, storage.writes)
    }

    @Test
    fun `a newer template is rejected and nothing stays loaded`() = runTest {
        assertThrows<WorldVersionTooNewException> { api.createTemporaryWorld("duels", byteArrayOf(1), worldVersion = 4) }

        assertTrue(api.loadedWorlds.isEmpty())
        assertTrue(bridge.platformWorlds.isEmpty())
    }

    @Test
    fun `a failing load unloads the platform world, caches nothing and touches no lock`() = runTest {
        bridge.failOnLoad = RuntimeException("corrupt")

        val exception = assertThrows<IllegalStateException> { api.createTemporaryWorld("duels", byteArrayOf(1)) }

        assertEquals("corrupt", exception.cause?.message)
        assertEquals(1, bridge.count("unload:"))
        assertTrue(api.loadedWorlds.isEmpty())
        assertEquals(0, locks.unlocks)
    }

    @Test
    fun `a temporary world cannot be saved`() = runTest {
        val world = api.createTemporaryWorld("duels", byteArrayOf(1))

        assertThrows<IllegalStateException> { api.saveWorld(world) }
        assertThrows<IllegalStateException> { world.save() }

        assertEquals(0, bridge.count("save:"))
        assertEquals(0, storage.writes)
    }

    @Test
    fun `unloading a temporary world discards it even with saveChanges`() = runTest {
        val world = api.createTemporaryWorld("duels", byteArrayOf(1))

        api.unloadWorld(world, saveChanges = true)

        assertEquals(listOf("load:${world.uuid}:[]", "unload:${world.uuid}"), bridge.calls)
        assertNull(api.findWorld(world.uuid, "duels"))
        assertEquals(0, storage.writes)
        assertEquals(0, locks.unlocks)
    }

    @Test
    fun `deleting a temporary world only unloads it`() = runTest {
        val world = api.createTemporaryWorld("duels", byteArrayOf(1))
        // A stored world that happens to share the uuid must survive
        store(world.uuid, byteArrayOf(9))

        world.delete()

        assertEquals(1, bridge.count("unload:"))
        assertNull(api.findWorld(world.uuid, "duels"))
        assertTrue(WorldCacheKey(world.uuid, "duels") in storage.stored)
        assertTrue(locks.held.isEmpty())
        assertEquals(0, locks.unlocks)
    }

    @Test
    fun `saveAllWorlds and the autosave skip temporary worlds`() = runTest {
        val api = SurfPolarPaperApiImpl(
            plugin, settings(autosave = true), { storage }, { bridge }, { locks }, autosaveScope = backgroundScope
        )
        val stored = UUID.randomUUID()
        store(stored, byteArrayOf(1))
        api.loadWorld(stored, "duels")
        api.createTemporaryWorld("duels", byteArrayOf(2))

        api.saveAllWorlds()
        advanceTimeBy(10.seconds + 1.seconds)

        assertEquals(listOf("save:$stored", "save:$stored"), bridge.calls.filter { it.startsWith("save:") })
        assertEquals(2, storage.writes)
        api.close()
    }

    @Test
    fun `close unloads temporary worlds without saving them`() = runTest {
        val temporary = api.createTemporaryWorld("duels", byteArrayOf(1))
        val stored = UUID.randomUUID()
        store(stored, byteArrayOf(1))
        api.loadWorld(stored, "duels")

        api.close()

        assertEquals(listOf("save:$stored"), bridge.calls.filter { it.startsWith("save:") })
        assertEquals(1, bridge.count("unload:${temporary.uuid}"))
        assertTrue(bridge.platformWorlds.isEmpty())
        assertEquals(1, storage.writes)
        assertEquals(1, locks.unlocks)
    }

    @Test
    fun `closeForShutdown neither saves nor locks temporary worlds`() = runTest {
        api.createTemporaryWorld("duels", byteArrayOf(1))
        val stored = UUID.randomUUID()
        store(stored, byteArrayOf(1))
        api.loadWorld(stored, "duels")

        api.closeForShutdown()

        assertEquals(listOf("save:$stored"), bridge.calls.filter { it.startsWith("save:") })
        assertEquals(0, bridge.count("unload:"))
        assertEquals(1, storage.writes)
    }

    @Test
    fun `readWorld returns the stored bytes and version without loading or locking`() = runTest {
        val uuid = UUID.randomUUID()
        store(uuid, byteArrayOf(4, 5), version = 1)

        val read = api.readWorld(uuid, "duels")

        assertArrayEquals(byteArrayOf(4, 5), read.polarBytes)
        assertEquals(1, read.worldVersion)
        assertArrayEquals(byteArrayOf(4, 5), api.readWorldBytes(uuid, "duels"))
        assertTrue(bridge.calls.isEmpty())
        assertTrue(locks.held.isEmpty())
        assertNull(api.findWorld(uuid, "duels"))
    }

    @Test
    fun `readWorldBytes of a loaded world returns its last saved state`() = runTest {
        val uuid = UUID.randomUUID()
        store(uuid, byteArrayOf(1))
        val world = api.loadWorld(uuid, "duels")
        bridge.savedBytes = { byteArrayOf(7) }

        assertArrayEquals(byteArrayOf(1), api.readWorldBytes(uuid, "duels"))

        world.save()
        assertArrayEquals(byteArrayOf(7), api.readWorldBytes(uuid, "duels"))
        assertEquals(1, bridge.count("save:"))
    }

    @Test
    fun `a stored world copied into a temporary world stays untouched`() = runTest {
        val arena = UUID.randomUUID()
        store(arena, byteArrayOf(3), version = 2)
        val stored = api.readWorld(arena, "duels")

        val match = api.createTemporaryWorld("duels", stored.polarBytes, stored.worldVersion)
        match.unload()

        assertEquals(listOf("load:${match.uuid}:[3]", "unload:${match.uuid}"), bridge.calls)
        assertEquals(2, WorldStorageCodec.decode(storage.stored.getValue(WorldCacheKey(arena, "duels"))).worldVersion)
        assertEquals(0, storage.writes)
    }

    @Test
    fun `readWorldBytes fails for a world that does not exist`() = runTest {
        assertThrows<IllegalStateException> { api.readWorldBytes(UUID.randomUUID(), "duels") }
    }

    @Test
    fun `temporary worlds and reads need an owned game mode and an open instance`() = runTest {
        assertThrows<IllegalArgumentException> { api.createTemporaryWorld("other", byteArrayOf(1)) }
        assertThrows<IllegalArgumentException> { api.readWorldBytes(UUID.randomUUID(), "other") }

        api.close()

        assertThrows<IllegalStateException> { api.createTemporaryWorld("duels", byteArrayOf(1)) }
        assertThrows<IllegalStateException> { api.readWorldBytes(UUID.randomUUID(), "duels") }
    }

    @Test
    fun `stored worlds are not temporary`() = runTest {
        val uuid = UUID.randomUUID()
        store(uuid, byteArrayOf(1))

        assertFalse(api.loadWorld(uuid, "duels").temporary)
        assertFalse(api.createWorld(UUID.randomUUID(), "duels").temporary)
    }
}
