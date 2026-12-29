/** Application class: creates the Room database, the repository and the retrieval facade once per process. */
package com.example.kalyansarathi

import android.app.Application
import com.example.kalyansarathi.data.KalyanSarathiDatabase
import com.example.kalyansarathi.rag.createKalyanRag
import com.example.kalyansarathi.repository.KalyanSarathiRepository

class KalyanSarathiApplication : Application() {

    val database by lazy { KalyanSarathiDatabase.getDatabase(this) }
    val repository by lazy {
        KalyanSarathiRepository(
            database.userProfileDao(),
            database.chatMessageDao(),
            database.chatSessionDao()
        )
    }

    /** Retrieval + grounded answers; the only entry point the UI uses for schemes and the LLM. */
    val rag by lazy { createKalyanRag(this) }
}
