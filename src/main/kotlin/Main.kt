import java.io.File
import java.util.Properties

fun main() {
    val apiKey = loadApiKey()
    val weatherService = WeatherService(apiKey)
    val mcpServer = McpServer(weatherService)
    val httpServer = HttpServer(mcpServer)

    Runtime.getRuntime().addShutdownHook(Thread {
        weatherService.close()
        httpServer.closeSessions()
    })
    httpServer.start()
}

private fun loadApiKey(): String {
    // Priority 1: local.properties file
    val localPropertiesFile = File("local.properties")
    if (localPropertiesFile.exists()) {
        val properties = Properties()
        localPropertiesFile.inputStream().use { properties.load(it) }
        properties.getProperty("OPEN_WEATHER_MAP_API_KEY")?.let { return it }
    }

    // Priority 2: environment variable
    System.getenv("OPEN_WEATHER_MAP_API_KEY")?.let { return it }

    error("API key not found. Set OPEN_WEATHER_MAP_API_KEY in local.properties or environment variable.")
}
