package com.jzi5nj.nmcweather.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jzi5nj.nmcweather.data.DayForecast
import com.jzi5nj.nmcweather.data.WeatherData
import java.time.LocalDate

/**
 * Main screen: alert banner (if any), current-conditions card, 7-day forecast.
 * The top-bar city name opens the province -> city picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(viewModel: WeatherViewModel) {
    val state by viewModel.uiState.collectAsState()
    val picker by viewModel.picker.collectAsState()
    val maps by viewModel.maps.collectAsState()

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { viewModel.openCityPicker() },
                    ) {
                        Text((state as? UiState.Success)?.weather?.city ?: "NMC天气")
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "选择城市")
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::openMaps) { Text("降水图") }
                },
                )
                QuickCityRow(viewModel)
            }
        },
    ) { padding ->
        // Pull-to-refresh replaces the old refresh button.
        PullToRefreshBox(
            isRefreshing = state is UiState.Loading,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when (val s = state) {
                UiState.Loading -> CircularProgressIndicator()

                is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("加载失败：${s.message}", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = viewModel::refresh) { Text("重试") }
                }

                is UiState.Success -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    val weather = s.weather
                    weather.current.alert?.let { AlertBanner(it) }
                    CurrentWeatherCard(weather)
                    if (weather.forecast.isNotEmpty()) ForecastSection(weather.forecast)
                    if (weather.forecast.isNotEmpty()) TempChartCard(weather.forecast)
                    Spacer(Modifier.height(24.dp))
                }
                }
            }
        }
    }

    CityPickerDialog(
        state = picker,
        onSelectProvince = viewModel::selectProvince,
        onSelectCity = { city -> viewModel.onPickerCity(city.code, city.name) },
        onDismiss = viewModel::closeCityPicker,
        onRetryProvinces = viewModel::openCityPicker,
    )

    MapsDialog(
        state = maps,
        onClose = viewModel::closeMaps,
        onRetry = viewModel::openMaps,
    )
}

/** User-managed favorite chips: tap = switch, x = remove, "+" = add via picker. */
@Composable
private fun QuickCityRow(viewModel: WeatherViewModel) {
    val favs by viewModel.favorites.collectAsState()
    val current by viewModel.currentCity.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (f in favs) {
            val iconRes = WeatherViewModel.CITY_CATALOG.find { it.code == f.code }?.iconRes
            AssistChip(
                onClick = { viewModel.selectCity(f.code) },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (iconRes != null) {
                            Icon(
                                painterResource(iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = Color.Unspecified,
                            )
                        }
                        Text(f.name)
                    }
                },
                trailingIcon = {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "移除收藏${f.name}",
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { viewModel.removeFavorite(f.code) },
                    )
                },
            )
        }
        AssistChip(
            onClick = { viewModel.openCityPicker(addMode = true) },
            label = { Text("+") },
        )
    }
}

@Composable
private fun AlertBanner(alert: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                alert,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CurrentWeatherCard(weather: WeatherData) {
    val c = weather.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Icon fallback: real img -> today's forecast day img -> overcast.
            // Icon sits beside the city name, clear of the big temperature.
            val iconCode = c.infoImg?.takeIf { WeatherIcons.kind(it) != null }
                ?: weather.forecast.firstOrNull()?.dayImg?.takeIf { WeatherIcons.kind(it) != null }
                ?: "2"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${weather.province} · ${weather.city}",
                    style = MaterialTheme.typography.titleMedium,
                )
                WeatherIcons.Icon(iconCode, night = false, size = 22.dp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = c.temperature?.let { "%.1f°".format(it) } ?: "--",
                fontSize = 64.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                c.info ?: WeatherIcons.label(iconCode) ?: "",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                InfoColumn("体感", c.feelsLike?.let { "%.1f°".format(it) } ?: "--")
                InfoColumn("湿度", c.humidity?.let { "%.0f%%".format(it) } ?: "--")
                InfoColumn(
                    "风",
                    listOfNotNull(c.windDirect, c.windPower).joinToString(" ").ifEmpty { "--" },
                )
            }
            Spacer(Modifier.height(12.dp))
            // Two columns per row: four across wrapped values like "16:54".
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                InfoColumn("降水", c.rain?.let { "%.1fmm".format(it) } ?: "--")
                InfoColumn("风速", c.windSpeed?.let { "%.1fm/s".format(it) } ?: "--")
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                InfoColumn("日出", c.sunrise?.takeLast(5) ?: "--")
                InfoColumn("日落", c.sunset?.takeLast(5) ?: "--")
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "发布时间 ${c.publishTime}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun InfoColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ForecastSection(forecast: List<DayForecast>) {
    Text(
        "7天预报",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp),
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column {
            forecast.forEachIndexed { i, day ->
                if (i > 0) HorizontalDivider()
                ForecastRow(day)
            }
        }
    }
}

@Composable
private fun ForecastRow(d: DayForecast) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(60.dp)) {
            Text(dateLabel(d.date), style = MaterialTheme.typography.bodyLarge)
            Text(
                weekday(d.date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        ForecastHalf("白天", d.dayInfo, d.dayTemp, d.dayWindDirect, d.dayWindPower, d.dayImg, Modifier.weight(1f))
        ForecastHalf("夜间", d.nightInfo, d.nightTemp, d.nightWindDirect, d.nightWindPower, d.nightImg, Modifier.weight(1f))
    }
}

@Composable
private fun ForecastHalf(
    label: String,
    info: String,
    temp: String,
    windDirect: String,
    windPower: String,
    img: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        // Icon rides after the day/night label, not in the info line.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WeatherIcons.Icon(img, night = label == "夜间", size = 18.dp)
        }
        val infoText = normText(info).takeIf { it != "--" } ?: WeatherIcons.label(img) ?: "--"
        Text("$infoText ${fmtTemp(temp)}", style = MaterialTheme.typography.bodyMedium)
        Text(
            listOf(normText(windDirect), normText(windPower))
                .filter { it != "--" }
                .joinToString(" ")
                .ifEmpty { "--" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Formatting helpers ------------------------------------------------------

/** Forecast strings may carry the same missing-value sentinels as current data. */
private fun normText(s: String): String =
    if (s.isEmpty() || s == "9999" || s == "-") "--" else s

private fun fmtTemp(s: String): String =
    if (s.isEmpty() || s == "9999" || s == "-") "--" else "$s°"

private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

internal fun dateLabel(date: String): String = try {
    val d = LocalDate.parse(date)
    if (d == LocalDate.now()) "今天" else "%02d-%02d".format(d.monthValue, d.dayOfMonth)
} catch (e: Exception) {
    date
}

private fun weekday(date: String): String = try {
    WEEKDAYS[LocalDate.parse(date).dayOfWeek.value - 1]
} catch (e: Exception) {
    ""
}