package ru.handz.auth

import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route

fun Route.authRoutes() {
    route("/auth") {
        post("/register") {
            val req = call.receive<RegisterRequest>()
            call.respond(AuthService.register(req))
        }
        post("/login") {
            val req = call.receive<LoginRequest>()
            call.respond(AuthService.login(req))
        }
    }
}