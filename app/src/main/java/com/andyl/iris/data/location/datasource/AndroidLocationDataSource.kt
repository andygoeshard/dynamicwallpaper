package com.andyl.iris.data.location.datasource

import android.annotation.SuppressLint
import android.content.Context
import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.domain.model.GeoLocation
import com.andyl.iris.domain.repository.UserPreferencesRepository
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AndroidLocationDataSource(
    context: Context,
    private val preferencesRepository: UserPreferencesRepository
) {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownLocation(): GeoLocation {
        val location = try {
            suspendCancellableCoroutine<android.location.Location?> { cont ->
                client.lastLocation
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(null) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("LocationDS", "GPS await failed", e)
            null
        }
        return if (location != null) {
            val geo = GeoLocation(location.latitude, location.longitude)
            Log.d("LocationDS", "Ubicación GPS ok: ${geo.latitude}")
            geo
        } else {
            Log.w("LocationDS", "GPS null, buscando en SharedPreferences...")
            preferencesRepository.getLastLocation() ?: GeoLocation(-34.6037, -58.3816)
        }
    }
}