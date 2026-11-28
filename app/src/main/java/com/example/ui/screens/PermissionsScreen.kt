package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.StatusPill
import com.example.ui.theme.SignalGreen
import com.example.util.AppStrings
import com.example.util.PermissionHelper
import com.example.util.PermissionStatusItem

@Composable
fun PermissionsScreen(
    statuses: List<PermissionStatusItem>,
    strings: AppStrings,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val singleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onRefreshPermissions()
    }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onRefreshPermissions()
    }

    val missingApplicable = statuses.filter { it.isApplicable && !it.isGranted }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = strings.permissionsTitle,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.permissionsTitle,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (strings.isHi)
                                "ऑटो कॉल, बल्क SMS, कॉन्टैक्ट इम्पोर्ट और वॉइस रिकॉर्डिंग के लिए नीचे दी गई रियल एंड्रॉइड अनुमतियाँ आवश्यक हैं।"
                            else
                                "Live Android OS permission status for real SIM calling, SMS dispatch, phonebook import, mic recording, and foreground notifications.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (missingApplicable.isNotEmpty()) {
                                        multiLauncher.launch(missingApplicable.map { it.spec.permission }.toTypedArray())
                                    }
                                },
                                enabled = missingApplicable.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grant_all_permissions_button")
                            ) {
                                Text(
                                    if (missingApplicable.isEmpty()) strings.grantedLabel
                                    else "${strings.grantAllMissing} (${missingApplicable.size})"
                                )
                            }
                            OutlinedButton(
                                onClick = { PermissionHelper.openAppSettings(context) },
                                modifier = Modifier.testTag("open_app_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Open Android App Settings"
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Settings")
                            }
                        }
                    }
                }
            }

            items(statuses, key = { it.spec.permission }) { item ->
                val spec = item.spec
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (strings.isHi) spec.titleHi else spec.titleEn,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = spec.permission.substringAfterLast('.'),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!item.isApplicable) {
                                StatusPill("OS N/A (API < ${spec.minApi})")
                            } else if (item.isGranted) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Granted",
                                        tint = SignalGreen
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    StatusPill(strings.grantedLabel)
                                }
                            } else {
                                StatusPill(strings.missingLabel)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (strings.isHi) spec.descriptionHi else spec.descriptionEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (item.isApplicable && !item.isGranted) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "Feature: ${spec.requiredFor}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Button(
                                    onClick = { singleLauncher.launch(spec.permission) },
                                    modifier = Modifier.testTag("grant_perm_${spec.permission.substringAfterLast('.')}")
                                ) {
                                    Text(if (strings.isHi) "अनुमति दें" else "Grant")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Android SDK ${Build.VERSION.SDK_INT}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                )
            }
        }
    }
}
