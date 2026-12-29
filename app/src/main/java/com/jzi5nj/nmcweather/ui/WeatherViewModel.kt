package com.jzi5nj.nmcweather.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jzi5nj.nmcweather.R
import com.jzi5nj.nmcweather.data.City
import com.jzi5nj.nmcweather.data.NmcApi
import com.jzi5nj.nmcweather.data.PrecipMap
import com.jzi5nj.nmcweather.data.Province
import com.jzi5nj.nmcweather.data.WeatherData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface UiState {
    data object Loading : UiState
    data class Success(val weather: WeatherData) : UiState
    data class Error(val message: String) : UiState
}

/** State of the province -> city picker dialog. */
data class CityPickerState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val provinces: List<Province> = emptyList(),
    val selectedProvince: Province? = null,
    val cities: List<City> = emptyList(),
    val error: String? = null,
    /** true = opened via "+": picking adds a favorite instead of switching. */
    val addMode: Boolean = false,
)

/** A user-favorited city (code + display name); icon resolved from the catalog. */
data class FavCity(val code: String, val name: String)

/** State of the national precipitation forecast maps dialog. */
data class MapsState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val maps: List<PrecipMap> = emptyList(),
    val error: String? = null,
)

class WeatherViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _picker = MutableStateFlow(CityPickerState())
    val picker: StateFlow<CityPickerState> = _picker.asStateFlow()

    private val _maps = MutableStateFlow(MapsState())
    val maps: StateFlow<MapsState> = _maps.asStateFlow()

    private var citiesJob: Job? = null

    private var cityCode: String =
        prefs.getString(KEY_CITY_CODE, DEFAULT_CITY_CODE) ?: DEFAULT_CITY_CODE

    private val _currentCity = MutableStateFlow(cityCode)
    val currentCity: StateFlow<String> = _currentCity.asStateFlow()

    private val _favorites = MutableStateFlow(loadFavs())
    val favorites: StateFlow<List<FavCity>> = _favorites.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            _uiState.value = try {
                UiState.Success(NmcApi.weather(cityCode))
            } catch (e: Exception) {
                UiState.Error(e.message ?: "network error")
            }
        }
    }

    /** Switch city and persist the choice. Never touches favorites. */
    fun selectCity(code: String) {
        cityCode = code
        _currentCity.value = code
        prefs.edit().putString(KEY_CITY_CODE, code).apply()
        closeCityPicker()
        refresh()
    }

    /** Picker result: add-mode favorites the city, otherwise switches to it. */
    fun onPickerCity(code: String, name: String) {
        if (_picker.value.addMode) {
            addFavorite(code, name)
            closeCityPicker()
        } else {
            selectCity(code)
        }
    }

    // ---- Favorite cities (user-managed) ---------------------------------------

    fun addFavorite(code: String, name: String) {
        if (_favorites.value.none { it.code == code }) {
            _favorites.value = _favorites.value + FavCity(code, name)
            saveFavs()
        }
    }

    fun removeFavorite(code: String) {
        _favorites.value = _favorites.value.filterNot { it.code == code }
        saveFavs()
    }

    /** Persisted favorites; first launch seeds from the build-time city set. */
    private fun loadFavs(): List<FavCity> {
        val raw = prefs.getString(KEY_FAVS, null)
        if (raw != null) {
            try {
                val arr = JSONArray(raw)
                return List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    FavCity(o.getString("code"), o.getString("name"))
                }
            } catch (e: Exception) {
                // fall through to seed on corrupt storage
            }
        }
        // Fixed initial seed; users add/remove favorites themselves afterwards.
        return listOf("nanjing", "dezhou").mapNotNull { k ->
            CITY_CATALOG.find { it.key == k }?.let { FavCity(it.code, it.name) }
        }
    }

    private fun saveFavs() {
        val arr = JSONArray()
        for (f in _favorites.value) {
            arr.put(JSONObject().put("code", f.code).put("name", f.name))
        }
        prefs.edit().putString(KEY_FAVS, arr.toString()).apply()
    }

    // ---- City picker ---------------------------------------------------------

    fun openCityPicker(addMode: Boolean = false) {
        _picker.value = CityPickerState(visible = true, loading = true, addMode = addMode)
        viewModelScope.launch {
            _picker.value = try {
                _picker.value.copy(provinces = NmcApi.provinces(), loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _picker.value.copy(loading = false, error = e.message ?: "network error")
            }
        }
    }

    fun selectProvince(province: Province) {
        // Cancel any in-flight city load so rapid province switching cannot
        // overwrite the list with a stale response.
        citiesJob?.cancel()
        _picker.value = _picker.value.copy(
            selectedProvince = province,
            cities = emptyList(),
            loading = true,
            error = null,
        )
        citiesJob = viewModelScope.launch {
            _picker.value = try {
                _picker.value.copy(cities = NmcApi.cities(province.code), loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _picker.value.copy(loading = false, error = e.message ?: "network error")
            }
        }
    }

    fun closeCityPicker() {
        citiesJob?.cancel()
        _picker.value = CityPickerState()
    }

    // ---- Precipitation forecast maps -----------------------------------------

    /** Always re-fetches so newly issued maps show up (refreshable). */
    fun openMaps() {
        _maps.value = MapsState(visible = true, loading = true)
        viewModelScope.launch {
            _maps.value = try {
                _maps.value.copy(maps = NmcApi.precipMaps(), loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _maps.value.copy(loading = false, error = e.message ?: "network error")
            }
        }
    }

    fun closeMaps() {
        _maps.value = MapsState()
    }

    companion object {
        const val DEFAULT_CITY_CODE = "CxOWZ" // Nanjing
        private const val PREFS_NAME = "nmc_weather"
        private const val KEY_CITY_CODE = "city_code"
        private const val KEY_FAVS = "fav_cities"

        /** Quick-switch city catalog: key, code, label, local-specialty icon. */
        data class QuickCity(val key: String, val code: String, val name: String, val iconRes: Int)

        val CITY_CATALOG = listOf(
            QuickCity("nanjing", "CxOWZ", "南京", R.drawable.ic_city_duck),    // osmanthus duck
            QuickCity("dezhou", "polCM", "德州", R.drawable.ic_city_chicken),  // braised chicken
            QuickCity("huzhou", "quMLV", "湖州", R.drawable.ic_city_zongzi),   // zongzi
            QuickCity("jining", "Jmcsg", "济宁", R.drawable.ic_city_scroll),   // Confucian scroll
        )

    }
}