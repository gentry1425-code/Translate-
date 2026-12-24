package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "translations")
data class TranslationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mode: String, // "overlay", "image", "text"
    val sourceLang: String,
    val targetLangCode: String,
    val originalText: String,
    val translatedText: String,
    val pronunciation: String = "",
    val blockCount: Int = 1,
    val blocksJson: String = "",
    val isFavorite: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Dao
interface TranslationDao {
    @Query("SELECT * FROM translations ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TranslationRecordEntity>>

    @Query("SELECT * FROM translations WHERE isFavorite = 1 ORDER BY timestampMs DESC")
    fun observeFavorites(): Flow<List<TranslationRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TranslationRecordEntity): Long

    @Query("UPDATE translations SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM translations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translations")
    suspend fun clearAll()
}

@Database(
    entities = [TranslationRecordEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LensLingoDatabase : RoomDatabase() {
    abstract fun translationDao(): TranslationDao

    companion object {
        @Volatile
        private var instance: LensLingoDatabase? = null

        fun getInstance(context: Context): LensLingoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LensLingoDatabase::class.java,
                    "lenslingo.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build()
                    .also { instance = it }
            }
        }
    }
}

class TranslationRepository(private val dao: TranslationDao) {
    val allRecords: Flow<List<TranslationRecordEntity>> = dao.observeAll()
    val favoriteRecords: Flow<List<TranslationRecordEntity>> = dao.observeFavorites()

    suspend fun saveScreenTranslation(
        mode: String,
        targetLangCode: String,
        result: ScreenTranslationResult,
    ): Long {
        if (result.blocks.isEmpty()) return -1L
        val combinedOriginal = result.blocks.joinToString("\n") { it.originalText }.take(4000)
        val combinedTranslated = result.blocks.joinToString("\n") { it.translatedText }.take(4000)
        val firstPron = result.blocks.firstOrNull { it.pronunciation.isNotBlank() }?.pronunciation.orEmpty()
        return dao.insert(
            TranslationRecordEntity(
                mode = mode,
                sourceLang = result.detectedLanguage.ifBlank { "Detected" },
                targetLangCode = targetLangCode,
                originalText = combinedOriginal,
                translatedText = combinedTranslated,
                pronunciation = firstPron,
                blockCount = result.blocks.size,
                blocksJson = encodeBlocksToJson(result.blocks),
                timestampMs = result.timestampMs,
            )
        )
    }

    suspend fun saveTextTranslation(
        sourceLang: String,
        targetLangCode: String,
        originalText: String,
        translatedText: String,
        pronunciation: String = "",
    ): Long {
        return dao.insert(
            TranslationRecordEntity(
                mode = "text",
                sourceLang = sourceLang,
                targetLangCode = targetLangCode,
                originalText = originalText.trim(),
                translatedText = translatedText.trim(),
                pronunciation = pronunciation.trim(),
                blockCount = 1,
            )
        )
    }

    suspend fun toggleFavorite(id: Long, current: Boolean) {
        dao.setFavorite(id, !current)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
