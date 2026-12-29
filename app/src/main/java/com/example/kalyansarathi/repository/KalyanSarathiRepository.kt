/** Thin repository over the DAOs, used by the ViewModels. */
package com.example.kalyansarathi.repository

import com.example.kalyansarathi.data.*
import kotlinx.coroutines.flow.Flow

/** Single access point for saved profiles, chat messages and search sessions (thin wrapper over the DAOs). */
class KalyanSarathiRepository(
    private val userProfileDao: UserProfileDao,
    private val chatMessageDao: ChatMessageDao,
    private val chatSessionDao: ChatSessionDao
) {
    // User Profile operations
    suspend fun insertUserProfile(userProfile: UserProfile): Long {
        return userProfileDao.insertUserProfile(userProfile)
    }

    suspend fun getUserProfileById(id: Long): UserProfile? {
        return userProfileDao.getUserProfileById(id)
    }

    // Chat Message operations
    suspend fun insertChatMessage(message: ChatMessage): Long {
        return chatMessageDao.insertMessage(message)
    }

    suspend fun getChatMessagesBySessionId(sessionId: Long): List<ChatMessage> {
        return chatMessageDao.getMessagesBySessionId(sessionId)
    }

    // Chat Session operations
    suspend fun insertChatSession(session: ChatSession): Long {
        return chatSessionDao.insertChatSession(session)
    }

    suspend fun updateChatSession(session: ChatSession) = chatSessionDao.updateChatSession(session)

    /** The saved search that already has exactly these answers, if any (see [findDuplicateSession]). */
    suspend fun findSavedSearch(profile: UserProfile, conditionAnswers: String): ChatSession? {
        val pairs = chatSessionDao.getAllChatSessionsOnce().mapNotNull { s ->
            userProfileDao.getUserProfileById(s.userProfileId)?.let { s to it }
        }
        return findDuplicateSession(pairs, profile, conditionAnswers)
    }

    fun getAllChatSessions(): Flow<List<ChatSession>> {
        return chatSessionDao.getAllChatSessions()
    }

    suspend fun getChatSessionById(id: Long): ChatSession? {
        return chatSessionDao.getChatSessionById(id)
    }

    /** Removes everything stored for one search: messages, session and the profile row. */
    suspend fun deleteSessionWithData(session: ChatSession) {
        chatMessageDao.deleteMessagesByUserProfile(session.userProfileId)
        chatSessionDao.deleteChatSession(session)
        userProfileDao.getUserProfileById(session.userProfileId)?.let { userProfileDao.deleteUserProfile(it) }
    }
}
