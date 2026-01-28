import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// OpenWeatherMap API Response Models

@Serializable
data class WeatherResponse(
    val name: String,
    val main: MainInfo,
    val weather: List<WeatherInfo>,
    val wind: WindInfo,
    val sys: SysInfo
)

@Serializable
data class MainInfo(
    val temp: Double,
    @SerialName("feels_like") val feelsLike: Double,
    val humidity: Int,
    val pressure: Int
)

@Serializable
data class WeatherInfo(
    val main: String,
    val description: String
)

@Serializable
data class WindInfo(
    val speed: Double
)

@Serializable
data class SysInfo(
    val country: String? = null
)

// Forecast Response Models

@Serializable
data class ForecastResponse(
    val city: CityInfo,
    val list: List<ForecastItem>
)

@Serializable
data class CityInfo(
    val name: String,
    val country: String
)

@Serializable
data class ForecastItem(
    @SerialName("dt_txt") val dateTime: String,
    val main: MainInfo,
    val weather: List<WeatherInfo>,
    val wind: WindInfo
)
