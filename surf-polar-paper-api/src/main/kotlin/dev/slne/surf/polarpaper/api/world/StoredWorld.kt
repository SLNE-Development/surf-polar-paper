package dev.slne.surf.polarpaper.api.world

/**
 * A world as it is in storage: its Polar bytes and the version they were saved at.
 * See [dev.slne.surf.polarpaper.api.SurfPolarPaperApi.readWorld].
 */
class StoredWorld(
    val polarBytes: ByteArray,
    val worldVersion: Int
) {
    override fun toString() = "StoredWorld(worldVersion=$worldVersion, size=${polarBytes.size})"
}
