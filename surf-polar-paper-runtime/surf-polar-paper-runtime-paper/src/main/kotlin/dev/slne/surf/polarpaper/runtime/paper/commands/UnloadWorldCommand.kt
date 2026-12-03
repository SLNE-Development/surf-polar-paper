package dev.slne.surf.polarpaper.runtime.paper.commands

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.jorel.commandapi.kotlindsl.uuidArgument
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend
import dev.slne.surf.polarpaper.core.client.SurfPolarPaperApiImpl
import org.bukkit.entity.Player
import java.util.*

fun CommandAPICommand.unloadWorldCommand() = subcommand("unload") {
    withPermission(WORLD_PERMISSION)

    stringArgument("gameModeIdentifier")
    uuidArgument("worldUuid")

    playerExecutorSuspend(commandScope) { player, arguments ->
        val gameModeIdentifier: String by arguments
        val worldUuid: UUID by arguments

        unloadWorld(ownerOrFail(player, gameModeIdentifier), player, worldUuid, gameModeIdentifier)
    }
}

internal suspend fun unloadWorld(
    api: SurfPolarPaperApiImpl,
    player: Player,
    worldUuid: UUID,
    gameModeIdentifier: String
) {
    val world = api.findWorld(worldUuid, gameModeIdentifier)
        ?: throw WorldTexts.fail(
            player,
            "polar-paper.world.not-loaded",
            "uuid" to worldUuid.toString(),
            "mode" to gameModeIdentifier
        )

    api.unloadWorld(world)

    WorldTexts.send(player, "polar-paper.world.unload.success", "world" to world.asComponent())
}
