package ru.mesh.dtop.linux

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.mesh.dtop.core.MeshLog
import ru.mesh.dtop.data.update.GitHubRelease
import java.io.File

/**
 * Самообновление AppImage: скачивание свежего образа, установка в
 * `~/.local/opt/mesh-dtop` и регистрация ярлыков. Запуск новой версии —
 * отдельным процессом, текущий завершается.
 */
object SelfUpdate {
    private val http = OkHttpClient.Builder().followRedirects(true).build()

    /** AppImage из вложений релиза: сначала версии самого релиза, иначе первый. */
    fun assetOf(release: GitHubRelease): ru.mesh.dtop.data.update.GitHubAsset? {
        val images = release.assets.filter { it.name?.endsWith(".AppImage") == true }
        val version = release.tagName?.removePrefix("v").orEmpty()
        return images.firstOrNull { version.isNotBlank() && it.name?.contains(version) == true }
            ?: images.firstOrNull()
    }

    /** Скачивает AppImage релиза и устанавливает его. Возвращает файл установки. */
    suspend fun install(release: GitHubRelease): File = withContext(Dispatchers.IO) {
        val asset = assetOf(release)
            ?: throw IllegalStateException("В релизе нет AppImage")
        val url = asset.browserDownloadUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("У AppImage нет ссылки на скачивание")

        val destDir = File(System.getProperty("user.home"), ".local/opt/mesh-dtop")
        destDir.mkdirs()
        val dest = File(destDir, "mesh-dtop.AppImage")
        val tmp = File(destDir, "mesh-dtop.AppImage.tmp")

        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Скачивание не удалось: HTTP ${response.code}")
            }
            response.body?.byteStream()?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Пустой ответ при скачивании")
        }
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        dest.setExecutable(true)
        writeDesktopFiles(destDir, dest)
        MeshLog.log("UPDATE", "установлено: ${dest.absolutePath}")
        dest
    }

    /** Запускает свежую версию и завершает текущий процесс. */
    fun relaunch(file: File) {
        runCatching { ProcessBuilder(file.absolutePath).start() }
        kotlin.system.exitProcess(0)
    }

    private fun writeDesktopFiles(destDir: File, dest: File) {
        val icon = File(destDir, "icon.png")
        val applications = File(System.getProperty("user.home"), ".local/share/applications")
        applications.mkdirs()
        val entry = """
            [Desktop Entry]
            Type=Application
            Name=mesh-dtop
            Comment=Свободный клиент МЭШ для Linux
            Exec=${dest.absolutePath}
            Icon=${icon.absolutePath}
            Categories=Education;
            Terminal=false
        """.trimIndent()
        File(applications, "mesh-dtop.desktop").writeText(entry)
        val desktop = File(System.getProperty("user.home"), "Desktop")
        if (desktop.isDirectory) {
            runCatching { File(desktop, "mesh-dtop.desktop").writeText(entry) }
        }
    }
}
