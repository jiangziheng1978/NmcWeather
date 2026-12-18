package com.jzi5nj.nmcweather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jzi5nj.nmcweather.ui.NmcWeatherTheme
import com.jzi5nj.nmcweather.ui.WeatherScreen
import com.jzi5nj.nmcweather.ui.WeatherViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NmcWeatherTheme {
                val viewModel: WeatherViewModel = viewModel()
                WeatherScreen(viewModel)
            }
        }
    }
}
