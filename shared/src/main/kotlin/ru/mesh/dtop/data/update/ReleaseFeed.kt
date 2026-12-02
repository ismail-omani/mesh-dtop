package ru.mesh.dtop.data.update

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

/** Релиз GitHub Releases в объёме, нужном клиенту. */
data class GitHubRelease(
    @SerializedName("tag_name") val tagName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("body") val body: String? = null,
    @SerializedName("html_url") val htmlUrl: String? = null,
    @SerializedName("prerelease") val prerelease: Boolean = false,
    @SerializedName("draft") val draft: Boolean = false,
    @SerializedName("target_commitish") val targetCommitish: String? = null,
    @SerializedName("published_at") val publishedAt: String? = null,
    @SerializedName("assets") val assets: List<GitHubAsset> = emptyList(),
)

/** Вложение релиза: AppImage, deb и другие файлы. */
data class GitHubAsset(
    @SerializedName("name") val name: String? = null,
    @SerializedName("browser_download_url") val browserDownloadUrl: String? = null,
)

interface ReleaseApiService {
    @GET("repos/ismail-omani/mesh-dtop/releases?per_page=30")
    suspend fun releases(): List<GitHubRelease>
}

/**
 * Лента релизов проекта на GitHub.
 *
 * Транспорт — Retrofit + Gson (AGENTS.md, п.1): обычный JSON REST, без
 * `HttpURLConnection` и ручного разбора.
 */
object ReleaseFeed {

    const val CHANNEL_RELEASES = "releases"
    const val CHANNEL_PRERELEASES = "prereleases"

    /** Канал сборок конкретной ветки (в этом репозитории — только `main`). */
    const val CHANNEL_BRANCH = "branch"
    const val BRANCH = "main"

    private val api: ReleaseApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ReleaseApiService::class.java)
    }

    /** Сравнение версий `X.Y.Z[-pre]`: >0, если [a] новее [b]. */
    fun compare(a: String, b: String): Int {
        fun parts(value: String): Pair<List<Int>, String> {
            // Debug-сборки и build-метаданные не участвуют в semver-сравнении.
            val core = value.trim().removePrefix("v").removePrefix("V")
                .removeSuffix("-debug").substringBefore('+')
            val dash = core.indexOf('-')
            val numbers = (if (dash >= 0) core.substring(0, dash) else core)
                .split('.')
                .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            return numbers to if (dash >= 0) core.substring(dash + 1) else ""
        }
        val (na, pa) = parts(a)
        val (nb, pb) = parts(b)
        for (index in 0 until maxOf(na.size, nb.size)) {
            val diff = (na.getOrNull(index) ?: 0) - (nb.getOrNull(index) ?: 0)
            if (diff != 0) return diff
        }
        // Стабильный релиз новее своего пререлиза с той же версией.
        return when {
            pa.isEmpty() && pb.isEmpty() -> 0
            pa.isEmpty() -> 1
            pb.isEmpty() -> -1
            else -> pa.compareTo(pb)
        }
    }

    /** Релиз собран из ветки [branch]: совпадает target_commitish или префикс тега. */
    fun isBranchBuild(release: GitHubRelease, branch: String = BRANCH): Boolean {
        val target = release.targetCommitish?.trim().orEmpty()
        val tag = release.tagName?.trim().orEmpty()
        return target.equals(branch, ignoreCase = true) ||
            target.startsWith("$branch/", ignoreCase = true) ||
            tag.startsWith("$branch-", ignoreCase = true)
    }

    /** Самая свежая сборка ветки [branch] по дате публикации. */
    fun latestBranch(releases: List<GitHubRelease>, branch: String = BRANCH): GitHubRelease? =
        releases.asSequence()
            .filter { !it.draft }
            .filter { it.tagName?.isNotBlank() == true }
            .filter { isBranchBuild(it, branch) }
            .maxWithOrNull(compareBy { it.publishedAt.orEmpty() })

    /**
     * Самый свежий релиз новее [installed] для канала [channel].
     * `null` — обновлений нет или лента недоступна.
     */
    fun latest(installed: String, channel: String = CHANNEL_RELEASES): GitHubRelease? =
        runCatching {
            val list = kotlinx.coroutines.runBlocking { api.releases() }
            if (channel == CHANNEL_BRANCH) {
                val candidate = latestBranch(list) ?: return@runCatching null
                // Канал main: если версия релиза совпадает с установленной или
                // старше, обновления нет — показываем «приложение обновлено».
                val tag = candidate.tagName?.trim().orEmpty()
                return@runCatching candidate.takeIf { compare(tag, installed) > 0 }
            }
            list.asSequence()
                .filter { !it.draft }
                .filter { it.tagName?.isNotBlank() == true }
                .filter { channel == CHANNEL_PRERELEASES || !it.prerelease }
                .filter { !isBranchBuild(it) }
                .filter { compare(it.tagName!!, installed) > 0 }
                .maxWithOrNull { a, b -> compare(a.tagName!!, b.tagName!!) }
        }.getOrNull()
}
