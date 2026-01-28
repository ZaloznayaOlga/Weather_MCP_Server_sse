import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

class McpServer(private val weatherService: WeatherService) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun handleRequest(request: String): String? {
        val jsonRequest = json.parseToJsonElement(request).jsonObject
        val method = jsonRequest["method"]?.jsonPrimitive?.content
        val id = jsonRequest["id"]

        return when (method) {
            "initialize" -> handleInitialize(id)
            "notifications/initialized" -> null // No response needed
            "tools/list" -> handleToolsList(id)
            "tools/call" -> handleToolsCall(jsonRequest, id)
            else -> createErrorResponse(id, -32601, "Method not found: $method")
        }
    }

    private fun handleInitialize(id: JsonElement?): String {
        val result = buildJsonObject {
            put("protocolVersion", "2024-11-05")
            putJsonObject("capabilities") {
                putJsonObject("tools") {}
            }
            putJsonObject("serverInfo") {
                put("name", "weather-server")
                put("version", "1.0.0")
            }
        }
        return createResponse(id, result)
    }

    private fun handleToolsList(id: JsonElement?): String {
        val tools = buildJsonArray {
            addJsonObject {
                put("name", "get_current_weather")
                put("description", "Get current weather conditions for a city")
                putJsonObject("inputSchema") {
                    put("type", "object")
                    putJsonObject("properties") {
                        putJsonObject("city") {
                            put("type", "string")
                            put("description", "City name (e.g., 'London' or 'London,UK')")
                        }
                        putJsonObject("units") {
                            put("type", "string")
                            put("description", "Temperature units: 'metric' (Celsius), 'imperial' (Fahrenheit), or 'standard' (Kelvin)")
                            put("default", "metric")
                        }
                    }
                    putJsonArray("required") { add("city") }
                }
            }
            addJsonObject {
                put("name", "get_weather_forecast")
                put("description", "Get a multi-day weather forecast for a city")
                putJsonObject("inputSchema") {
                    put("type", "object")
                    putJsonObject("properties") {
                        putJsonObject("city") {
                            put("type", "string")
                            put("description", "City name (e.g., 'London' or 'London,UK')")
                        }
                        putJsonObject("days") {
                            put("type", "integer")
                            put("description", "Number of days for forecast (1-5)")
                            put("default", 3)
                        }
                        putJsonObject("units") {
                            put("type", "string")
                            put("description", "Temperature units: 'metric' (Celsius), 'imperial' (Fahrenheit), or 'standard' (Kelvin)")
                            put("default", "metric")
                        }
                    }
                    putJsonArray("required") { add("city") }
                }
            }
        }

        val result = buildJsonObject {
            put("tools", tools)
        }
        return createResponse(id, result)
    }

    private suspend fun handleToolsCall(request: JsonObject, id: JsonElement?): String {
        val params = request["params"]?.jsonObject
        val toolName = params?.get("name")?.jsonPrimitive?.content
        val arguments = params?.get("arguments")?.jsonObject

        return when (toolName) {
            "get_current_weather" -> callGetCurrentWeather(arguments, id)
            "get_weather_forecast" -> callGetWeatherForecast(arguments, id)
            else -> createErrorResponse(id, -32602, "Unknown tool: $toolName")
        }
    }

    private suspend fun callGetCurrentWeather(arguments: JsonObject?, id: JsonElement?): String {
        val city = arguments?.get("city")?.jsonPrimitive?.content
            ?: return createToolError(id, "Missing required parameter: city")
        val units = arguments["units"]?.jsonPrimitive?.content ?: "metric"

        return try {
            val weather = weatherService.getCurrentWeather(city, units)
            val unitSymbol = when (units) {
                "imperial" -> "°F"
                "standard" -> "K"
                else -> "°C"
            }
            val speedUnit = if (units == "imperial") "mph" else "m/s"

            val text = buildString {
                appendLine("Weather in ${weather.name}, ${weather.sys.country ?: ""}:")
                appendLine("  Temperature: ${weather.main.temp}$unitSymbol (feels like ${weather.main.feelsLike}$unitSymbol)")
                appendLine("  Conditions: ${weather.weather.firstOrNull()?.description ?: "N/A"}")
                appendLine("  Humidity: ${weather.main.humidity}%")
                appendLine("  Wind: ${weather.wind.speed} $speedUnit")
                appendLine("  Pressure: ${weather.main.pressure} hPa")
            }
            createToolResult(id, text)
        } catch (e: Exception) {
            createToolError(id, "Failed to get weather: ${e.message}")
        }
    }

    private suspend fun callGetWeatherForecast(arguments: JsonObject?, id: JsonElement?): String {
        val city = arguments?.get("city")?.jsonPrimitive?.content
            ?: return createToolError(id, "Missing required parameter: city")
        val days = arguments["days"]?.jsonPrimitive?.intOrNull ?: 3
        val units = arguments["units"]?.jsonPrimitive?.content ?: "metric"

        return try {
            val forecast = weatherService.getForecast(city, days.coerceIn(1, 5), units)
            val unitSymbol = when (units) {
                "imperial" -> "°F"
                "standard" -> "K"
                else -> "°C"
            }

            val text = buildString {
                appendLine("Weather forecast for ${forecast.city.name}, ${forecast.city.country}:")
                appendLine()

                // Group by date and show one entry per day (noon if available)
                val dailyForecasts = forecast.list
                    .groupBy { it.dateTime.substringBefore(" ") }
                    .entries
                    .take(days)

                for ((date, items) in dailyForecasts) {
                    val midday = items.find { "12:00" in it.dateTime } ?: items.first()
                    appendLine("$date:")
                    appendLine("  Temperature: ${midday.main.temp}$unitSymbol (feels like ${midday.main.feelsLike}$unitSymbol)")
                    appendLine("  Conditions: ${midday.weather.firstOrNull()?.description ?: "N/A"}")
                    appendLine("  Humidity: ${midday.main.humidity}%")
                    appendLine()
                }
            }
            createToolResult(id, text)
        } catch (e: Exception) {
            createToolError(id, "Failed to get forecast: ${e.message}")
        }
    }

    private fun createResponse(id: JsonElement?, result: JsonElement): String {
        val response = buildJsonObject {
            put("jsonrpc", "2.0")
            id?.let { put("id", it) }
            put("result", result)
        }
        return json.encodeToString(response)
    }

    private fun createErrorResponse(id: JsonElement?, code: Int, message: String): String {
        val response = buildJsonObject {
            put("jsonrpc", "2.0")
            id?.let { put("id", it) }
            putJsonObject("error") {
                put("code", code)
                put("message", message)
            }
        }
        return json.encodeToString(response)
    }

    private fun createToolResult(id: JsonElement?, text: String): String {
        val result = buildJsonObject {
            putJsonArray("content") {
                addJsonObject {
                    put("type", "text")
                    put("text", text)
                }
            }
        }
        return createResponse(id, result)
    }

    private fun createToolError(id: JsonElement?, message: String): String {
        val result = buildJsonObject {
            putJsonArray("content") {
                addJsonObject {
                    put("type", "text")
                    put("text", "Error: $message")
                }
            }
            put("isError", true)
        }
        return createResponse(id, result)
    }
}
