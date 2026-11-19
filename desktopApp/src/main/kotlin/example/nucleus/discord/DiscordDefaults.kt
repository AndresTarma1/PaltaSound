package example.nucleus.discord

/**
 * Constantes de la presencia de Discord.
 *
 * Vía activa: IPC local contra el cliente de Discord identificado como una
 * app ya existente ([IPC_APP_ID]). No requiere OAuth, login, tokens ni
 * Client ID propio; el nombre visible ("YouTube Music") lo pone esa app.
 *
 * Vía futura (OAuth + gateway propio, estilo Metrolist GPL-3.0): exige crear
 * una aplicación en https://discord.com/developers/applications, registrar
 * el redirect `paltasound-auth://discord/callback` y poner su Client ID en
 * [DISCORD_APP_ID]. El motor está portado y compilando (clases DiscordAuth*,
 * DiscordGateway*, DiscordRpc* gateway), a falta de reactivar el login.
 */
object DiscordDefaults {
    /**
     * App ID que identifica la presencia vía IPC (el nombre visible lo pone
     * esta app): `1143202598460076053` es la app "YouTube Music" de YTMDesktop
     * (adlerluiz/ytmdesktop, GPL-3.0), que ya existe en Discord.
     *
     * Cuando tengas Client ID propio, créalo en
     * https://discord.com/developers/applications y sustitúyelo aquí: el
     * nombre e imagen visibles pasarán a ser los de tu aplicación.
     */
    const val IPC_APP_ID = "1143202598460076053"

    // ── Vía OAuth + gateway (futura, con Client ID propio) ──
    /** Client ID de la aplicación de Discord (ver comentario del objeto). */
    const val DISCORD_APP_ID = "1447278780795064401"

    /** Esquema del callback OAuth. Debe estar registrado en la app de Discord. */
    const val CALLBACK_SCHEME = "metrolist-auth"
    const val DISCORD_REDIRECT_URI = "metrolist-auth://discord/callback"

    const val DISCORD_OAUTH_AUTHORIZE = "https://discord.com/oauth2/authorize"
    const val DISCORD_OAUTH_TOKEN = "https://discord.com/api/v10/oauth2/token"
    const val DISCORD_SCOPES = "openid sdk.social_layer_presence"

    const val YOUTUBE_WATCH_URL = "https://music.youtube.com/watch?v="

    /** Botón 1 por defecto: abre la canción en YouTube Music. */
    const val BUTTON1_LABEL = "Listen on YouTube Music"
    const val BUTTON1_URL_TEMPLATE = "{song.url}"

    /** Botón 2 por defecto: repositorio del proyecto. */
    const val BUTTON2_URL = "https://github.com/AndresTarma1/PaltaSound"

    const val STATE_TEMPLATE = "{artist.name}"
    const val DETAILS_TEMPLATE = "{song.name}"
}

/** Resuelve la etiqueta de un botón: respeta el texto del usuario salvo que sea el de defecto. */
fun resolveDiscordButtonLabel(configured: String, default: String, localized: String): String =
    if (configured.isEmpty() || configured == default) localized else configured
