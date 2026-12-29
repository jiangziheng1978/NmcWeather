package com.jzi5nj.nmcweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jzi5nj.nmcweather.data.City
import com.jzi5nj.nmcweather.data.Province

/**
 * Two-pane province -> city picker. Left pane lists provinces; picking one
 * loads its cities into the right pane; picking a city switches the weather.
 */
@Composable
fun CityPickerDialog(
    state: CityPickerState,
    onSelectProvince: (Province) -> Unit,
    onSelectCity: (City) -> Unit,
    onDismiss: () -> Unit,
    onRetryProvinces: () -> Unit,
) {
    if (!state.visible) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.75f),
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Text(
                        if (state.addMode) "添加收藏城市" else "选择城市",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                HorizontalDivider()

                when {
                    state.loading && state.provinces.isEmpty() ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }

                    state.error != null && state.provinces.isEmpty() ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("省份列表加载失败：${state.error}")
                                TextButton(onClick = onRetryProvinces) { Text("重试") }
                            }
                        }

                    else -> Row(Modifier.fillMaxSize()) {
                        // Left pane: provinces
                        LazyColumn(Modifier.weight(1f)) {
                            items(state.provinces, key = { it.code }) { province ->
                                val selected = province == state.selectedProvince
                                Text(
                                    province.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.secondaryContainer
                                            else MaterialTheme.colorScheme.surface,
                                        )
                                        .clickable { onSelectProvince(province) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                        VerticalDivider()
                        // Right pane: cities of the selected province
                        Box(Modifier.weight(1.4f)) {
                            val province = state.selectedProvince
                            when {
                                province == null -> HintText("请先选择省份")
                                state.loading -> Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }

                                state.error != null -> Column(
                                    Modifier.fillMaxSize().padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("城市列表加载失败：${state.error}")
                                    TextButton(onClick = { onSelectProvince(province) }) { Text("重试") }
                                }

                                else -> LazyColumn(Modifier.fillMaxSize()) {
                                    items(state.cities, key = { it.code }) { city ->
                                        Text(
                                            city.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSelectCity(city) }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HintText(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}