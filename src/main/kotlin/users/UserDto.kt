package ru.handz.users

import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: Long,
    val email: String,
    val name: String,
    val role: String,
    val categories: List<String> = emptyList(),
)

@Serializable
data class PublicUserDto(
    val id: Long,
    val name: String,
    val role: String,
    val categories: List<String>,
    val rating: Float,
    val reviewsCount: Int
)

@Serializable
data class ReviewDto(
    val id: Long,
    val masterId: Long,
    val authorId: Long,
    val authorName: String,
    val rating: Int,
    val text: String,
    val createdAt: String
)

@Serializable
data class CreateReviewRequest(val rating: Int, val text: String)