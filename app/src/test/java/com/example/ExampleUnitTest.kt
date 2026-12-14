package com.example

import com.example.data.local.ExportableSettingsSnapshot
import com.example.data.local.SettingsJsonCodec
import com.example.data.model.FilterType
import com.example.data.model.SortDirection
import com.example.data.model.TagSortCriterion
import com.example.data.model.TaskListProfile
import com.example.data.model.TaskOrdering
import com.example.data.model.TaskOrdering.sortedByPriorityAndManualOrder
import com.example.data.model.TaskSearchAndSort
import com.example.data.model.TaskTextFormatter
import com.example.data.model.TodoTxtParser
import com.example.data.model.WebDavConfig
import com.example.data.remote.HttpStatusException
import com.example.data.remote.LinkMetadataExtractor
import com.example.data.remote.WebDavClient
import com.example.data.remote.WebDavXmlParser
import com.example.data.repository.TaskRepositoryImpl
import com.example.image.TaskImageStorage
import com.example.logging.DiagnosticLogStore
import com.example.notification.ReminderDisplayFormatter
import com.example.notification.TaskReminderReceiver
import com.example.stt.SttModelManager
import com.example.stt.SttModelType
import com.example.stt.TranscriptionEngine
import com.example.ui.dashboard.buildTimelineWeekDays
import com.example.ui.dashboard.pickDefaultHighlightedTaskId
import com.example.ui.dashboard.sortTimelineTasks
import com.example.ui.markdown.MarkdownFileCleaner
import com.example.ui.markdown.MarkdownWikiLinkHelper
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.ui.tasks.TaskUiState
import com.example.ui.tasks.components.TaskComposerLogic
import com.example.ui.tasks.components.buildAudioTaskEntries
import com.example.ui.tasks.components.extractTaskMedia
import kotlinx.coroutines.runBlocking
import okhttp3.Challenge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ExampleUnitTest {

  @Test
  fun testTodoTxtParser_basicTask() {
    val line = "(A) 2026-11-11 Comprar pan +Compras @Supermercado due:2026-11-12"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertEquals("A", task?.priority)
    assertEquals("2026-11-11", task?.creationDate)
    assertEquals("2026-11-12", task?.dueDate)
    assertTrue(task!!.projects.contains("Compras"))
    assertTrue(task.contexts.contains("Supermercado"))
    assertFalse(task.isCompleted)
  }

  @Test
  fun testTodoTxtParser_completedTask() {
    val line = "x 2026-11-11 2026-11-10 Tarea terminada +Proyecto"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertTrue(task!!.isCompleted)
    assertEquals("2026-11-11", task.completionDate)
    assertEquals("2026-11-10", task.creationDate)
  }

  @Test
  fun testTodoTxtParser_subtask() {
    val line = "2026-11-11 +id_1234/Subtarea importante due:2026-11-15"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertTrue(task!!.isSubtask)
    assertEquals("+id_1234", task.parentKey)
    assertTrue(task.text.startsWith("Subtarea importante"))
  }

  @Test
  fun testTodoTxtParser_subtaskWithUrl() {
    val line = "2026-11-15 +id_ab12c/Revisar https://kotlinlang.org/docs"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertTrue(task!!.isSubtask)
    assertEquals("+id_ab12c", task.parentKey)
    assertTrue(task.text.contains("https://kotlinlang.org/docs"))
  }

  @Test
  fun testTodoTxtParser_timeTracking() {
    val line = "2026-11-11 Programar app start:09:00 end:10:30 spent:1h30m"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertEquals("09:00", task?.startTime)
    assertEquals("10:30", task?.endTime)
    assertEquals(90, task?.spentMinutes)
    assertEquals("1h 30m", task?.formattedSpentTime)
  }

  @Test
  fun testTodoTxtParser_urlDoesNotExtractHandleAsContext() {
    val line = "2026-11-15 title:[Canal interesante] url:[https://youtube.com/@mi_canal] favicon:[https://youtube.com/favicon.ico] image:[https://img.example.com/thumb.jpg] @Lectura"
    val task = TodoTxtParser.parse(line)
    assertNotNull(task)
    assertEquals(listOf("Lectura"), task!!.contexts)
    assertTrue(task.projects.isEmpty())
  }

  @Test
  fun testSharedTagAndFilterCounts() {
    val sharedUrl = TodoTxtParser.parse("2026-11-15 title:[Doc] url:[https://example.com] +compartido")!!
    val sharedText = TodoTxtParser.parse("2026-11-15 Nota compartida +compartido")!!
    val normal = TodoTxtParser.parse("2026-11-15 Tarea normal +Trabajo")!!

    assertTrue(sharedUrl.projects.contains("compartido"))
    assertTrue(sharedText.projects.contains("compartido"))
    assertEquals(FilterType.Shared, FilterType.fromId("shared"))

    val state = TaskUiState(tasks = listOf(sharedUrl, sharedText, normal))
    assertEquals(2, state.filterCounts["shared"])
    assertEquals(3, state.filterCounts["all"])
  }

  @Test
  fun testExtractTaskMedia_complexAndBareUrls() {
    val complex = "title:[Articulo] url:[https://example.com/post] favicon:[https://example.com/fav.ico] image:[https://example.com/cover.png]"
    val media1 = extractTaskMedia(complex)
    assertEquals("https://example.com/post", media1.linkUrl)
    assertEquals("https://example.com/fav.ico", media1.faviconUrl)
    assertEquals("https://example.com/cover.png", media1.imageUrl)

    val bare = "Revisar https://kotlinlang.org/docs/home.html pronto"
    val media2 = extractTaskMedia(bare)
    assertEquals("https://kotlinlang.org/docs/home.html", media2.linkUrl)
    assertEquals("https://www.google.com/s2/favicons?domain=kotlinlang.org&sz=64", media2.faviconUrl)
  }

  @Test
  fun testTodoTxtParser_subtaskEditRoundTripKeepsDateBeforeParentKey() {
    val parsed = TodoTxtParser.parse("2026-11-19 +id_sqjp1/Si lees via tts", id = 42L)
    assertNotNull(parsed)
    val edited = parsed!!.copy(text = "Convertir a audio")
    val serialized = TodoTxtParser.stringify(edited)
    assertEquals("2026-11-19 +id_sqjp1/Convertir a audio", serialized)

    val reparsed = TodoTxtParser.parse(serialized, id = 42L)
    assertNotNull(reparsed)
    assertEquals("2026-11-19", reparsed!!.creationDate)
    assertEquals("+id_sqjp1", reparsed.parentKey)
    assertEquals("Convertir a audio", reparsed.text)
    assertTrue(reparsed.isSubtask)
  }

  @Test
  fun testTodoTxtParser_normalizesPostSlashDateInSubtask() {
    val malformed = TodoTxtParser.parse("+id_sqjp1/2026-11-19 Convertir a audio")
    assertNotNull(malformed)
    assertTrue(malformed!!.isSubtask)
    assertEquals("+id_sqjp1", malformed.parentKey)
    assertEquals("2026-11-19", malformed.creationDate)
    assertEquals("Convertir a audio", malformed.text)
    assertEquals("2026-11-19 +id_sqjp1/Convertir a audio", TodoTxtParser.stringify(malformed))
  }

  @Test
  fun testYouTubeVideoIdAndThumbnailExtraction() {
    assertEquals("dQw4w9WgXcQ", LinkMetadataExtractor.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
    assertEquals("dQw4w9WgXcQ", LinkMetadataExtractor.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
    assertEquals("dQw4w9WgXcQ", LinkMetadataExtractor.extractYouTubeVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))

    val media = extractTaskMedia("https://youtu.be/dQw4w9WgXcQ")
    assertEquals("https://youtu.be/dQw4w9WgXcQ", media.linkUrl)
    assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", media.imageUrl)
    assertNotNull(media.faviconUrl)
  }

  @Test
  fun testTodoTxtParser_titleBracketsDoNotCreateSpuriousTags() {
    val line = "2026-11-19 title:[C++ tutorial @Google] url:[https://youtube.com/watch?v=abc12345678] +compartido"
    val parsed = TodoTxtParser.parse(line)
    assertNotNull(parsed)
    assertEquals(listOf("compartido"), parsed!!.projects)
    assertTrue(parsed.contexts.isEmpty())
  }

  @Test
  fun testAudioTaskAndSubtaskParsingAndMediaExtraction() {
    val task = TodoTxtParser.parse("2026-11-19 Nota de voz (12:05) audio:[audio/voz_20261119_120500.m4a] +Trabajo")
    assertNotNull(task)
    assertFalse(task!!.isSubtask)
    assertEquals(listOf("Trabajo"), task.projects)
    assertTrue(task.contexts.isEmpty())
    val taskMedia = extractTaskMedia(task.text)
    assertEquals("audio/voz_20261119_120500.m4a", taskMedia.audioPath)

    val subtask = TodoTxtParser.parse("2026-11-19 +id_ab12c/Recordar llamada audio:[audio/voz_20261119_120510.m4a]")
    assertNotNull(subtask)
    assertTrue(subtask!!.isSubtask)
    assertEquals("+id_ab12c", subtask.parentKey)
    val subMedia = extractTaskMedia(subtask.text)
    assertEquals("audio/voz_20261119_120510.m4a", subMedia.audioPath)
  }

  @Test
  fun testWebDavClient_resolveAudioSubfolderUrls() {
    assertEquals(
      "http://192.168.1.116/dav/todo/audio/",
      WebDavClient.resolveAudioDirUrl("http://192.168.1.116/dav/todo/todo.txt")
    )
    assertEquals(
      "http://192.168.1.116/dav/todo/audio/voz_20261120_120000_001.m4a",
      WebDavClient.resolveAudioFileUrl(
        "http://192.168.1.116/dav/todo/todo.txt",
        "audio/voz_20261120_120000_001.m4a"
      )
    )
    assertEquals(
      "http://192.168.1.116/dav/todo/audio/",
      WebDavClient.resolveAudioDirUrl("http://192.168.1.116/dav/todo/audio/todo.txt")
    )
    assertEquals(
      "https://cloud.example.com/dav/trabajo/audio/voz_1.m4a",
      WebDavClient.resolveAudioFileUrl(
        "cloud.example.com/dav/trabajo/trabajo.txt".let { "https://$it" },
        "audio/voz_1.m4a"
      )
    )
  }

  @Test
  fun testExtractAudioRefs_ignoresEmptyAndUndefinedAndHandlesLegacy() {
    val refs = TaskRepositoryImpl.extractAudioRefs(
      "2026-11-20 Nota audio:[audio/voz_1.m4a] audio:[audios/voz_2.m4a] audio:[undefined] audio:[  ]"
    )
    assertEquals(listOf("audio/voz_1.m4a", "audios/voz_2.m4a"), refs)
  }

  @Test
  fun testWebDavClient_deleteSendsDeleteAndHandles204And404() = runBlocking {
    val receivedRequests = mutableListOf<String>()
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val serverThread = thread(start = true) {
      repeat(2) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val requestLine = reader.readLine() ?: ""
          receivedRequests.add(requestLine)
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val status = if (idx == 0) "204 No Content" else "404 Not Found"
          socket.getOutputStream().write(
            "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
          )
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val config = WebDavConfig(serverUrl = "http://127.0.0.1:${server.localPort}/dav/todo/todo.txt")
      val url = WebDavClient.resolveAudioFileUrl(config.serverUrl, "audio/voz_test.m4a")

      val res204 = client.delete(url, config)
      assertTrue(res204.isSuccess)

      val res404 = client.delete(url, config)
      assertTrue(res404.isSuccess)

      assertEquals(2, receivedRequests.size)
      assertTrue(receivedRequests[0].startsWith("DELETE /dav/todo/audio/voz_test.m4a"))
      assertTrue(receivedRequests[1].startsWith("DELETE /dav/todo/audio/voz_test.m4a"))
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testAudioListSection_flatEntriesAndSubtaskParentReference() {
    assertEquals(FilterType.Audios, FilterType.fromId("audios"))

    val parentWithAudio = TodoTxtParser.parse(
      "2026-11-20 Reunión semanal +id_abc12 +Trabajo audio:[audio/voz_parent.m4a]",
      id = 1L
    )!!
    val subAudio = TodoTxtParser.parse(
      "2026-11-20 +id_abc12/Enviar resumen audio:[audio/voz_sub1.m4a]",
      id = 2L
    )!!
    val parentNoAudio = TodoTxtParser.parse(
      "2026-11-20 Preparar viaje +id_xyz99",
      id = 3L
    )!!
    val completedSubAudio = TodoTxtParser.parse(
      "x 2026-11-20 2026-11-19 +id_xyz99/Confirmar hotel audio:[audio/voz_sub2.m4a]",
      id = 4L
    )!!
    val plainTask = TodoTxtParser.parse("2026-11-20 Comprar café", id = 5L)!!

    val allTasks = listOf(parentWithAudio, subAudio, parentNoAudio, completedSubAudio, plainTask)
    val uiState = TaskUiState(tasks = allTasks)
    assertEquals(3, uiState.filterCounts["audios"])

    val entries = buildAudioTaskEntries(allTasks)
    assertEquals(3, entries.size)

    assertEquals("audio/voz_parent.m4a", entries[0].audioRef)
    assertEquals("Reunión semanal", entries[0].cleanTaskTitle)
    assertEquals(null, entries[0].parentTitle)

    assertEquals("audio/voz_sub1.m4a", entries[1].audioRef)
    assertEquals("Enviar resumen", entries[1].cleanTaskTitle)
    assertEquals("Reunión semanal", entries[1].parentTitle)
    assertEquals(1L, entries[1].parentTask?.id)

    assertEquals("audio/voz_sub2.m4a", entries[2].audioRef)
    assertEquals("Confirmar hotel", entries[2].cleanTaskTitle)
    assertEquals("Preparar viaje", entries[2].parentTitle)
    assertEquals(3L, entries[2].parentTask?.id)
  }

  @Test
  fun testReminderDisplayFormatter_spanishLabelsAndCleanTitle() {
    val todayStr = TodoTxtParser.getTodayString()
    val parsed = TodoTxtParser.parse("(A) $todayStr Revisar presupuesto +Ideas @Oficina due:$todayStr start:09:30")!!
    val display = ReminderDisplayFormatter.formatTask(
      task = parsed,
      reminderType = TaskReminderReceiver.TYPE_START,
      timeInfo = "09:30"
    )
    assertEquals("Ideas", display.listTitle)
    assertEquals("Revisar presupuesto @Oficina", display.taskTitle)
    assertEquals("@Oficina", display.subtitle)
    assertEquals("Hoy, 09:30", display.dateTimeLabel)
    assertEquals("A", display.priority)
  }

  @Test
  fun testWebDavClient_existsHeadAndHttpStatusException() = runBlocking {
    val receivedMethods = mutableListOf<String>()
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val serverThread = thread(start = true) {
      repeat(3) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val requestLine = reader.readLine() ?: ""
          receivedMethods.add(requestLine)
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val status = when (idx) {
            0 -> "200 OK"
            1 -> "404 Not Found"
            else -> "405 Method Not Allowed"
          }
          socket.getOutputStream().write(
            "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
          )
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val config = WebDavConfig(serverUrl = "http://127.0.0.1:${server.localPort}/dav/todo/todo.txt")
      val url = WebDavClient.resolveAudioFileUrl(config.serverUrl, "audio/voz_check.m4a")

      val existsTrue = client.exists(url, config)
      assertTrue(existsTrue.isSuccess)
      assertEquals(true, existsTrue.getOrNull())

      val existsFalse = client.exists(url, config)
      assertTrue(existsFalse.isSuccess)
      assertEquals(false, existsFalse.getOrNull())

      val err405 = client.exists(url, config)
      assertTrue(err405.isFailure)
      val ex = err405.exceptionOrNull()
      assertTrue(ex is HttpStatusException)
      assertEquals(405, (ex as HttpStatusException).code)

      assertEquals(3, receivedMethods.size)
      assertTrue(receivedMethods.all { it.startsWith("HEAD /dav/todo/audio/voz_check.m4a") })
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testTaskOrdering_priorityTiersAndManualOrderPreserved() {
    val none1 = TodoTxtParser.parse("2026-11-20 Sin prioridad 1", id = 1L)!!.copy(sortOrder = 0)
    val low2 = TodoTxtParser.parse("(C) 2026-11-20 Baja 2", id = 2L)!!.copy(sortOrder = 2)
    val med1 = TodoTxtParser.parse("(B) 2026-11-20 Media 1", id = 3L)!!.copy(sortOrder = 0)
    val high2 = TodoTxtParser.parse("(A) 2026-11-20 Alta 2", id = 4L)!!.copy(sortOrder = 5)
    val high1 = TodoTxtParser.parse("(A) 2026-11-20 Alta 1", id = 5L)!!.copy(sortOrder = 1)
    val doneHigh = TodoTxtParser.parse("x 2026-11-20 (A) Completada alta", id = 6L)!!.copy(sortOrder = 0)
    val low1 = TodoTxtParser.parse("(C) 2026-11-20 Baja 1", id = 7L)!!.copy(sortOrder = 1)

    val sorted = listOf(none1, low2, med1, high2, high1, doneHigh, low1)
      .sortedWith(TaskOrdering.PriorityAndManualOrderComparator)

    assertEquals(listOf(5L, 4L, 3L, 7L, 2L, 1L, 6L), sorted.map { it.id })
  }

  @Test
  fun testTaskOrdering_reorderWithinPriorityClampsAtPriorityBoundaries() {
    val a1 = TodoTxtParser.parse("(A) Alta 1", id = 1L)!!.copy(sortOrder = 0)
    val b1 = TodoTxtParser.parse("(B) Media 1", id = 2L)!!.copy(sortOrder = 1)
    val b2 = TodoTxtParser.parse("(B) Media 2", id = 3L)!!.copy(sortOrder = 2)
    val b3 = TodoTxtParser.parse("(B) Media 3", id = 4L)!!.copy(sortOrder = 3)
    val c1 = TodoTxtParser.parse("(C) Baja 1", id = 5L)!!.copy(sortOrder = 4)
    val group = listOf(a1, b1, b2, b3, c1)

    // Reorder within same priority (B): b3 (index 3) -> index 1
    val movedWithinB = TaskOrdering.reorderGroupWithinPriority(group, fromIndex = 3, toIndex = 1)
    assertEquals(listOf(1L, 4L, 2L, 3L, 5L), movedWithinB.map { it.id })

    // Attempt to drag (B) item b2 (index 2) above (A) at index 0 -> clamps to top of (B) tier (index 1)
    val clampedTop = TaskOrdering.reorderGroupWithinPriority(group, fromIndex = 2, toIndex = 0)
    assertEquals(listOf(1L, 3L, 2L, 4L, 5L), clampedTop.map { it.id })

    // Attempt to drag (B) item b1 (index 1) below (C) at index 4 -> clamps to bottom of (B) tier (index 3)
    val clampedBottom = TaskOrdering.reorderGroupWithinPriority(group, fromIndex = 1, toIndex = 4)
    assertEquals(listOf(1L, 3L, 4L, 2L, 5L), clampedBottom.map { it.id })
  }

  @Test
  fun testTaskOrdering_applyGroupReorderAndInsertRespectingPriority() {
    val a1 = TodoTxtParser.parse("(A) Alta 1 +Trabajo", id = 1L)!!.copy(sortOrder = 0)
    val bOther = TodoTxtParser.parse("(B) Media otro +Casa", id = 2L)!!.copy(sortOrder = 1)
    val b1 = TodoTxtParser.parse("(B) Media 1 +Trabajo", id = 3L)!!.copy(sortOrder = 2)
    val b2 = TodoTxtParser.parse("(B) Media 2 +Trabajo", id = 4L)!!.copy(sortOrder = 3)
    val c1 = TodoTxtParser.parse("(C) Baja 1 +Trabajo", id = 5L)!!.copy(sortOrder = 4)
    val all = listOf(a1, bOther, b1, b2, c1)

    val reorderedGroup = TaskOrdering.reorderGroupWithinPriority(listOf(a1, b1, b2, c1), fromIndex = 2, toIndex = 1)
    val updatedAll = TaskOrdering.applyGroupReorderToAllTasks(all, reorderedGroup)
    assertEquals(listOf(1L, 2L, 4L, 3L, 5L), updatedAll.map { it.id })
    assertEquals(listOf(0, 1, 2, 3, 4), updatedAll.map { it.sortOrder })

    val newB = TodoTxtParser.parse("(B) Nueva Media", id = 6L)!!
    val afterInsert = TaskOrdering.insertNewTaskRespectingPriority(updatedAll + newB, newTaskId = 6L)
    // Inserted at the top of priority B tier (right after A, before bOther)
    assertEquals(listOf(1L, 6L, 2L, 4L, 3L, 5L), afterInsert.map { it.id })
    assertEquals(listOf(0, 1, 2, 3, 4, 5), afterInsert.map { it.sortOrder })
  }

  @Test
  fun testTaskTextFormatter_stripsSyntaxAndFormatsSubtasks() {
    val parent = TodoTxtParser.parse(
      "(A) 2026-11-23 **Revisar** `documentación` [guia.md] +ProyectoX @Oficina due:2026-11-30 rec:weekly start:09:00 end:10:00 spent:1h title:[Manual] url:[https://example.com/doc] audio:[audio/voz_1.m4a] +id_p1",
      id = 10L
    )!!
    val sub1 = TodoTxtParser.parse(
      "(B) 2026-11-23 +id_p1/Leer *sección* [enlace](https://example.com) @Casa due:2026-11-25",
      id = 11L
    )!!
    val sub2 = TodoTxtParser.parse(
      "2026-11-23 +id_p1/audio:[audio/voz_2.m4a]",
      id = 12L
    )!!
    val completedSub = TodoTxtParser.parse(
      "x 2026-11-23 +id_p1/Ya terminada",
      id = 13L
    )!!

    assertEquals("Revisar documentación Manual", TaskTextFormatter.toPlainText(parent))
    assertEquals("Leer sección enlace", TaskTextFormatter.toPlainText(sub1))
    assertEquals("Nota de voz", TaskTextFormatter.toPlainText(sub2))

    val singleFormatted = TaskTextFormatter.formatTaskWithSubtasksPlainText(parent, listOf(parent, sub1, sub2, completedSub))
    assertEquals(
      "Revisar documentación Manual\n- Leer sección enlace\n- Nota de voz\n- Ya terminada",
      singleFormatted
    )

    val listFormatted = TaskTextFormatter.formatTasksListWithSubtasksPlainText(
      visibleTasks = listOf(parent, sub1, sub2),
      allTasks = listOf(parent, sub1, sub2, completedSub)
    )
    // Pending list skips completed subtasks and avoids duplicating subtasks already emitted under parent
    assertEquals(
      "Revisar documentación Manual\n- Leer sección enlace\n- Nota de voz",
      listFormatted
    )
  }

  @Test
  fun testWebDavClient_resolveImageAndTodoFileUrls() {
    assertEquals(
      "http://192.168.1.116/dav/todo/imagen/",
      WebDavClient.resolveImageDirUrl("http://192.168.1.116/dav/todo/todo.txt")
    )
    assertEquals(
      "http://192.168.1.116/dav/todo/imagen/img_20261124_120000_001.jpg",
      WebDavClient.resolveImageFileUrl(
        "http://192.168.1.116/dav/todo/todo.txt",
        "imagen/img_20261124_120000_001.jpg"
      )
    )
    assertEquals(
      "http://192.168.1.116/dav/todo/todo.txt",
      WebDavClient.resolveTodoFileUrl("http://192.168.1.116/dav/todo/")
    )
    assertEquals(
      "http://192.168.1.116/dav/todo/todo.txt",
      WebDavClient.resolveTodoFileUrl("http://192.168.1.116/dav/todo")
    )
    assertEquals(
      "https://cloud.example.com/dav/trabajo/listas.txt",
      WebDavClient.resolveTodoFileUrl("https://cloud.example.com/dav/trabajo/listas.txt")
    )
  }

  @Test
  fun testExtractLocalImageRefs_filtersRemoteAndUndefined() {
    assertTrue(TaskImageStorage.isLocalImageRef("imagen/img_1.jpg"))
    assertFalse(TaskImageStorage.isLocalImageRef("https://example.com/pic.jpg"))
    assertFalse(TaskImageStorage.isLocalImageRef("undefined"))
    assertFalse(TaskImageStorage.isLocalImageRef("   "))

    val refs = TaskRepositoryImpl.extractLocalImageRefs(
      "2026-11-24 Nota image:[imagen/img_1.jpg] image:[https://example.com/pic.png] image:[undefined] image:[imagen/img_2.png] image:[imagen/img_1.jpg]"
    )
    assertEquals(listOf("imagen/img_1.jpg", "imagen/img_2.png"), refs)
  }

  @Test
  fun testExtractTaskMedia_andPlainTextForLocalImages() {
    val taskWithLocalImg = TodoTxtParser.parse(
      "2026-11-24 Captura de pantalla image:[imagen/img_123.png] +Trabajo",
      id = 20L
    )!!
    val mediaLocal = extractTaskMedia(taskWithLocalImg.text)
    assertEquals("imagen/img_123.png", mediaLocal.localImagePath)
    assertNull(mediaLocal.imageUrl)
    assertEquals("Captura de pantalla", TaskTextFormatter.toPlainText(taskWithLocalImg))

    val imageOnlySubtask = TodoTxtParser.parse(
      "2026-11-24 +id_p1/image:[imagen/img_456.jpg]",
      id = 21L
    )!!
    val mediaOnly = extractTaskMedia(imageOnlySubtask.text)
    assertEquals("imagen/img_456.jpg", mediaOnly.localImagePath)
    assertNull(mediaOnly.imageUrl)
    assertEquals("Imagen", TaskTextFormatter.toPlainText(imageOnlySubtask))
  }

  @Test
  fun testWebDavClient_get404AndEnsureDirectoryHierarchyAndPut() = runBlocking {
    val requests = mutableListOf<Pair<String, String>>()
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val serverThread = thread(start = true) {
      repeat(4) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val requestLine = reader.readLine() ?: ""
          var contentLength = 0
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
              contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
          }
          if (contentLength > 0) {
            val buf = CharArray(contentLength)
            var total = 0
            while (total < contentLength) {
              val read = reader.read(buf, total, contentLength - total)
              if (read <= 0) break
              total += read
            }
          }
          val parts = requestLine.split(" ")
          requests.add((parts.getOrNull(0) ?: "") to (parts.getOrNull(1) ?: ""))
          val status = when (idx) {
            0 -> "404 Not Found"
            1 -> "201 Created"
            2 -> "201 Created"
            else -> "201 Created"
          }
          socket.getOutputStream().write(
            "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
          )
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val baseUrl = "http://127.0.0.1:${server.localPort}/dav/todo/todo.txt"
      val config = WebDavConfig(serverUrl = baseUrl, username = "u", password = "p")

      val getRes = client.get(baseUrl, config)
      assertTrue(getRes.isFailure)
      val ex = getRes.exceptionOrNull()
      assertTrue(ex is HttpStatusException)
      assertEquals(404, (ex as HttpStatusException).code)

      val dirRes = client.ensureDirectoryHierarchy("http://127.0.0.1:${server.localPort}/dav/todo/", config)
      assertTrue(dirRes.isSuccess)

      // Consume second MKCOL or verify based on exact server responses:
      // ensureDirectoryHierarchy returns after direct ensureDirectory succeeds on idx=1!
      val putRes = client.put(baseUrl, "", config)
      assertTrue(putRes.isSuccess)

      val imgDirRes = client.ensureDirectoryHierarchy(WebDavClient.resolveImageDirUrl(baseUrl), config)
      assertTrue(imgDirRes.isSuccess)

      assertEquals(4, requests.size)
      assertEquals("GET" to "/dav/todo/todo.txt", requests[0])
      assertEquals("MKCOL" to "/dav/todo/", requests[1])
      assertEquals("PUT" to "/dav/todo/todo.txt", requests[2])
      assertEquals("MKCOL" to "/dav/todo/imagen/", requests[3])
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testWebDavXmlParser_parseResourcesExtractsFilesCollectionsAndSizes() {
    val xml = """
      <?xml version="1.0" encoding="utf-8"?>
      <D:multistatus xmlns:D="DAV:">
        <D:response>
          <D:href>/dav/stt/onnx/</D:href>
          <D:propstat>
            <D:prop>
              <D:displayname>onnx</D:displayname>
              <D:resourcetype><D:collection/></D:resourcetype>
            </D:prop>
          </D:propstat>
        </D:response>
        <D:response>
          <D:href>/dav/stt/onnx/sherpa-es-zipformer/</D:href>
          <D:propstat>
            <D:prop>
              <D:displayname>sherpa-es-zipformer</D:displayname>
              <D:resourcetype><D:collection/></D:resourcetype>
            </D:prop>
          </D:propstat>
        </D:response>
        <D:response>
          <D:href>/dav/stt/onnx/tiny-q5_1.bin</D:href>
          <D:propstat>
            <D:prop>
              <D:displayname>tiny-q5_1.bin</D:displayname>
              <D:resourcetype/>
              <D:getcontentlength>31457280</D:getcontentlength>
            </D:prop>
          </D:propstat>
        </D:response>
      </D:multistatus>
    """.trimIndent()

    val parsed = WebDavXmlParser.parseResources(xml, "http://192.168.1.116/dav/stt/onnx/")
    assertEquals(2, parsed.size)
    assertEquals("sherpa-es-zipformer", parsed[0].name)
    assertTrue(parsed[0].isDirectory)
    assertEquals("tiny-q5_1.bin", parsed[1].name)
    assertFalse(parsed[1].isDirectory)
    assertEquals(31457280L, parsed[1].contentLength)
  }

  @Test
  fun testWebDavClient_sttListingDownloadAndCancellation() = runBlocking {
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val serverThread = thread(start = true) {
      repeat(5) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          var contentLength = 0
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
              contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
          }
          if (contentLength > 0) {
            val buf = CharArray(contentLength)
            var total = 0
            while (total < contentLength) {
              val r = reader.read(buf, total, contentLength - total)
              if (r <= 0) break
              total += r
            }
          }

          when (idx) {
            0 -> { // listFilesByExtensions("bin")
              val body = """
                <?xml version="1.0" encoding="utf-8"?>
                <D:multistatus xmlns:D="DAV:">
                  <D:response><D:href>/dav/whisper/</D:href><D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/whisper/tiny-q5_1.bin</D:href><D:propstat><D:prop><D:getcontentlength>1024</D:getcontentlength></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/whisper/readme.txt</D:href><D:propstat><D:prop><D:getcontentlength>100</D:getcontentlength></D:prop></D:propstat></D:response>
                </D:multistatus>
              """.trimIndent()
              val bytes = body.toByteArray()
              socket.getOutputStream().write(
                "HTTP/1.1 207 Multi-Status\r\nContent-Type: text/xml\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes
              )
            }
            1 -> { // listSubdirectories
              val body = """
                <?xml version="1.0" encoding="utf-8"?>
                <D:multistatus xmlns:D="DAV:">
                  <D:response><D:href>/dav/onnx/</D:href><D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/onnx/es_transducer/</D:href><D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/onnx/notes.txt</D:href><D:propstat><D:prop><D:getcontentlength>42</D:getcontentlength></D:prop></D:propstat></D:response>
                </D:multistatus>
              """.trimIndent()
              val bytes = body.toByteArray()
              socket.getOutputStream().write(
                "HTTP/1.1 207 Multi-Status\r\nContent-Type: text/xml\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes
              )
            }
            2 -> { // listAllFilesInDirectory
              val body = """
                <?xml version="1.0" encoding="utf-8"?>
                <D:multistatus xmlns:D="DAV:">
                  <D:response><D:href>/dav/onnx/es_transducer/</D:href><D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/onnx/es_transducer/encoder-int8.onnx</D:href><D:propstat><D:prop><D:getcontentlength>500</D:getcontentlength></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/onnx/es_transducer/decoder-joint-int8.onnx</D:href><D:propstat><D:prop><D:getcontentlength>250</D:getcontentlength></D:prop></D:propstat></D:response>
                  <D:response><D:href>/dav/onnx/es_transducer/tokens.txt</D:href><D:propstat><D:prop><D:getcontentlength>50</D:getcontentlength></D:prop></D:propstat></D:response>
                </D:multistatus>
              """.trimIndent()
              val bytes = body.toByteArray()
              socket.getOutputStream().write(
                "HTTP/1.1 207 Multi-Status\r\nContent-Type: text/xml\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes
              )
            }
            3 -> { // downloadToFileWithProgress success
              val payload = ByteArray(2048) { (it % 127).toByte() }
              socket.getOutputStream().write(
                "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n".toByteArray() + payload
              )
            }
            else -> { // downloadToFileWithProgress cancelled mid-stream
              val chunk = ByteArray(32768) { 1 }
              socket.getOutputStream().write(
                "HTTP/1.1 200 OK\r\nContent-Length: ${chunk.size * 2}\r\nConnection: close\r\n\r\n".toByteArray() + chunk
              )
            }
          }
          socket.getOutputStream().flush()
        }
      }
    }

    val tempDir = Files.createTempDirectory("stt_webdav_test").toFile()
    try {
      val client = WebDavClient()
      val base = "http://127.0.0.1:${server.localPort}"
      val config = WebDavConfig(serverUrl = "$base/dav/todo/todo.txt")

      val binFiles = client.listFilesByExtensions("$base/dav/whisper/", listOf("bin"), config).getOrThrow()
      assertEquals(1, binFiles.size)
      assertEquals("tiny-q5_1.bin", binFiles[0].name)
      assertEquals("$base/dav/whisper/tiny-q5_1.bin", binFiles[0].href)

      val subDirs = client.listSubdirectories("$base/dav/onnx/", config).getOrThrow()
      assertEquals(1, subDirs.size)
      assertEquals("es_transducer", subDirs[0].name)
      assertTrue(subDirs[0].href.endsWith("/es_transducer/"))

      val onnxFiles = client.listAllFilesInDirectory("$base/dav/onnx/es_transducer/", config).getOrThrow()
      assertEquals(3, onnxFiles.size)
      assertTrue(SttModelManager.hasRequiredOnnxFiles(onnxFiles.map { it.name }))

      val destOk = File(tempDir, "tiny-q5_1.bin")
      var lastReported = 0L
      val dlOk = client.downloadToFileWithProgress(
        url = "$base/dav/whisper/tiny-q5_1.bin",
        destFile = destOk,
        config = config,
        onProgress = { read, _ -> lastReported = read }
      )
      assertTrue(dlOk.isSuccess)
      assertEquals(2048L, destOk.length())
      assertEquals(2048L, lastReported)

      val cancelFlag = AtomicBoolean(false)
      val destCancelled = File(tempDir, "cancelled.bin")
      val dlCancel = client.downloadToFileWithProgress(
        url = "$base/dav/whisper/cancelled.bin",
        destFile = destCancelled,
        config = config,
        onProgress = { read, _ -> if (read > 0L) cancelFlag.set(true) },
        isCancelled = { cancelFlag.get() }
      )
      assertTrue(dlCancel.isFailure)
      assertTrue(dlCancel.exceptionOrNull() is CancellationException)
      assertFalse(destCancelled.exists())
    } finally {
      tempDir.deleteRecursively()
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testSttModelManager_encoderDecoderValidationStagingAndPercent() {
    assertTrue(SttModelManager.isEncoderFileName("encoder-int8.onnx"))
    assertTrue(SttModelManager.isEncoderFileName("encoder_custom.onnx"))
    assertFalse(SttModelManager.isEncoderFileName("my_encoder.onnx"))

    assertTrue(SttModelManager.isDecoderFileName("decoder-joint-int8.onnx"))
    assertTrue(SttModelManager.isDecoderFileName("decoder-v2.onnx"))
    assertFalse(SttModelManager.isDecoderFileName("decoder.pt"))

    assertTrue(
      SttModelManager.hasRequiredOnnxFiles(
        listOf("encoder-int8.onnx", "decoder-joint-int8.onnx", "tokens.txt")
      )
    )
    assertFalse(SttModelManager.hasRequiredOnnxFiles(listOf("encoder-int8.onnx", "tokens.txt")))
    assertEquals(42, SttModelManager.calculatePercent(420_000L, 1_000_000L))
    assertEquals(100, SttModelManager.calculatePercent(200L, 100L))
    assertEquals(0, SttModelManager.calculatePercent(50L, 0L))

    val filesDir = Files.createTempDirectory("stt_local_models").toFile()
    try {
      val binDir = SttModelManager.getBinDir(filesDir)
      File(binDir, "tiny-q5_1.bin").writeBytes(ByteArray(128) { 1 })

      val onnxDir = SttModelManager.getOnnxDir(filesDir)
      val validOnnx = File(onnxDir, "zipformer-es").apply { mkdirs() }
      File(validOnnx, "encoder-int8.onnx").writeBytes(ByteArray(64) { 2 })
      File(validOnnx, "decoder-joint-int8.onnx").writeBytes(ByteArray(32) { 3 })

      val stagingOnnx = File(onnxDir, ".staging_zipformer-fr").apply { mkdirs() }
      File(stagingOnnx, "encoder-int8.onnx").writeBytes(ByteArray(64) { 2 })
      File(stagingOnnx, "decoder-joint-int8.onnx").writeBytes(ByteArray(32) { 3 })

      val invalidOnnx = File(onnxDir, "broken-model").apply { mkdirs() }
      File(invalidOnnx, "encoder-int8.onnx").writeBytes(ByteArray(64) { 2 })

      val discovered = SttModelManager.listLocalModelsInDir(filesDir)
      assertEquals(2, discovered.size)
      assertEquals(SttModelType.WHISPER_BIN, discovered[0].type)
      assertEquals("tiny-q5_1.bin", discovered[0].name)
      assertEquals(SttModelType.ONNX_TRANSDUCER, discovered[1].type)
      assertEquals("zipformer-es", discovered[1].name)
      assertEquals(96L, discovered[1].sizeBytes)
    } finally {
      filesDir.deleteRecursively()
    }
  }

  @Test
  fun testTranscriptionEngine_helpersSilenceTrimSegmentsWavAndTxtPath() {
    val audio = File("/tmp/audio/voz_20261125_120000.m4a")
    val txt = TranscriptionEngine.resolveTranscriptFile(audio)
    assertEquals("voz_20261125_120000.txt", txt.name)
    assertEquals(audio.parentFile, txt.parentFile)

    // Build 2s silence + 0.5s speech burst + 2s silence at 16kHz
    val sr = TranscriptionEngine.TARGET_SAMPLE_RATE
    val pcm = FloatArray(sr * 4 + sr / 2)
    val speechStart = sr * 2
    val speechEnd = speechStart + sr / 2
    for (i in speechStart until speechEnd) {
      pcm[i] = 0.45f
    }
    val trimmed = TranscriptionEngine.trimSilences(pcm, sr)
    assertTrue("Expected silence trimming to shrink audio", trimmed.size < pcm.size / 2)
    assertTrue("Expected active speech region preserved", trimmed.any { it >= 0.4f })

    // Split 4.5 minutes into 2-minute segments => 3 segments
    val longSamples = FloatArray(sr * 270) { 0.05f }
    val segments = TranscriptionEngine.splitIntoSegments(longSamples, sr, segmentMinutes = 2)
    assertEquals(3, segments.size)
    assertEquals(longSamples.size, segments.sumOf { it.size })

    val wav = TranscriptionEngine.encodeWavBytes(floatArrayOf(0f, 0.5f, -0.5f), sr)
    assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
    assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
    assertEquals(44 + 6, wav.size)
  }

  @Test
  fun testSettingsJsonCodec_strictRoundTripAndValidationRejectsInvalidTypes() {
    val snapshot = ExportableSettingsSnapshot(
      serverUrl = "http://192.168.1.116/dav/todo/todo.txt",
      doneUrl = "http://192.168.1.116/dav/todo/done.txt",
      proxyUrl = "http://192.168.1.116:94",
      useProxy = true,
      davUser = "usuario",
      davPass = "secreto",
      theme = "dark",
      showImages = true,
      showFavicons = false,
      notifEnabled = true,
      notifOnStart = true,
      notifOnDue = false,
      notifDaysBefore = 2,
      notifDefaultTime = "08:30",
      pinnedTags = listOf("+Trabajo", "@Oficina"),
      showPinActions = true,
      appFontScale = 1.15f,
      extraLists = listOf(
        TaskListProfile(
          id = "trabajo",
          name = "Trabajo",
          serverUrl = "http://192.168.1.116/dav/trabajo/todo.txt",
          doneUrl = "http://192.168.1.116/dav/trabajo/done.txt",
          useSameServerAuth = true
        )
      ),
      activeListId = "trabajo",
      mainListName = "Principal",
      openOnDashboard = true,
      audioTranscriptionUrl = "http://192.168.1.116:8439/",
      sttWhisperWebDavUrl = "http://192.168.1.116/dav/stt/bin/",
      sttOnnxWebDavUrl = "http://192.168.1.116/dav/stt/onnx/",
      sttSelectedModelId = "onnx:zipformer-es",
      sttLanguage = "es",
      sttTrimSilences = true,
      sttFastMode = false,
      sttSegmentMinutes = 5,
      diagnosticLogsEnabled = true
    )

    val encoded = SettingsJsonCodec.encode(snapshot)
    assertTrue(encoded.contains("\"use_proxy\": true"))
    assertTrue(encoded.contains("\"notif_days_before\": 2"))
    assertTrue(encoded.contains("\"app_font_scale\": 1.15"))
    assertTrue(encoded.contains("\"stt_segment_minutes\": 5"))
    assertTrue(encoded.contains("\"diagnostic_logs_enabled\": true"))
    assertTrue(encoded.contains("\"pinned_tags\": ["))

    val decodedRes = SettingsJsonCodec.decodeAndValidate(encoded, ExportableSettingsSnapshot())
    assertTrue(decodedRes.isSuccess)
    val decoded = decodedRes.getOrThrow()
    assertEquals(snapshot.useProxy, decoded.useProxy)
    assertEquals(snapshot.notifDaysBefore, decoded.notifDaysBefore)
    assertEquals(snapshot.appFontScale, decoded.appFontScale, 0.0001f)
    assertEquals(snapshot.pinnedTags, decoded.pinnedTags)
    assertEquals(snapshot.extraLists, decoded.extraLists)
    assertEquals(snapshot.sttWhisperWebDavUrl, decoded.sttWhisperWebDavUrl)
    assertEquals(snapshot.sttOnnxWebDavUrl, decoded.sttOnnxWebDavUrl)
    assertEquals(snapshot.sttSelectedModelId, decoded.sttSelectedModelId)
    assertEquals(snapshot.sttSegmentMinutes, decoded.sttSegmentMinutes)
    assertEquals(snapshot.diagnosticLogsEnabled, decoded.diagnosticLogsEnabled)

    // Reject wrong native JSON types (string instead of boolean / float instead of int)
    val wrongBoolType = SettingsJsonCodec.decodeAndValidate(
      """{"use_proxy": "true"}""",
      snapshot
    )
    assertTrue(wrongBoolType.isFailure)

    val wrongDiagBoolType = SettingsJsonCodec.decodeAndValidate(
      """{"diagnostic_logs_enabled": "false"}""",
      snapshot
    )
    assertTrue(wrongDiagBoolType.isFailure)

    val wrongIntType = SettingsJsonCodec.decodeAndValidate(
      """{"notif_days_before": 1.5}""",
      snapshot
    )
    assertTrue(wrongIntType.isFailure)

    // Reject unknown parameters and malformed JSON
    val unknownKey = SettingsJsonCodec.decodeAndValidate(
      """{"unknown_param": 123}""",
      snapshot
    )
    assertTrue(unknownKey.isFailure)

    val malformedJson = SettingsJsonCodec.decodeAndValidate(
      """{"theme": "dark",}""",
      snapshot
    )
    assertTrue(malformedJson.isFailure)
  }

  @Test
  fun testDashboardPriorityTasks_filteredAndOrderedABCPreservingManualOrder() {
    val c1 = TodoTxtParser.parse("(C) 2026-11-25 Baja primera +Proyecto", id = 1L)!!.copy(sortOrder = 0)
    val a2 = TodoTxtParser.parse("(A) 2026-11-25 Alta segunda", id = 2L)!!.copy(sortOrder = 5)
    val b1 = TodoTxtParser.parse("(B) 2026-11-25 Media primera", id = 3L)!!.copy(sortOrder = 1)
    val a1 = TodoTxtParser.parse("(A) 2026-11-25 Alta primera", id = 4L)!!.copy(sortOrder = 2)
    val normal = TodoTxtParser.parse("2026-11-25 Sin prioridad", id = 5L)!!.copy(sortOrder = 0)
    val doneHigh = TodoTxtParser.parse("x 2026-11-25 (A) Completada", id = 6L)!!.copy(sortOrder = 0)

    val priorityTasks = listOf(c1, a2, b1, a1, normal, doneHigh)
      .filter { !it.isCompleted && !it.isSubtask && it.priority in listOf("A", "B", "C") }
      .sortedByPriorityAndManualOrder()

    assertEquals(listOf(4L, 2L, 3L, 1L), priorityTasks.map { it.id })
    assertEquals(listOf("A", "A", "B", "C"), priorityTasks.map { it.priority })
  }

  @Test
  fun testTranscriptionEngine_resolveOnnxModelFilesAndWhisperHeaderValidation() {
    val root = Files.createTempDirectory("stt_engine_resolve").toFile()
    try {
      // 1. Standard offline Zipformer (encoder + decoder + joiner + tokens)
      val zipDir = File(root, "zipformer-es").apply { mkdirs() }
      File(zipDir, "encoder-int8.onnx").writeBytes(ByteArray(32) { 1 })
      File(zipDir, "decoder-int8.onnx").writeBytes(ByteArray(32) { 2 })
      File(zipDir, "joiner-int8.onnx").writeBytes(ByteArray(32) { 3 })
      File(zipDir, "tokens.txt").writeText("<blk> 0\na 1\n")

      val zipResolved = TranscriptionEngine.resolveOnnxModelFiles(zipDir, "zipformer-es")
      assertFalse(zipResolved.isWhisperOnnx)
      assertFalse(zipResolved.isNemoTransducer)
      assertFalse(zipResolved.isStreaming)
      assertNotNull(zipResolved.joinerFile)
      assertEquals("tokens.txt", zipResolved.tokensFile.name)

      // 2. NeMo Transducer (encoder + decoder-joint + tokens, no joiner)
      val nemoDir = File(root, "nemo-es").apply { mkdirs() }
      File(nemoDir, "encoder-int8.onnx").writeBytes(ByteArray(32) { 1 })
      File(nemoDir, "decoder-joint-int8.onnx").writeBytes(ByteArray(32) { 2 })
      File(nemoDir, "tokens.txt").writeText("<blk> 0\nb 1\n")

      val nemoResolved = TranscriptionEngine.resolveOnnxModelFiles(nemoDir, "nemo-es")
      assertFalse(nemoResolved.isWhisperOnnx)
      assertTrue(nemoResolved.isNemoTransducer)
      assertFalse(nemoResolved.isStreaming)
      assertNull(nemoResolved.joinerFile)

      // 3. Streaming Zipformer
      val streamDir = File(root, "sherpa-onnx-streaming-zipformer-es").apply { mkdirs() }
      File(streamDir, "encoder-epoch-99-avg-1-chunk-16-left-128.onnx").writeBytes(ByteArray(32) { 1 })
      File(streamDir, "decoder-epoch-99-avg-1-chunk-16-left-128.onnx").writeBytes(ByteArray(32) { 2 })
      File(streamDir, "joiner-epoch-99-avg-1-chunk-16-left-128.onnx").writeBytes(ByteArray(32) { 3 })
      File(streamDir, "tokens.txt").writeText("<blk> 0\n")

      val streamResolved = TranscriptionEngine.resolveOnnxModelFiles(streamDir, "sherpa-onnx-streaming-zipformer-es")
      assertTrue(streamResolved.isStreaming)
      assertFalse(streamResolved.isWhisperOnnx)

      // 4. Whisper ONNX
      val whisperOnnxDir = File(root, "sherpa-onnx-whisper-tiny").apply { mkdirs() }
      File(whisperOnnxDir, "tiny-encoder.int8.onnx").writeBytes(ByteArray(32) { 1 })
      File(whisperOnnxDir, "tiny-decoder.int8.onnx").writeBytes(ByteArray(32) { 2 })
      File(whisperOnnxDir, "tiny-tokens.txt").writeText("<|endoftext|> 0\n")

      val whisperResolved = TranscriptionEngine.resolveOnnxModelFiles(whisperOnnxDir, "sherpa-onnx-whisper-tiny")
      assertTrue(whisperResolved.isWhisperOnnx)
      assertFalse(whisperResolved.isNemoTransducer)
      assertFalse(whisperResolved.isStreaming)

      // 5. GGML Whisper magic headers
      val validBin = File(root, "tiny-q5_1.bin").apply {
        writeBytes("ggjt".toByteArray(Charsets.US_ASCII) + ByteArray(64))
      }
      val invalidBin = File(root, "broken.bin").apply {
        writeBytes("<html>404</html>".toByteArray(Charsets.US_ASCII))
      }
      assertTrue(TranscriptionEngine.isValidGgmlWhisperHeader(validBin))
      assertFalse(TranscriptionEngine.isValidGgmlWhisperHeader(invalidBin))
    } finally {
      root.deleteRecursively()
    }
  }

  @Test
  fun testTranscriptionEngine_applyTranscriptToTaskText() {
    // 1. Standard voice note replaces "Nota de voz (HH:mm)" preserving tags and audio ref
    val voiceNote = "Nota de voz (21:41) audio:[audio/voz_20261119_214107_778.m4a] +Trabajo @Oficina"
    val replaced = TranscriptionEngine.applyTranscriptToTaskText(
      taskText = voiceNote,
      transcript = "Comprar pan y leche mañana"
    )
    assertEquals(
      "Comprar pan y leche mañana audio:[audio/voz_20261119_214107_778.m4a] +Trabajo @Oficina",
      replaced
    )

    // 2. Subtask voice note without timestamp
    val subNote = "Nota de voz audio:[audio/voz_sub.m4a]"
    assertEquals(
      "Enviar correo a Juan audio:[audio/voz_sub.m4a]",
      TranscriptionEngine.applyTranscriptToTaskText(subNote, "Enviar correo a Juan")
    )

    // 3. Re-transcription updates previous transcript in place without duplicating
    val retranscribed = TranscriptionEngine.applyTranscriptToTaskText(
      taskText = replaced,
      transcript = "Comprar pan integral mañana",
      previousTranscript = "Comprar pan y leche mañana"
    )
    assertEquals(
      "Comprar pan integral mañana audio:[audio/voz_20261119_214107_778.m4a] +Trabajo @Oficina",
      retranscribed
    )

    // 4. Audio-only task prepends transcript cleanly
    val audioOnly = "audio:[audio/voz_solo.m4a] +Personal"
    assertEquals(
      "Llamar al dentista audio:[audio/voz_solo.m4a] +Personal",
      TranscriptionEngine.applyTranscriptToTaskText(audioOnly, "Llamar al dentista")
    )

    // 5. Custom user title appends transcript before audio tag and collapses newlines
    val customTitle = "Reunión semanal audio:[audio/voz_meet.m4a] +Equipo"
    assertEquals(
      "Reunión semanal - Revisar presupuesto. Confirmar fecha. audio:[audio/voz_meet.m4a] +Equipo",
      TranscriptionEngine.applyTranscriptToTaskText(
        customTitle,
        "Revisar presupuesto.\n\nConfirmar fecha."
      )
    )
  }

  @Test
  fun testDiagnosticLogStore_disabledEnabledRedactionSizeCapAndClear() {
    val dir = Files.createTempDirectory("diag_log_test").toFile()
    try {
      val logFile = File(dir, "wdtask_diagnostic.log")
      val store = DiagnosticLogStore(
        logFile = logFile,
        maxBytes = 4096,
        trimTargetBytes = 2560,
        initialEnabled = false
      )

      // 1. Disabled by default: writes nothing
      assertFalse(store.isEnabled())
      store.logEvent("ERROR", "Sync", "No debería guardarse", IllegalStateException("skip"))
      assertFalse(logFile.exists())
      assertEquals("", store.readLogs())
      assertEquals(0L, store.getLogSizeBytes())

      // 2. Enabled: logs timestamp, tag, description, stack trace, and redacts sensitive secrets
      store.setEnabled(true)
      val err = IllegalStateException("Fallo en http://miuser:SuperPass123@192.168.1.116/dav Authorization: Basic dXNlcjpwYXNz token=secretToken123")
      store.logEvent(
        level = "ERROR",
        tag = "WebDavTest",
        description = "Error con \"dav_pass\": \"MiClaveSecreta\"",
        throwable = err
      )
      val logged = store.readLogs()
      assertTrue(logged.contains("ERROR [WebDavTest]"))
      assertTrue(logged.contains("IllegalStateException"))
      assertFalse(logged.contains("SuperPass123"))
      assertFalse(logged.contains("dXNlcjpwYXNz"))
      assertFalse(logged.contains("secretToken123"))
      assertFalse(logged.contains("MiClaveSecreta"))
      assertTrue(logged.contains("[REDACTADO]"))

      // 3. Size cap preserves newest entries and stays bounded
      for (i in 1..40) {
        store.logEvent("WARN", "Stress", "Evento diagnóstico número $i - detalle extenso para superar el límite")
      }
      val bounded = store.readLogs()
      assertTrue("Log size ${logFile.length()} should stay <= maxBytes (4096)", logFile.length() <= 4096L)
      assertTrue(bounded.contains("Evento diagnóstico número 40"))
      assertFalse(bounded.contains("Evento diagnóstico número 1 -"))

      // 4. Disable stops writing while preserving existing logs; clear wipes file completely
      store.setEnabled(false)
      store.logEvent("ERROR", "AfterDisable", "Debe ignorarse")
      assertFalse(store.readLogs().contains("AfterDisable"))

      store.clearLogs()
      assertEquals("", store.readLogs())
      assertEquals(0L, store.getLogSizeBytes())
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun testWebDavClient_resolveSiblingSpacesDigestRedirectAndMkcolFallback() = runBlocking {
    // 1. Safe done.txt derivation even on HTTP IP:port root URLs & spaces in folder names
    assertEquals(
      "http://192.168.1.50:8080/done.txt",
      WebDavClient.resolveSiblingFileUrl("http://192.168.1.50:8080", "done.txt")
    )
    assertEquals(
      "http://192.168.1.116/dav/Mi Lista/todo.txt",
      WebDavClient.resolveTodoFileUrl("http://192.168.1.116/dav/Mi Lista")
    )

    // 2. Digest Auth header construction
    val challenge = Challenge(
      scheme = "Digest",
      authParams = mapOf(
        "realm" to "SabreDAV",
        "nonce" to "dcd98b7102dd2f0e8b11d0f600bfb0c093",
        "qop" to "auth",
        "algorithm" to "MD5"
      )
    )
    val digestHeader = WebDavClient.buildDigestAuthHeader(
      challenge = challenge,
      method = "GET",
      uriPath = "/dav/todo/todo.txt",
      username = "alice",
      password = "secret"
    )
    assertNotNull(digestHeader)
    assertTrue(digestHeader!!.startsWith("Digest "))
    assertTrue(digestHeader.contains("username=\"alice\""))
    assertTrue(digestHeader.contains("realm=\"SabreDAV\""))
    assertTrue(digestHeader.contains("response=\""))

    // 3. MKCOL trailing-slash fallback & 307 redirect preserving PUT auth
    val observed = mutableListOf<Triple<String, String, String?>>()
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val serverThread = thread(start = true) {
      repeat(4) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val requestLine = reader.readLine() ?: ""
          var authHeader: String? = null
          var contentLength = 0
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Authorization:", ignoreCase = true)) {
              authHeader = line.substringAfter(":").trim()
            } else if (line.startsWith("Content-Length:", ignoreCase = true)) {
              contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
          }
          if (contentLength > 0) {
            val buf = CharArray(contentLength)
            var total = 0
            while (total < contentLength) {
              val read = reader.read(buf, total, contentLength - total)
              if (read <= 0) break
              total += read
            }
          }
          val parts = requestLine.split(" ")
          observed.add(Triple(parts.getOrNull(0) ?: "", parts.getOrNull(1) ?: "", authHeader))

          val resp = when (idx) {
            0 -> "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            1 -> "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            2 -> "HTTP/1.1 307 Temporary Redirect\r\nLocation: /dav/final/todo.txt\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            else -> "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
          }
          socket.getOutputStream().write(resp)
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val base = "http://127.0.0.1:${server.localPort}"
      val config = WebDavConfig(serverUrl = "$base/dav/todo.txt", username = "u", password = "p")

      val mkcolRes = client.ensureDirectory("$base/dav/tasks/", config)
      assertTrue(mkcolRes.isSuccess)

      val putRes = client.put("$base/dav/todo.txt", "2026-11-28 Prueba\n", config)
      assertTrue(putRes.isSuccess)

      assertEquals(4, observed.size)
      assertEquals("MKCOL", observed[0].first)
      assertEquals("/dav/tasks/", observed[0].second)
      assertEquals("MKCOL", observed[1].first)
      assertEquals("/dav/tasks", observed[1].second)
      assertEquals("PUT", observed[2].first)
      assertEquals("/dav/todo.txt", observed[2].second)
      assertEquals("PUT", observed[3].first)
      assertEquals("/dav/final/todo.txt", observed[3].second)
      assertTrue(observed[3].third?.startsWith("Basic ") == true)
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testWebDavClient_getRedirectCookieJarMkcolContentLengthAndIsoAuthFallback() = runBlocking {
    val requests = mutableListOf<Map<String, String>>()
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val expectedIsoHeader = okhttp3.Credentials.basic("uñ", "cláve", Charsets.ISO_8859_1)
    val serverThread = thread(start = true) {
      repeat(5) { idx ->
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val requestLine = reader.readLine() ?: ""
          val headers = linkedMapOf<String, String>()
          headers["requestLine"] = requestLine
          var contentLength = -1
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
              val name = line.substring(0, colon).trim().lowercase()
              val value = line.substring(colon + 1).trim()
              headers[name] = value
              if (name == "content-length") {
                contentLength = value.toIntOrNull() ?: -1
              }
            }
          }
          if (contentLength > 0) {
            val buf = CharArray(contentLength)
            var total = 0
            while (total < contentLength) {
              val read = reader.read(buf, total, contentLength - total)
              if (read <= 0) break
              total += read
            }
          }
          requests.add(headers)

          val resp = when (idx) {
            // 0: GET receives 401 for UTF-8 Basic, issues challenge -> authenticator retries with ISO-8859-1
            0 -> "HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Basic realm=\"dav\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            // 1: Retried GET with ISO-8859-1 succeeds with Set-Cookie + 302 redirect
            1 -> "HTTP/1.1 302 Found\r\nLocation: /dav/redirected/todo.txt\r\nSet-Cookie: dav_sess=abc123; Path=/\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            // 2: Redirected GET returns 404
            2 -> "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            // 3: MKCOL receives 201 Created
            3 -> "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
            // 4: PUT receives 201 Created
            else -> "HTTP/1.1 201 Created\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()
          }
          socket.getOutputStream().write(resp)
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val base = "http://127.0.0.1:${server.localPort}"
      val config = WebDavConfig(
        serverUrl = "$base/dav/todo/todo.txt",
        username = "uñ",
        password = "cláve"
      )

      val getRes = client.get("$base/dav/todo/todo.txt", config)
      assertTrue(getRes.isFailure)
      assertEquals(404, (getRes.exceptionOrNull() as? HttpStatusException)?.code)

      val mkcolRes = client.ensureDirectory("$base/dav/redirected/", config)
      assertTrue(mkcolRes.isSuccess)

      val putRes = client.put("$base/dav/redirected/todo.txt", "2026-11-28 Hola\n", config)
      assertTrue(putRes.isSuccess)

      assertEquals(5, requests.size)
      // Request 1: authenticator retried with ISO-8859-1 Basic auth
      assertEquals(expectedIsoHeader, requests[1]["authorization"])
      // Request 2: redirected GET kept Authorization, User-Agent, and Cookie
      assertTrue(requests[2]["requestLine"]?.startsWith("GET /dav/redirected/todo.txt") == true)
      assertTrue(requests[2]["authorization"]?.startsWith("Basic ") == true)
      assertTrue(requests[2]["cookie"]?.contains("dav_sess=abc123") == true)
      assertEquals("wdtask-android/1.0", requests[2]["user-agent"])
      // Request 3: MKCOL explicitly sent Content-Length: 0 and Cookie
      assertTrue(requests[3]["requestLine"]?.startsWith("MKCOL /dav/redirected/") == true)
      assertEquals("0", requests[3]["content-length"])
      assertTrue(requests[3]["cookie"]?.contains("dav_sess=abc123") == true)
      // Request 4: PUT carried Cookie
      assertTrue(requests[4]["requestLine"]?.startsWith("PUT /dav/redirected/todo.txt") == true)
      assertTrue(requests[4]["cookie"]?.contains("dav_sess=abc123") == true)
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testDiagnoseConnection404_detectsExpress404AndAlternatePortWebDav() = runBlocking {
    val expressServer = ServerSocket(0)
    expressServer.soTimeout = 5000
    val webDavServer = ServerSocket(0)
    webDavServer.soTimeout = 5000

    val expressThread = thread(start = true) {
      // Probe 1: GET /dav/todo/todo.txt -> Express 404
      // Probe 2: GET /todo/todo.txt (Probe C if reached, though Probe B finds webDavServer first)
      repeat(1) {
        expressServer.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val body = "<!DOCTYPE html><html><body><pre>Cannot GET /dav/todo/todo.txt</pre></body></html>"
          val resp = "HTTP/1.1 404 Not Found\r\n" +
            "X-Powered-By: Express\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${body.toByteArray().size}\r\n" +
            "Connection: close\r\n\r\n$body"
          socket.getOutputStream().write(resp.toByteArray())
          socket.getOutputStream().flush()
        }
      }
    }

    val webDavThread = thread(start = true) {
      // First connection: OkHttp HTTP proxy probe (GET http://127.0.0.1:<expressPort>/dav/todo/todo.txt) -> 404 Not Found
      // Second connection: Direct WebDAV probe (GET /dav/todo/todo.txt) -> 200 OK
      repeat(2) { idx ->
        webDavServer.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val reqLine = reader.readLine() ?: ""
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          val isProxyStyle = reqLine.contains("http://")
          val resp = if (!isProxyStyle && reqLine.startsWith("GET /dav/todo/todo.txt")) {
            val body = "2026-11-28 Tarea ok\n"
            "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
          } else {
            "HTTP/1.1 404 Not Found\r\nX-Powered-By: Express\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
          }
          socket.getOutputStream().write(resp.toByteArray())
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val expressUrl = "http://127.0.0.1:${expressServer.localPort}/dav/todo/todo.txt"
      val altPortUrl = "http://127.0.0.1:${webDavServer.localPort}"
      val config = WebDavConfig(
        serverUrl = expressUrl,
        proxyUrl = altPortUrl,
        useProxy = false,
        username = "user",
        password = "secret"
      )

      val diagnosis = client.diagnoseConnection404(config)
      assertEquals(404, diagnosis.directStatusCode)
      assertEquals("Express", diagnosis.directPoweredBy)
      assertTrue(diagnosis.isExpressNotFound)
      assertNull(diagnosis.workingProxyConfig)
      assertEquals("$altPortUrl/dav/todo/todo.txt", diagnosis.suggestedTodoUrl)
      assertEquals("$altPortUrl/dav/todo/done.txt", diagnosis.suggestedDoneUrl)
      assertEquals(false, diagnosis.suggestedUseProxy)
    } finally {
      expressThread.join(3000)
      webDavThread.join(3000)
      runCatching { expressServer.close() }
      runCatching { webDavServer.close() }
    }
  }

  @Test
  fun testDiagnoseConnection404_andProxyAuthenticatorHandles407() = runBlocking {
    val expressServer = ServerSocket(0)
    expressServer.soTimeout = 5000
    val proxyServer = ServerSocket(0)
    proxyServer.soTimeout = 5000
    val seenProxyAuth = mutableListOf<String?>()

    val expressThread = thread(start = true) {
      expressServer.accept().use { socket ->
        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
        while (true) {
          val line = reader.readLine() ?: break
          if (line.isEmpty()) break
        }
        val body = "Cannot GET /dav/todo/todo.txt"
        val resp = "HTTP/1.1 404 Not Found\r\nX-Powered-By: Express\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
        socket.getOutputStream().write(resp.toByteArray())
        socket.getOutputStream().flush()
      }
    }

    val proxyThread = thread(start = true) {
      // Hop 0: 407 Proxy Authentication Required; Hop 1: 200 OK when Proxy-Authorization is sent
      repeat(2) { idx ->
        proxyServer.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          reader.readLine()
          var proxyAuth: String? = null
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Proxy-Authorization:", ignoreCase = true)) {
              proxyAuth = line.substringAfter(":").trim()
            }
          }
          seenProxyAuth.add(proxyAuth)
          val resp = if (proxyAuth == null) {
            "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"proxy\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
          } else {
            val body = "2026-11-28 Via proxy\n"
            "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
          }
          socket.getOutputStream().write(resp.toByteArray())
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val config = WebDavConfig(
        serverUrl = "http://127.0.0.1:${expressServer.localPort}/dav/todo/todo.txt",
        proxyUrl = "http://127.0.0.1:${proxyServer.localPort}",
        useProxy = false,
        username = "alice",
        password = "pw"
      )
      val diagnosis = client.diagnoseConnection404(config)
      assertNotNull(diagnosis.workingProxyConfig)
      assertTrue(diagnosis.workingProxyConfig?.useProxy == true)
      assertEquals(200, diagnosis.proxyStatusCode)
      assertEquals(2, seenProxyAuth.size)
      assertNull(seenProxyAuth[0])
      assertEquals(okhttp3.Credentials.basic("alice", "pw", Charsets.UTF_8), seenProxyAuth[1])
    } finally {
      expressThread.join(3000)
      proxyThread.join(3000)
      runCatching { expressServer.close() }
      runCatching { proxyServer.close() }
    }
  }

  @Test
  fun testEnsureDirectoryHierarchy_doesNotDuplicateMkcolOnLeafOrDeadParent() = runBlocking {
    val server = ServerSocket(0)
    server.soTimeout = 5000
    val mkcolPaths = mutableListOf<String>()

    val serverThread = thread(start = true) {
      // Expected: /dav/todo/ (404), /dav/todo (404), /dav/ (404), /dav (404) -> 4 requests total, NO duplicate /dav/todo/
      repeat(4) {
        server.accept().use { socket ->
          val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
          val reqLine = reader.readLine() ?: ""
          while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
          }
          mkcolPaths.add(reqLine.substringAfter(" ").substringBefore(" "))
          val resp = "HTTP/1.1 404 Not Found\r\nX-Powered-By: Express\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
          socket.getOutputStream().write(resp.toByteArray())
          socket.getOutputStream().flush()
        }
      }
    }

    try {
      val client = WebDavClient()
      val base = "http://127.0.0.1:${server.localPort}"
      val res = client.ensureDirectoryHierarchy(
        "$base/dav/todo/",
        WebDavConfig(serverUrl = "$base/dav/todo/todo.txt", username = "u", password = "p")
      )
      assertTrue(res.isFailure)
      assertEquals(listOf("/dav/todo/", "/dav/todo", "/dav/", "/dav"), mkcolPaths)
    } finally {
      serverThread.join(3000)
      runCatching { server.close() }
    }
  }

  @Test
  fun testDefaultWhisperBinWebDavUrl() {
    val expected = "http://192.168.1.116/dav/llm-modelos/transcribir/"
    assertEquals(expected, WebDavConfig().sttWhisperWebDavUrl)
    assertEquals(expected, ExportableSettingsSnapshot().sttWhisperWebDavUrl)
  }

  @Test
  fun testTimelineSortingWeekStripAndHighlightSelection() {
    val week = buildTimelineWeekDays("2026-12-08", weekOffset = 0)
    assertEquals(7, week.size)
    assertEquals("2026-12-07", week.first().isoDate)
    assertEquals("2026-12-13", week.last().isoDate)

    val tEarly = TodoTxtParser.parse("2026-12-08 Despertar start:07:00", 1)!!.copy(id = 1L)
    val tMid = TodoTxtParser.parse("2026-12-08 Reunión start:09:00 end:10:00", 2)!!.copy(id = 2L)
    val tNoTime = TodoTxtParser.parse("(A) 2026-12-08 Revisar correo", 3)!!.copy(id = 3L)
    val tDone = TodoTxtParser.parse("x 2026-12-08 2026-12-08 Ejercicio start:08:00", 4)!!.copy(id = 4L)

    val sorted = sortTimelineTasks(listOf(tDone, tNoTime, tMid, tEarly))
    assertEquals(listOf(1L, 2L, 3L, 4L), sorted.map { it.id })

    assertEquals(2L, pickDefaultHighlightedTaskId(sorted, "08:30"))
    assertEquals(1L, pickDefaultHighlightedTaskId(sorted, "06:45"))
    assertEquals(2L, pickDefaultHighlightedTaskId(sorted, "18:00"))
  }

  @Test
  fun testTaskComposerLogic_mergeUpdateAndTagAutocomplete() {
    assertEquals(
      "Llamar al cliente +Trabajo Confirmar horario",
      TaskComposerLogic.mergeMainAndDetails("Llamar al cliente\n+Trabajo", "Confirmar\nhorario")
    )

    assertEquals(
      "Revisar informe +Trabajo",
      TaskComposerLogic.appendToken("Revisar informe", "+Trabajo")
    )
    assertEquals(
      "Revisar informe +Trabajo",
      TaskComposerLogic.appendToken("Revisar informe +Trabajo", "+Trabajo")
    )

    val value = TextFieldValue("Comprar café @ofi", selection = TextRange("Comprar café @ofi".length))
    val tokenQuery = TaskComposerLogic.detectTokenQuery(value)
    assertNotNull(tokenQuery)
    assertEquals('@', tokenQuery!!.prefixChar)
    assertEquals("ofi", tokenQuery.query)

    val applied = TaskComposerLogic.applyTokenSuggestion(value, tokenQuery, "Oficina")
    assertEquals("Comprar café @Oficina ", applied.text)

    val original = TodoTxtParser.parse("(B) 2026-12-01 +id_p1/Borrador due:2026-12-05", id = 99L)!!
    val updated = TaskComposerLogic.buildUpdatedTask(
      original = original,
      mainText = "+id_p1/Revisar\ndocumento",
      detailsText = "con equipo",
      selectedPriority = "A",
      dueDateInput = "2026-12-10",
      creationDateInput = "2026-12-01",
      startTimeInput = "09:30",
      endTimeInput = "10:15"
    )
    assertEquals("A", updated.priority)
    assertEquals("2026-12-10", updated.dueDate)
    assertEquals("09:30", updated.startTime)
    assertEquals("10:15", updated.endTime)
    assertEquals("Revisar documento con equipo due:2026-12-10", updated.text)
  }

  @Test
  fun testTodoTxtParser_customSubtaskWithPriorityAndScheduleRoundTrip() {
    val rawLine = "(A) 2026-12-08 +id_ab12/Revisar notas @Trabajo due:2026-12-10 start:09:00 end:10:00"
    val parsed = TodoTxtParser.parse(rawLine, id = 77L)
    assertNotNull(parsed)
    assertTrue(parsed!!.isSubtask)
    assertEquals("+id_ab12", parsed.parentKey)
    assertEquals("A", parsed.priority)
    assertEquals("2026-12-08", parsed.creationDate)
    assertEquals("2026-12-10", parsed.dueDate)
    assertEquals("09:00", parsed.startTime)
    assertEquals("10:00", parsed.endTime)
    assertTrue(parsed.contexts.contains("Trabajo"))

    val serialized = TodoTxtParser.stringify(parsed)
    assertTrue(serialized.startsWith("(A) 2026-12-08 +id_ab12/"))
    assertTrue(serialized.contains("due:2026-12-10"))
    assertTrue(serialized.contains("start:09:00"))
    assertTrue(serialized.contains("end:10:00"))

    val reparsed = TodoTxtParser.parse(serialized, id = 77L)
    assertNotNull(reparsed)
    assertEquals(parsed.priority, reparsed!!.priority)
    assertEquals(parsed.parentKey, reparsed.parentKey)
    assertEquals(parsed.dueDate, reparsed.dueDate)
    assertEquals(parsed.startTime, reparsed.startTime)
    assertEquals(parsed.endTime, reparsed.endTime)
  }

  @Test
  fun testMarkdownWikiLinkHelper_obsidianAutocompleteInsertAndResolveTasksAndSubtasks() {
    val parent = TodoTxtParser.parse("(A) 2026-12-08 Planificar sprint +id_sp1 +Trabajo", id = 100L)!!
    val sub = TodoTxtParser.parse("2026-12-08 +id_sp1/Definir endpoints API @Backend", id = 101L)!!
    val doneTask = TodoTxtParser.parse("x 2026-12-08 2026-12-07 Cerrar presupuesto", id = 102L)!!
    val allTasks = listOf(parent, sub, doneTask)

    // Build entries & verify subtask resolves parent label
    val entries = MarkdownWikiLinkHelper.buildTaskLinkEntries(allTasks)
    assertEquals(3, entries.size)
    val subEntry = entries.first { it.task.id == 101L }
    assertTrue(subEntry.isSubtask)
    assertEquals("Planificar sprint", subEntry.parentLabel)
    assertEquals("Definir endpoints API", subEntry.label)

    // Filter by parent name or subtask label
    val filteredByParent = MarkdownWikiLinkHelper.filterTaskLinkEntries(entries, "sprint")
    assertEquals(listOf(100L, 101L), filteredByParent.map { it.task.id })

    // Live [[ query detection while typing
    val typed = TextFieldValue("Ver detalles de [[endp", selection = TextRange("Ver detalles de [[endp".length))
    val wikiQuery = MarkdownWikiLinkHelper.detectWikiLinkQuery(typed)
    assertNotNull(wikiQuery)
    assertEquals("endp", wikiQuery!!.query)
    assertEquals(16, wikiQuery.bracketStartIndex)

    // Closed ]] must not trigger autocomplete
    val closed = TextFieldValue("Ver [[Planificar sprint]] listo", selection = TextRange("Ver [[Planificar sprint]] listo".length))
    assertNull(MarkdownWikiLinkHelper.detectWikiLinkQuery(closed))

    // Apply live autocomplete suggestion
    val applied = MarkdownWikiLinkHelper.applyWikiLinkSuggestion(typed, wikiQuery, subEntry.label)
    assertEquals("Ver detalles de [[Definir endpoints API]] ", applied.text)

    // Insert link at cursor via toolbar button
    val base = TextFieldValue("Notas:", selection = TextRange("Notas:".length))
    val inserted = MarkdownWikiLinkHelper.insertWikiLinkAtCursor(base, MarkdownWikiLinkHelper.buildWikiLinkLabel(parent))
    assertEquals("Notas: [[Planificar sprint]] ", inserted.text)

    // Pipe alias parsing & task resolution
    val (target, display) = MarkdownWikiLinkHelper.parseWikiLinkTargetAndDisplay("Definir endpoints API|Endpoints")
    assertEquals("Definir endpoints API", target)
    assertEquals("Endpoints", display)
    assertEquals(101L, MarkdownWikiLinkHelper.findTaskForWikiLink(target, allTasks)?.id)
    assertEquals(100L, MarkdownWikiLinkHelper.findTaskForWikiLink("Planificar sprint", allTasks)?.id)
  }

  @Test
  fun testMarkdownFileCleaner_detectsOrphanMarkdownFilesAcrossTasksSubtasksAndCompleted() {
    val activeParent = TodoTxtParser.parse("2026-12-08 Revisar arquitectura [Arquitectura.md] +id_ar1", id = 200L)!!
    val activeSub = TodoTxtParser.parse("2026-12-08 +id_ar1/Notas reunión [reunion_api.md]", id = 201L)!!
    val completedTask = TodoTxtParser.parse("x 2026-12-08 2026-12-01 Histórica [archivo_viejo.md]", id = 202L)!!
    val allTasks = listOf(activeParent, activeSub, completedTask)

    val remoteFiles = listOf(
      "arquitectura.md",
      "reunion_api.md",
      "archivo_viejo.md",
      "borrador_sin_tarea.md",
      "nota_suelta.md"
    )

    val orphans = MarkdownFileCleaner.findOrphanMarkdownFiles(remoteFiles, allTasks)
    assertEquals(listOf("borrador_sin_tarea.md", "nota_suelta.md"), orphans)
  }

  @Test
  fun testTaskSearchAndSort_projectAndContextMetricsWithBidirectionalSorting() {
    val alfa1 = TodoTxtParser.parse("(A) 2026-12-10 Lanzamiento web +id_alfa +Alfa @Oficina", id = 1L)!!
    val alfa2 = TodoTxtParser.parse("2026-12-10 Revisar dominio +Alfa @Casa", id = 2L)!!
    val alfaSub1 = TodoTxtParser.parse("2026-12-10 +id_alfa/Comprar servidor", id = 3L)!!
    val alfaSubDone = TodoTxtParser.parse("x 2026-12-10 2026-12-10 +id_alfa/Configurar DNS", id = 4L)!!

    val beta1 = TodoTxtParser.parse("(B) 2026-12-10 Planificar app +id_beta +Beta @Movil", id = 5L)!!
    val betaSub1 = TodoTxtParser.parse("2026-12-10 +id_beta/Boceto pantalla 1", id = 6L)!!
    val betaSub2 = TodoTxtParser.parse("2026-12-10 +id_beta/Boceto pantalla 2", id = 7L)!!
    val betaSub3 = TodoTxtParser.parse("2026-12-10 +id_beta/Prototipo @Oficina", id = 8L)!!

    val doneGamma = TodoTxtParser.parse("x 2026-12-10 2026-12-09 Tarea cerrada +Gamma @Casa", id = 9L)!!

    val allTasks = listOf(alfa1, alfa2, alfaSub1, alfaSubDone, beta1, betaSub1, betaSub2, betaSub3, doneGamma)

    val projects = TaskSearchAndSort.computeProjectMetrics(allTasks)
    // Should exclude internal +id_ tags and completed-only +Gamma
    assertEquals(listOf("Alfa", "Beta"), projects.map { it.name })
    val alfaMetric = projects.first { it.name == "Alfa" }
    val betaMetric = projects.first { it.name == "Beta" }
    assertEquals(2, alfaMetric.pendingTaskCount)
    assertEquals(1, alfaMetric.pendingSubtaskCount)
    assertEquals(1, betaMetric.pendingTaskCount)
    assertEquals(3, betaMetric.pendingSubtaskCount)

    // Sort by pending tasks descending vs ascending
    assertEquals(
      listOf("Alfa", "Beta"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "", TagSortCriterion.PENDING_TASKS, SortDirection.DESCENDING).map { it.name }
    )
    assertEquals(
      listOf("Beta", "Alfa"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "", TagSortCriterion.PENDING_TASKS, SortDirection.ASCENDING).map { it.name }
    )

    // Sort by pending subtasks descending vs ascending
    assertEquals(
      listOf("Beta", "Alfa"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "", TagSortCriterion.PENDING_SUBTASKS, SortDirection.DESCENDING).map { it.name }
    )
    assertEquals(
      listOf("Alfa", "Beta"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "", TagSortCriterion.PENDING_SUBTASKS, SortDirection.ASCENDING).map { it.name }
    )

    // Sort by name descending vs ascending and filter with #/@ prefix
    assertEquals(
      listOf("Beta", "Alfa"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "", TagSortCriterion.NAME, SortDirection.DESCENDING).map { it.name }
    )
    assertEquals(
      listOf("Beta"),
      TaskSearchAndSort.filterAndSortTagMetrics(projects, "#bet", TagSortCriterion.NAME, SortDirection.ASCENDING).map { it.name }
    )

    val contexts = TaskSearchAndSort.computeContextMetrics(allTasks)
    val oficina = contexts.first { it.name == "Oficina" }
    val casa = contexts.first { it.name == "Casa" }
    val movil = contexts.first { it.name == "Movil" }
    assertEquals(1, oficina.pendingTaskCount)
    assertEquals(2, oficina.pendingSubtaskCount) // alfaSub1 (inherited) + betaSub3 (direct @Oficina)
    assertEquals(1, casa.pendingTaskCount)
    assertEquals(0, casa.pendingSubtaskCount)
    assertEquals(1, movil.pendingTaskCount)
    assertEquals(3, movil.pendingSubtaskCount)

    assertEquals(
      listOf("Movil", "Oficina", "Casa"),
      TaskSearchAndSort.filterAndSortTagMetrics(contexts, "", TagSortCriterion.PENDING_SUBTASKS, SortDirection.DESCENDING).map { it.name }
    )
  }

  @Test
  fun testTaskSearchAndSort_generalSearchBlocksAndSectionAndSubtaskFilters() {
    val parentTrabajo = TodoTxtParser.parse("(A) 2026-12-10 Informe trimestral +id_tr1 +Trabajo @Oficina", id = 10L)!!
    val subTrabajo1 = TodoTxtParser.parse("2026-12-10 +id_tr1/Exportar tabla de ventas", id = 11L)!!
    val subTrabajo2 = TodoTxtParser.parse("2026-12-10 +id_tr1/Enviar borrador al gerente", id = 12L)!!
    val taskCasa = TodoTxtParser.parse("2026-12-10 Comprar bombillas +Hogar @Casa", id = 13L)!!
    val doneTrabajo = TodoTxtParser.parse("x 2026-12-10 2026-12-09 Cerrar trimestre +Trabajo @Oficina", id = 14L)!!

    val allTasks = listOf(parentTrabajo, subTrabajo1, subTrabajo2, taskCasa, doneTrabajo)

    // 1. General search with no query and no filters returns projects & contexts block, empty tasks block
    val emptySearch = TaskSearchAndSort.executeGeneralSearch(
      allTasks = allTasks,
      query = "",
      selectedProjects = emptySet(),
      selectedContexts = emptySet()
    )
    assertEquals(listOf("Hogar", "Trabajo"), emptySearch.matchingProjects.map { it.name })
    assertEquals(listOf("Casa", "Oficina"), emptySearch.matchingContexts.map { it.name })
    assertTrue(emptySearch.matchingTasks.isEmpty())

    // 2. General search filtered by project +Trabajo and context @Oficina includes inherited subtasks
    val filteredByProjectAndContext = TaskSearchAndSort.executeGeneralSearch(
      allTasks = allTasks,
      query = "",
      selectedProjects = setOf("Trabajo"),
      selectedContexts = setOf("Oficina")
    )
    assertEquals(listOf(10L, 11L, 12L), filteredByProjectAndContext.matchingTasks.map { it.id })

    // 3. General search combining project filter + text query
    val narrowed = TaskSearchAndSort.executeGeneralSearch(
      allTasks = allTasks,
      query = "ventas",
      selectedProjects = setOf("Trabajo"),
      selectedContexts = emptySet()
    )
    assertEquals(listOf(11L), narrowed.matchingTasks.map { it.id })

    // 4. Section search inside a Project matches parent task via its own text or subtask text
    val sectionTasks = listOf(parentTrabajo)
    assertEquals(
      listOf(10L),
      TaskSearchAndSort.filterTasksByQuery(sectionTasks, allTasks, "gerente", includeSubtasks = true).map { it.id }
    )
    assertTrue(
      TaskSearchAndSort.filterTasksByQuery(sectionTasks, allTasks, "bombillas", includeSubtasks = true).isEmpty()
    )

    // 5. Subtask search inside opened parent filters only matching subtasks
    val parentSubtasks = listOf(subTrabajo1, subTrabajo2)
    assertEquals(
      listOf(12L),
      TaskSearchAndSort.filterTasksByQuery(parentSubtasks, allTasks, "borrador", includeSubtasks = false).map { it.id }
    )
  }
}
