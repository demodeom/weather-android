package cn.cloudscape.weather.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cn.cloudscape.weather.data.WeatherDatabase
import cn.cloudscape.weather.data.WeatherRepository
import cn.cloudscape.weather.widget.WeatherWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class WeatherRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val database = WeatherDatabase.getInstance(applicationContext)
        val repository = WeatherRepository(database.weatherDao(), database.cityDao())
        database.cityDao().observeAll().first().forEach { city -> repository.refresh(city) }
        WeatherWidget().updateAll(applicationContext)
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Result.retry()
    }

    companion object {
        const val UNIQUE_WORK = "weather-periodic-refresh"
    }
}
