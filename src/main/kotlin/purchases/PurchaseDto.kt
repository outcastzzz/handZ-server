package ru.handz.purchases

import kotlinx.serialization.Serializable

@Serializable
data class PurchaseDto(
    val id: Long,
    val productId: Long,
    val productName: String,
    val productImageUrl: String? = null,
    val masterId: Long,
    val masterName: String,
    val priceAtPurchase: Long,
    val address: String,
    val paymentMethod: String,
    val status: String,
    val createdAt: String
)

@Serializable
data class CreatePurchaseRequest(
    val productId: Long,
    val address: String,
    val paymentMethod: String
)