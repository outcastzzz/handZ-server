package ru.handz.chats

import kotlinx.serialization.Serializable

@Serializable
data class ChatPreviewDto(
    val id: Long,
    val otherUserId: Long,
    val otherUserName: String,
    val otherUserRole: String,
    val lastMessage: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Int
)

@Serializable
data class MessageDto(
    val id: Long,
    val chatId: Long,
    val senderId: Long,
    val text: String,
    val createdAt: String
)

@Serializable
data class SendMessageRequest(val text: String)