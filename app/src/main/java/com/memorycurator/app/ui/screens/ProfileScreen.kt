package com.memorycurator.app.ui.screens

import android.Manifest
import android.os.Build
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.memorycurator.app.data.local.UserPreferences
import com.memorycurator.app.ui.components.AppScreenLayout
import com.memorycurator.app.ui.navigation.BottomNavItem

@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val userPrefs = remember { UserPreferences(context) }
    var isDeepAnalysis by remember { mutableStateOf(userPrefs.isDeepAnalysisEnabled) }
    var isNotifications by remember { mutableStateOf(userPrefs.isNotificationsEnabled) }
    var isPhysicalStorage by remember { mutableStateOf(userPrefs.isPhysicalStorageEnabled) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotifications = granted
        userPrefs.isNotificationsEnabled = granted
    }

    AppScreenLayout(
        title = "Profile",
        subtitle = "Preferences & Privacy",
        selectedRoute = BottomNavItem.Profile.route
    ) { topPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = topPadding, bottom = 120.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFFE8F5E9), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Footage Curator",
                            color = Color(0xFF111115),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = Color(0xFF2E7D32),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "100% On-Device Private AI",
                                color = Color(0xFF2E7D32),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Notifications Card
            SettingSectionCard(title = "Notifications & Alerts") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Notifications",
                            color = Color(0xFF111115),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isNotifications) "Receiving alerts for curation" else "Notifications turned off",
                            color = Color(0xFF555560),
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isNotifications,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        isNotifications = true
                                        userPrefs.isNotificationsEnabled = true
                                    }
                                } else {
                                    isNotifications = true
                                    userPrefs.isNotificationsEnabled = true
                                }
                            } else {
                                isNotifications = false
                                userPrefs.isNotificationsEnabled = false
                            }
                        }
                    )
                }
            }

            // AI Analysis Card
            SettingSectionCard(title = "AI Analysis Settings") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Deep AI Analysis",
                            color = Color(0xFF111115),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isDeepAnalysis) "Advanced Embeddings (Detailed)" else "Fast ML Triage (Standard)",
                            color = Color(0xFF555560),
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isDeepAnalysis,
                        onCheckedChange = {
                            isDeepAnalysis = it
                            userPrefs.isDeepAnalysisEnabled = it
                        }
                    )
                }
            }

            // Physical Storage Card
            SettingSectionCard(title = "File Properties & Storage") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Save AI score in file properties",
                            color = Color(0xFF111115),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isPhysicalStorage) "Writing tags to Image EXIF" else "Storing results in App Database",
                            color = Color(0xFF555560),
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isPhysicalStorage,
                        onCheckedChange = { checked ->
                            isPhysicalStorage = checked
                            userPrefs.isPhysicalStorageEnabled = checked
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFF8F8FA),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.5.dp, Color(0xFFE2E2E8))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Why this is recommended:",
                            color = Color(0xFF2E7D32),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• Privacy: AI ratings stay with your photos even if you uninstall.\n" +
                                   "• Compatibility: Pro galleries & desktops can read these EXIF tags.\n" +
                                   "• Portability: When switching phones, your curation is preserved.",
                            color = Color(0xFF555560),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp,
        border = BorderStroke(0.8.dp, Color(0xFFDCDCE0))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title.uppercase(),
                color = Color(0xFF555560),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            content()
        }
    }
}
