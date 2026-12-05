package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CarScanEntity
import com.example.model.CarColorDetails
import com.example.model.CarIdentificationResult
import com.example.ui.components.CarResultView
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonCardBorder
import com.example.ui.theme.CarbonDark
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.RacingRed
import com.example.ui.theme.SpeedBlue
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GarageHistoryScreen(
    scanHistory: List<CarScanEntity>,
    onDeleteItem: (CarScanEntity) -> Unit,
    onClearAll: () -> Unit,
    onNavigateToScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedScanForDetail by remember { mutableStateOf<CarScanEntity?>(null) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredHistory = remember(scanHistory, searchQuery) {
        if (searchQuery.isBlank()) scanHistory
        else scanHistory.filter {
            it.makeModel.contains(searchQuery, ignoreCase = true) ||
                it.exteriorColor.contains(searchQuery, ignoreCase = true) ||
                it.vehicleSegment.contains(searchQuery, ignoreCase = true) ||
                it.fuelType.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF071B2C))
                            .border(1.dp, SpeedBlue.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_car360_logo),
                            contentDescription = "Car 360 Logo",
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Car 360 Garage",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${scanHistory.size} vehicle${if (scanHistory.size == 1) "" else "s"} saved locally",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                if (scanHistory.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearConfirmation = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_clear_garage")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear Garage History",
                            tint = TextMuted
                        )
                    }
                }
            }
        }

        if (scanHistory.size > 2) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search saved cars, colors, segments...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = SpeedBlue)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .testTag("input_garage_search"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpeedBlue,
                        unfocusedBorderColor = CarbonCardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }

        if (scanHistory.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .padding(vertical = 24.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CarbonCard),
                    border = BorderStroke(1.dp, CarbonCardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF071B2C))
                                .border(1.dp, SpeedBlue.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_car360_logo),
                                contentDescription = null,
                                modifier = Modifier.size(46.dp)
                            )
                        }
                        Text(
                            text = "Your Garage is Empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Scan any car with the camera or gallery to save full OEM specs and photos directly to your offline garage.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onNavigateToScanner,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_empty_to_scanner"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SpeedBlue,
                                contentColor = Color(0xFF002238)
                            )
                        ) {
                            Icon(imageVector = Icons.Default.Search, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Scanner", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (filteredHistory.isEmpty()) {
            item {
                Text(
                    text = "No saved vehicles match \"$searchQuery\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        } else {
            items(filteredHistory, key = { it.id }) { scan ->
                GarageItemCard(
                    scan = scan,
                    onClick = { selectedScanForDetail = scan },
                    onDelete = { onDeleteItem(scan) },
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }
    }

    // Full-Size Scrollable Vehicle Detail Modal
    selectedScanForDetail?.let { scan ->
        val result = CarIdentificationResult(
            makeAndModel = scan.makeModel,
            estimatedYearGen = scan.yearGen,
            vehicleSegment = scan.vehicleSegment.ifBlank { "Passenger Automobile" },
            exteriorColor = scan.exteriorColor,
            colorDetails = CarColorDetails(
                primaryColorName = scan.exteriorColor,
                finishType = scan.colorFinish,
                factoryPaintCode = scan.colorCode,
                shadeTone = scan.colorTone,
                accentDetails = scan.colorAccents,
                hexColor = scan.colorHex
            ),
            bodyStyle = scan.bodyStyle,
            enginePowertrain = scan.enginePowertrain,
            drivetrain = scan.drivetrain,
            horsepower = scan.horsepower,
            torque = scan.torque.ifBlank { "Factory Rated Torque" },
            transmission = scan.transmission.ifBlank { "Manual / Automatic" },
            fuelType = scan.fuelType.ifBlank { "Petrol" },
            topSpeedMileage = scan.topSpeedMileage.ifBlank { "Factory Rating" },
            dimensionsWeight = scan.dimensionsWeight.ifBlank { "Standard Passenger Dimensions" },
            notableFeatures = scan.notableFeatures,
            confidenceLevel = scan.confidenceLevel,
            rawFormattedResponse = scan.rawResponse,
            isCarDetected = scan.isCarDetected
        )
        val parsedUri = scan.imageUri?.let {
            try { Uri.parse(it) } catch (_: Exception) { null }
        }

        Dialog(
            onDismissRequest = { selectedScanForDetail = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 14.dp, vertical = 24.dp),
                shape = RoundedCornerShape(24.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, SpeedBlue.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = scan.makeModel,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { selectedScanForDetail = null },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close detail sheet",
                                tint = TextSecondary
                            )
                        }
                    }
                    HorizontalDivider(color = CarbonCardBorder)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        CarResultView(
                            result = result,
                            scannedUri = parsedUri
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("Clear Garage History?", color = TextPrimary) },
            text = { Text("This will permanently remove all saved vehicle reports and stored photos from this device.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearConfirmation = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RacingRed)
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = CarbonCard
        )
    }
}

@Composable
private fun GarageItemCard(
    scan: CarScanEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()) }
    val formattedDate = remember(scan.timestamp) { dateFormat.format(Date(scan.timestamp)) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("garage_item_${scan.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CarbonCard),
        border = BorderStroke(1.dp, CarbonCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CarbonDark)
                    .border(1.dp, CarbonCardBorder, RoundedCornerShape(12.dp))
            ) {
                if (!scan.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = scan.imageUri,
                        contentDescription = scan.makeModel,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = SpeedBlue,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = scan.makeModel,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val hexColor = parseHexColor(scan.colorHex, Color(0xFF0077C8))
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(hexColor)
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    )
                    Text(
                        text = "${scan.exteriorColor} · ${scan.colorFinish}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_delete_${scan.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete ${scan.makeModel}",
                    tint = TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun parseHexColor(hexString: String, fallback: Color): Color {
    return try {
        val clean = hexString.trim().removePrefix("#")
        if (clean.length == 6) {
            Color(clean.toLong(16) or 0x00000000FF000000L)
        } else {
            fallback
        }
    } catch (_: Throwable) {
        fallback
    }
}
