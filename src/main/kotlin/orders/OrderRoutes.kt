package ru.handz.orders

import ru.handz.config.role
import ru.handz.config.userId
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.handz.response.ResponseService

fun Route.orderRoutes() {
    route("/orders") {
        get("/mine") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            call.respond(OrderService.mine(p.userId()))
        }

        get("/feed") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Master") { "master only" }
            call.respond(OrderService.feedForMaster(p.userId()))
        }

        post {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val req = call.receive<CreateOrderRequest>()
            call.respond(HttpStatusCode.Created, OrderService.create(p.userId(), req))
        }

        patch("/{id}") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            val req = call.receive<UpdateOrderRequest>()
            call.respond(OrderService.update(id, p.userId(), req))
        }

        delete("/{id}") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            OrderService.delete(id, p.userId())
            call.respond(HttpStatusCode.NoContent)
        }

        post("/{id}/respond") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Master") { "master only" }
            val orderId = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            val resp = ResponseService.respond(orderId, p.userId())
            // Возвращаем chatId как раньше (клиент уже умеет это парсить)
            call.respond(mapOf("chatId" to resp.chatId))
        }

        get("/{id}/responses") {
            val p = call.principal<JWTPrincipal>()!!
            val orderId = call.parameters["id"]?.toLongOrNull()
                ?: throw IllegalArgumentException("bad id")
            call.respond(OrderService.listResponses(orderId, p.userId()))
        }
    }
}