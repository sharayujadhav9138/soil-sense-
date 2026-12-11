package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Agriculture
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Esp32Device
import com.example.data.model.FarmScale
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.data.model.UserProfile
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    profile: UserProfile,
    devices: List<Esp32Device>,
    bleState: BleHardwareState,
    isBusy: Boolean,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onSaveProfile: (
        fullName: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var fullName by rememberSaveable(profile.fullName) { mutableStateOf(profile.fullName) }
    var farmName by rememberSaveable(profile.farmName) { mutableStateOf(profile.farmName) }
    var location by rememberSaveable(profile.location) { mutableStateOf(profile.location) }
    var soilType by rememberSaveable(profile.soilType) { mutableStateOf(profile.resolvedSoilType()) }
    var farmScale by rememberSaveable(profile.farmScale) { mutableStateOf(profile.resolvedFarmScale()) }
    var tempUnit by rememberSaveable(profile.tempUnit) { mutableStateOf(profile.resolvedTempUnit()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        SoilSenseTopBar(
            title = strings.editProfileTitle,
            esp32Connected = bleState.status == BleLinkStatus.CONNECTED,
            pairedDevicesCount = devices.size,
            onBack = onBack,
            onEsp32PillClick = onOpenDevices
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 700.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = strings.editProfileTitle,
                                style = MaterialTheme.typography.titleMedium
                            )

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(strings.setupFullName) },
                                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_full_name_input")
                            )

                            OutlinedTextField(
                                value = farmName,
                                onValueChange = { farmName = it },
                                label = { Text(strings.setupFarmName) },
                                leadingIcon = { Icon(Icons.Rounded.Agriculture, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_farm_name_input")
                            )

                            OutlinedTextField(
                                value = location,
                                onValueChange = { location = it },
                                label = { Text(strings.setupLocation) },
                                leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_location_input")
                            )

                            Text(strings.setupSoilType, style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SoilType.entries.forEach { item ->
                                    FilterChip(
                                        selected = soilType == item,
                                        onClick = { soilType = item },
                                        label = { Text(strings.soilTypeLabel(item)) }
                                    )
                                }
                            }

                            Text(strings.setupFarmScale, style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FarmScale.entries.forEach { item ->
                                    FilterChip(
                                        selected = farmScale == item,
                                        onClick = { farmScale = item },
                                        label = { Text(strings.farmScaleLabel(item)) }
                                    )
                                }
                            }

                            Text(strings.setupTempUnit, style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TempUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = tempUnit == unit,
                                        onClick = { tempUnit = unit },
                                        label = { Text(strings.tempUnitLabel(unit)) }
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (fullName.isNotBlank() && farmName.isNotBlank()) {
                                        onSaveProfile(
                                            fullName.trim(),
                                            farmName.trim(),
                                            location.trim(),
                                            soilType,
                                            farmScale,
                                            tempUnit
                                        )
                                        onBack()
                                    }
                                },
                                enabled = !isBusy && fullName.isNotBlank() && farmName.isNotBlank(),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("account_save_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.saveChanges)
                            }
                        }
                    }
                }
            }
        }
    }
}
