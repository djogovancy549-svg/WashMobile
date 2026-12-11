package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.AttendanceLocationSetting
import com.example.data.model.AttendanceLog
import com.example.data.model.AttendanceWindowPhase
import com.example.data.model.AttendanceWindowState
import com.example.data.model.BannerSlide
import com.example.data.model.SanitationCatalog
import com.example.data.model.TrackerHealthStatus
import com.example.data.model.UserProfile
import com.example.ui.components.OfficerAvatar
import com.example.ui.theme.AquaBright
import com.example.ui.theme.NavyDeep
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    userProfileState: UiState<UserProfile?>,
    locations: List<AttendanceLocationSetting>,
    logs: List<AttendanceLog>,
    windowState: AttendanceWindowState,
    isOfficerRegistered: Boolean,
    isLiveTrackingActive: Boolean,
    trackerHealth: TrackerHealthStatus,
    isBusy: Boolean,
    onRefreshSheets: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (userProfileState as? UiState.Success)?.data
    val latestLog = logs.firstOrNull()

    val emeraldColor = Color(0xFF10B981)
    val amberColor = Color(0xFFF59E0B)
    val violetColor = Color(0xFF8B5CF6)
    val royalBlueColor = Color(0xFF3B82F6)
    val indigoColor = Color(0xFF6366F1)
    val tealColor = Color(0xFF14B8A6)
    val locationAccents = remember {
        listOf(
            Color(0xFF0EA5E9),
            Color(0xFF8B5CF6),
            Color(0xFF14B8A6),
            Color(0xFF3B82F6)
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Greeting Header + Active Officer + Sheet Sync
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OfficerAvatar(
                            name = profile?.displayName ?: "Petugas",
                            fotoProfil = profile?.fotoProfil.orEmpty(),
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Halo, ${profile?.displayName?.ifBlank { "Petugas Kebersihan" } ?: "Petugas Kebersihan"}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = tealColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${profile?.jabatan ?: "Petugas"} • Sektor ${profile?.sektor ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tealColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = royalBlueColor.copy(alpha = 0.14f)
                        ) {
                            IconButton(
                                onClick = onRefreshSheets,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("sync_sheets_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sinkronkan Google Sheet Admin",
                                    tint = royalBlueColor
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = tealColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isOfficerRegistered) "Terverifikasi PIN" else "Sesi Aktif",
                                style = MaterialTheme.typography.labelMedium,
                                color = tealColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Decorative Slide Banner
            item {
                val dynamicSlides = remember(windowState.startText, windowState.endText) {
                    SanitationCatalog.bannerSlides.mapIndexed { idx, slide ->
                        if (idx == 0) {
                            slide.copy(
                                title = "Tertib Absen Masuk ${windowState.startText} - ${windowState.endText}",
                                subtitle = "Presensi pagi petugas kebersihan ditutup pukul ${windowState.endText} WITA."
                            )
                        } else {
                            slide
                        }
                    }
                }
                UnsplashBannerCarousel(
                    slides = dynamicSlides
                )
            }

            // Morning Attendance Card
            item {
                val cardAccent = if (windowState.alreadyCheckedInToday || windowState.phase == AttendanceWindowPhase.OPEN) {
                    emeraldColor
                } else {
                    amberColor
                }
                Card(
                    onClick = onOpenAttendance,
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = cardAccent.copy(alpha = 0.12f)
                    ),
                    border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_attendance_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cardAccent,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (windowState.alreadyCheckedInToday) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.Fingerprint
                                        },
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = when {
                                        windowState.alreadyCheckedInToday -> "Absen Masuk Hari Ini Selesai"
                                        windowState.phase == AttendanceWindowPhase.OPEN -> "Absen Masuk Dibuka (${windowState.startText} - ${windowState.endText})"
                                        windowState.phase == AttendanceWindowPhase.BEFORE_OPEN -> "Absen Dibuka Pukul ${windowState.startText}"
                                        else -> "Batas Akhir Absen ${windowState.endText} Lewat"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        tint = cardAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            windowState.alreadyCheckedInToday -> "Hanya absen awal 1x/hari • Ketuk untuk lihat"
                                            windowState.phase == AttendanceWindowPhase.OPEN -> "Jam ${windowState.currentTimeText} • Sisa ${windowState.remainingMinutes} menit"
                                            else -> "Ketuk untuk ijin/sakit atau tracking GPS"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Buka Absen",
                            tint = cardAccent
                        )
                    }
                }
            }

            // Status Tracker Otomatis Sopir & Petugas (06:00 - 11:00 WITA)
            item {
                val trackerAccent = if (isLiveTrackingActive) emeraldColor else violetColor
                val roleLabel = if (profile?.jabatan?.contains("sopir", ignoreCase = true) == true) {
                    "Sopir"
                } else {
                    "Petugas"
                }
                Card(
                    onClick = onOpenAttendance,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = trackerAccent.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, trackerAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_driver_tracker_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = trackerAccent,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isLiveTrackingActive ->
                                        "Tracker Otomatis $roleLabel: HIDUP (${trackerHealth.workHoursText})"
                                    !trackerHealth.isWithinWorkHours ->
                                        "Tracker Otomatis $roleLabel: Standby (${trackerHealth.workHoursText})"
                                    else ->
                                        "Tracker $roleLabel: Mati (Siap Cek)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = trackerAccent
                            )
                            Text(
                                text = if (isLiveTrackingActive) {
                                    "Otomatis mengirim titik GPS tiap 30 dtk ke Sheet Tracking • Sesi ini: ${trackerHealth.sentCountThisSession} titik"
                                } else {
                                    "Otomatis hidup pukul 06:00 - 11:00 WITA • Ketuk untuk kelola / cek status"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Buka Tracker",
                            tint = trackerAccent
                        )
                    }
                }
            }

            // Info & Panduan Aplikasi Card
            item {
                Card(
                    onClick = onOpenInfo,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tealColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_info_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tealColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = tealColor
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Info & Panduan Aplikasi",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Cara absen GPS, jadwal ${windowState.startText} - ${windowState.endText}, & keamanan PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Buka Info Aplikasi",
                            tint = tealColor
                        )
                    }
                }
            }

            if (latestLog != null) {
                item {
                    Card(
                        onClick = onOpenHistory,
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, indigoColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_latest_log_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = indigoColor.copy(alpha = 0.16f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = indigoColor
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Aktivitas Terakhir",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = indigoColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${latestLog.resolvedType().label} • ${latestLog.targetLocation}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${latestLog.officerName} • ${latestLog.dateKey} ${latestLog.timeText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Lihat Riwayat",
                                tint = indigoColor
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Lokasi Absen Kerja",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(locations, key = { it.locationId }) { loc ->
                val locIndex = locations.indexOf(loc).coerceAtLeast(0)
                val locColor = locationAccents[locIndex % locationAccents.size]
                Card(
                    onClick = onOpenAttendance,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, locColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = locColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = locColor
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = loc.locationName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = loc.address.ifBlank { "Koordinat ${loc.latitude}, ${loc.longitude}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Jam ${loc.formattedWindow()} • Radius ${loc.radiusMeters} m",
                                style = MaterialTheme.typography.labelSmall,
                                color = locColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun UnsplashBannerCarousel(
    slides: List<BannerSlide>
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { slides.size })

    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && slides.size > 1) {
            delay(3800L)
            val next = (pagerState.currentPage + 1) % slides.size
            pagerState.animateScrollToPage(next)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_banner_carousel")
    ) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
        ) { page ->
            val slide = slides[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .testTag("banner_slide_${page + 1}")
            ) {
                if (page == 0) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(id = R.drawable.img_welcome_hero_orange),
                        contentDescription = slide.title,
                        contentScale = ContentScale.Crop,
                        alignment = androidx.compose.ui.BiasAlignment(0f, -0.92f),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(slide.imageUrl)
                            .crossfade(true)
                            .build(),
                        placeholder = painterResource(id = R.drawable.img_sanitation_banner_1796722027008),
                        error = painterResource(id = R.drawable.img_sanitation_banner_1796722027008),
                        contentDescription = slide.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    NavyDeep.copy(alpha = 0.88f),
                                    NavyDeep.copy(alpha = 0.48f),
                                    NavyDeep.copy(alpha = 0.08f)
                                )
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                ) {
                    Text(
                        text = "${page + 1} / ${slides.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(20.dp)
                        .fillMaxWidth(0.84f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AquaBright.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = slide.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = AquaBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = slide.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.90f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            slides.forEachIndexed { index, _ ->
                val selected = pagerState.currentPage == index
                val width by animateDpAsState(
                    targetValue = if (selected) 20.dp else 7.dp,
                    label = "indicatorWidth"
                )
                val color by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    },
                    label = "indicatorColor"
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
    }
}
