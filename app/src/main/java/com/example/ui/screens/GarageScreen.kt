package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.drawMotorsportVehicle
import com.example.model.EffectiveStats
import com.example.model.GarageVehicle
import com.example.model.LightingMode
import com.example.model.UpgradeType
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import com.example.ui.viewmodel.GarageSnapshot
import kotlin.math.PI

@Composable
fun GarageScreen(
    snapshot: GarageSnapshot,
    onSelectVehicle: (String) -> Unit,
    onPurchaseVehicle: (String) -> Unit,
    onUpgradeVehicle: (String, UpgradeType, Int) -> Unit,
    onCustomizeVehicle: (String, String, String, Int, String) -> Unit,
    onLaunchWithVehicle: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inspectedVehicleId by remember(snapshot.profile.selectedVehicleId) {
        mutableStateOf(snapshot.profile.selectedVehicleId)
    }
    var categoryFilter by remember { mutableStateOf<VehicleCategory?>(null) }
    var customTabIndex by remember { mutableIntStateOf(0) } // 0 = Performance, 1 = Visuals
    var manualAngleOffset by remember { mutableFloatStateOf(0f) }

    val spec = VehicleCatalog.specById(inspectedVehicleId)
    val owned = snapshot.ownedVehicles[inspectedVehicleId]
    val isUnlocked = owned?.unlocked == true
    val isSelected = snapshot.profile.selectedVehicleId == inspectedVehicleId
    val stats = VehicleCatalog.computeEffectiveStats(spec, owned)

    val paint = VehicleCatalog.paintById(owned?.paintId ?: spec.defaultPaintId)
    val rim = VehicleCatalog.rimById(owned?.rimId ?: "track_forged")
    val aeroLevel = (owned?.aeroLevel ?: 0L).toInt().coerceIn(0, 2)
    val underglow = VehicleCatalog.underglowById(owned?.underglowId ?: "none")

    val filteredVehicles = remember(categoryFilter) {
        if (categoryFilter == null) VehicleCatalog.vehicles
        else VehicleCatalog.vehicles.filter { it.category == categoryFilter }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "turntable")
    val autoSpin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live 2.5D Showroom Turntable
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            manualAngleOffset += dragAmount * 0.012f
                        }
                    }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_garage_bay_1797360800512),
                    contentDescription = "Motorsport pit garage showroom",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x660A0C10),
                                    Color(0x220A0C10),
                                    Color(0xEE0A0C10)
                                )
                            )
                        )
                )

                // Turntable Ring + Live Customized Vehicle Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.54f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x44E11D48), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = 165f
                        ),
                        radius = 165f,
                        center = Offset(cx, cy)
                    )
                    drawMotorsportVehicle(
                        spec = spec,
                        paint = paint,
                        rim = rim,
                        aeroLevel = aeroLevel,
                        underglow = underglow,
                        position = Offset(cx, cy),
                        headingRad = autoSpin + manualAngleOffset,
                        scale = 3.25f,
                        leanAngleDeg = if (spec.category == VehicleCategory.BIKE) 14f else 0f,
                        isNitroActive = true,
                        lightingMode = LightingMode.NIGHT,
                        flamePulse = 0.65f
                    )
                }

                // Overlay Info Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (spec.category == VehicleCategory.CAR) {
                                    Icons.Filled.DirectionsCar
                                } else {
                                    Icons.Filled.TwoWheeler
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = spec.manufacturer.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "DRAG TO ROTATE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = spec.tagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stats.topSpeedKmh.toInt()} KM/H",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // 2. Category Filter & Vehicle Selector Strip
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(null to "All (7)", VehicleCategory.CAR to "Cars (4)", VehicleCategory.BIKE to "Superbikes (3)").forEach { (cat, label) ->
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { categoryFilter = cat },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredVehicles, key = { it.id }) { item ->
                        val itemOwned = snapshot.ownedVehicles[item.id]?.unlocked == true
                        val itemActive = snapshot.profile.selectedVehicleId == item.id
                        val isInspected = inspectedVehicleId == item.id
                        VehicleSelectorCard(
                            spec = item,
                            isOwned = itemOwned,
                            isActive = itemActive,
                            isInspected = isInspected,
                            onClick = { inspectedVehicleId = item.id }
                        )
                    }
                }
            }
        }

        // 3. Telemetry Specs & Equip/Purchase CTA
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpecBarsGrid(stats = stats)

                    if (!isUnlocked) {
                        val canAfford = snapshot.profile.credits >= spec.price
                        Button(
                            onClick = { onPurchaseVehicle(spec.id) },
                            enabled = canAfford,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("unlock_vehicle_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (canAfford) "UNLOCK FOR ${spec.price} CR" else "NEED ${spec.price} CR TO UNLOCK",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isSelected) {
                                Button(
                                    onClick = { onSelectVehicle(spec.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("equip_vehicle_button")
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("EQUIP VEHICLE", style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onLaunchWithVehicle,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("race_from_garage_button")
                                ) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("EQUIPPED • RACE NOW", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Performance Upgrades & Visual Customization (When Owned)
        if (owned != null && owned.unlocked) {
            item {
                TabRow(
                    selectedTabIndex = customTabIndex,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .clip(MaterialTheme.shapes.medium)
                ) {
                    Tab(
                        selected = customTabIndex == 0,
                        onClick = { customTabIndex = 0 },
                        text = { Text("PERFORMANCE UPGRADES", style = MaterialTheme.typography.labelLarge) },
                        icon = { Icon(Icons.Filled.Upgrade, contentDescription = null) }
                    )
                    Tab(
                        selected = customTabIndex == 1,
                        onClick = { customTabIndex = 1 },
                        text = { Text("CUSTOMIZE LOOKS", style = MaterialTheme.typography.labelLarge) },
                        icon = { Icon(Icons.Filled.Palette, contentDescription = null) }
                    )
                }
            }

            if (customTabIndex == 0) {
                items(UpgradeType.entries) { upg ->
                    val lvl = owned.levelFor(upg)
                    val cost = upg.levelCost(lvl)
                    val canAfford = snapshot.profile.credits >= cost
                    UpgradeRowCard(
                        upgradeType = upg,
                        currentLevel = lvl,
                        cost = cost,
                        canAfford = canAfford,
                        onUpgrade = { onUpgradeVehicle(spec.id, upg, lvl) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                item {
                    VisualCustomizerCard(
                        owned = owned,
                        onCustomize = { pId, rId, aero, glowId ->
                            onCustomizeVehicle(spec.id, pId, rId, aero, glowId)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VehicleSelectorCard(
    spec: VehicleSpec,
    isOwned: Boolean,
    isActive: Boolean,
    isInspected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        isInspected -> MaterialTheme.colorScheme.primary
        isActive -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        color = if (isInspected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .width(156.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(if (isInspected) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("vehicle_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (spec.category == VehicleCategory.CAR) {
                        Icons.Filled.DirectionsCar
                    } else {
                        Icons.Filled.TwoWheeler
                    },
                    contentDescription = spec.category.name,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when {
                        isActive -> "ACTIVE"
                        isOwned -> "OWNED"
                        else -> "${spec.price} CR"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isActive -> MaterialTheme.colorScheme.secondary
                        isOwned -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.tertiary
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = spec.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${spec.baseTopSpeedKmh.toInt()} KM/H • ${spec.category.name}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpecBarsGrid(stats: EffectiveStats) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBar("TOP SPEED", stats.speedRating, "${stats.topSpeedKmh.toInt()} KM/H", MaterialTheme.colorScheme.secondary)
        StatBar("ACCELERATION", stats.accelRating, "${(stats.accelRating * 100).toInt()}", MaterialTheme.colorScheme.primary)
        StatBar("HANDLING & GRIP", stats.handlingRating, "${(stats.handlingRating * 100).toInt()}", Color(0xFF10B981))
        StatBar("NITROUS POWER", stats.nitroRating, "${(stats.nitroRating * 100).toInt()}", MaterialTheme.colorScheme.tertiary)
    }
}

@Composable
private fun StatBar(label: String, progress: Float, valueText: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = color)
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(MaterialTheme.shapes.extraSmall)
        )
    }
}

@Composable
private fun UpgradeRowCard(
    upgradeType: UpgradeType,
    currentLevel: Int,
    cost: Long,
    canAfford: Boolean,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(upgradeType.label, style = MaterialTheme.typography.titleMedium)
                }
                Text(upgradeType.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (stage in 1..5) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(
                                    if (stage <= currentLevel) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("STAGE $currentLevel/5", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (currentLevel >= 5) {
                Surface(
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "MAXED",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else {
                Button(
                    onClick = onUpgrade,
                    enabled = canAfford,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("upgrade_${upgradeType.name.lowercase()}"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text("$cost CR", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun VisualCustomizerCard(
    owned: GarageVehicle,
    onCustomize: (String, String, Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Paint Finish
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BODY PAINT & CLEARCOAT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(VehicleCatalog.paints) { paint ->
                        val selected = owned.paintId == paint.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clickable {
                                    onCustomize(paint.id, owned.rimId, owned.aeroLevel.toInt(), owned.underglowId)
                                }
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(paint.primaryColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = paint.name.split(" ").first(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Wheel / Rim Style
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ALLOY WHEEL RIMS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleCatalog.rims.forEach { rim ->
                        val selected = owned.rimId == rim.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onCustomize(owned.paintId, rim.id, owned.aeroLevel.toInt(), owned.underglowId)
                            },
                            label = { Text(rim.name.split(" ").first(), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Aero Body Kit
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AERO WING & SPLITTER KIT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Stock", 1 to "Sport Lip", 2 to "GT Carbon").forEach { (stage, label) ->
                        FilterChip(
                            selected = owned.aeroLevel.toInt() == stage,
                            onClick = {
                                onCustomize(owned.paintId, owned.rimId, stage, owned.underglowId)
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Neon Underglow
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CHASSIS UNDERGLOW", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleCatalog.underglows.forEach { glow ->
                        val selected = owned.underglowId == glow.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onCustomize(owned.paintId, owned.rimId, owned.aeroLevel.toInt(), glow.id)
                            },
                            label = {
                                Text(glow.name.split(" ").first(), style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
