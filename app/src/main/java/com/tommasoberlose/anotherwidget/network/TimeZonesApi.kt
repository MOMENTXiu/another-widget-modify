package com.tommasoberlose.anotherwidget.network

import android.content.Context
import com.chibatching.kotpref.Kotpref
import com.haroldadmin.cnradapter.NetworkResponse
import com.haroldadmin.cnradapter.NetworkResponseAdapterFactory
import com.tommasoberlose.anotherwidget.helpers.DebugLogger
import com.tommasoberlose.anotherwidget.network.api.ApiServices
import kotlinx.coroutines.CancellationException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class TimeZonesApi(val context: Context) {
    suspend fun getTimeZone(lat: String, long: String): String? {
        Kotpref.init(context)
        var id: String? = null

        val response = try {
            httpsService.getTimeZone(lat, long)
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DebugLogger.w("TimeZonesApi", "HTTPS timezone request failed: ${ex.javaClass.simpleName}")
            return null
        }

        when (response) {
            is NetworkResponse.Success -> {
                try {
                    id = response.body["timezoneId"] as? String
                } catch (ex: Exception) {
                    DebugLogger.w("TimeZonesApi", "Failed to parse timezoneId: ${ex.javaClass.simpleName}")
                }
            }
            else -> DebugLogger.d("TimeZonesApi", "Timezone request did not succeed")
        }

        return id
    }

    companion object {
        private const val SECURE_GEONAMES_BASE_URL = "https://secure.geonames.org/"

        private val httpsService: ApiServices.TimeZonesService by lazy {
            Retrofit.Builder()
                .baseUrl(SECURE_GEONAMES_BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .addCallAdapterFactory(NetworkResponseAdapterFactory())
                .build()
                .create(ApiServices.TimeZonesService::class.java)
        }
    }
}