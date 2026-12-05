package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CarDataRepository
import com.example.model.CarIdentificationResult
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardBorder
import com.example.ui.theme.CarbonDark
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RacingRed
import com.example.ui.theme.SpeedBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CarResultView(
    result: CarIdentificationResult,
    modifier: Modifier = Modifier,
    scannedUri: Uri? = null,
    scannedBitmap: Bitmap? = null,
    onOverrideModel: ((String) -> Unit)? = null,
    onOpenApiKeyDialog: (() -> Unit)? = null,
    onDismissApiWarning: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var copiedToClipboard by remember { mutableStateOf(false) }
    var showModelPickerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!result.isCarDetected) {
            NoCarDetectedCard(result.messageIfNotDetected)
            return
        }

        // [0] Optional Vision Notice Banner
        if (!result.apiWarning.isNullOrBlank()) {
            ApiNoticeCard(
                warning = result.apiWarning,
                onDismiss = onDismissApiWarning,
                onOpenApiKeyDialog = onOpenApiKeyDialog
            )
        }

        // [1] Scanned Vehicle Photo Card
        if (scannedBitmap != null || scannedUri != null) {
            ScannedPhotoCard(
                result = result,
                scannedUri = scannedUri,
                scannedBitmap = scannedBitmap
            )
        }

        // [2] Hero Vehicle Identity & Quick Telemetry Card
        HeroIdentityCard(result = result)

        // [3] Exterior Color & OEM Paint Specification Card
        PaintSpecificationCard(result = result, context = context)

        // [4] Powertrain & Mechanical Architecture Card
        SpecSectionCard(
            title = "3. POWERTRAIN & MECHANICAL ARCHITECTURE",
            icon = Icons.Default.Engineering,
            borderColor = NeonGreen.copy(alpha = 0.4f),
            testTag = "car_result_powertrain_card",
            rows = listOf(
                "Engine Powertrain" to result.enginePowertrain,
                "Maximum Power" to result.horsepower,
                "Peak Torque" to result.torque.ifBlank { "Factory Rated" },
                "Drivetrain" to result.drivetrain,
                "Transmission" to result.transmission,
                "Fuel / Propulsion" to result.fuelType,
                "Speed & Efficiency" to result.topSpeedMileage.ifBlank { "Factory Rating" }
            )
        )

        // [5] Chassis & Dimensions Card
        InfoBlockCard(
            title = "4. CHASSIS, DIMENSIONS & CAPACITIES",
            subtitle = "Dimensions & Structure",
            body = result.dimensionsWeight,
            icon = Icons.Default.SquareFoot,
            borderColor = SpeedBlue.copy(alpha = 0.4f),
            accentColor = SpeedBlue,
            testTag = "car_result_chassis_card"
        )

        // [6] Design Profile & Key Identifiers Card
        InfoBlockCard(
            title = "5. DESIGN PROFILE & KEY IDENTIFIERS",
            subtitle = "Distinctive Visual Markers & Silhouette",
            body = result.notableFeatures,
            icon = Icons.Default.Star,
            borderColor = AmberWarning.copy(alpha = 0.4f),
            accentColor = TextSecondary,
            testTag = "car_result_design_card"
        )

        // [7] Compact Model Verification & Quick Switch Strip
        if (onOverrideModel != null) {
            ModelQuickSwitchCard(
                currentModel = result.makeAndModel,
                onSelectModel = { modelName ->
                    onOverrideModel(modelName)
                    Toast.makeText(context, "Switched model to $modelName", Toast.LENGTH_SHORT).show()
                },
                onOpenAllModels = { showModelPickerDialog = true }
            )
        }

        // [8] Systematic Spec Sheet Export & Actions
        SpecSheetExportCard(
            reportText = result.toSystematicReport(),
            copiedToClipboard = copiedToClipboard,
            onCopy = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Car 360 Spec Sheet", result.toSystematicReport()))
                copiedToClipboard = true
                Toast.makeText(context, "Copied Car 360 spec sheet!", Toast.LENGTH_SHORT).show()
            },
            onReset = onReset
        )
    }

    if (showModelPickerDialog && onOverrideModel != null) {
        ModelPickerDialog(
            onSelectModel = { modelName ->
                onOverrideModel(modelName)
                Toast.makeText(context, "Selected $modelName", Toast.LENGTH_SHORT).show()
                showModelPickerDialog = false
            },
            onDismiss = { showModelPickerDialog = false }
        )
    }
}

@Composable
private fun NoCarDetectedCard(message: String?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("result_no_car_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, RacingRed.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(RacingRed.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "No car detected",
                    tint = RacingRed,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = "Vehicle Not Detected",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = message ?: "The image does not clearly depict an automobile. Please capture or upload a clearer photo of a car.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ApiNoticeCard(
    warning: String,
    onDismiss: (() -> Unit)?,
    onOpenApiKeyDialog: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("api_warning_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF26190B)),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Vision API Notice",
                    tint = AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vision Connection Notice",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = AmberWarning
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        lineHeight = 16.sp
                    )
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss notice",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (onOpenApiKeyDialog != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onOpenApiKeyDialog,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberWarning,
                            contentColor = Color(0xFF26190B)
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Configure Key", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedPhotoCard(
    result: CarIdentificationResult,
    scannedUri: Uri?,
    scannedBitmap: Bitmap?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .testTag("scanned_car_image_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.2.dp, SpeedBlue.copy(alpha = 0.45f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                scannedBitmap != null -> Image(
                    bitmap = scannedBitmap.asImageBitmap(),
                    contentDescription = "Scanned vehicle photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                scannedUri != null -> AsyncImage(
                    model = scannedUri,
                    contentDescription = "Scanned vehicle photo",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = SpeedBlue,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Scanned Vehicle",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val swatchColor = parseHexColor(result.colorDetails.hexColor, guessColor(result.exteriorColor))
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, CarbonCardBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    )
                    Text(
                        text = result.colorDetails.primaryColorName.ifEmpty { result.exteriorColor },
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroIdentityCard(result: CarIdentificationResult) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("car_result_hero_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.5.dp, SpeedBlue.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_car360_logo),
                        contentDescription = "Car 360",
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SpeedBlue.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "CAR 360 SPECIFICATION REPORT",
                            color = SpeedBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val confColor = if (!result.isFallback && result.confidenceLevel.startsWith("High", ignoreCase = true)) {
                    NeonGreen
                } else {
                    AmberWarning
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(confColor)
                    )
                    Text(
                        text = if (result.isFallback) "Offline Match" else "AI Verified",
                        color = confColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = result.makeAndModel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = result.estimatedYearGen,
                    style = MaterialTheme.typography.titleSmall,
                    color = SpeedBlue
                )
                Text(
                    text = "${result.vehicleSegment} • ${result.bodyStyle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // 3-Column Quick Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricTile(
                    label = "POWER",
                    value = result.horsepower.substringBefore("@").trim(),
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricTile(
                    label = "DRIVETRAIN",
                    value = result.drivetrain.substringBefore(" with").substringBefore(" (").trim(),
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricTile(
                    label = "FUEL",
                    value = result.fuelType.substringBefore("/").substringBefore("(").trim(),
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = CarbonCardBorder, thickness = 1.dp)

            SystematicTableHeader(
                icon = Icons.Default.DirectionsCar,
                title = "1. VEHICLE IDENTITY & CLASSIFICATION"
            )
            SystematicFormGrid(
                rows = listOf(
                    "Manufacturer" to result.brandMake.ifBlank { CarDataRepository.extractBrandAndModel(result.makeAndModel).first },
                    "Model Trim" to result.modelName.ifBlank { CarDataRepository.extractBrandAndModel(result.makeAndModel).second },
                    "Generation / Era" to result.estimatedYearGen,
                    "Segment" to result.vehicleSegment,
                    "Body Style" to result.bodyStyle
                )
            )
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CarbonDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CarbonCardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                color = TextMuted,
                maxLines = 1
            )
            Text(
                text = value.ifBlank { "N/A" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PaintSpecificationCard(
    result: CarIdentificationResult,
    context: Context
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("car_result_color_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SystematicTableHeader(
                icon = Icons.Default.ColorLens,
                title = "2. EXTERIOR COLOR & FACTORY PAINT SPECIFICATION"
            )

            val swatchColor = parseHexColor(result.colorDetails.hexColor, guessColor(result.exteriorColor))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(swatchColor, swatchColor.copy(alpha = 0.84f), swatchColor)
                            )
                        )
                        .border(2.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(bottomEnd = 22.dp))
                            .background(Color.White.copy(alpha = 0.25f))
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = result.colorDetails.primaryColorName.ifEmpty { result.exteriorColor },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = result.colorDetails.finishType,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CarbonDark)
                        .border(1.dp, CarbonCardBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Color Hex", result.colorDetails.hexColor))
                            Toast.makeText(context, "Copied HEX ${result.colorDetails.hexColor}", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "HEX", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = result.colorDetails.hexColor,
                            color = SpeedBlue,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = CarbonCardBorder, thickness = 1.dp)

            SystematicFormGrid(
                rows = listOf(
                    "Colorway" to result.colorDetails.primaryColorName.ifEmpty { result.exteriorColor },
                    "Paint Finish" to result.colorDetails.finishType,
                    "OEM Code" to result.colorDetails.factoryPaintCode,
                    "Shade & Tone" to result.colorDetails.shadeTone,
                    "Accent Trim" to result.colorDetails.accentDetails
                )
            )
        }
    }
}

@Composable
private fun SpecSectionCard(
    title: String,
    icon: ImageVector,
    borderColor: Color,
    testTag: String,
    rows: List<Pair<String, String>>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SystematicTableHeader(icon = icon, title = title)
            SystematicFormGrid(rows = rows)
        }
    }
}

@Composable
private fun InfoBlockCard(
    title: String,
    subtitle: String,
    body: String,
    icon: ImageVector,
    borderColor: Color,
    accentColor: Color,
    testTag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SystematicTableHeader(icon = icon, title = title)
            Surface(
                color = CarbonDark,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CarbonCardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Text(
                        text = body.ifBlank { "Standard factory specification" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelQuickSwitchCard(
    currentModel: String,
    onSelectModel: (String) -> Unit,
    onOpenAllModels: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_quick_switch_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonDark),
        border = BorderStroke(1.dp, SpeedBlue.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = SpeedBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Verify or Switch Model",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }

                TextButton(
                    onClick = onOpenAllModels,
                    modifier = Modifier.testTag("btn_open_model_picker"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Browse All (${CarDataRepository.vehicleCatalog.size})", color = SpeedBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarDataRepository.getQuickSuggestions().forEach { modelName ->
                    val isSelected = currentModel.equals(modelName, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) SpeedBlue else CarbonCard,
                        border = BorderStroke(1.dp, if (isSelected) SpeedBlue else CarbonCardBorder),
                        modifier = Modifier.clickable {
                            if (!isSelected) onSelectModel(modelName)
                        }
                    ) {
                        Text(
                            text = modelName,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = if (isSelected) Color(0xFF002238) else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecSheetExportCard(
    reportText: String,
    copiedToClipboard: Boolean,
    onCopy: () -> Unit,
    onReset: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exact_ai_formatted_response_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonDark),
        border = BorderStroke(1.dp, CarbonCardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Systematic Spec Sheet",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onReset != null) {
                        OutlinedButton(
                            onClick = onReset,
                            modifier = Modifier.testTag("btn_scan_another"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, CarbonCardBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Scan another vehicle",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("New Scan", color = TextSecondary, fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("btn_copy_report"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, SpeedBlue.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = if (copiedToClipboard) Icons.Default.CheckCircle else Icons.Default.ContentCopy,
                            contentDescription = "Copy spec sheet",
                            tint = SpeedBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (copiedToClipboard) "Copied" else "Copy",
                            color = SpeedBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CarbonCardBorder)
            ) {
                Text(
                    text = reportText,
                    modifier = Modifier.padding(14.dp),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    color = TextPrimary,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun SystematicTableHeader(
    title: String,
    icon: ImageVector? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SpeedBlue,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = SpeedBlue,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun SystematicFormGrid(rows: List<Pair<String, String>>) {
    Surface(
        color = CarbonDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CarbonCardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(0.42f)
                    )
                    Text(
                        text = value.ifEmpty { "N/A" },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.58f)
                    )
                }
                if (index < rows.size - 1) {
                    HorizontalDivider(color = CarbonCardBorder.copy(alpha = 0.5f), thickness = 0.5.dp)
                }
            }
        }
    }
}

private fun guessColor(name: String): Color {
    val lower = name.lowercase()
    return when {
        lower.contains("red") -> Color(0xFFC62828)
        lower.contains("blue") -> Color(0xFF1565C0)
        lower.contains("green") -> Color(0xFF2E7D32)
        lower.contains("yellow") || lower.contains("gold") -> Color(0xFFF9A825)
        lower.contains("orange") -> Color(0xFFEF6C00)
        lower.contains("purple") -> Color(0xFF6A1B9A)
        lower.contains("white") || lower.contains("polar") || lower.contains("superior") -> Color(0xFFF8F9FA)
        lower.contains("silver") || lower.contains("silky") -> Color(0xFFCFD8DC)
        lower.contains("gray") || lower.contains("grey") || lower.contains("nardo") -> Color(0xFF78909C)
        lower.contains("black") -> Color(0xFF212121)
        else -> Color(0xFF0077C8)
    }
}

private fun parseHexColor(hexString: String, fallback: Color): Color {
    val clean = hexString.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> Color(clean.toLong(16) or 0x00000000FF000000L)
            8 -> Color(clean.toLong(16))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
