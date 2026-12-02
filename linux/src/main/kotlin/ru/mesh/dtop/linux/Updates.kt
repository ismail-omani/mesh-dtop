@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ru.mesh.dtop.linux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.mesh.dtop.data.update.GitHubRelease
import ru.mesh.dtop.data.update.ReleaseFeed

/**
 * Проверка обновлений Linux-клиента.
 *
 * Пакеты ставятся из deb/rpm, поэтому авто-установки нет: показываем
 * найденный релиз и открываем страницу загрузки в браузере.
 */
@Composable
fun UpdatePanel() {
    val channel = ReleaseFeed.CHANNEL_BRANCH
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var release by remember { mutableStateOf<GitHubRelease?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var updating by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun check() {
        checking = true
        failure = null
        scope.launch {
            try {
                release = withContext(Dispatchers.IO) {
                    ReleaseFeed.latest(MESH_DTOP_VERSION, channel)
                }
                checked = true
            } catch (e: Exception) {
                failure = e.message ?: "Не удалось проверить обновления"
            } finally {
                checking = false
            }
        }
    }

    Panel("Обновления") {
        LabeledValue("Версия", MESH_DTOP_VERSION)
        // Единственный канал обновлений: сборки ветки main репозитория mesh-dtop.
        LabeledValue("Канал", "main · ismail-omani/mesh-dtop")
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = ::check, enabled = !checking) {
                Text(if (checking) "Проверяю…" else "Проверить обновления")
            }
        }
        failure?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        val found = release
        when {
            found != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (channel == ReleaseFeed.CHANNEL_BRANCH) {
                        "Сборка ветки linux: ${found.tagName}"
                    } else {
                        "Доступна версия ${found.tagName}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                found.name?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (channel == ReleaseFeed.CHANNEL_BRANCH) {
                    found.publishedAt?.takeIf { it.isNotBlank() }?.let {
                        Text("Опубликовано: ${it.take(10)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                updating = true
                                updateError = null
                                try {
                                    val file = SelfUpdate.install(found)
                                    SelfUpdate.relaunch(file)
                                } catch (e: Exception) {
                                    updateError = e.message ?: "Не удалось обновить"
                                    updating = false
                                }
                            }
                        },
                        enabled = !updating,
                    ) { Text(if (updating) "Обновляю…" else "Обновить") }
                    OutlinedButton(onClick = { found.htmlUrl?.let(::openExternal) }) {
                        Text("Страница релиза")
                    }
                }
                updateError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }

            checked && failure == null -> Text(
                "Приложение обновлено — установлена последняя версия.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "AppImage/deb скачиваются со страницы релиза; клиент только сообщает о новой сборке.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
