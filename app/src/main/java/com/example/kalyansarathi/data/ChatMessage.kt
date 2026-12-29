/** Room entities for saved chat lines ([ChatMessage]) and saved searches ([ChatSession]). */
package com.example.kalyansarathi.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** `userProfileId` doubles as the session key: each search session has its own profile row. */
@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val userProfileId: Long,
    val message: String,
    val isFromUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val language: Language = Language.ENGLISH,
    /** Scheme ids an assistant answer cited, comma separated, so a reopened answer keeps its official-page links. See SessionCodec. */
    @ColumnInfo(defaultValue = "''")
    val citedIds: String = "",
    /** The answer's internet part (text + source links) as JSON, "" if none. See SessionCodec.encodeWeb. */
    @ColumnInfo(defaultValue = "''")
    val webJson: String = ""
)

@Entity(tableName = "chat_sessions")
data class ChatSession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val userProfileId: Long,
    val title: String,
    val timestamp: Long = System.currentTimeMillis(),
    val language: Language = Language.ENGLISH,
    /** Retrieved scheme ids, comma separated (ids are [a-z0-9-]+). See SessionCodec. */
    @ColumnInfo(defaultValue = "''")
    val schemeIds: String = "",
    /** Answers to the conditional questions, e.g. "land_owner=1,widow=0". See SessionCodec. */
    @ColumnInfo(defaultValue = "''")
    val conditionAnswers: String = "",
    /** The model-written advice shown with those schemes, as JSON, so reopening needs no new call. See SessionCodec. */
    @ColumnInfo(defaultValue = "''")
    val adviceJson: String = ""
)
