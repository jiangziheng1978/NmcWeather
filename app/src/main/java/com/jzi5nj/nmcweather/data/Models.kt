package com.jzi5nj.nmcweather.data

/** Province entry from /rest/province, e.g. Province("ABJ", "北京市"). */
data class Province(
    val code: String,
    val name: String,
)

/** City entry from /rest/province/{code}. [code] is the stationid used by /rest/weather. */
data class City(
    val code: String,
    val province: String,
    val name: String,
)

/**
 * Current conditions. A null field means the station reported a missing value
 * (NMC encodes missing data as 9999 / "-" / empty string).
 */
data class CurrentWeather(
    val publishTime: String,
    val temperature: Double?,
    val feelsLike: Double?,
    val humidity: Double?,
    val rain: Double?,
    val windDirect: String?,
    val windPower: String?,
    val windSpeed: Double?,
    val info: String?,
    /** NMC weather icon code, e.g. "0" clear, "7" light rain (no zero padding). */
    val infoImg: String?,
    val sunrise: String?,
    val sunset: String?,
    val alert: String?,
)

/** One day of the 7-day forecast. Temperatures stay as strings: NMC may send "9999" or ranges. */
data class DayForecast(
    val date: String,
    val dayInfo: String,
    val dayTemp: String,
    val dayWindDirect: String,
    val dayWindPower: String,
    val dayImg: String,
    val nightInfo: String,
    val nightTemp: String,
    val nightWindDirect: String,
    val nightWindPower: String,
    val nightImg: String,
)

/** One national precipitation forecast map (24h..168h) from the NMC publish pages. */
data class PrecipMap(
    val day: Int,
    val hours: Int,
    val date: String,
    val url: String,
)

/**
 * Full payload of /rest/weather. The forecast is parsed but not yet shown in the UI;
 * add screens/sections on top of it as needed.
 */
data class WeatherData(
    val province: String,
    val city: String,
    val current: CurrentWeather,
    val forecastPublishTime: String,
    val forecast: List<DayForecast>,
)
