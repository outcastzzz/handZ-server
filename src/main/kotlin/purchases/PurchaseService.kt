package ru.handz.purchases

import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import org.jetbrains.exposed.sql.*
import java.time.Instant

object PurchaseService {

    suspend fun listMine(buyerId: Long): List<PurchaseDto> = dbQuery {
        Tables.Purchases
            .join(Tables.Products, JoinType.INNER,
                onColumn = Tables.Purchases.productId, otherColumn = Tables.Products.id)
            .join(Tables.Users, JoinType.INNER,
                onColumn = Tables.Purchases.masterId, otherColumn = Tables.Users.id)
            .selectAll()
            .where { Tables.Purchases.buyerId eq buyerId }
            .orderBy(Tables.Purchases.createdAt to SortOrder.DESC)
            .map { row ->
                PurchaseDto(
                    id = row[Tables.Purchases.id].value,
                    productId = row[Tables.Purchases.productId].value,
                    productName = row[Tables.Products.name],
                    productImageUrl = row[Tables.Products.imageUrl],
                    masterId = row[Tables.Purchases.masterId].value,
                    masterName = row[Tables.Users.name],
                    priceAtPurchase = row[Tables.Purchases.priceAtPurchase],
                    address = row[Tables.Purchases.address],
                    paymentMethod = row[Tables.Purchases.paymentMethod],
                    status = row[Tables.Purchases.status],
                    createdAt = row[Tables.Purchases.createdAt].toString()
                )
            }
    }

    suspend fun create(buyerId: Long, req: CreatePurchaseRequest): PurchaseDto {
        require(req.address.isNotBlank()) { "address required" }
        require(req.paymentMethod.isNotBlank()) { "payment required" }

        val (masterId, price) = dbQuery {
            val row = Tables.Products.selectAll().where { Tables.Products.id eq req.productId }
                .singleOrNull() ?: throw NoSuchElementException("product")
            row[Tables.Products.masterId].value to row[Tables.Products.price]
        }
        require(masterId != buyerId) { "can't buy own product" }

        val id = dbQuery {
            Tables.Purchases.insertAndGetId {
                it[productId] = req.productId
                it[Tables.Purchases.buyerId] = buyerId
                it[Tables.Purchases.masterId] = masterId
                it[priceAtPurchase] = price
                it[address] = req.address.trim()
                it[paymentMethod] = req.paymentMethod
                it[status] = "PAID"
                it[createdAt] = Instant.now()
            }.value
        }

        return listMine(buyerId).first { it.id == id }
    }
}