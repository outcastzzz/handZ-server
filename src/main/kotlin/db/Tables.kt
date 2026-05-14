package ru.handz.db

import org.jetbrains.exposed.dao.id.LongIdTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.javatime.date

object Tables {

    object Users : LongIdTable("users") {
        val email = varchar("email", 255).uniqueIndex()
        val passwordHash = varchar("password_hash", 255)
        val name = varchar("name", 120)
        val role = varchar("role", 16)
        val createdAt = timestamp("created_at")
    }

    object UserCategories : Table("user_categories") {
        val userId = reference("user_id", Users)
        val category = varchar("category", 64)
        override val primaryKey = PrimaryKey(userId, category)
    }

    object Products : LongIdTable("products") {
        val masterId = reference("master_id", Users)
        val name = varchar("name", 200)
        val price = long("price")
        val imageUrl = varchar("image_url", 1024).nullable()
        val description = text("description")
        val category = varchar("category", 64)
        val rating = float("rating").default(4.5f)
        val createdAt = timestamp("created_at")
    }

    object Favorites : Table("favorites") {
        val userId = reference("user_id", Users)
        val productId = reference("product_id", Products)
        override val primaryKey = PrimaryKey(userId, productId)
    }

    object Orders : LongIdTable("orders") {
        val authorId = reference("author_id", Users)
        val title = varchar("title", 200)
        val category = varchar("category", 64)
        val description = text("description")
        val budget = long("budget").nullable()
        val deadline = date("deadline").nullable()
        val status = varchar("status", 32)
        val responsesCount = integer("responses_count").default(0)
        val createdAt = timestamp("created_at")
    }

    object Chats : LongIdTable("chats") {
        val userAId = reference("user_a", Users)
        val userBId = reference("user_b", Users)
        val createdAt = timestamp("created_at")
        init { uniqueIndex(userAId, userBId) }
    }

    object Messages : LongIdTable("messages") {
        val chatId = reference("chat_id", Chats)
        val senderId = reference("sender_id", Users)
        val text = text("text")
        val createdAt = timestamp("created_at")
        init { index(false, chatId, id) }
    }

    object Reviews : LongIdTable("reviews") {
        val masterId = reference("master_id", Users, onDelete = ReferenceOption.CASCADE)
        val authorId = reference("author_id", Users, onDelete = ReferenceOption.CASCADE)
        val rating = integer("rating")
        val text = text("text")
        val createdAt = timestamp("created_at")
    }

    object Purchases : LongIdTable("purchases") {
        val productId = reference("product_id", Products, onDelete = ReferenceOption.CASCADE)
        val buyerId = reference("buyer_id", Users, onDelete = ReferenceOption.CASCADE)
        val masterId = reference("master_id", Users, onDelete = ReferenceOption.CASCADE)
        val priceAtPurchase = long("price_at_purchase")
        val address = text("address")
        val paymentMethod = varchar("payment_method", 64)
        val status = varchar("status", 32)
        val createdAt = timestamp("created_at")
    }

    object Responses : LongIdTable("responses") {
        val orderId = reference("order_id", Orders, onDelete = ReferenceOption.CASCADE)
        val masterId = reference("master_id", Users, onDelete = ReferenceOption.CASCADE)
        val chatId = reference("chat_id", Chats, onDelete = ReferenceOption.CASCADE)
        val createdAt = timestamp("created_at")

        init { uniqueIndex(orderId, masterId) }
    }
}