package example.nucleus.discord

/** Destino de las actualizaciones de presencia (IPC real o doble de test). */
interface DiscordPresencePublisher {
    fun setActivity(activity: IpcActivity)
    fun clear()
}
