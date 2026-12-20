package com.reader.app.core.database

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import net.sqlcipher.database.SupportOpenHelperFactory
import com.reader.app.core.dao.AnnotationDao
import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.CollectionDao
import com.reader.app.core.dao.PdfPageDao
import com.reader.app.core.dao.ReadingProgressDao
import com.reader.app.core.dao.SearchDao
import com.reader.app.core.model.AnnotationEntity
import com.reader.app.core.model.AnnotationSearchEntity
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.BookSearchEntity
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.CollectionMemberEntity
import com.reader.app.core.model.PdfPageEntity
import com.reader.app.core.model.PdfPageSearchEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.core.util.Converters

@Database(
    entities = [
        BookEntity::class,
        BookSearchEntity::class,
        CollectionEntity::class,
        CollectionMemberEntity::class,
        AnnotationEntity::class,
        AnnotationSearchEntity::class,
        ReadingProgressEntity::class,
        PdfPageEntity::class,
        PdfPageSearchEntity::class,
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao
    abstract fun collectionDao(): CollectionDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun searchDao(): SearchDao
    abstract fun pdfPageDao(): PdfPageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private const val DATABASE_NAME = "reader_database"
        private const val TAG = "AppDatabase"

        /**
         * Get database instance with optional encryption.
         * If encryption is enabled, uses SafeHelperFactory with key from EncryptedDatabaseProvider.
         */
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val encryptionProvider = EncryptedDatabaseProvider.getInstance(appContext)
                val safeHelperFactory = encryptionProvider.getSafeHelperFactory()

                var builder = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*Migrations.ALL_MIGRATIONS.toTypedArray())

                // Add encryption if enabled
                if (safeHelperFactory != null) {
                    builder = builder.openHelperFactory(safeHelperFactory)
                    Log.i(TAG, "Building database with SQLCipher encryption")
                } else {
                    Log.i(TAG, "Building database without encryption")
                }

                val instance = builder
                    .build()

                INSTANCE = instance
                instance
            }
        }

        /**
         * Get database instance with a specific encryption key.
         * Used when unlocking with biometric or master password.
         */
        fun getInstanceWithKey(context: Context, encryptionKey: ByteArray): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val safeHelperFactory = SupportOpenHelperFactory(encryptionKey)

                val instance = Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .openHelperFactory(safeHelperFactory)
                    .addMigrations(*Migrations.ALL_MIGRATIONS.toTypedArray())
                    .build()

                INSTANCE = instance
                instance
            }
        }

        /**
         * Clear the database instance (e.g., on logout or encryption change).
         */
        fun clearInstance() {
            INSTANCE?.close()
            INSTANCE = null
            EncryptedDatabaseProvider.clearInstance()
        }

        /**
         * Check if database is currently encrypted.
         */
        fun isEncrypted(context: Context): Boolean {
            return EncryptedDatabaseProvider.getInstance(context.applicationContext).isEncryptionEnabled
        }
    }
}