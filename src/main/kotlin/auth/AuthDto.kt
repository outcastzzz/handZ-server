package ru.handz.auth

import kotlinx.serialization.Serializable
import ru.handz.users.UserDto

@Serializable
data class RegisterRequest(
    val email: String,
    val password: String,
    val name: String,
    val role: String,
    val categories: List<String> = emptyList()
)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class AuthResponse(val token: String, val user: UserDto)