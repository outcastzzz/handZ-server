package ru.handz.purchases

import ru.handz.config.role
import ru.handz.config.userId
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.purchaseRoutes() {
    route("/purchases") {
        get("/mine") {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            call.respond(PurchaseService.listMine(p.userId()))
        }
        post {
            val p = call.principal<JWTPrincipal>()!!
            require(p.role() == "Buyer") { "buyer only" }
            val req = call.receive<CreatePurchaseRequest>()
            call.respond(HttpStatusCode.Created, PurchaseService.create(p.userId(), req))
        }
    }
}