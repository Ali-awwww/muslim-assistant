package com.qabas.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.qabas.app.ui.components.AppleCard
import com.qabas.app.ui.components.ApplePrimaryButton
import com.qabas.app.ui.theme.*


@Composable
internal fun SpatialIslamicSuiteSector(
    onIslamicLibrary: () -> Unit,
    onAzkar: () -> Unit,
    onPrayerTimes: () -> Unit,
    onScholarBiographies: () -> Unit,
    onKnowledgeHub: () -> Unit,
) {
    val theme = QabasTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SpatialHubCard(
                title = "الأذكار وحصن المسلم",
                subtitle = "أذكار الصباح والمساء والسبحة الذكية",
                icon = Icons.Default.Favorite,
                badge = "حصن المسلم",
                color = Color(0xFFFF2D55),
                modifier = Modifier.weight(1f),
                onClick = onAzkar
            )
            SpatialHubCard(
                title = "مواقيت الصلاة والقبلة",
                subtitle = "حساب فلكي دقيق وبوصلة القبلة",
                icon = Icons.Default.Explore,
                badge = "المواقيت",
                color = Color(0xFF0A84FF),
                modifier = Modifier.weight(1f),
                onClick = onPrayerTimes
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SpatialHubCard(
                title = "المكتبة الإسلامية الكبرى",
                subtitle = "أمهات كتب التفسير، الحديث، والعقيدة",
                icon = Icons.Default.LocalLibrary,
                badge = "كتب محققة",
                color = Color(0xFFFF9500),
                modifier = Modifier.weight(1f),
                onClick = onIslamicLibrary
            )
            SpatialHubCard(
                title = "سيرة الأكابر وتراجم الأئمة",
                subtitle = "سير أئمة السلف والعلماء والمحدثين",
                icon = Icons.Default.School,
                badge = "التراجم",
                color = Color(0xFF5856D6),
                modifier = Modifier.weight(1f),
                onClick = onScholarBiographies
            )
        }

        SpatialHubCard(
            title = "منارة المعرفة وتزكية النفس",
            subtitle = "مقالات إيمانية وبناء الوعي الدعوي والتزكية",
            icon = Icons.Default.Lightbulb,
            badge = "تزكية ومعرفة",
            color = Color(0xFF14B8A6),
            modifier = Modifier.fillMaxWidth(),
            onClick = onKnowledgeHub
        )
    }
}

@Composable
internal fun SpatialAiEnginesSector(
    onAiAssistant: () -> Unit,
) {
    val theme = QabasTheme.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SpatialHubCard(
                title = "مستشار الذكاء الاصطناعي",
                subtitle = "توليد سيناريوهات وأفكار إخراجية مبتكرة",
                icon = Icons.Default.Psychology,
                badge = "AI",
                color = theme.primary,
                modifier = Modifier.weight(1f),
                onClick = onAiAssistant
            )
        }




        SpatialHubCard(
            title = "بوابة خادم المسلم والمستودع الرسمي",
            subtitle = "الموقع الرسمي: تحميل التحديثات والدروس العلمية",
            icon = Icons.Default.Language,
            badge = "الموقع",
            color = Color(0xFF0A84FF),
            modifier = Modifier.fillMaxWidth(),
            onClick = { QabasWebConfig.openWebsite(context) }
        )

    }
}


@Composable
internal fun SpatialHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badge: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    AppleCard(
        modifier = modifier,
        onClick = {
            AppSoundManager.playClick()
            onClick()
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(color),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }

                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badge,
                        color = color,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontFamily = CairoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontFamily = NotoSansFont,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    lineHeight = 16.sp,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

