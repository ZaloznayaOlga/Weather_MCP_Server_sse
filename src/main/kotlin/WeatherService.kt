import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json

class WeatherService(private val apiKey: String) {
    private val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    private val baseUrl = "https://api.openweathermap.org/data/2.5"

    suspend fun getCurrentWeather(city: String, units: String = "metric"): WeatherResponse {
        return client.get("$baseUrl/weather") {
            parameter("q", city)
            parameter("appid", apiKey)
            parameter("units", units)
        }.body()
    }

    suspend fun getForecast(city: String, days: Int = 5, units: String = "metric"): ForecastResponse {
        val response: ForecastResponse = client.get("$baseUrl/forecast") {
            parameter("q", city)
            parameter("appid", apiKey)
            parameter("units", units)
            parameter("cnt", days * 8) // API returns 3-hour intervals, 8 per day
        }.body()
        return response
    }

    fun close() {
        client.close()
    }
}
