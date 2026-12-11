package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CropPresets
import com.example.data.model.FarmScale
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.LanguageSelectorSection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountSetupScreen(
    initialFullName: String,
    email: String,
    isBusy: Boolean,
    onCompleteSetup: (
        fullName: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit,
        createStarterPlot: Boolean,
        starterPlotName: String,
        starterCrop: String
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var fullName by rememberSaveable { mutableStateOf(initialFullName) }
    var farmName by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var selectedSoilType by rememberSaveable { mutableStateOf(SoilType.LOAM) }
    var selectedFarmScale by rememberSaveable { mutableStateOf(FarmScale.HOME_GARDEN) }
    var selectedTempUnit by rememberSaveable { mutableStateOf(TempUnit.CELSIUS) }
    var createFirstPlot by rememberSaveable { mutableStateOf(true) }
    var starterPlotName by rememberSaveable { mutableStateOf("Zone A — Main Bed") }
    var starterCrop by rememberSaveable { mutableStateOf("Tomatoes") }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Agriculture,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = strings.setupStepLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = email.ifBlank { "Google Account Verified" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("setup_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = strings.signOut
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                LanguageSelectorSection(modifier = Modifier.padding(14.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.setupTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = strings.setupSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = strings.setupGrowerDetails,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it; validationError = null },
                        label = { Text(strings.setupFullName) },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_full_name_input")
                    )

                    OutlinedTextField(
                        value = farmName,
                        onValueChange = { farmName = it; validationError = null },
                        label = { Text(strings.setupFarmName) },
                        placeholder = { Text("e.g., Green Valley Plots") },
                        leadingIcon = { Icon(Icons.Rounded.Agriculture, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_farm_name_input")
                    )

                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text(strings.setupLocation) },
                        placeholder = { Text("e.g., Pune, MH") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_location_input")
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = strings.setupSoilType,
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SoilType.entries.forEach { soil ->
                            FilterChip(
                                selected = selectedSoilType == soil,
                                onClick = { selectedSoilType = soil },
                                label = { Text(strings.soilTypeLabel(soil)) },
                                modifier = Modifier.testTag("setup_soil_${soil.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = strings.setupFarmScale,
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FarmScale.entries.forEach { scale ->
                            FilterChip(
                                selected = selectedFarmScale == scale,
                                onClick = { selectedFarmScale = scale },
                                label = { Text(strings.farmScaleLabel(scale)) },
                                modifier = Modifier.testTag("setup_scale_${scale.name.lowercase()}")
                            )
                        }
                    }

                    Text(
                        text = strings.setupTempUnit,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TempUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = selectedTempUnit == unit,
                                onClick = { selectedTempUnit = unit },
                                label = { Text(strings.tempUnitLabel(unit)) },
                                modifier = Modifier.testTag("setup_unit_${unit.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.setupFirstPlotTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = strings.setupFirstPlotSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = createFirstPlot,
                            onCheckedChange = { createFirstPlot = it },
                            modifier = Modifier.testTag("setup_create_first_plot_switch")
                        )
                    }

                    if (createFirstPlot) {
                        Text(strings.cropPresetLabel, style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CropPresets.all.forEach { preset ->
                                val presetLabel = preset.displayName(language)
                                FilterChip(
                                    selected = starterCrop.equals(presetLabel, ignoreCase = true) ||
                                        starterCrop.equals(preset.englishName, ignoreCase = true),
                                    onClick = {
                                        starterCrop = presetLabel
                                        selectedSoilType = preset.recommendedSoil
                                    },
                                    label = { Text(presetLabel) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = starterPlotName,
                            onValueChange = { starterPlotName = it },
                            label = { Text(strings.setupPlotName) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_plot_name_input")
                        )
                        OutlinedTextField(
                            value = starterCrop,
                            onValueChange = { starterCrop = it },
                            label = { Text(strings.setupCropType) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_plot_crop_input")
                        )
                    }
                }
            }

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val trimmedName = fullName.trim()
                    val trimmedFarm = farmName.trim()
                    when {
                        trimmedName.isEmpty() -> validationError = "Please enter your full name."
                        trimmedFarm.isEmpty() -> validationError = "Please enter your farm or garden name."
                        createFirstPlot && starterPlotName.isBlank() -> validationError = "Enter a name for your starter plot or toggle it off."
                        createFirstPlot && starterCrop.isBlank() -> validationError = "Enter a crop name for your starter plot."
                        else -> onCompleteSetup(
                            trimmedName,
                            trimmedFarm,
                            location.trim(),
                            selectedSoilType,
                            selectedFarmScale,
                            selectedTempUnit,
                            createFirstPlot,
                            starterPlotName.trim(),
                            starterCrop.trim()
                        )
                    }
                },
                enabled = !isBusy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("setup_complete_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.setupFinishButton)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
