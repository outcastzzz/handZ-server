package ru.handz.orders

import ru.handz.config.LocalDateSerializer
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class OrderDto(
    val id: Long,
    val title: String,
    val category: String,
    val description: String,
    val budget: Long? = null,
    @Serializable(with = LocalDateSerializer::class)
    val deadline: LocalDate? = null,
    val status: String,
    val responsesCount: Int,
    val createdAt: String,
    val authorId: Long,
    val authorName: String,
    val hasRespondedByMe: Boolean = false
)

@Serializable
data class CreateOrderRequest(
    val title: String,
    val category: String,
    val description: String,
    val budget: Long? = null,
    @Serializable(with = LocalDateSerializer::class)
    val deadline: LocalDate? = null
)

@Serializable
data class UpdateOrderRequest(
    val title: String? = null,
    val category: String? = null,
    val description: String? = null,
    val budget: Long? = null,
    @Serializable(with = LocalDateSerializer::class)
    val deadline: LocalDate? = null,
    val status: String? = null
)