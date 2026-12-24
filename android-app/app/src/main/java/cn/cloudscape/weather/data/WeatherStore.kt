package cn.cloudscape.weather.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query as RoomQuery
import androidx.room.Room
import androidx.room.RoomDatabase
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.Query as RetrofitQuery

@Entity(tableName = "weather_snapshot")
data class WeatherSnapshot(
    @PrimaryKey val cityId: String,
    val cityName: String,
    val region: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Int,
    val feelsLikeC: Int?,
    val condition: String,
    val humidity: Int?,
    val windSpeed: Double?,
    val uvIndex: Int?,
    val visibilityKm: Double?,
    val pressureHpa: Double?,
    val cloudCover: Int?,
    val airQualityIndex: Int?,
    val primaryPollutant: String?,
    val windDirection: String?,
    val highC: Int?,
    val lowC: Int?,
    val updatedAt: String,
)

@Entity(tableName = "saved_city")
data class SavedCity(
    @PrimaryKey val cityId: String,
    val cityName: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val isPinned: Boolean = false,
)

@Entity(tableName = "forecast_cache")
data class ForecastCache(
    @PrimaryKey val cityId: String,
    val dailyJson: String,
    val hourlyJson: String,
)

@Dao
interface WeatherDao {
    @RoomQuery("SELECT * FROM weather_snapshot WHERE cityId = :cityId LIMIT 1")
    fun observe(cityId: String): Flow<WeatherSnapshot?>

    @RoomQuery("SELECT * FROM weather_snapshot ORDER BY cityName COLLATE NOCASE")
    fun observeAll(): Flow<List<WeatherSnapshot>>

    @RoomQuery("SELECT * FROM weather_snapshot WHERE cityId = :cityId LIMIT 1")
    suspend fun get(cityId: String): WeatherSnapshot?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: WeatherSnapshot)

    @RoomQuery("SELECT * FROM forecast_cache WHERE cityId = :cityId LIMIT 1")
    fun observeForecast(cityId: String): Flow<ForecastCache?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertForecast(forecast: ForecastCache)

}

@Dao
interface CityDao {
    @RoomQuery("SELECT * FROM saved_city ORDER BY isPinned DESC, cityName COLLATE NOCASE")
    fun observeAll(): Flow<List<SavedCity>>

    @RoomQuery("SELECT * FROM saved_city WHERE cityId = :cityId LIMIT 1")
    suspend fun get(cityId: String): SavedCity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(city: SavedCity)

    @RoomQuery("DELETE FROM saved_city WHERE cityId = :cityId AND isPinned = 0")
    suspend fun delete(cityId: String)

    @RoomQuery("DELETE FROM saved_city WHERE isPinned = 0")
    suspend fun deleteAddedCities()

    @RoomQuery("SELECT COUNT(*) FROM saved_city")
    suspend fun count(): Int
}

@Database(entities = [WeatherSnapshot::class, SavedCity::class, ForecastCache::class], version = 3, exportSchema = false)
abstract class WeatherDatabase : RoomDatabase() {
    abstract fun weatherDao(): WeatherDao
    abstract fun cityDao(): CityDao

    companion object {
        @Volatile private var instance: WeatherDatabase? = null

        fun getInstance(context: Context): WeatherDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                WeatherDatabase::class.java,
                "cloudscape-weather.db",
            ).fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}

data class DailyForecast(
    val date: String,
    val condition: String,
    val highC: Int?,
    val lowC: Int?,
    val precipitation: Int?,
    val daySummary: String? = null,
    val nightCondition: String? = null,
    val nightSummary: String? = null,
    val nightPrecipitation: Int? = null,
    val rainAmount: Double? = null,
    val windSpeed: Double? = null,
    val humidity: Int? = null,
    val uvIndex: Int? = null,
    val visibilityKm: Double? = null,
)

data class HourlyForecast(
    val time: String,
    val condition: String,
    val temperatureC: Int?,
    val precipitation: Int?,
    val windSpeed: Double?,
)

data class WeatherOverview(
    val snapshot: WeatherSnapshot,
    val forecast: List<DailyForecast>,
    val hourly: List<HourlyForecast>,
)

class WeatherRepository(private val dao: WeatherDao, private val cityDao: CityDao) {
    fun observe(cityId: String): Flow<WeatherSnapshot?> = dao.observe(cityId)
    fun observeForecast(cityId: String): Flow<ForecastCache?> = dao.observeForecast(cityId)
    fun observeCities(): Flow<List<SavedCity>> = cityDao.observeAll()
    fun observeSnapshots(): Flow<List<WeatherSnapshot>> = dao.observeAll()

    suspend fun ensureDefaultCity() {
        if (cityDao.count() == 0) {
            cityDao.upsert(SavedCity("guangzhou", "广州", "广东", "中国", 23.1167, 113.2530, true))
        }
    }

    suspend fun addCity(place: PlaceSuggestion): SavedCity {
        val latitude = place.geo?.latitude ?: error("地点缺少纬度")
        val longitude = place.geo.longitude ?: error("地点缺少经度")
        val city = SavedCity(
            cityId = place.id?.takeIf(String::isNotBlank) ?: "${latitude}_${longitude}",
            cityName = place.name?.takeIf(String::isNotBlank) ?: "未命名地点",
            region = place.address?.addressRegion.orEmpty(),
            country = place.address?.addressCountry.orEmpty(),
            latitude = latitude,
            longitude = longitude,
        )
        cityDao.upsert(city)
        return city
    }

    suspend fun removeCity(cityId: String) = cityDao.delete(cityId)

    suspend fun removeAddedCities() = cityDao.deleteAddedCities()

    suspend fun refresh(city: SavedCity): WeatherOverview {
        val config = WeatherApi.clientConfig().weatherApi
        val overview = WeatherApi.overview(config, UUID.randomUUID().toString(), city.latitude, city.longitude)
        val weather = overview.responses.firstOrNull()?.weather?.firstOrNull()
            ?: error("天气响应中缺少 weather 数据")
        val current = weather.current ?: error("天气响应中缺少 current 数据")
        val daily = weather.forecast?.days.orEmpty().mapNotNull { day ->
            val detail = day.daily ?: return@mapNotNull null
            DailyForecast(
                date = detail.valid.orEmpty(),
                condition = detail.day?.cap ?: detail.day?.pvdrCap ?: "天气状况未知",
                highC = detail.tempHi?.toInt(),
                lowC = detail.tempLo?.toInt(),
                precipitation = detail.day?.precip,
                daySummary = detail.day?.summary,
                nightCondition = detail.night?.cap ?: detail.night?.pvdrCap,
                nightSummary = detail.night?.summary,
                nightPrecipitation = detail.night?.precip,
                rainAmount = detail.rainAmount,
                windSpeed = listOfNotNull(detail.day?.windSpd, detail.night?.windSpd).maxOrNull(),
                humidity = detail.rh,
                uvIndex = detail.uv,
                visibilityKm = detail.vis,
            )
        }
        val hourly = weather.forecast?.days.orEmpty().flatMap { it.hourly.orEmpty() }.take(24).map { hour ->
            HourlyForecast(
                time = hour.valid.orEmpty(),
                condition = hour.cap ?: hour.pvdrCap ?: "天气",
                temperatureC = hour.temp?.toInt(),
                precipitation = hour.precip,
                windSpeed = hour.windSpd,
            )
        }
        val snapshot = WeatherSnapshot(
            cityId = city.cityId,
            cityName = city.cityName,
            region = city.region,
            latitude = city.latitude,
            longitude = city.longitude,
            temperatureC = current.temp?.toInt() ?: error("天气响应缺少当前温度"),
            feelsLikeC = current.feels?.toInt(),
            condition = current.cap ?: current.pvdrCap ?: "天气状况未知",
            humidity = current.rh,
            windSpeed = current.windSpd,
            uvIndex = current.uv,
            visibilityKm = current.vis,
            pressureHpa = current.baro,
            cloudCover = current.cloudCover,
            airQualityIndex = current.aqi,
            primaryPollutant = current.primaryPollutant,
            windDirection = current.pvdrWindDir ?: current.windDir,
            highC = daily.firstOrNull()?.highC,
            lowC = daily.firstOrNull()?.lowC,
            updatedAt = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()),
        )
        dao.upsert(snapshot)
        val gson = Gson()
        dao.upsertForecast(
            ForecastCache(
                cityId = city.cityId,
                dailyJson = gson.toJson(daily),
                hourlyJson = gson.toJson(hourly),
            ),
        )
        return WeatherOverview(snapshot, daily, hourly)
    }

    fun parseForecast(cache: ForecastCache?): Pair<List<DailyForecast>, List<HourlyForecast>> {
        if (cache == null) return emptyList<DailyForecast>() to emptyList()
        val gson = Gson()
        val dailyType = object : TypeToken<List<DailyForecast>>() {}.type
        val hourlyType = object : TypeToken<List<HourlyForecast>>() {}.type
        return runCatching {
            gson.fromJson<List<DailyForecast>>(cache.dailyJson, dailyType).orEmpty() to
                gson.fromJson<List<HourlyForecast>>(cache.hourlyJson, hourlyType).orEmpty()
        }.getOrDefault(emptyList<DailyForecast>() to emptyList())
    }

    suspend fun searchPlaces(keyword: String): PlacesResponse = WeatherApi.searchPlaces(keyword)
}

data class ResolverResponse(val configs: Map<String, ResolverConfig> = emptyMap())
data class ResolverConfig(val properties: ResolverProperties = ResolverProperties())
data class ResolverProperties(val weatherApi: WeatherApiConfig = WeatherApiConfig())
data class WeatherApiConfig(
    val weatherAccess: String = "",
    val appId: String = "",
    val ocid: String = "msftweather",
    val endpointNonUser: String = "https://assets.msn.cn",
    val path: String = "weather/overview",
)
data class OverviewResponse(val responses: List<OverviewItem> = emptyList())
data class OverviewItem(val weather: List<WeatherBlock> = emptyList())
data class WeatherBlock(val current: CurrentWeather? = null, val forecast: Forecast? = null)
data class Forecast(val days: List<ForecastDay> = emptyList())
data class ForecastDay(val daily: DailyDetail? = null, val hourly: List<HourlyDetail> = emptyList())
data class HourlyDetail(
    val valid: String? = null,
    val cap: String? = null,
    val pvdrCap: String? = null,
    val temp: Double? = null,
    val precip: Int? = null,
    val windSpd: Double? = null,
)
data class DailyDetail(
    val valid: String? = null,
    val tempHi: Double? = null,
    val tempLo: Double? = null,
    val day: DayPart? = null,
    val night: DayPart? = null,
    val rainAmount: Double? = null,
    val rh: Int? = null,
    val uv: Int? = null,
    val vis: Double? = null,
)
data class DayPart(
    val cap: String? = null,
    val pvdrCap: String? = null,
    val precip: Int? = null,
    val summary: String? = null,
    val windSpd: Double? = null,
)
data class CurrentWeather(
    val temp: Double? = null,
    val feels: Double? = null,
    val cap: String? = null,
    val pvdrCap: String? = null,
    val rh: Int? = null,
    val windSpd: Double? = null,
    val uv: Int? = null,
    val vis: Double? = null,
    val baro: Double? = null,
    val cloudCover: Int? = null,
    val aqi: Int? = null,
    val primaryPollutant: String? = null,
    val windDir: String? = null,
    val pvdrWindDir: String? = null,
)
data class PlacesResponse(val value: List<PlaceSuggestion> = emptyList())
data class PlaceSuggestion(
    val id: String? = null,
    val name: String? = null,
    val geo: PlaceCoordinates? = null,
    val address: PlaceAddress? = null,
)
data class PlaceCoordinates(val latitude: Double? = null, val longitude: Double? = null)
data class PlaceAddress(val addressCountry: String? = null, val addressRegion: String? = null, val text: String? = null)
data class ResolvedConfig(val weatherApi: WeatherApiConfig)

object WeatherApi {
    private val client = OkHttpClient.Builder().build()

    suspend fun clientConfig(): ResolvedConfig {
        val response = retrofit("https://assets.msn.cn/").create(ResolverService::class.java).resolveConfig()
        val config = response.configs["WeatherData/default"]?.properties?.weatherApi
            ?: error("Resolver 响应中缺少 WeatherData/default 配置")
        check(config.weatherAccess.isNotBlank() && config.appId.isNotBlank()) { "Resolver 配置缺少 API key 或 appId" }
        return ResolvedConfig(config)
    }

    suspend fun overview(config: WeatherApiConfig, activityId: String, lat: Double, lon: Double): OverviewResponse {
        val path = config.path.trimStart('/').let { if (it.startsWith("service/")) it else "service/$it" }
        return retrofit(config.endpointNonUser.trimEnd('/') + "/").create(WeatherService::class.java).overview(
            path = path,
            apiKey = config.weatherAccess,
            appId = config.appId,
            ocid = config.ocid,
            activityId = activityId,
            lat = lat,
            lon = lon,
        )
    }

    suspend fun searchPlaces(keyword: String): PlacesResponse = retrofit("https://assets.msn.cn/")
        .create(PlacesService::class.java)
        .search(keyword = keyword, activityId = UUID.randomUUID().toString())

    private fun retrofit(baseUrl: String) = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
}

internal interface ResolverService {
    @Headers("Accept: application/json", "Accept-Language: zh-CN,zh;q=0.9,en;q=0.8", "Origin: https://www.msn.cn", "Referer: https://www.msn.cn/zh-cn/weather")
    @GET("resolver/api/resolve/v3/config/")
    suspend fun resolveConfig(
        @RetrofitQuery("expType") expType: String = "AppConfig",
        @RetrofitQuery("expInstance") expInstance: String = "default",
        @RetrofitQuery("apptype") appType: String = "weather",
        @RetrofitQuery("v") version: String = SimpleDateFormat("yyyyMM01.100", Locale.US).format(Date()),
        @RetrofitQuery("targetScope") targetScope: String = """{"audienceMode":"adult","browser":{"browserType":"chrome","version":"131","ismobile":"false"},"deviceFormFactor":"desktop","domain":"www.msn.cn","locale":{"content":{"language":"zh","market":"cn"},"display":{"language":"zh","market":"cn"}},"os":"windows","modes":{"audienceMode":"adult"},"platform":"web","pageType":"weather::weathertoday","pageExperiments":[]}""",
    ): ResolverResponse
}

internal interface WeatherService {
    @Headers("Accept: application/json", "Accept-Language: zh-CN,zh;q=0.9,en;q=0.8", "Origin: https://www.msn.cn", "Referer: https://www.msn.cn/zh-cn/weather")
    @GET("{path}")
    suspend fun overview(
        @Path(value = "path", encoded = true) path: String,
        @RetrofitQuery("apikey") apiKey: String,
        @RetrofitQuery("activityId") activityId: String,
        @RetrofitQuery("ocid") ocid: String,
        @RetrofitQuery("appId") appId: String,
        @RetrofitQuery("wrapodata") wrapOData: Boolean = false,
        @RetrofitQuery("cuthour") cutHour: Boolean = true,
        @RetrofitQuery("days") days: Int = 10,
        @RetrofitQuery("market") market: String = "zh-cn",
        @RetrofitQuery("locale") locale: String = "zh-cn",
        @RetrofitQuery("cm") contentMarket: String = "zh-cn",
        @RetrofitQuery("it") interfaceType: String = "web",
        @RetrofitQuery("user") user: String = "m-1",
        @RetrofitQuery("scn") scenario: String = "ANON",
        @RetrofitQuery("lifeDays") lifeDays: Int = 2,
        @RetrofitQuery("lifeModes") lifeModes: Int = 18,
        @RetrofitQuery("insights") insights: Int = 65536,
        @RetrofitQuery("startDate") startDate: Int = -1,
        @RetrofitQuery("endDate") endDate: String = "+9",
        @RetrofitQuery("region") region: String = "cn",
        @RetrofitQuery("source") source: String = "weather_csr",
        @RetrofitQuery("lat") lat: Double,
        @RetrofitQuery("lon") lon: Double,
    ): OverviewResponse
}

internal interface PlacesService {
    @Headers("Accept: application/json", "Accept-Language: zh-CN,zh;q=0.9,en;q=0.8", "Origin: https://www.msn.cn", "Referer: https://www.msn.cn/zh-cn/weather")
    @GET("service/weather/api/v6/Places/AutoSuggest")
    suspend fun search(
        @RetrofitQuery("appid") appId: String = "EDEC3CB74CF190BBBE26DF7938F3D961E925F593",
        @RetrofitQuery("count") count: Int = 8,
        @RetrofitQuery("q") keyword: String,
        @RetrofitQuery("localcircularview") localCircularView: String = "23.1167,113.2530,100",
        @RetrofitQuery("setmkt") market: String = "zh-cn",
        @RetrofitQuery("setlang") language: String = "zh-cn",
        @RetrofitQuery("types") types: String = "Place,Address,Business",
        @RetrofitQuery("abbrtext") abbreviatedText: Int = 1,
        @RetrofitQuery("structuredaddress") structuredAddress: Boolean = true,
        @RetrofitQuery("strucaddrread") structuredAddressRead: Int = 1,
        @RetrofitQuery("activityId") activityId: String,
    ): PlacesResponse
}
