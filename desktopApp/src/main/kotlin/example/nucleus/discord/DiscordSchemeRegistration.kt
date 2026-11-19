package example.nucleus.discord

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import example.nucleus.platform.Platform
import io.github.aakira.napier.Napier
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "DiscordSvc"

/**
 * Registra el esquema del callback OAuth (`metrolist-auth://`) apuntando a
 * este ejecutable, para que el navegador devuelva el code a la app.
 *
 * Windows: HKCU\Software\Classes (no requiere admin). Linux: archivo
 * `.desktop` en XDG_DATA_HOME + `xdg-mime default`. macOS no se empaqueta.
 *
 * Si Metrolist está instalado y registra el mismo esquema, el último que
 * registró gana: el callback puede abrir la otra app. Es el coste de
 * reutilizar su Application ID (ver [DiscordDefaults]).
 */
internal fun registerDiscordCallbackScheme(displayName: String): Boolean = runCatching {
    val launcher = System.getProperty("jpackage.app-path")?.let(::File)
        ?: ProcessHandle.current().info().command().orElse(null)?.let(::File)
    when {
        Platform.isWindows -> registerWindowsScheme(launcher, displayName)
        Platform.isLinux -> registerLinuxScheme(launcher, displayName)
        else -> false
    }
}.onFailure { Napier.w("Unable to register Discord callback scheme", it, tag = TAG) }.getOrDefault(false)

private fun registerWindowsScheme(launcher: File?, displayName: String): Boolean {
    if (launcher == null || !launcher.isAbsolute || !launcher.isFile ||
        launcher.extension.equals("exe", ignoreCase = true).not() ||
        launcher.name.lowercase() in setOf("java.exe", "javaw.exe")
    ) {
        return false
    }
    val scheme = DiscordDefaults.CALLBACK_SCHEME
    val key = "Software\\Classes\\$scheme"
    fun write(name: String, value: String) {
        Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, key)
        Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, name, value)
    }
    write("", displayName)
    write("URL Protocol", "")
    Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, "$key\\DefaultIcon")
    Advapi32Util.registrySetStringValue(
        WinReg.HKEY_CURRENT_USER, "$key\\DefaultIcon", "", "\"${launcher.absolutePath}\",0",
    )
    Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, "$key\\shell\\open\\command")
    Advapi32Util.registrySetStringValue(
        WinReg.HKEY_CURRENT_USER, "$key\\shell\\open\\command", "", "\"${launcher.absolutePath}\" \"%1\"",
    )
    return true
}

private const val DISCORD_DESKTOP_FILE = "paltasound.discord-auth.desktop"

private fun discordMimeType() = "x-scheme-handler/${DiscordDefaults.CALLBACK_SCHEME}"

private fun registerLinuxScheme(launcher: File?, displayName: String): Boolean {
    if (!System.getenv("FLATPAK_ID").isNullOrBlank()) return true
    val query = listOf("xdg-mime", "query", "default", discordMimeType())
    val packagedHandler = runRegistrationCommand(query)?.trim()
    if (packagedHandler == DISCORD_DESKTOP_FILE) return true
    val appImage = System.getenv("APPIMAGE")
    val executable = ((appImage?.takeIf { it.isNotBlank() } ?: launcher?.absolutePath)?.let(::File)
        ?.takeIf { it.isAbsolute && it.isFile && it.canExecute() }
        ?: return false)
    if (executable.name in setOf("java", "java.exe", "javaw.exe")) return false
    val xdgDataHome = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(::File)
        ?: File(System.getProperty("user.home"), ".local/share")
    val desktopFile = File(xdgDataHome, "applications/$DISCORD_DESKTOP_FILE")
    desktopFile.parentFile.mkdirs()
    desktopFile.writeText(linuxDiscordDesktopEntry(executable.absolutePath, displayName))
    return runRegistrationCommand(
        listOf("xdg-mime", "default", DISCORD_DESKTOP_FILE, discordMimeType()),
    ) != null && runRegistrationCommand(query)?.trim() == DISCORD_DESKTOP_FILE
}

internal fun linuxDiscordDesktopEntry(executable: String, displayName: String): String {
    require('\n' !in executable && '\r' !in executable && '\n' !in displayName && '\r' !in displayName)
    val quoted = buildString {
        append('"')
        executable.forEach { char ->
            when (char) {
                '\\' -> append("\\\\\\\\")
                '"', '$', '`' -> append("\\\\").append(char)
                '%' -> append("%%")
                else -> append(char)
            }
        }
        append('"')
    }
    return """
        [Desktop Entry]
        Type=Application
        Name=$displayName
        Exec=env $quoted %u
        Terminal=false
        NoDisplay=true
        MimeType=${discordMimeType()};
    """.trimIndent() + "\n"
}

private fun runRegistrationCommand(command: List<String>): String? {
    val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!process.waitFor(5, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        return null
    }
    return if (process.exitValue() == 0) process.inputStream.bufferedReader().use { it.readText() } else null
}
