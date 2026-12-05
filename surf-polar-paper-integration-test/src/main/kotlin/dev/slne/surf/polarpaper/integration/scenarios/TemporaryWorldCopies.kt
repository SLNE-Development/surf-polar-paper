package dev.slne.surf.polarpaper.integration.scenarios

import dev.slne.surf.polarpaper.api.data.DataType
import dev.slne.surf.polarpaper.api.migration.RawWorld
import dev.slne.surf.polarpaper.api.migration.WorldMigration
import dev.slne.surf.polarpaper.api.settings.PolarPaperSettingsBuilder
import dev.slne.surf.polarpaper.integration.Scenario
import dev.slne.surf.polarpaper.integration.ScenarioContext
import dev.slne.surf.polarpaper.integration.ScenarioFailure
import dev.slne.surf.polarpaper.integration.check
import dev.slne.surf.polarpaper.integration.expectEquals
import kotlinx.serialization.builtins.serializer
import net.kyori.adventure.key.Key
import org.bukkit.Material
import java.nio.file.Files
import java.util.UUID

/**
 * A stored arena serves as the template of two temporary copies, like a duels plugin loads one per match: the copies
 * run the migrations the arena is missing, are independent of each other, and never reach storage.
 */
class TemporaryWorldCopies : Scenario("temporary-world-copies") {
    private val label = DataType(Key.key("integration", "arena-label"), String.serializer())

    private object AddDiamond : WorldMigration(2) {
        override fun migrateRaw(world: RawWorld) {
            world.chunk(0, 0)!!.setBlock(2, 61, 2, "minecraft:diamond_block")
        }
    }

    private fun settings(version: Int): PolarPaperSettingsBuilder.() -> Unit = {
        gameMode("arena") {
            this.version = version
            if (version >= 2) migration(AddDiamond)
        }
        data(label)
    }

    override suspend fun run(context: ScenarioContext) {
        // The arena is stored at version 1, before the migration existed
        val builder = context.newApi(settings(1))
        val arenaUuid = UUID.randomUUID()
        val arena = builder.createWorld(arenaUuid, "arena")
        context.anchor(arena.bukkitWorld, 0, 0)
        context.onMain { arena.bukkitWorld.getBlockAt(1, 61, 1).setType(Material.GOLD_BLOCK, false) }
        arena.data[label] = "arena"
        builder.saveWorld(arena)
        context.closeApi(builder)

        val api = context.newApi(settings(2))
        val storedBefore = context.storedBytes("arena", arenaUuid)
        val template = api.readWorld(arenaUuid, "arena")
        expectEquals(1, template.worldVersion, "Version of the stored arena")

        val first = api.createTemporaryWorld("arena", template.polarBytes, template.worldVersion)
        val second = api.createTemporaryWorld("arena", template.polarBytes, template.worldVersion)
        check(first.temporary && second.temporary) { "The copies are not temporary" }
        check(first.uuid != second.uuid && first.uuid != arenaUuid) { "The copies share a uuid: $first, $second" }
        expectEquals(2, first.version, "Version of the copy after the migration")
        expectEquals("arena", first.data[label], "World data of the copy")

        context.loadChunk(first.bukkitWorld, 0, 0)
        context.loadChunk(second.bukkitWorld, 0, 0)
        context.onMain {
            for (copy in listOf(first, second)) {
                expectEquals(Material.GOLD_BLOCK, copy.bukkitWorld.getBlockAt(1, 61, 1).type, "Arena block in $copy")
                expectEquals(Material.DIAMOND_BLOCK, copy.bukkitWorld.getBlockAt(2, 61, 2).type, "Migrated block in $copy")
            }
            // A match changes its own copy only
            first.bukkitWorld.getBlockAt(1, 61, 1).setType(Material.AIR, false)
            expectEquals(Material.GOLD_BLOCK, second.bukkitWorld.getBlockAt(1, 61, 1).type, "Block of the other copy")
        }

        try {
            first.save()
            throw ScenarioFailure("Saving a temporary world did not throw")
        } catch (_: IllegalStateException) {
        }

        first.unload(saveChanges = true)
        second.delete()

        for (copy in listOf(first, second)) {
            check(context.bukkitWorldOf(copy.uuid) == null) { "Copy $copy is still loaded" }
            check(Files.notExists(context.storedFile(copy))) { "Copy $copy was written to storage" }
        }
        check(storedBefore.contentEquals(context.storedBytes("arena", arenaUuid))) { "The stored arena changed" }
        expectEquals(0, api.loadedWorlds.size, "Loaded worlds after the matches")
    }
}
