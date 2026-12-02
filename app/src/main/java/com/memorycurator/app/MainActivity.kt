package com.memorycurator.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.memorycurator.app.data.local.DatabaseProvider
import com.memorycurator.app.data.media.MediaIndexer
import com.memorycurator.app.data.media.MediaRepositoryImpl
import com.memorycurator.app.ui.core.enableEdgeToEdge
import com.memorycurator.app.ui.gallery.GalleryViewModel
import com.memorycurator.app.ui.gallery.GalleryViewModelFactory
import com.memorycurator.app.ui.navigation.MainNavigation
import com.memorycurator.app.ui.theme.GlassTheme

import com.memorycurator.app.ui.core.CoilConfig
import coil.Coil

import com.memorycurator.app.ui.navigation.LocalMediaNavigator
import com.memorycurator.app.ui.navigation.DefaultMediaNavigator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import com.memorycurator.app.data.notifications.MemoryNotificationWorker
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {

    private lateinit var galleryViewModel: GalleryViewModel

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            if (::galleryViewModel.isInitialized) {
                galleryViewModel.indexMedia()
            }
        }
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(this)

        // Initialize Coil for video thumbnails
        Coil.setImageLoader(CoilConfig.getImageLoader(applicationContext))

        val factory = GalleryViewModelFactory(
            repository = MediaRepositoryImpl(applicationContext),
            mediaIndexer = MediaIndexer(
                applicationContext,
                DatabaseProvider.getDatabase(applicationContext).mediaDao()
            ),
            context = applicationContext
        )
        galleryViewModel = ViewModelProvider(this, factory)[GalleryViewModel::class.java]

        // Removed automatic checkAndRequestPermissions() to defer it to OnboardingScreen

        val openTimeline = intent?.getBooleanExtra("OPEN_TIMELINE", false) == true

        // Schedule periodic background work for automatic memory notifications
        val notificationWorkRequest = PeriodicWorkRequestBuilder<MemoryNotificationWorker>(
            6, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "MemoryNotificationWork",
            ExistingPeriodicWorkPolicy.KEEP,
            notificationWorkRequest
        )

        setContent {
            GlassTheme {
                CompositionLocalProvider(LocalMediaNavigator provides DefaultMediaNavigator()) {
                    MainNavigation(
                        viewModel = galleryViewModel,
                        openTimelineFresh = openTimeline
                    )
                }
            }
        }
        val window = window
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.isAppearanceLightStatusBars = true
    }

    override fun onResume() {
        super.onResume()
        if (::galleryViewModel.isInitialized) {
            // Comprehensive quick scan of the latest 100 items on return
            galleryViewModel.indexMedia(limit = 100)
            
            // Check and send memory notification if criteria are met
            com.memorycurator.app.data.notifications.MemoryNotifications.checkAndSendMemoryNotification(applicationContext)
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= 33) {
            val list = mutableListOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (Build.VERSION.SDK_INT >= 34) {
                list.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
            }
            list.toTypedArray()
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            requestPermissionLauncher.launch(missingPermissions.toTypedArray())
        } else {
            if (::galleryViewModel.isInitialized) {
                galleryViewModel.indexMedia()
            }
        }
    }
}
