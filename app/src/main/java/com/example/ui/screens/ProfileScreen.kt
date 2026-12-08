package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceRecordType
import com.example.data.model.SanitationCatalog
import com.example.data.model.UserProfile
import com.example.ui.components.OfficerAvatar
import com.example.ui.viewmodel.UiState
import java.io.File

@Composable
fun ProfileScreen(
    userProfileState: UiState<UserProfile?>,
    logs: List<AttendanceLog>,
    isOfficerRegistered: Boolean,
    isBusy: Boolean,
    onSaveProfile: (
        uid: String,
        displayName: String,
        email: String,
        jabatan: String,
        sektor: String,
        phone: String,
        address: String,
        fotoProfil: String
    ) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hadirCount = logs.count { it.resolvedType() == AttendanceRecordType.HADIR }
    val ijinCount = logs.count { it.resolvedType() == AttendanceRecordType.IJIN_SAKIT }
    val trackingCount = logs.count { it.resolvedType() == AttendanceRecordType.TRACKING }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (userProfileState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = userProfileState.message,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    val profile = userProfileState.data
                    val uid = profile?.uid ?: ""
                    var displayName by remember(profile?.displayName) {
                        mutableStateOf(profile?.displayName ?: "")
                    }
                    var email by remember(profile?.email) {
                        mutableStateOf(profile?.email ?: "")
                    }
                    var jabatan by remember(profile?.jabatan) {
                        mutableStateOf(profile?.jabatan ?: "Petugas Kebersihan")
                    }
                    var sektor by remember(profile?.sektor) {
                        mutableStateOf(profile?.sektor ?: "Pasar Danga")
                    }
                    var phone by remember(profile?.phone) {
                        mutableStateOf(profile?.phone ?: "")
                    }
                    var address by remember(profile?.address) {
                        mutableStateOf(profile?.address ?: "")
                    }
                    var fotoProfil by remember(profile?.fotoProfil) {
                        mutableStateOf(profile?.fotoProfil ?: "")
                    }

                    // Ambil Foto dari Kamera HP
                    val takePictureLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.TakePicturePreview()
                    ) { bitmap ->
                        if (bitmap != null) {
                            val localPath = saveBitmapToLocal(context, bitmap)
                            fotoProfil = localPath
                            if (uid.trim().length >= 3 && displayName.trim().isNotEmpty()) {
                                onSaveProfile(uid, displayName, email, jabatan, sektor, phone, address, localPath)
                            }
                        }
                    }

                    val cameraPermissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission()
                    ) { isGranted ->
                        if (isGranted) {
                            takePictureLauncher.launch()
                        }
                    }

                    // Pilih Foto dari Galeri HP (Zero-Permission Android Photo Picker)
                    val photoPickerLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.PickVisualMedia()
                    ) { uri ->
                        if (uri != null) {
                            val localPath = saveUriToLocal(context, uri)
                            fotoProfil = localPath
                            if (uid.trim().length >= 3 && displayName.trim().isNotEmpty()) {
                                onSaveProfile(uid, displayName, email, jabatan, sektor, phone, address, localPath)
                            }
                        }
                    }

                    val skyBlueColor = Color(0xFF0EA5E9)
                    val emeraldColor = Color(0xFF10B981)
                    val amberColor = Color(0xFFF59E0B)
                    val violetColor = Color(0xFF8B5CF6)
                    val indigoColor = Color(0xFF6366F1)
                    val tealColor = Color(0xFF14B8A6)
                    val royalBlueColor = Color(0xFF3B82F6)
                    val roseColor = Color(0xFFF43F5E)

                    // Kartu Identitas Petugas (PIN disembunyikan penuh)
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = tealColor.copy(alpha = 0.12f)
                        ),
                        border = BorderStroke(1.dp, tealColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OfficerAvatar(
                                name = displayName.ifBlank { "Petugas" },
                                fotoProfil = fotoProfil,
                                size = 66.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = displayName.ifBlank { "PETUGAS KEBERSIHAN" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = tealColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isOfficerRegistered) "Akun Terverifikasi PIN" else "Sesi Terlindungi PIN",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tealColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (email.isNotBlank()) {
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "$jabatan • Sektor $sektor",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val syncedSheet = profile?.profileSyncedToSheet ?: true
                                val syncColor = if (syncedSheet) emeraldColor else amberColor
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = syncColor.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (syncedSheet) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                                            contentDescription = null,
                                            tint = syncColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (syncedSheet) "Sinkron Google Sheet" else "Tersimpan di HP (Sheet belum update)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = syncColor,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Statistik Aktivitas Pribadi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMiniCard(
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = emeraldColor,
                            value = "$hadirCount",
                            label = "Hadir Masuk",
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniCard(
                            icon = Icons.Rounded.EventBusy,
                            accentColor = amberColor,
                            value = "$ijinCount",
                            label = "Ijin / Sakit",
                            modifier = Modifier.weight(1f)
                        )
                        StatMiniCard(
                            icon = Icons.Rounded.MyLocation,
                            accentColor = skyBlueColor,
                            value = "$trackingCount",
                            label = "Titik GPS",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Kartu Perlindungan Cyber & Privasi Akun
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, tealColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tealColor.copy(alpha = 0.16f),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = tealColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Perlindungan Data & Sesi",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = indigoColor.copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = indigoColor.copy(alpha = 0.18f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = indigoColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "PIN Pribadi: •••••• (Disembunyikan)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Data Anda terenkripsi AES-256 dan hanya dapat dibuka dengan PIN dari Admin.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onLogout,
                                border = BorderStroke(1.dp, roseColor.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_logout_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    tint = roseColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kunci & Keluar (Ganti Petugas)", color = roseColor)
                            }
                        }
                    }

                    // Form Pengaturan Data Pribadi Petugas
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Data & Foto Profil Saya",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            // Ambil Foto dari Kamera atau Galeri HP
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Foto Profil Petugas",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )

                                    OfficerAvatar(
                                        name = displayName.ifBlank { "Petugas" },
                                        fotoProfil = fotoProfil,
                                        size = 76.dp
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val hasCam = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.CAMERA
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasCam) {
                                                    takePictureLauncher.launch()
                                                } else {
                                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = royalBlueColor,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("camera_photo_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoCamera,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Kamera HP")
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            border = BorderStroke(1.dp, violetColor.copy(alpha = 0.55f)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("gallery_photo_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoLibrary,
                                                contentDescription = null,
                                                tint = violetColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Dari Galeri", color = violetColor)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Ikon:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        listOf("👷‍♂️", "👷‍♀️", "🧹", "🚛", "🗑️", "✨").forEach { emoji ->
                                            FilterChip(
                                                selected = fotoProfil == emoji,
                                                onClick = { fotoProfil = emoji },
                                                label = { Text(emoji, fontSize = 16.sp) }
                                            )
                                        }
                                        if (fotoProfil.isNotBlank()) {
                                            TextButton(onClick = { fotoProfil = "" }) {
                                                Text("Reset Foto")
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it.uppercase() },
                                label = { Text("Nama Lengkap Petugas") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = skyBlueColor
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input")
                            )

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email Terdaftar di Sheet") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = null,
                                        tint = indigoColor
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_email_input")
                            )

                            Text(
                                text = "Jabatan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SanitationCatalog.roles.filterNot { it.equals("Admin", ignoreCase = true) }.forEach { role ->
                                    FilterChip(
                                        selected = jabatan.equals(role, ignoreCase = true),
                                        onClick = { jabatan = role },
                                        label = { Text(role) }
                                    )
                                }
                            }

                            Text(
                                text = "Sektor Tugas",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SanitationCatalog.sectors.forEach { sec ->
                                    FilterChip(
                                        selected = sektor.equals(sec, ignoreCase = true),
                                        onClick = { sektor = sec },
                                        label = { Text(sec) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Nomor WhatsApp / Telepon") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Phone,
                                        contentDescription = null,
                                        tint = emeraldColor
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_phone_input")
                            )

                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text("Alamat Domisili / Catatan Tugas") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = amberColor
                                    )
                                },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_address_input")
                            )

                            Button(
                                onClick = {
                                    onSaveProfile(uid, displayName, email, jabatan, sektor, phone, address, fotoProfil)
                                },
                                enabled = !isBusy && uid.trim().length >= 3 && displayName.trim().isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tealColor,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_profile_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Simpan Perubahan Data")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun saveBitmapToLocal(context: Context, bitmap: Bitmap): String {
    val file = File(context.filesDir, "avatar_${System.currentTimeMillis()}.jpg")
    file.outputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
    }
    return file.absolutePath
}

private fun saveUriToLocal(context: Context, uri: Uri): String {
    val file = File(context.filesDir, "avatar_${System.currentTimeMillis()}.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        file.outputStream().use { output ->
            input.copyTo(output)
        }
    }
    return file.absolutePath
}

@Composable
private fun StatMiniCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
