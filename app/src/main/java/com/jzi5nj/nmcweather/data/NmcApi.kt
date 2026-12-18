package com.jzi5nj.nmcweather.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Minimal client for the public JSON endpoints of www.nmc.cn
 * (China Meteorological Administration). No API key required.
 *
 * Endpoints:
 *   /rest/province                     -> province list
 *   /rest/province/{provinceCode}      -> city list of a province
 *   /rest/weather?stationid={cityCode} -> current conditions + 7-day forecast
 *
 * Notes:
 * - stationid is the encoded city code (e.g. "Wqsps" for Beijing), NOT a numeric station id.
 * - Requests must carry a browser User-Agent and a Referer from nmc.cn,
 *   otherwise the server returns an empty data payload.
 * - Missing measurements are encoded as 9999 / "-" / "" and normalized to null here.
 */
object NmcApi {

    private const val BASE_URL = "https://www.nmc.cn"
    private const val TIMEOUT_MS = 15_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    class ApiException(message: String) : Exception(message)

    suspend fun provinces(): List<Province> {
        val arr = getJsonArray("/rest/province")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Province(code = o.getString("code"), name = o.getString("name"))
        }
    }

    suspend fun cities(provinceCode: String): List<City> {
        val arr = getJsonArray("/rest/province/$provinceCode")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            City(
                code = o.getString("code"),
                province = o.optString("province"),
                name = o.getString("city"),
            )
        }
    }

    suspend fun weather(cityCode: String): WeatherData {
        val root = getJsonObject("/rest/weather?stationid=$cityCode")
        if (root.optInt("code", -1) != 0) {
            throw ApiException(root.optString("msg", "unknown error"))
        }
        // On invalid stationid the server answers {"code":0,"data":""}
        val data = root.optJSONObject("data")
            ?: throw ApiException("empty data for city code '$cityCode'")
        return parseWeather(data)
    }

    /**
     * National precipitation forecast maps for days 1-7, scraped from the NMC
     * publish pages (the first ER24 product image on each page is that day's
     * map). Re-fetch on every call so newly issued maps show up on refresh.
     */
    suspend fun precipMaps(): List<PrecipMap> = coroutineScope {
        MAP_PAGES.mapIndexed { i, page ->
            async {
                val html = get("/publish/precipitation/$page.html")
                val url = MAP_IMG_RE.find(html)?.value?.substringBefore('?') ?: return@async null
                var hours = (i + 1) * 24
                var date = ""
                // Filename suffix: YYYYMMDDHH + hours*100, e.g. 20261215070002400
                val suffix = url.substringAfterLast('_').substringBefore('.')
                if (suffix.length >= 15) {
                    try {
                        val base = LocalDateTime.parse(suffix.take(10), MAP_TIME_FMT)
                        hours = suffix.substring(10).toInt() / 100
                        date = base.plusHours((hours - 24).toLong()).format(MAP_DATE_FMT)
                    } catch (e: Exception) {
                        // keep the day-index fallback label
                    }
                }
                PrecipMap(day = i + 1, hours = hours, date = date, url = url)
            }
        }.awaitAll().filterNotNull()
    }

    private val MAP_PAGES = listOf("1-day", "2-day", "3-day", "day4", "day5", "day6", "day7")
    private val MAP_IMG_RE = Regex("""https://image\.nmc\.cn/product/[^"'\s<>]*ER24[^"'\s<>]*""")
    private val MAP_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHH")
    private val MAP_DATE_FMT = DateTimeFormatter.ofPattern("MM-dd")

    // ---- Parsing -------------------------------------------------------------
    // Extension point: to surface more weather fields, add them to Models.kt
    // and read them here. Keep all JSON field names confined to this section.

    private fun parseWeather(data: JSONObject): WeatherData {
        val real = data.getJSONObject("real")
        val station = real.getJSONObject("station")
        val w = real.getJSONObject("weather")
        val wind = real.getJSONObject("wind")
        val sun = real.optJSONObject("sunriseSunset")
        val warn = real.optJSONObject("warn")

        val current = CurrentWeather(
            publishTime = real.optString("publish_time"),
            temperature = w.optDoubleOrNull("temperature"),
            feelsLike = w.optDoubleOrNull("feelst"),
            humidity = w.optDoubleOrNull("humidity"),
            rain = w.optDoubleOrNull("rain"),
            windDirect = wind.optStringOrNull("direct"),
            windPower = wind.optStringOrNull("power"),
            windSpeed = wind.optDoubleOrNull("speed"),
            info = w.optStringOrNull("info"),
            infoImg = w.optStringOrNull("img"),
            sunrise = sun?.optStringOrNull("sunrise"),
            sunset = sun?.optStringOrNull("sunset"),
            alert = warn?.optStringOrNull("issuecontent"),
        )

        val predict = data.optJSONObject("predict")
        val details = predict?.optJSONArray("detail") ?: JSONArray()
        val forecast = List(details.length()) { i ->
            val d = details.getJSONObject(i)
            val day = d.getJSONObject("day")
            val night = d.getJSONObject("night")
            val dayWeather = day.getJSONObject("weather")
            val nightWeather = night.getJSONObject("weather")
            val dayWind = day.getJSONObject("wind")
            val nightWind = night.getJSONObject("wind")
            DayForecast(
                date = d.getString("date"),
                dayInfo = dayWeather.optString("info"),
                dayTemp = dayWeather.optString("temperature"),
                dayWindDirect = dayWind.optString("direct"),
                dayWindPower = dayWind.optString("power"),
                dayImg = dayWeather.optString("img"),
                nightInfo = nightWeather.optString("info"),
                nightTemp = nightWeather.optString("temperature"),
                nightWindDirect = nightWind.optString("direct"),
                nightWindPower = nightWind.optString("power"),
                nightImg = nightWeather.optString("img"),
            )
        }

        return WeatherData(
            province = station.optString("province"),
            city = station.optString("city"),
            current = current,
            forecastPublishTime = predict?.optString("publish_time").orEmpty(),
            forecast = forecast,
        )
    }

    /** NMC uses 9999 as the "missing measurement" sentinel. */
    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN() || v == 9999.0) null else v
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        val v = optString(key, "")
        return v.takeIf { it.isNotEmpty() && it != "9999" && it != "-" }
    }

    // ---- HTTP ----------------------------------------------------------------

    private suspend fun getJsonObject(path: String): JSONObject = JSONObject(get(path))

    private suspend fun getJsonArray(path: String): JSONArray = JSONArray(get(path))

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val conn = URL(BASE_URL + path).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Referer", "$BASE_URL/")
            conn.setRequestProperty("Accept", "application/json")
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw ApiException("HTTP $status from $path")
            body
        } finally {
            conn.disconnect()
        }
    }
}
