package ru.handz

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import ru.handz.auth.authRoutes
import ru.handz.chats.chatRoutes
import ru.handz.config.DatabaseFactory
import ru.handz.config.configureSecurity
import ru.handz.orders.orderRoutes
import ru.handz.products.productRoutes
import ru.handz.purchases.purchaseRoutes
import ru.handz.users.publicUserRoutes
import ru.handz.users.userRoutes

fun main(args: Array<String>) = EngineMain.main(args)

fun Application.module() {
    DatabaseFactory.init(environment.config)

    install(ContentNegotiation) {
        json(Json {
            prettyPrint = false
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }

    install(CallLogging)

    install(CORS) {
        anyHost()
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        allowMethod(HttpMethod.Get); allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Patch); allowMethod(HttpMethod.Delete)
    }

    configureSecurity(environment.config)

    install(StatusPages) {
        exception<IllegalArgumentException> { call, e ->
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to (e.message ?: "bad request")))
        }
        exception<NoSuchElementException> { call, _ ->
            call.respond(HttpStatusCode.NotFound, mapOf("error" to "not found"))
        }
        exception<Throwable> { call, e ->
            call.application.log.error("Unhandled", e)
            call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "internal"))
        }
    }

    routing {
        get("/health") { call.respondText("ok") }
        authRoutes()
        authenticate("auth-jwt") {
            userRoutes()
            productRoutes()
            orderRoutes()
            chatRoutes()
            publicUserRoutes()
            purchaseRoutes()
        }
    }
}