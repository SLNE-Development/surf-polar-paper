package dev.slne.surf.polarpaper.runtime.paper.commands

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.jorel.commandapi.kotlindsl.uuidArgument
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend
import dev.slne.surf.polarpaper.api.world.SurfWorld
import dev.slne.surf.polarpaper.core.client.SurfPolarPaperApiImpl
import kotlinx.coroutines.CancellationException
import net.kyori.adventure.audience.Audience
import org.bukkit.entity.Player
import java.util.*

fun CommandAPICommand.loadWorldCommand() = subcommand("load") {
    withPermission(WORLD_PERMISSION)

    stringArgument("gameModeIdentifier")
    uuidArgument("worldUuid")

    playerExecutorSuspend(commandScope) { player, arguments ->
        val gameModeIdentifier: String by arguments
        val worldUuid: UUID by arguments

        loadWorld(ownerOrFail(player, gameModeIdentifier), player, worldUuid, gameModeIdentifier)
    }
}

internal suspend fun loadWorld(
    api: SurfPolarPaperApiImpl,
    player: Player,
    worldUuid: UUID,
    gameModeIdentifier: String
) {
    val world = loadWorldOrFail(api, player, worldUuid, gameModeIdentifier)

    WorldTexts.send(player, "polar-paper.world.load.success", "world" to world.asComponent())
}

internal suspend fun loadWorldOrFail(
    api: SurfPolarPaperApiImpl,
    audience: Audience,
    worldUuid: UUID,
    gameModeIdentifier: String
): SurfWorld = try {
    api.loadWorld(worldUuid, gameModeIdentifier)
} catch (exception: CancellationException) {
    throw exception
} catch (exception: Exception) {
    throw WorldTexts.fail(
        audience,
        "polar-paper.world.load.failed",
        "uuid" to worldUuid.toString(),
        "mode" to gameModeIdentifier,
        "reason" to (exception.message ?: exception::class.simpleName)
    )
}
