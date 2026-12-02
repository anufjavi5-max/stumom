package com.example.location

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.repository.FamilyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveLocationService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trackingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val familyId = intent?.getStringExtra(EXTRA_FAMILY_ID)
        if (familyId.isNullOrBlank() || !LiveLocationManager.hasLocationPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Stumom Family Location Check-In")
            .setContentText("Sharing live safety location with your family space")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        trackingJob?.cancel()
        val repository = FamilyRepository(applicationContext)
        trackingJob = serviceScope.launch {
            while (isActive) {
                LiveLocationManager.fetchCurrentLocation(applicationContext).onSuccess { checkIn ->
                    repository.updateLocation(
                        familyId = familyId,
                        latitude = checkIn.latitude,
                        longitude = checkIn.longitude,
                        accuracyMeters = checkIn.accuracyMeters,
                        placeLabel = checkIn.placeLabel,
                        liveTrackingActive = true
                    )
                }
                delay(60_000L)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        trackingJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Stumom Live Location",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active family safety check-in during school hours"
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "stumom_location_channel"
        private const val NOTIFICATION_ID = 4102
        const val EXTRA_FAMILY_ID = "extra_family_id"

        fun start(context: Context, familyId: String) {
            val intent = Intent(context, LiveLocationService::class.java).apply {
                putExtra(EXTRA_FAMILY_ID, familyId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveLocationService::class.java))
        }
    }
}
