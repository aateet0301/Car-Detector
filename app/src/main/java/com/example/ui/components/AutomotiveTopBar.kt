package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.AppScreen
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardBorder
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.SpeedBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AutomotiveTopBar(
    hasApiKey: Boolean,
    onOpenApiKeyDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CarbonSurface,
        tonalElevation = 6.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF071B2C))
                            .border(1.dp, SpeedBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_car360_logo),
                            contentDescription = "Car 360 Logo",
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Car 360",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "AI Vehicle Scanner & Specs",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(CarbonCard)
                        .border(
                            1.dp,
                            if (hasApiKey) SpeedBlue.copy(alpha = 0.45f) else AmberWarning.copy(alpha = 0.65f),
                            RoundedCornerShape(22.dp)
                        )
                        .clickable(onClick = onOpenApiKeyDialog)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("btn_topbar_api_key"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (hasApiKey) NeonGreen else AmberWarning)
                        )
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Vision API Key Settings",
                            tint = if (hasApiKey) SpeedBlue else AmberWarning,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (hasApiKey) "Vision Key" else "Add Key",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (hasApiKey) TextPrimary else AmberWarning,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = CarbonCardBorder.copy(alpha = 0.55f), thickness = 0.75.dp)
        }
    }
}

@Composable
fun AutomotiveBottomNav(
    currentScreen: AppScreen,
    historyCount: Int,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = CarbonCardBorder.copy(alpha = 0.55f), thickness = 0.75.dp)
        NavigationBar(
            modifier = Modifier.navigationBarsPadding(),
            containerColor = CarbonSurface,
            tonalElevation = 8.dp
        ) {
            NavigationBarItem(
                modifier = Modifier.testTag("nav_scanner"),
                selected = currentScreen == AppScreen.SCANNER,
                onClick = { onNavigate(AppScreen.SCANNER) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = "Scanner",
                        modifier = Modifier.size(24.dp)
                    )
                },
                label = {
                    Text(
                        text = "Scanner",
                        fontWeight = if (currentScreen == AppScreen.SCANNER) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SpeedBlue,
                    selectedTextColor = SpeedBlue,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                    indicatorColor = CarbonCard
                )
            )

            NavigationBarItem(
                modifier = Modifier.testTag("nav_garage"),
                selected = currentScreen == AppScreen.GARAGE,
                onClick = { onNavigate(AppScreen.GARAGE) },
                icon = {
                    if (historyCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = SpeedBlue,
                                    contentColor = Color(0xFF002238)
                                ) {
                                    Text(
                                        text = historyCount.toString(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Garage,
                                contentDescription = "My Garage",
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Garage,
                            contentDescription = "My Garage",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                label = {
                    Text(
                        text = "My Garage",
                        fontWeight = if (currentScreen == AppScreen.GARAGE) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SpeedBlue,
                    selectedTextColor = SpeedBlue,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                    indicatorColor = CarbonCard
                )
            )
        }
    }
}
