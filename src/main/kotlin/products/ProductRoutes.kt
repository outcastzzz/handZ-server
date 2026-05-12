package ru.handz.products

import ru.handz.config.role
import ru.handz.config.userId
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.productRoutes() {
    route("/products") {
        get {
            val p = call.principal<JWTPrincipal>()!!
            call.respond(ProductService.feed(p.userId()))
        }

        get("/mine") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Master") { "master only" }
            call.respond(ProductService.mine(p.userId()))
        }

        get("/favorites") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            call.respond(ProductService.favorites(p.userId()))
        }

        post {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Master") { "master only" }
            val req = call.receive<CreateProductRequest>()
            call.respond(HttpStatusCode.Created, ProductService.create(p.userId(), req))
        }

        delete("/{id}") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Master") { "master only" }
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            ProductService.delete(id, p.userId())
            call.respond(HttpStatusCode.NoContent)
        }

        post("/{id}/favorite") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            ProductService.setFavorite(p.userId(), id, true)
            call.respond(HttpStatusCode.NoContent)
        }

        delete("/{id}/favorite") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val id = call.parameters["id"]?.toLongOrNull() ?: throw IllegalArgumentException("bad id")
            ProductService.setFavorite(p.userId(), id, false)
            call.respond(HttpStatusCode.NoContent)
        }
    }
}