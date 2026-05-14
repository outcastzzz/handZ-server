package ru.handz.response

import org.jetbrains.exposed.sql.*
import ru.handz.chats.ChatService
import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import java.time.Instant

object ResponseService {

    /** Идемпотентно: повторный отклик возвращает существующий. */
    suspend fun respond(orderId: Long, masterId: Long): ResponseDto {
        // Проверим что заказ существует и что это не свой заказ
        val authorId = dbQuery {
            val row = Tables.Orders.selectAll()
                .where { Tables.Orders.id eq orderId }
                .singleOrNull() ?: throw NoSuchElementException("order not found")
            row[Tables.Orders.authorId].value
        }
        require(authorId != masterId) { "cannot respond to own order" }

        // Существующий отклик?
        val existing = dbQuery {
            Tables.Responses.selectAll()
                .where { (Tables.Responses.orderId eq orderId) and (Tables.Responses.masterId eq masterId) }
                .singleOrNull()
        }
        if (existing != null) return toDto(existing)

        // Чат с автором заказа
        val chatId = ChatService.getOrCreateChat(authorId, masterId)

        val newId = dbQuery {
            Tables.Responses.insertAndGetId {
                it[Tables.Responses.orderId] = orderId
                it[Tables.Responses.masterId] = masterId
                it[Tables.Responses.chatId] = chatId
                it[createdAt] = Instant.now()
            }.value
        }

        // Увеличим responsesCount у заказа
        dbQuery {
            Tables.Orders.update({ Tables.Orders.id eq orderId }) {
                with(SqlExpressionBuilder) {
                    it.update(Tables.Orders.responsesCount,
                        Tables.Orders.responsesCount + 1)
                }
            }
        }

        return listForOrder(orderId).first { it.id == newId }
    }

    suspend fun listForOrder(orderId: Long): List<ResponseDto> = dbQuery {
        Tables.Responses
            .join(Tables.Users, JoinType.INNER,
                onColumn = Tables.Responses.masterId, otherColumn = Tables.Users.id)
            .selectAll()
            .where { Tables.Responses.orderId eq orderId }
            .orderBy(Tables.Responses.createdAt to SortOrder.DESC)
            .map { row ->
                val masterId = row[Tables.Responses.masterId].value
                val (avg, cnt) = computeRating(masterId)
                ResponseDto(
                    id = row[Tables.Responses.id].value,
                    orderId = row[Tables.Responses.orderId].value,
                    masterId = masterId,
                    masterName = row[Tables.Users.name],
                    masterRating = avg,
                    masterReviewsCount = cnt,
                    chatId = row[Tables.Responses.chatId].value,
                    createdAt = row[Tables.Responses.createdAt].toString()
                )
            }
    }

    private fun toDto(row: ResultRow): ResponseDto {
        val masterId = row[Tables.Responses.masterId].value
        val (avg, cnt) = computeRating(masterId)
        val name = Tables.Users.selectAll()
            .where { Tables.Users.id eq masterId }
            .single()[Tables.Users.name]
        return ResponseDto(
            id = row[Tables.Responses.id].value,
            orderId = row[Tables.Responses.orderId].value,
            masterId = masterId,
            masterName = name,
            masterRating = avg,
            masterReviewsCount = cnt,
            chatId = row[Tables.Responses.chatId].value,
            createdAt = row[Tables.Responses.createdAt].toString()
        )
    }

    private fun computeRating(masterId: Long): Pair<Float, Int> {
        val ratings = Tables.Reviews.select(Tables.Reviews.rating)
            .where { Tables.Reviews.masterId eq masterId }
            .map { it[Tables.Reviews.rating] }
        return (if (ratings.isEmpty()) 0f else ratings.average().toFloat()) to ratings.size
    }
}