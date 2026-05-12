package ru.handz.products

import ru.handz.config.Categories
import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.Instant

object ProductService {

    suspend fun feed(currentUserId: Long): List<ProductDto> = dbQuery {
        val favIds = Tables.Favorites
            .select(Tables.Favorites.productId)
            .where { Tables.Favorites.userId eq currentUserId }
            .map { it[Tables.Favorites.productId].value }
            .toSet()

        (Tables.Products innerJoin Tables.Users)
            .selectAll()
            .orderBy(Tables.Products.createdAt to SortOrder.DESC)
            .map { row -> row.toDto(favIds) }
    }

    suspend fun mine(masterId: Long): List<ProductDto> = dbQuery {
        (Tables.Products innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Products.masterId eq masterId }
            .orderBy(Tables.Products.createdAt to SortOrder.DESC)
            .map { it.toDto(emptySet()) }
    }

    suspend fun favorites(userId: Long): List<ProductDto> = dbQuery {
        val favIds = Tables.Favorites
            .select(Tables.Favorites.productId)
            .where { Tables.Favorites.userId eq userId }
            .map { it[Tables.Favorites.productId].value }
            .toSet()
        if (favIds.isEmpty()) return@dbQuery emptyList()

        (Tables.Products innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Products.id inList favIds }
            .orderBy(Tables.Products.createdAt to SortOrder.DESC)
            .map { it.toDto(favIds) }
    }

    suspend fun create(masterId: Long, req: CreateProductRequest): ProductDto {
        require(req.name.isNotBlank()) { "name required" }
        require(req.price > 0) { "price must be positive" }
        require(Categories.isValid(req.category)) { "unknown category" }

        val id = dbQuery {
            Tables.Products.insertAndGetId {
                it[Tables.Products.masterId] = masterId
                it[name] = req.name.trim()
                it[price] = req.price
                it[imageUrl] = req.imageUrl?.takeIf { s -> s.isNotBlank() }
                it[description] = req.description.trim()
                it[category] = req.category
                it[createdAt] = Instant.now()
            }.value
        }
        return getById(id, masterId)
    }

    suspend fun delete(productId: Long, masterId: Long) = dbQuery {
        val deleted = Tables.Products.deleteWhere {
            (Tables.Products.id eq productId) and (Tables.Products.masterId eq masterId)
        }
        require(deleted > 0) { "not found or not yours" }
    }

    suspend fun setFavorite(userId: Long, productId: Long, fav: Boolean) = dbQuery {
        val exists = Tables.Products.select(Tables.Products.id)
            .where { Tables.Products.id eq productId }.any()
        require(exists) { "product not found" }

        if (fav) {
            Tables.Favorites.insertIgnore {
                it[Tables.Favorites.userId] = userId
                it[Tables.Favorites.productId] = productId
            }
        } else {
            Tables.Favorites.deleteWhere {
                (Tables.Favorites.userId eq userId) and (Tables.Favorites.productId eq productId)
            }
        }
    }

    private suspend fun getById(productId: Long, currentUserId: Long): ProductDto = dbQuery {
        val favIds = Tables.Favorites
            .select(Tables.Favorites.productId)
            .where { (Tables.Favorites.userId eq currentUserId) and (Tables.Favorites.productId eq productId) }
            .map { it[Tables.Favorites.productId].value }
            .toSet()

        (Tables.Products innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Products.id eq productId }
            .single()
            .toDto(favIds)
    }

    private fun ResultRow.toDto(favIds: Set<Long>): ProductDto {
        val pid = this[Tables.Products.id].value
        return ProductDto(
            id = pid,
            name = this[Tables.Products.name],
            price = this[Tables.Products.price],
            imageUrl = this[Tables.Products.imageUrl],
            description = this[Tables.Products.description],
            category = this[Tables.Products.category],
            rating = this[Tables.Products.rating],
            masterId = this[Tables.Products.masterId].value,
            masterName = this[Tables.Users.name],
            isFavorite = pid in favIds
        )
    }
}