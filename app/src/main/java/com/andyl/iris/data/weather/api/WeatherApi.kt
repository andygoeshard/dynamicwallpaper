package com.andyl.iris.data.weather.api

import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.data.weather.dto.WeatherResponseDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.CancellationException

class WeatherApi(
    private val client: HttpClient
) {
    suspend fun getCurrentWeather(
        latitude: Double,
        longitude: Double
    ): WeatherResponseDto {
        return try {
            val response: HttpResponse = client.get("https://api.open-meteo.com/v1/forecast") {
                parameter("latitude", latitude)
                parameter("longitude", longitude)
                parameter("current_weather", true)
                parameter("daily", "sunrise,sunset")
                parameter("timezone", "auto")
            }
            
            if (response.status.value in 200..299) {
                response.body()
            } else {
                val error = response.body<String>()
                Log.e("IRIS_WEATHER_API", "Error ${response.status.value}: $error")
                WeatherResponseDto()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WEATHER_API", "Failed to fetch weather", e)
            WeatherResponseDto()
        }
    }

    suspend fun getDailyForecast(
        latitude: Double,
        longitude: Double,
        days: Int = 7
    ): WeatherResponseDto {
        return try {
            val response: HttpResponse = client.get("https://api.open-meteo.com/v1/forecast") {
                parameter("latitude", latitude)
                parameter("longitude", longitude)
                parameter("current_weather", true)
                parameter("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
                parameter("forecast_days", days)
                parameter("timezone", "auto")
            }

            if (response.status.value in 200..299) {
                response.body()
            } else {
                val error = response.body<String>()
                Log.e("IRIS_WEATHER_API", "Error ${response.status.value}: $error")
                WeatherResponseDto()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WEATHER_API", "Failed to fetch forecast", e)
            WeatherResponseDto()
        }
    }
}
