package com.calendarwidget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.calendarwidget.voice.VoiceEventActivity

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var grantButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusView = findViewById(R.id.status)
        grantButton = findViewById(R.id.grant_permission)

        grantButton.setOnClickListener { requestNeededPermissions() }
        findViewById<Button>(R.id.add_widget).setOnClickListener { pinWidget() }
        findViewById<Button>(R.id.open_calendar).setOnClickListener { openCalendar() }
        findViewById<Button>(R.id.dictate).setOnClickListener {
            startActivity(Intent(this, VoiceEventActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        updateUi()
        // Виджет мог быть добавлен до выдачи доступа: обновим его.
        WidgetRenderer.updateAll(this)
    }

    private fun isGranted(permission: String): Boolean =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun hasCalendarAccess(): Boolean = isGranted(Manifest.permission.READ_CALENDAR)

    private fun hasVoiceAccess(): Boolean =
        isGranted(Manifest.permission.RECORD_AUDIO) &&
            isGranted(Manifest.permission.WRITE_CALENDAR)

    private fun requestNeededPermissions() {
        requestPermissions(
            arrayOf(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR,
                Manifest.permission.RECORD_AUDIO,
            ),
            REQUEST_PERMISSIONS,
        )
    }

    private fun updateUi() {
        val calendarGranted = hasCalendarAccess()
        statusView.setText(if (calendarGranted) R.string.status_granted else R.string.status_denied)

        val allGranted = calendarGranted && hasVoiceAccess()
        grantButton.isEnabled = !allGranted
        grantButton.setText(
            if (allGranted) R.string.permission_granted else R.string.grant_permission
        )
    }

    private fun pinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, MonthWidgetProvider::class.java)

        if (!manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(this, R.string.add_widget_manually, Toast.LENGTH_LONG).show()
            return
        }
        manager.requestPinAppWidget(provider, null, null)
    }

    private fun openCalendar() {
        val candidates = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI),
        )
        for (intent in candidates) {
            if (packageManager.resolveActivity(intent, 0) != null) {
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, R.string.no_calendar_app, Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        if (requestCode != REQUEST_PERMISSIONS) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
            return
        }

        updateUi()
        WidgetRenderer.updateAll(this)

        val calendarDenied = !hasCalendarAccess() &&
            !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)
        if (calendarDenied) {
            Toast.makeText(this, R.string.permission_hint_settings, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val REQUEST_PERMISSIONS = 10
    }
}
