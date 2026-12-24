package com.local.dl.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Estado en vivo de las descargas en curso, observable por la UI.
 * Antes el progreso solo existía en las notificaciones, así que la pantalla
 * de descargas no mostraba nada mientras algo bajaba. El servicio escribe
 * aquí y la UI lo pinta (y refresca el historial cuando una tarea termina).
 */
object DownloadProgress {
    data class Task(
        val id: Int,
        val title: String,
        val isAudio: Boolean,
        val pct: Int,            // 0..100
        val indeterminate: Boolean,
    )

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks

    fun start(id: Int, title: String, isAudio: Boolean) = _tasks.update { list ->
        list.filterNot { it.id == id } + Task(id, title.ifBlank { "Descargando…" }, isAudio, 0, true)
    }

    fun update(id: Int, title: String? = null, pct: Int, indeterminate: Boolean) = _tasks.update { list ->
        list.map {
            if (it.id == id)
                it.copy(title = title ?: it.title, pct = pct, indeterminate = indeterminate)
            else it
        }
    }

    fun finish(id: Int) = _tasks.update { list -> list.filterNot { it.id == id } }
}
