# Weather MCP Server

MCP-сервер для получения данных о погоде через [OpenWeatherMap API](https://openweathermap.org/api).

Работает через SSE по протоколу [Model Context Protocol](https://modelcontextprotocol.io/).

## Требования

- JDK 21+
- API ключ OpenWeatherMap

## Настройка

Создайте файл `local.properties` в корне проекта:

```properties
OPEN_WEATHER_MAP_API_KEY=your_api_key_here
```

Или установите переменную окружения `OPEN_WEATHER_MAP_API_KEY`.

## Запуск

```bash
./gradlew run
```

Сервер запустится на `http://localhost:3001`.

## Endpoints

| Endpoint | Метод | Описание |
|----------|-------|----------|
| `/sse` | GET | SSE-подключение для MCP-клиента |
| `/message?sessionId=<id>` | POST | Отправка JSON-RPC сообщений |
| `/health` | GET | Проверка состояния сервера |

## MCP Tools

### get_current_weather

Получение текущей погоды для города.

**Параметры:**
- `city` (обязательный) - название города (например, "Moscow" или "London,UK")
- `units` (опциональный) - единицы измерения: `metric` (Цельсий), `imperial` (Фаренгейт), `standard` (Кельвин). По умолчанию: `metric`

### get_weather_forecast

Получение прогноза погоды на несколько дней.

**Параметры:**
- `city` (обязательный) - название города
- `days` (опциональный) - количество дней прогноза (1-5). По умолчанию: 3
- `units` (опциональный) - единицы измерения. По умолчанию: `metric`

## Подключение к Claude Desktop

Добавьте в конфигурацию Claude Desktop (`claude_desktop_config.json`):

```json
{
  "mcpServers": {
    "weather": {
      "command": "curl",
      "args": ["-N", "http://localhost:3001/sse"]
    }
  }
}
```

Или используйте SSE-транспорт напрямую с URL `http://localhost:3001/sse`.

## Технологии

- Kotlin
- Ktor (HTTP-сервер и клиент)
- kotlinx.serialization
- MCP Protocol (JSON-RPC 2.0 over SSE)

## Автор

Ольга Залозная

## Лицензия

Проект создан для образовательных целей.