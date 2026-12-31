package com.submail.vault.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Entity(tableName = "threads", primaryKeys = ["accountId", "threadId"])
data class ThreadEntity(
    val accountId: String,
    val threadId: String,
    val sender: String,
    val subject: String,
    val snippet: String,
    val internalDateMs: Long,
    val isUnread: Boolean,
    val labelIdsCsv: String,
    val authStatus: String = "UNVERIFIED",
    val cachedHtmlBody: String? = null
)

@Dao
interface ThreadDao {
    @Query("SELECT * FROM threads WHERE accountId = :accountId AND labelIdsCsv LIKE '%' || :label || '%' ORDER BY internalDateMs DESC")
    fun observeThreads(accountId: String, label: String = "INBOX"): Flow<List<ThreadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ThreadEntity>)

    @Query("DELETE FROM threads WHERE accountId = :accountId")
    suspend fun wipeAccount(accountId: String)

    @Query("DELETE FROM threads")
    suspend fun wipeAll()
}

@Database(entities = [ThreadEntity::class], version = 1, exportSchema = false)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun threadDao(): ThreadDao

    companion object {
        fun open(context: Context, passphrase: ByteArray): VaultDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(passphrase)
            return Room.databaseBuilder(context.applicationContext, VaultDatabase::class.java, "submail_vault.db")
                .openHelperFactory(factory)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .build()
        }
    }
}
