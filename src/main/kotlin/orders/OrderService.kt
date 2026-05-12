package ru.handz.orders

import ru.handz.config.Categories
import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.Instant

object OrderService {

    private val activeStatuses = setOf("SearchingMaster", "HasResponses", "InProgress")
    private val allStatuses = setOf("SearchingMaster", "HasResponses", "InProgress", "Completed", "Cancelled")

    suspend fun mine(authorId: Long): List<OrderDto> = dbQuery {
        (Tables.Orders innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Orders.authorId eq authorId }
            .orderBy(Tables.Orders.createdAt to SortOrder.DESC)
            .map { it.toDto() }
    }

    suspend fun feedForMaster(masterId: Long): List<OrderDto> = dbQuery {
        val cats = Tables.UserCategories
            .select(Tables.UserCategories.category)
            .where { Tables.UserCategories.userId eq masterId }
            .map { it[Tables.UserCategories.category] }

        if (cats.isEmpty()) return@dbQuery emptyList()

        (Tables.Orders innerJoin Tables.Users)
            .selectAll()
            .where {
                (Tables.Orders.category inList cats) and
                        (Tables.Orders.status inList activeStatuses) and
                        (Tables.Orders.authorId neq masterId)
            }
            .orderBy(Tables.Orders.createdAt to SortOrder.DESC)
            .map { it.toDto() }
    }

    suspend fun create(authorId: Long, req: CreateOrderRequest): OrderDto {
        require(req.title.isNotBlank()) { "title required" }
        val cat = req.category.ifBlank { "Другое" }
        require(Categories.isValid(cat)) { "unknown category" }
        req.budget?.let { require(it >= 0) { "budget must be non-negative" } }

        val id = dbQuery {
            Tables.Orders.insertAndGetId {
                it[Tables.Orders.authorId] = authorId
                it[title] = req.title.trim()
                it[category] = cat
                it[description] = req.description.trim()
                it[budget] = req.budget
                it[deadline] = req.deadline
                it[status] = "SearchingMaster"
                it[responsesCount] = 0
                it[createdAt] = Instant.now()
            }.value
        }
        return getById(id)
    }

    suspend fun update(orderId: Long, authorId: Long, req: UpdateOrderRequest): OrderDto {
        req.category?.let { require(Categories.isValid(it)) { "unknown category" } }
        req.status?.let { require(it in allStatuses) { "unknown status" } }

        dbQuery {
            val updated = Tables.Orders.update({
                (Tables.Orders.id eq orderId) and (Tables.Orders.authorId eq authorId)
            }) {
                req.title?.let { v -> it[title] = v.trim() }
                req.category?.let { v -> it[category] = v }
                req.description?.let { v -> it[description] = v.trim() }
                if (req.budget != null) it[budget] = req.budget
                if (req.deadline != null) it[deadline] = req.deadline
                req.status?.let { v -> it[status] = v }
            }
            require(updated > 0) { "not found or not yours" }
        }
        return getById(orderId)
    }

    suspend fun delete(orderId: Long, authorId: Long) = dbQuery {
        val deleted = Tables.Orders.deleteWhere {
            (Tables.Orders.id eq orderId) and (Tables.Orders.authorId eq authorId)
        }
        require(deleted > 0) { "not found or not yours" }
    }

    /** Мастер откликается на заявку → получаем/создаём чат с автором + увеличиваем счётчик откликов */
    suspend fun respond(orderId: Long, masterId: Long): Long = dbQuery {
        val order = Tables.Orders.selectAll().where { Tables.Orders.id eq orderId }.singleOrNull()
            ?: throw NoSuchElementException("order")
        val authorId = order[Tables.Orders.authorId].value
        require(authorId != masterId) { "can't respond to own order" }

        Tables.Orders.update({ Tables.Orders.id eq orderId }) {
            with(SqlExpressionBuilder) {
                it[responsesCount] = Tables.Orders.responsesCount + 1
            }
            if (order[Tables.Orders.status] == "SearchingMaster") it[status] = "HasResponses"
        }

        ru.handz.chats.ChatService.getOrCreateChatBlocking(authorId, masterId)
    }

    private suspend fun getById(id: Long): OrderDto = dbQuery {
        (Tables.Orders innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Orders.id eq id }
            .single()
            .toDto()
    }

    private fun ResultRow.toDto() = OrderDto(
        id = this[Tables.Orders.id].value,
        title = this[Tables.Orders.title],
        category = this[Tables.Orders.category],
        description = this[Tables.Orders.description],
        budget = this[Tables.Orders.budget],
        deadline = this[Tables.Orders.deadline],
        status = this[Tables.Orders.status],
        responsesCount = this[Tables.Orders.responsesCount],
        createdAt = this[Tables.Orders.createdAt].toString(),
        authorId = this[Tables.Orders.authorId].value,
        authorName = this[Tables.Users.name]
    )
}