package ru.handz.auth

import at.favre.lib.crypto.bcrypt.BCrypt
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.insertAndGetId
import org.jetbrains.exposed.sql.selectAll
import ru.handz.config.Categories
import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.config.jwt
import ru.handz.db.Tables
import ru.handz.users.UserDto
import java.time.Instant

object AuthService {

    private val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    suspend fun register(req: RegisterRequest): AuthResponse {
        val email = req.email.trim().lowercase()
        require(emailRegex.matches(email)) { "invalid email" }
        require(req.password.length >= 6) { "password too short" }
        require(req.name.isNotBlank()) { "name required" }
        require(req.role == "Buyer" || req.role == "Master") { "invalid role" }
        val cats = req.categories.distinct()
        if (req.role == "Master") {
            require(cats.isNotEmpty()) { "master must have at least 1 category" }
            require(cats.all(Categories::isValid)) { "unknown category" }
        }

        val hash = BCrypt.withDefaults().hashToString(10, req.password.toCharArray())

        val userId = dbQuery {
            val exists = Tables.Users.select(Tables.Users.id)
                .where { Tables.Users.email eq email }.any()
            require(!exists) { "email already taken" }

            val id = Tables.Users.insertAndGetId {
                it[Tables.Users.email] = email
                it[passwordHash] = hash
                it[name] = req.name.trim()
                it[role] = req.role
                it[createdAt] = Instant.now()
            }.value

            if (req.role == "Master") {
                Tables.UserCategories.batchInsert(cats) { c ->
                    this[Tables.UserCategories.userId] = id
                    this[Tables.UserCategories.category] = c
                }
            }
            id
        }

        val user = loadUser(userId)
        return AuthResponse(jwt.makeToken(userId, user.role), user)
    }

    suspend fun login(req: LoginRequest): AuthResponse {
        val email = req.email.trim().lowercase()
        val row = dbQuery {
            Tables.Users.selectAll().where { Tables.Users.email eq email }.singleOrNull()
        } ?: throw IllegalArgumentException("invalid credentials")

        val ok = BCrypt.verifyer()
            .verify(req.password.toCharArray(), row[Tables.Users.passwordHash]).verified
        require(ok) { "invalid credentials" }

        val user = loadUser(row[Tables.Users.id].value)
        return AuthResponse(jwt.makeToken(user.id, user.role), user)
    }

    suspend fun loadUser(id: Long): UserDto = dbQuery {
        val row = Tables.Users.selectAll().where { Tables.Users.id eq id }.single()
        val cats = if (row[Tables.Users.role] == "Master") {
            Tables.UserCategories.select(Tables.UserCategories.category)
                .where { Tables.UserCategories.userId eq id }
                .map { it[Tables.UserCategories.category] }
        } else emptyList()

        UserDto(
            id = row[Tables.Users.id].value,
            email = row[Tables.Users.email],
            name = row[Tables.Users.name],
            role = row[Tables.Users.role],
            categories = cats
        )
    }
}