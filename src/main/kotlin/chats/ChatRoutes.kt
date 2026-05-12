package ru.handz.chats

import ru.handz.config.userId
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.chatRoutes() {
    route("/chats") {
        get {
            val p = call.principal<JWTPrincipal>()!!
            call.respond(ChatService.list(p.userId()))
        }

        post("/with/{userId}") {
            val p = call.principal<JWTPrincipal>()!!
            val other = call.parameters["userId"]?.toLongOrNull() ?: throw IllegalArgumentException("bad userId")
            val chatId = ChatService.getOrCreateChat(p.userId(), other)
            call.respond(mapOf("chatId" to chatId))
        }

        get("/{id}/messages") {
            val p = call.principal<JWTPrincipal>()!!
            val chatId = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            val afterId = call.request.queryParameters["afterId"]?.toLongOrNull()
            call.respond(ChatService.poll(chatId, p.userId(), afterId))
        }

        post("/{id}/messages") {
            val p = call.principal<JWTPrincipal>()!!
            val chatId = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            val req = call.receive<SendMessageRequest>()
            call.respond(HttpStatusCode.Created, ChatService.send(chatId, p.userId(), req.text))
        }
    }
}