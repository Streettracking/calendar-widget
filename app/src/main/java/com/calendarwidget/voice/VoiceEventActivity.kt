package com.calendarwidget.voice

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.calendarwidget.R
import com.calendarwidget.calendar.EventWriter
import com.calendarwidget.calendar.WritableCalendar
import java.time.format.DateTimeFormatter

/**
 * Шторка голосового ввода: слушает фразу, разбирает её и сразу создаёт событие.
 * После создания даёт 8 секунд на отмену.
 */
class VoiceEventActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var hintView: TextView
    private lateinit var transcriptView: TextView
    private lateinit var previewView: TextView
    private lateinit var retryButton: Button
    private lateinit var undoButton: Button

    private lateinit var recognizer: VoiceRecognizer
    private val handler = Handler(Looper.getMainLooper())
    private var insertedEventId: Long? = null

    private val requiredPermissions = arrayOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.WRITE_CALENDAR,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDimAmount(0.65f)
        setContentView(R.layout.activity_voice_event)

        statusView = findViewById(R.id.voice_status)
        hintView = findViewById(R.id.voice_hint)
        transcriptView = findViewById(R.id.voice_transcript)
        previewView = findViewById(R.id.voice_preview)
        retryButton = findViewById(R.id.voice_retry)
        undoButton = findViewById(R.id.voice_undo)

        recognizer = VoiceRecognizer(this)

        retryButton.setOnClickListener { startListening() }
        undoButton.setOnClickListener { undoInsertion() }
        findViewById<Button>(R.id.voice_close).setOnClickListener { finish() }

        if (hasPermissions()) {
            startListening()
        } else {
            requestNeededPermissions()
        }
    }

    private fun hasPermissions(): Boolean = requiredPermissions.all { permission ->
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestNeededPermissions() {
        statusView.setText(R.string.voice_error_permission)
        hintView.visibility = View.GONE
        retryButton.visibility = View.VISIBLE
        requestPermissions(requiredPermissions, REQUEST_PERMISSIONS)
    }

    private fun startListening() {
        if (!hasPermissions()) {
            requestNeededPermissions()
            return
        }

        handler.removeCallbacksAndMessages(null)
        insertedEventId = null
        transcriptView.visibility = View.GONE
        previewView.visibility = View.GONE
        undoButton.visibility = View.GONE
        retryButton.visibility = View.GONE
        hintView.visibility = View.VISIBLE

        if (!recognizer.isAvailable()) {
            showError(getString(R.string.voice_error_no_service))
            return
        }

        statusView.setText(R.string.voice_listening)
        recognizer.start(object : VoiceRecognizer.Callback {
            override fun onReady() {
                statusView.setText(R.string.voice_listening)
            }

            override fun onPartial(text: String) {
                transcriptView.text = text
                transcriptView.visibility = View.VISIBLE
            }

            override fun onFinal(text: String) {
                onRecognized(text)
            }

            override fun onError(message: String) {
                showError(message)
            }

            override fun onEnd() {
                statusView.setText(R.string.voice_processing)
            }
        })
    }

    private fun onRecognized(text: String) {
        transcriptView.text = text
        transcriptView.visibility = View.VISIBLE

        val parsed = RussianEventParser.parse(text)
        if (parsed.title.isBlank()) {
            showError(getString(R.string.voice_no_title))
            return
        }
        createEvent(parsed)
    }

    private fun createEvent(parsed: ParsedEvent) {
        val calendar = EventWriter.pickCalendar(this)
        if (calendar == null) {
            showError(getString(R.string.voice_no_calendar))
            return
        }

        val eventId = EventWriter.insert(this, calendar, parsed.title, parsed.start, parsed.end)
        if (eventId == null) {
            // Прямая запись не разрешена — открываем системный экран создания события.
            openSystemInsert(parsed, calendar)
            return
        }

        insertedEventId = eventId
        showPreview(parsed)
        statusView.setText(getString(R.string.voice_added, calendar.displayName))
        hintView.visibility = View.GONE
        undoButton.visibility = View.VISIBLE
        retryButton.visibility = View.GONE
        handler.postDelayed({ finish() }, AUTO_CLOSE_DELAY)
    }

    private fun openSystemInsert(parsed: ParsedEvent, calendar: WritableCalendar) {
        val intent = EventWriter.openInsertScreen(
            this, parsed.title, parsed.start, parsed.end, calendar.id,
        )
        runCatching {
            startActivity(intent)
            finish()
        }.onFailure {
            showError(getString(R.string.voice_no_calendar))
        }
    }

    private fun showPreview(parsed: ParsedEvent) {
        val locale = resources.configuration.locales[0]
        val dateText = parsed.start
            .format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        val timePattern = if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a"
        val startText = parsed.start.format(DateTimeFormatter.ofPattern(timePattern, locale))
        val endText = parsed.end.format(DateTimeFormatter.ofPattern(timePattern, locale))

        previewView.text = getString(
            R.string.voice_preview,
            dateText,
            startText,
            endText,
            parsed.title,
        )
        previewView.visibility = View.VISIBLE
    }

    private fun undoInsertion() {
        val eventId = insertedEventId ?: return
        EventWriter.delete(this, eventId)
        insertedEventId = null

        statusView.setText(R.string.voice_undone)
        previewView.visibility = View.GONE
        undoButton.visibility = View.GONE
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ finish() }, UNDO_CLOSE_DELAY)
    }

    private fun showError(message: String) {
        handler.removeCallbacksAndMessages(null)
        statusView.text = message
        previewView.visibility = View.GONE
        undoButton.visibility = View.GONE
        retryButton.visibility = View.VISIBLE
        hintView.visibility = View.GONE
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_PERMISSIONS) return

        if (hasPermissions()) {
            startListening()
        } else {
            statusView.setText(R.string.voice_error_permission)
            hintView.visibility = View.GONE
            retryButton.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        recognizer.stop()
        handler.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val REQUEST_PERMISSIONS = 20
        const val AUTO_CLOSE_DELAY = 8_000L
        const val UNDO_CLOSE_DELAY = 900L
    }
}
