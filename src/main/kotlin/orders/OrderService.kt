package ru.handz.orders

import ru.handz.config.Categories
import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import ru.handz.chats.ChatService
import ru.handz.response.ResponseDto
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
        val masterCategories = Tables.UserCategories
            .select(Tables.UserCategories.category)
            .where { Tables.UserCategories.userId eq masterId }
            .map { it[Tables.UserCategories.category] }

        if (masterCategories.isEmpty()) return@dbQuery emptyList()

        // ID заказов где этот мастер уже откликался
        val respondedIds = Tables.Responses
            .select(Tables.Responses.orderId)
            .where { Tables.Responses.masterId eq masterId }
            .map { it[Tables.Responses.orderId].value }

        val rows = (Tables.Orders innerJoin Tables.Users)
            .selectAll()
            .where {
                (Tables.Orders.authorId neq masterId) and
                        (Tables.Orders.category inList masterCategories) and
                        (Tables.Orders.status eq "SearchingMaster") and
                        (Tables.Orders.id notInList respondedIds)
            }
            .orderBy(Tables.Orders.createdAt to SortOrder.DESC)
            .toList()

        rows.map { row -> row.toDto() }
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
        // Уже откликался?
        val existing = Tables.Responses.selectAll()
            .where { (Tables.Responses.orderId eq orderId) and
                    (Tables.Responses.masterId eq masterId) }
            .singleOrNull()
        if (existing != null) return@dbQuery existing[Tables.Responses.chatId].value

        // Проверка: заказ существует и это не свой
        val authorId = Tables.Orders.selectAll()
            .where { Tables.Orders.id eq orderId }
            .singleOrNull()
            ?.get(Tables.Orders.authorId)?.value
            ?: throw NoSuchElementException("order not found")
        require(authorId != masterId) { "cannot respond to own order" }

        // Чат с автором заказа (используем ту же логику что в /chats/with/{userId})
        val chatId = ChatService.getOrCreateChat(authorId, masterId)

        Tables.Responses.insert {
            it[Tables.Responses.orderId] = orderId
            it[Tables.Responses.masterId] = masterId
            it[Tables.Responses.chatId] = chatId
            it[createdAt] = Instant.now()
        }

        Tables.Orders.update({ Tables.Orders.id eq orderId }) {
            with(SqlExpressionBuilder) {
                it.update(responsesCount, responsesCount + 1)
            }
        }

        chatId
    }


    suspend fun listResponses(orderId: Long, requesterId: Long): List<ResponseDto> = dbQuery {
        val authorId = Tables.Orders.selectAll()
            .where { Tables.Orders.id eq orderId }
            .singleOrNull()
            ?.get(Tables.Orders.authorId)?.value
            ?: throw NoSuchElementException("order not found")
        require(authorId == requesterId) { "only author can view responses" }

        Tables.Responses
            .join(Tables.Users, JoinType.INNER,
                onColumn = Tables.Responses.masterId,
                otherColumn = Tables.Users.id)
            .selectAll()
            .where { Tables.Responses.orderId eq orderId }
            .orderBy(Tables.Responses.createdAt to SortOrder.DESC)
            .map { row ->
                val mid = row[Tables.Responses.masterId].value
                val (avg, cnt) = computeMasterRating(mid)
                ResponseDto(
                    id = row[Tables.Responses.id].value,
                    orderId = row[Tables.Responses.orderId].value,
                    masterId = mid,
                    masterName = row[Tables.Users.name],
                    masterRating = avg,
                    masterReviewsCount = cnt,
                    chatId = row[Tables.Responses.chatId].value,
                    createdAt = row[Tables.Responses.createdAt].toString()
                )
            }
    }

    private fun computeMasterRating(masterId: Long): Pair<Float, Int> {
        val ratings = Tables.Reviews
            .select(Tables.Reviews.rating)
            .where { Tables.Reviews.masterId eq masterId }
            .map { it[Tables.Reviews.rating] }
        return (if (ratings.isEmpty()) 0f else ratings.average().toFloat()) to ratings.size
    }

    private suspend fun getById(id: Long): OrderDto = dbQuery {
        (Tables.Orders innerJoin Tables.Users)
            .selectAll()
            .where { Tables.Orders.id eq id }
            .single()
            .toDto()
    }

    private fun ResultRow.toDto(hasRespondedByMe: Boolean = false) = OrderDto(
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
        authorName = this[Tables.Users.name],
        hasRespondedByMe = hasRespondedByMe,
    )
}