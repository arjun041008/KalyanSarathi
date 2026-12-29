/** Saved searches list. Public API: chatSessions (newest first), profiles (form answers per session), deleteChatSession(session). */
package com.example.kalyansarathi.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kalyansarathi.data.ChatSession
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.repository.KalyanSarathiRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val repository: KalyanSarathiRepository
) : ViewModel() {

    val chatSessions: StateFlow<List<ChatSession>> = repository.getAllChatSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * The saved form answers of each search, keyed by [ChatSession.userProfileId], so rows can be told apart
     * (occupation, age, ...). A session whose profile row is missing is simply absent.
     */
    val profiles: StateFlow<Map<Long, UserProfile>> = repository.getAllChatSessions()
        .map { sessions ->
            sessions.map { it.userProfileId }.distinct()
                .mapNotNull { id -> repository.getUserProfileById(id)?.let { id to it } }
                .toMap()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Deletes the saved search together with its profile row and chat messages. */
    fun deleteChatSession(session: ChatSession) {
        viewModelScope.launch { repository.deleteSessionWithData(session) }
    }
}
