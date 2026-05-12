package ru.handz.chats

import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.exposed.sql.*
import java.time.Instant

object ChatService {

    // Шина новых сообщений: chatId → MessageDto. Подписчики long-polling'a её слушают.
    private val bus = MutableSharedFlow<MessageDto>(extraBufferCapacity = 64)

    suspend fun list(userId: Long): List<ChatPreviewDto> = dbQuery {
        val chats = Tables.Chats.selectAll()
            .where { (Tables.Chats.userAId eq userId) or (Tables.Chats.userBId eq userId) }
            .toList()

        chats.map { row ->
            val chatId = row[Tables.Chats.id].value
            val otherId = if (row[Tables.Chats.userAId].value == userId)
                row[Tables.Chats.userBId].value else row[Tables.Chats.userAId].value

            val other = Tables.Users.selectAll().where { Tables.Users.id eq otherId }.single()

            val last = Tables.Messages
                .selectAll()
                .where { Tables.Messages.chatId eq chatId }
                .orderBy(Tables.Messages.id to SortOrder.DESC)
                .limit(1)
                .singleOrNull()

            ChatPreviewDto(
                id = chatId,
                otherUserId = otherId,
                otherUserName = other[Tables.Users.name],
                otherUserRole = other[Tables.Users.role],
                lastMessage = last?.get(Tables.Messages.text),
                lastMessageAt = last?.get(Tables.Messages.createdAt)?.toString(),
                unreadCount = 0 // упрощаем, без отслеживания прочитанного
            )
        }.sortedByDescending { it.lastMessageAt ?: "" }
    }

    suspend fun getOrCreateChat(currentUserId: Long, otherUserId: Long): Long {
        require(currentUserId != otherUserId) { "can't chat with self" }
        return getOrCreateChatBlocking(currentUserId, otherUserId)
    }

    /** Используется и из ChatService и из OrderService (отклик мастера). */
    suspend fun getOrCreateChatBlocking(a: Long, b: Long): Long = dbQuery {
        val (lo, hi) = if (a < b) a to b else b to a
        val existing = Tables.Chats.select(Tables.Chats.id)
            .where { (Tables.Chats.userAId eq lo) and (Tables.Chats.userBId eq hi) }
            .singleOrNull()
        existing?.get(Tables.Chats.id)?.value
            ?: Tables.Chats.insertAndGetId {
                it[userAId] = lo
                it[userBId] = hi
                it[createdAt] = Instant.now()
            }.value
    }

    suspend fun ensureMember(chatId: Long, userId: Long) = dbQuery {
        val row = Tables.Chats.selectAll().where { Tables.Chats.id eq chatId }.singleOrNull()
            ?: throw NoSuchElementException("chat")
        require(row[Tables.Chats.userAId].value == userId || row[Tables.Chats.userBId].value == userId) {
            "not a member"
        }
    }

    suspend fun send(chatId: Long, senderId: Long, text: String): MessageDto {
        require(text.isNotBlank()) { "empty message" }
        ensureMember(chatId, senderId)

        val msg = dbQuery {
            val id = Tables.Messages.insertAndGetId {
                it[Tables.Messages.chatId] = chatId
                it[Tables.Messages.senderId] = senderId
                it[Tables.Messages.text] = text.trim()
                it[Tables.Messages.createdAt] = Instant.now()
            }.value
            val row = Tables.Messages.selectAll().where { Tables.Messages.id eq id }.single()
            MessageDto(
                id = id,
                chatId = chatId,
                senderId = senderId,
                text = row[Tables.Messages.text],
                createdAt = row[Tables.Messages.createdAt].toString()
            )
        }
        bus.tryEmit(msg)
        return msg
    }

    /**
     * Если есть сообщения после afterId — возвращаем сразу.
     * Иначе ждём до 25с появления новых через bus, либо отдаём пустой список.
     */
    suspend fun poll(chatId: Long, userId: Long, afterId: Long?): List<MessageDto> {
        ensureMember(chatId, userId)

        val initial = dbQuery {
            Tables.Messages.selectAll()
                .where {
                    val base: Op<Boolean> = Tables.Messages.chatId eq chatId
                    if (afterId != null) base and (Tables.Messages.id greater afterId) else base
                }
                .orderBy(Tables.Messages.id to SortOrder.ASC)
                .limit(if (afterId == null) 100 else 200)
                .map {
                    MessageDto(
                        id = it[Tables.Messages.id].value,
                        chatId = chatId,
                        senderId = it[Tables.Messages.senderId].value,
                        text = it[Tables.Messages.text],
                        createdAt = it[Tables.Messages.createdAt].toString()
                    )
                }
        }
        if (initial.isNotEmpty() || afterId == null) return initial

        // Long-poll: ждём новых
        val msg = withTimeoutOrNull(25_000L) {
            bus.asSharedFlow().filter { it.chatId == chatId && it.id > afterId }.first()
        }
        return msg?.let { listOf(it) } ?: emptyList()
    }
}