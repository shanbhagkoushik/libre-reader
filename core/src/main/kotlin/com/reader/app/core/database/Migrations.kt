package com.reader.app.core.database

import android.content.Context
import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File

/**
 * Database migrations for the reader app.
 * Handles migration from unencrypted to encrypted database and FTS setup.
 */
object Migrations {

    private const val TAG = "Migrations"

    /**
     * Migration from version 1 (unencrypted) to version 2 (encrypted).
     * This migration enables SQLCipher encryption on an existing database.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // This migration is handled specially - we don't actually run SQL here.
            // The encryption is enabled at the database builder level via SafeHelperFactory.
            // However, we need this migration object to tell Room the schema version changed.
            // The actual encryption enabling happens in AppDatabase.getInstance()

            Log.i(TAG, "Migration 1->2: Database version upgraded for encryption support")
        }
    }

    /**
     * Version 3 did not change the Room schema. This no-op migration keeps
     * version-2 databases eligible for the version-3-to-4 FTS migration.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) = Unit
    }

    /**
     * Migration from version 3 to 4 - Creates FTS4 virtual tables for full-text search.
     *
     * Creates:
     * - books_fts: FTS4 virtual table for book search (title, author, genre, series)
     * - annotations_fts: FTS4 virtual table for annotation search (selected_text, note_text)
     * - Triggers to keep FTS tables in sync with main tables
     * - Initial population of FTS tables from existing data
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(database: SupportSQLiteDatabase) {
            Log.i(TAG, "Migration 3->4: Creating FTS4 virtual tables and triggers")

            // Keep the external-content tables and triggers identical to Room schema 4.
            database.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `books_fts` USING FTS4(`title` TEXT NOT NULL, `author` TEXT NOT NULL, `genre` TEXT NOT NULL, `series_id` TEXT NOT NULL, `sequence_display_name` TEXT NOT NULL, `asset_id` TEXT NOT NULL, tokenize=porter unicode61, content=`books`)")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_books_fts_BEFORE_UPDATE BEFORE UPDATE ON `books` BEGIN DELETE FROM `books_fts` WHERE `docid`=OLD.`rowid`; END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_books_fts_BEFORE_DELETE BEFORE DELETE ON `books` BEGIN DELETE FROM `books_fts` WHERE `docid`=OLD.`rowid`; END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_books_fts_AFTER_UPDATE AFTER UPDATE ON `books` BEGIN INSERT INTO `books_fts`(`docid`, `title`, `author`, `genre`, `series_id`, `sequence_display_name`, `asset_id`) VALUES (NEW.`rowid`, NEW.`title`, NEW.`author`, NEW.`genre`, NEW.`series_id`, NEW.`sequence_display_name`, NEW.`asset_id`); END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_books_fts_AFTER_INSERT AFTER INSERT ON `books` BEGIN INSERT INTO `books_fts`(`docid`, `title`, `author`, `genre`, `series_id`, `sequence_display_name`, `asset_id`) VALUES (NEW.`rowid`, NEW.`title`, NEW.`author`, NEW.`genre`, NEW.`series_id`, NEW.`sequence_display_name`, NEW.`asset_id`); END")
            database.execSQL("INSERT INTO books_fts(books_fts) VALUES ('rebuild')")
            database.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `annotations_fts` USING FTS4(`selected_text` TEXT NOT NULL, `note_text` TEXT NOT NULL, `asset_id` TEXT NOT NULL, `chapter_index` INTEGER NOT NULL, `cfi_start` TEXT NOT NULL, `cfi_end` TEXT NOT NULL, `annotation_id` TEXT NOT NULL, `type` INTEGER NOT NULL, `color` INTEGER NOT NULL, `created_date` INTEGER NOT NULL, tokenize=porter unicode61, content=`annotations`)")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_annotations_fts_BEFORE_UPDATE BEFORE UPDATE ON `annotations` BEGIN DELETE FROM `annotations_fts` WHERE `docid`=OLD.`rowid`; END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_annotations_fts_BEFORE_DELETE BEFORE DELETE ON `annotations` BEGIN DELETE FROM `annotations_fts` WHERE `docid`=OLD.`rowid`; END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_annotations_fts_AFTER_UPDATE AFTER UPDATE ON `annotations` BEGIN INSERT INTO `annotations_fts`(`docid`, `selected_text`, `note_text`, `asset_id`, `chapter_index`, `cfi_start`, `cfi_end`, `annotation_id`, `type`, `color`, `created_date`) VALUES (NEW.`rowid`, NEW.`selected_text`, NEW.`note_text`, NEW.`asset_id`, NEW.`chapter_index`, NEW.`cfi_start`, NEW.`cfi_end`, NEW.`annotation_id`, NEW.`type`, NEW.`color`, NEW.`created_date`); END")
            database.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_annotations_fts_AFTER_INSERT AFTER INSERT ON `annotations` BEGIN INSERT INTO `annotations_fts`(`docid`, `selected_text`, `note_text`, `asset_id`, `chapter_index`, `cfi_start`, `cfi_end`, `annotation_id`, `type`, `color`, `created_date`) VALUES (NEW.`rowid`, NEW.`selected_text`, NEW.`note_text`, NEW.`asset_id`, NEW.`chapter_index`, NEW.`cfi_start`, NEW.`cfi_end`, NEW.`annotation_id`, NEW.`type`, NEW.`color`, NEW.`created_date`); END")
            database.execSQL("INSERT INTO annotations_fts(annotations_fts) VALUES ('rebuild')")
        }
    }

    /**
     * Migration from version 4 to 5 - Adds per-page PDF text storage, text-only FTS4 virtual table,
     * FTS sync triggers, and book-level PDF extraction progress tracking columns.
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            Log.i(TAG, "Migration 4->5: Adding PDF page text storage and FTS4 index")

            database.execSQL(
                "ALTER TABLE `books` ADD COLUMN `text_extraction_status` INTEGER NOT NULL DEFAULT 0",
            )
            database.execSQL(
                "ALTER TABLE `books` ADD COLUMN `extracted_page_count` INTEGER NOT NULL DEFAULT 0",
            )

            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `pdf_pages` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`asset_id` TEXT NOT NULL, " +
                    "`page_index` INTEGER NOT NULL, " +
                    "`text` TEXT NOT NULL, " +
                    "FOREIGN KEY(`asset_id`) REFERENCES `books`(`asset_id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            database.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_pdf_pages_asset_id_page_index` " +
                    "ON `pdf_pages` (`asset_id`, `page_index`)",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pdf_pages_asset_id` ON `pdf_pages` (`asset_id`)",
            )

            database.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `pdf_pages_fts` USING FTS4(" +
                    "`text` TEXT NOT NULL, tokenize=porter unicode61, content=`pdf_pages`)",
            )

            database.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_UPDATE " +
                    "BEFORE UPDATE ON `pdf_pages` BEGIN DELETE FROM `pdf_pages_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            database.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_BEFORE_DELETE " +
                    "BEFORE DELETE ON `pdf_pages` BEGIN DELETE FROM `pdf_pages_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            database.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_UPDATE " +
                    "AFTER UPDATE ON `pdf_pages` BEGIN INSERT INTO `pdf_pages_fts`(`docid`, `text`) " +
                    "VALUES (NEW.`rowid`, NEW.`text`); END",
            )
            database.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_pdf_pages_fts_AFTER_INSERT " +
                    "AFTER INSERT ON `pdf_pages` BEGIN INSERT INTO `pdf_pages_fts`(`docid`, `text`) " +
                    "VALUES (NEW.`rowid`, NEW.`text`); END",
            )
        }
    }

    /**
     * All migrations in order.
     * Add new migrations to this list.
     */
    val ALL_MIGRATIONS = listOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
    )

    /**
     * Attempts to migrate an existing unencrypted database to encrypted.
     * This should be called before building the Room database if encryption is being enabled.
     *
     * @param context Application context
     * @param dbName Database name
     * @param encryptionKey The encryption key to use
     * @return true if migration was successful or not needed, false if failed
     */
    fun migrateToEncrypted(
        context: Context,
        dbName: String,
        encryptionKey: ByteArray
    ): Boolean {
        val dbFile = File(context.getDatabasePath(dbName).path)

        // If database doesn't exist, no migration needed
        if (!dbFile.exists()) {
            Log.i(TAG, "No existing database found, encryption will be applied on creation")
            return true
        }

        // Check if database is already encrypted by trying to open it without a key
        if (isDatabaseEncrypted(context, dbFile)) {
            Log.i(TAG, "Database appears to already be encrypted")
            return true
        }

        Log.i(TAG, "Migrating unencrypted database to encrypted...")

        try {
            // Load SQLCipher native libraries
            System.loadLibrary("sqlcipher")

            // Open the unencrypted database
            val unencryptedDb = SQLiteDatabase.openOrCreateDatabase(
                dbFile.path,
                "", // Empty password for unencrypted
                null,
                null,
                null,
            )

            // Attach a new encrypted database
            val encryptedDbFile = File("${dbFile.path}.encrypted")
            if (encryptedDbFile.exists()) {
                encryptedDbFile.delete()
            }

            val keyHex = bytesToHex(encryptionKey)
            val escapedPath = encryptedDbFile.path.replace("'", "''")
            unencryptedDb.execSQL(
                "ATTACH DATABASE '$escapedPath' AS encrypted KEY \"x'$keyHex'\""
            )

            // Export schema and data to encrypted database
            unencryptedDb.execSQL("SELECT sqlcipher_export('encrypted')")

            // Detach encrypted database
            unencryptedDb.execSQL("DETACH DATABASE encrypted")

            // Close unencrypted database
            unencryptedDb.close()

            // Replace the original database with the encrypted one
            val walFile = File("${dbFile.path}-wal")
            val shmFile = File("${dbFile.path}-shm")
            walFile.delete()
            shmFile.delete()
            dbFile.delete()

            val encryptedWalFile = File("${encryptedDbFile.path}-wal")
            val encryptedShmFile = File("${encryptedDbFile.path}-shm")
            encryptedWalFile.delete()
            encryptedShmFile.delete()

            if (!encryptedDbFile.renameTo(dbFile)) {
                Log.e(TAG, "Failed to rename encrypted database file")
                return false
            }

            Log.i(TAG, "Database successfully migrated to encrypted")
            return true

        } catch (e: Exception) {
            Log.e(TAG, "Failed to migrate database to encrypted", e)
            return false
        }
    }

    /**
     * Checks if a database file is encrypted by attempting to open it without a key.
     */
    internal fun isDatabaseEncrypted(context: Context, dbFile: File): Boolean {
        var db: SQLiteDatabase? = null
        try {
            System.loadLibrary("sqlcipher")
            db = SQLiteDatabase.openOrCreateDatabase(
                dbFile.path,
                "",
                null,
                null,
                null,
            )
            // If we can open it and query, it's not encrypted (or empty)
            val cursor = db.rawQuery("SELECT count(*) FROM sqlite_master", null)
            cursor.moveToFirst()
            val count = cursor.getInt(0)
            cursor.close()
            db.close()
            // If there are tables but we opened without a key, it's not encrypted
            return count == 0
        } catch (e: SQLiteException) {
            // SQLiteException typically means the database is encrypted or corrupted
            db?.close()
            return true
        } catch (e: Exception) {
            db?.close()
            return false
        }
    }

    /**
     * Converts byte array to hex string.
     */
    internal fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

}

/**
 * Helper class for handling encrypted database creation and migration.
 */
class EncryptedDatabaseHelper(private val context: Context) {

    private val DB_NAME = "reader_database"

    /**
     * Prepares the database for encryption.
     * Handles migration from unencrypted to encrypted if needed.
     */
    fun prepareDatabase(encryptionKey: ByteArray?): Boolean {
        if (encryptionKey == null) {
            // No encryption, nothing to prepare
            return true
        }

        val dbFile = File(context.getDatabasePath(DB_NAME).path)

        // If database doesn't exist, it will be created encrypted
        if (!dbFile.exists()) {
            return true
        }

        // Check if already encrypted
        if (Migrations.isDatabaseEncrypted(context, dbFile)) {
            // Verify we can open with the provided key
            return verifyKey(dbFile, encryptionKey)
        }

        // Migrate from unencrypted to encrypted
        return Migrations.migrateToEncrypted(context, DB_NAME, encryptionKey)
    }

    /**
     * Verifies that the encryption key can open the database.
     */
    private fun verifyKey(dbFile: File, key: ByteArray): Boolean {
        var db: SQLiteDatabase? = null
        try {
            System.loadLibrary("sqlcipher")
            val keyHex = Migrations.bytesToHex(key)
            db = SQLiteDatabase.openOrCreateDatabase(
                dbFile.path,
                "",
                null,
                null,
                null,
            )
            db.execSQL("PRAGMA key = \"x'$keyHex'\"")
            // Try a simple query
            val cursor = db.rawQuery("SELECT 1", null)
            cursor.moveToFirst()
            cursor.close()
            db.close()
            return true
        } catch (e: Exception) {
            db?.close()
            return false
        }
    }

    /**
     * Deletes the database file (for "Forgot Password" scenario).
     */
    fun deleteDatabase(): Boolean {
        val dbFile = File(context.getDatabasePath(DB_NAME).path)
        var success = true

        if (dbFile.exists()) {
            success = dbFile.delete()
        }

        // Delete WAL and SHM files
        File("${dbFile.path}-wal").delete()
        File("${dbFile.path}-shm").delete()

        return success
    }
}
