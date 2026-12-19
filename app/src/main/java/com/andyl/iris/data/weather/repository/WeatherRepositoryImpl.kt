package com.andyl.iris.data.weather.repository

import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.data.weather.api.WeatherApi
import com.andyl.iris.domain.mapper.toDomain
import com.andyl.iris.domain.mapper.weatherCodeToWeather
import com.andyl.iris.domain.model.DailyForecast
import com.andyl.iris.domain.model.GeoLocation
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.domain.repository.WeatherInfo
import com.andyl.iris.domain.repository.WeatherRepository
import kotlinx.coroutines.CancellationException

class WeatherRepositoryImpl(
    private val api: WeatherApi
) : WeatherRepository {

    override suspend fun getCurrentWeather(
        location: GeoLocation
    ): WeatherInfo {
        return try {
            Log.d("IRIS_WEATHER", "Fetching weather for Lat: ${location.latitude}, Lon: ${location.longitude}")
            val response = api.getCurrentWeather(
                latitude = location.latitude,
                longitude = location.longitude
            )

            val current = response.currentWeather
            if (current == null) {
                Log.w("IRIS_WEATHER", "Weather response empty, throwing to allow fallback")
                throw IllegalStateException("Empty weather response")
            }

            val domainWeather = current.toDomain()
            val sunrise = response.daily?.sunrise?.firstOrNull()
            val sunset = response.daily?.sunset?.firstOrNull()

            Log.d("IRIS_WEATHER", "✅ Weather fetched: ${domainWeather.javaClass.simpleName}, Sunrise: $sunrise, Sunset: $sunset, Temp: ${current.temperature}")
            
            WeatherInfo(
                weather = domainWeather,
                sunrise = sunrise,
                sunset = sunset,
                temperature = current.temperature
            )
        } catch (e: Exception) {
            Log.e("IRIS_WEATHER", "❌ Failed to fetch weather", e)
            throw e
        }
    }

    override suspend fun getDailyForecast(
        location: GeoLocation,
        days: Int
    ): List<DailyForecast> {
        return try {
            Log.d("IRIS_WEATHER", "Fetching ${days}-day forecast for Lat: ${location.latitude}, Lon: ${location.longitude}")
            val response = api.getDailyForecast(
                latitude = location.latitude,
                longitude = location.longitude,
                days = days
            )

            val daily = response.daily ?: return emptyList()
            val times = daily.time.orEmpty()

            times.mapIndexed { index, date ->
                DailyForecast(
                    date = date,
                    weather = daily.weatherCode?.getOrNull(index)?.let { weatherCodeToWeather(it) }
                        ?: Weather.Cloudy,
                    tempMax = daily.temperatureMax?.getOrNull(index),
                    tempMin = daily.temperatureMin?.getOrNull(index),
                    precipitationProbability = daily.precipitationProbabilityMax?.getOrNull(index)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("IRIS_WEATHER", "❌ Failed to fetch forecast", e)
            emptyList()
        }
    }
}
