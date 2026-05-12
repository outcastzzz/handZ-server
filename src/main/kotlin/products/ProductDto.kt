package ru.handz.products

import kotlinx.serialization.Serializable

@Serializable
data class ProductDto(
    val id: Long,
    val name: String,
    val price: Long,
    val imageUrl: String? = null,
    val description: String,
    val category: String,
    val rating: Float,
    val masterId: Long,
    val masterName: String,
    val isFavorite: Boolean
)

@Serializable
data class CreateProductRequest(
    val name: String,
    val price: Long,
    val imageUrl: String? = null,
    val description: String,
    val category: String
)