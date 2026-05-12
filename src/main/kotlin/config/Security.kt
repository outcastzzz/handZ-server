package ru.handz.config

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.config.ApplicationConfig
import java.sql.Date

data class JwtConfig(
    val secret: String,
    val issuer: String,
    val audience: String,
    val realm: String,
    val expirationDays: Long
) {
    private val algorithm = Algorithm.HMAC256(secret)
    val verifier: JWTVerifier = JWT.require(algorithm).withAudience(audience).withIssuer(issuer).build()

    fun makeToken(userId: Long, role: String): String =
        JWT.create()
            .withAudience(audience).withIssuer(issuer)
            .withClaim("uid", userId)
            .withClaim("role", role)
            .withExpiresAt(Date(System.currentTimeMillis() + expirationDays * 86_400_000))
            .sign(algorithm)
}

lateinit var jwt: JwtConfig
    private set

fun Application.configureSecurity(config: ApplicationConfig) {
    jwt = JwtConfig(
        secret = config.property("jwt.secret").getString(),
        issuer = config.property("jwt.issuer").getString(),
        audience = config.property("jwt.audience").getString(),
        realm = config.property("jwt.realm").getString(),
        expirationDays = config.property("jwt.expirationDays").getString().toLong()
    )

    install(Authentication) {
        jwt("auth-jwt") {
            realm = jwt.realm
            verifier(jwt.verifier)
            validate { cred ->
                if (cred.payload.getClaim("uid").asLong() != null) JWTPrincipal(cred.payload) else null
            }
        }
    }
}

fun JWTPrincipal.userId(): Long = payload.getClaim("uid").asLong()
fun JWTPrincipal.role(): String = payload.getClaim("role").asString()