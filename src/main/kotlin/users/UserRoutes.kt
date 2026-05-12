package ru.handz.users

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import ru.handz.auth.AuthService
import ru.handz.config.role
import ru.handz.config.userId

fun Route.userRoutes() {
    get("/me") {
        val principal = call.principal<JWTPrincipal>()!!
        call.respond(AuthService.loadUser(principal.userId()))
    }
}

fun Route.publicUserRoutes() {
    route("/users") {
        get("/{id}") {
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            call.respond(UserService.getPublic(id))
        }

        get("/{id}/reviews") {
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            call.respond(UserService.listReviews(id))
        }

        post("/{id}/reviews") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val masterId = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            val req = call.receive<CreateReviewRequest>()
            call.respond(HttpStatusCode.Created, UserService.createReview(masterId, p.userId(), req))
        }
    }
}