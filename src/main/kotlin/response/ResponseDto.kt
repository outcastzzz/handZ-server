package ru.handz.response

import kotlinx.serialization.Serializable

@Serializable
data class ResponseDto(
    val id: Long,
    val orderId: Long,
    val masterId: Long,
    val masterName: String,
    val masterRating: Float,
    val masterReviewsCount: Int,
    val chatId: Long,
    val createdAt: String
)