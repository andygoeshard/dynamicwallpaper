package com.andyl.iris.data.time.datasource

import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.domain.model.TimeOfDay
import java.time.LocalTime

class TimeOfDayDataSource(
) {
    fun getTimeOfDay(): TimeOfDay {
        val hour = LocalTime.now().hour
        Log.d("TimeDataSource", "Hora actual detectada: $hour")

        return when (hour) {
            in 6..8 -> TimeOfDay.DAWN
            in 9..17 -> TimeOfDay.DAY
            in 18..20 -> TimeOfDay.DUSK
            else -> TimeOfDay.NIGHT
        }
    }

}
