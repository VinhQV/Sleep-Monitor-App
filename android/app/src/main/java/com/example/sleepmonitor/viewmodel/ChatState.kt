package com.example.sleepmonitor.viewmodel

import com.example.sleepmonitor.data.AssistantStatus
import com.example.sleepmonitor.data.ChatMessage

/** partialAnswer la doan dang nhan, messages chi chua lich su da xu ly. */
data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val sending: Boolean = false,
    val partialAnswer: String = "",
    val shareContext: Boolean = false,
    val status: AssistantStatus = AssistantStatus(),
)
