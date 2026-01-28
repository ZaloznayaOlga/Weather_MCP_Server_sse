import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.sse.*
import io.ktor.sse.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val logger = KotlinLogging.logger {}

class HttpServer(
    private val mcpServer: McpServer,
    private val port: Int = 3001
) {
    private val sessions = ConcurrentHashMap<String, Channel<String>>()

    fun start() {
        logger.info { "Starting MCP Weather Server on http://0.0.0.0:$port" }
        logger.info { "SSE endpoint: GET /sse" }
        logger.info { "Message endpoint: POST /message?sessionId=<id>" }

        embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(CORS) {
                anyHost()
                allowMethod(HttpMethod.Get)
                allowMethod(HttpMethod.Post)
                allowMethod(HttpMethod.Options)
                allowHeader(HttpHeaders.ContentType)
                allowHeader(HttpHeaders.Accept)
                allowHeader(HttpHeaders.CacheControl)
                allowHeader(HttpHeaders.Connection)
                exposeHeader(HttpHeaders.ContentType)
            }
            install(ContentNegotiation) {
                json()
            }
            install(SSE)

            routing {
                sse("/sse") {
                    val sessionId = UUID.randomUUID().toString()
                    val channel = Channel<String>(Channel.UNLIMITED)
                    sessions[sessionId] = channel

                    logger.info { "Client connected: $sessionId" }

                    // MCP SSE format: send endpoint event with full URL
                    // The SDK expects event: endpoint with data containing the POST URL
                    val endpointUrl = "/message?sessionId=$sessionId"
                    send(ServerSentEvent(data = endpointUrl, event = "endpoint"))

                    // Heartbeat job to keep connection alive
                    val heartbeatJob = launch {
                        while (isActive) {
                            delay(25_000) // 25 seconds
                            // SSE comment for keepalive (lines starting with : are comments)
                            send(ServerSentEvent(comments = "heartbeat"))
                        }
                    }

                    try {
                        for (message in channel) {
                            // MCP SDK expects event: message for JSON-RPC responses
                            send(ServerSentEvent(data = message, event = "message"))
                        }
                    } finally {
                        heartbeatJob.cancel()
                        sessions.remove(sessionId)
                        channel.close()
                        logger.info { "Client disconnected: $sessionId" }
                    }
                }

                post("/message") {
                    val sessionId = call.request.queryParameters["sessionId"]
                    if (sessionId == null) {
                        call.respond(HttpStatusCode.BadRequest, "Missing sessionId parameter")
                        return@post
                    }

                    val channel = sessions[sessionId]
                    if (channel == null) {
                        call.respond(HttpStatusCode.NotFound, "Session not found. Connect to /sse first.")
                        return@post
                    }

                    val requestBody = call.receiveText()
                    logger.debug { "Request [$sessionId]: $requestBody" }

                    val response = mcpServer.handleRequest(requestBody)
                    if (response != null) {
                        logger.debug { "Response [$sessionId]: $response" }
                        channel.send(response)
                    }

                    call.respond(HttpStatusCode.Accepted, "Message received")
                }

                get("/health") {
                    call.respondText(
                        """{"status":"ok","sessions":${sessions.size}}""",
                        ContentType.Application.Json
                    )
                }
            }
        }.start(wait = true)
    }

    fun closeSessions() {
        sessions.values.forEach { it.close() }
    }
}
