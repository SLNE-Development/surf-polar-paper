package dev.slne.surf.polarpaper.runtime.paper.commands

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend
import dev.slne.surf.polarpaper.core.client.SurfPolarPaperApiImpl
import kotlinx.coroutines.CancellationException
import org.bukkit.entity.Player
import java.util.*

fun CommandAPICommand.createWorldCommand() = subcommand("create") {
    withPermission(WORLD_PERMISSION)

    stringArgument("gameModeIdentifier")

    playerExecutorSuspend(commandScope) { player, arguments ->
        val gameModeIdentifier: String by arguments

        createWorld(ownerOrFail(player, gameModeIdentifier), player, gameModeIdentifier)
    }
}

internal suspend fun createWorld(
    api: SurfPolarPaperApiImpl,
    player: Player,
    gameModeIdentifier: String
) {
    val world = try {
        api.createWorld(UUID.randomUUID(), gameModeIdentifier)
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        throw WorldTexts.fail(
            player,
            "polar-paper.world.create.failed",
            "mode" to gameModeIdentifier,
            "reason" to (exception.message ?: exception::class.simpleName)
        )
    }

    val platformWorld = platformWorldOrFail(world) {
        WorldTexts.fail(player, "polar-paper.world.create.not-loaded", "mode" to gameModeIdentifier)
    }

    player.teleportAsync(platformWorld.spawnLocation)

    WorldTexts.send(player, "polar-paper.world.create.success", "world" to world.asComponent())
}
