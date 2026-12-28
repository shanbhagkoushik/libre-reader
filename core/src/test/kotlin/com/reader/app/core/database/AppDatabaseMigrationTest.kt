package com.reader.app.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.reader.app.core.model.PdfExtractionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun versionThreeSearchUpgradeIndexesExistingRowsAndTracksChanges() {
        // Schema 3 is not exported. Recreate the pre-index state from the v4 base tables.
        helper.createDatabase("migration-search", 4).use { db ->
            for (table in listOf("books", "annotations")) {
                for (event in listOf("BEFORE_UPDATE", "BEFORE_DELETE", "AFTER_UPDATE", "AFTER_INSERT")) {
                    db.execSQL("DROP TRIGGER IF EXISTS room_fts_content_sync_${table}_fts_$event")
                }
                db.execSQL("DROP TABLE ${table}_fts")
            }
            fun insert(table: String, textField: String) {
                val fields = mutableListOf<String>()
                val values = mutableListOf<String>()
                db.query("PRAGMA table_info($table)").use { rows ->
                    while (rows.moveToNext()) {
                        val name = rows.getString(1)
                        fields.add(name)
                        values.add(when {
                            name == textField -> "'original'"
                            name == "asset_id" -> "'book'"
                            rows.getString(2) == "TEXT" -> "''"
                            else -> "1"
                        })
                    }
                }
                db.execSQL("INSERT INTO $table (${fields.joinToString()}) VALUES (${values.joinToString()})")
            }
            insert("books", "title")
            insert("annotations", "selected_text")
            Migrations.MIGRATION_3_4.migrate(db)
            for ((table, field) in listOf("annotations" to "selected_text", "books" to "title")) {
                fun hits(term: String) = db.query(
                    "SELECT docid FROM ${table}_fts WHERE ${table}_fts MATCH '$term'"
                ).use { it.count }
                assertEquals(1, hits("original"))
                db.execSQL("UPDATE $table SET $field = 'changed'")
                assertEquals(0, hits("original"))
                assertEquals(1, hits("changed"))
                db.execSQL("DELETE FROM $table")
                assertEquals(0, hits("changed"))
            }
        }
    }

    @Test
    fun migrate4To5ValidatesSchemaAndPreservesExistingBooks() {
        val dbName = "migration-test-v4-to-v5"

        helper.createDatabase(dbName, 4).use { v4Db ->
            assertTrue(
                "books.asset_id must have a unique index before adding foreign key",
                hasUniqueIndexOnAssetId(v4Db),
            )
            v4Db.execSQL(
                """
                INSERT INTO `books` (
                    `asset_id`, `asset_guid`, `title`, `sort_title`, `author`, `sort_author`,
                    `content_type`, `reading_progress`, `high_watermark_progress`, `is_finished`,
                    `rating`, `genre`, `series_id`, `sequence_number`, `sequence_display_name`,
                    `page_count`, `duration`, `file_size`, `path`, `epub_id`, `cover_url`,
                    `is_locked`, `is_sample`, `date_finished`, `last_engaged_date`, `last_open_date`,
                    `creation_date`, `modification_date`, `author_names_blob`, `genres_blob`,
                    `narrator_names_blob`
                ) VALUES (
                    'pdf-asset-1', 'pdf-asset-1', 'Linear Algebra', 'linear algebra', 'Gilbert', 'gilbert',
                    2, 0.25, 0.25, 0,
                    0, '', '', 0.0, '',
                    120, 0.0, 4096, '/data/books/pdf-asset-1/source.pdf', '', '',
                    0, 0, 0, 1000, 1000,
                    1000, 1000, X'', X'', X''
                )
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(dbName, 5, true, Migrations.MIGRATION_4_5).use { v5Db ->
            v5Db.query(
                "SELECT title, text_extraction_status, extracted_page_count FROM books WHERE asset_id = 'pdf-asset-1'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Linear Algebra", cursor.getString(0))
                assertEquals(PdfExtractionState.NOT_STARTED, cursor.getInt(1))
                assertEquals(0, cursor.getInt(2))
            }

            v5Db.execSQL(
                "INSERT INTO pdf_pages (asset_id, page_index, text) VALUES ('pdf-asset-1', 0, 'Eigenvalues and eigenvectors')",
            )
            v5Db.query(
                """
                SELECT p.asset_id, p.page_index
                FROM pdf_pages_fts
                JOIN pdf_pages p ON p.id = pdf_pages_fts.rowid
                WHERE pdf_pages_fts MATCH 'eigenvalue*' AND p.asset_id = 'pdf-asset-1'
                """.trimIndent(),
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("pdf-asset-1", cursor.getString(0))
                assertEquals(0, cursor.getInt(1))
            }
        }
    }

    @Test
    fun freshV5AndUpgradedV4ToV5HaveIdenticalTablesIndicesAndTriggers() {
        val migratedName = "parity-migrated-v5"
        val freshName = "parity-fresh-v5"

        helper.createDatabase(migratedName, 4).close()
        val migratedDb = helper.runMigrationsAndValidate(migratedName, 5, true, Migrations.MIGRATION_4_5)
        val freshDb = helper.createDatabase(freshName, 5)

        try {
            assertEquals(queryObjectNames(freshDb, "table"), queryObjectNames(migratedDb, "table"))
            assertEquals(queryObjectNames(freshDb, "index"), queryObjectNames(migratedDb, "index"))
            assertEquals(queryTriggers(freshDb), queryTriggers(migratedDb))
            assertEquals(queryTableInfo(freshDb, "books"), queryTableInfo(migratedDb, "books"))
            assertEquals(queryTableInfo(freshDb, "pdf_pages"), queryTableInfo(migratedDb, "pdf_pages"))
        } finally {
            migratedDb.close()
            freshDb.close()
        }
    }

    private fun hasUniqueIndexOnAssetId(db: SupportSQLiteDatabase): Boolean {
        db.query("PRAGMA index_list(`books`)").use { cursor ->
            val nameCol = cursor.getColumnIndexOrThrow("name")
            val uniqueCol = cursor.getColumnIndexOrThrow("unique")
            while (cursor.moveToNext()) {
                val indexName = cursor.getString(nameCol)
                val isUnique = cursor.getInt(uniqueCol) == 1
                if (!isUnique) continue
                db.query("PRAGMA index_info(`$indexName`)").use { info ->
                    val colNameIdx = info.getColumnIndexOrThrow("name")
                    val cols = mutableListOf<String>()
                    while (info.moveToNext()) {
                        cols.add(info.getString(colNameIdx))
                    }
                    if (cols == listOf("asset_id")) return true
                }
            }
        }
        return false
    }

    private fun queryObjectNames(db: SupportSQLiteDatabase, type: String): List<String> {
        val results = mutableListOf<String>()
        db.query(
            "SELECT name FROM sqlite_master WHERE type = ? AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' ORDER BY name",
            arrayOf(type),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursor.getString(0))
            }
        }
        return results
    }

    private fun queryTriggers(db: SupportSQLiteDatabase): Map<String, String> {
        val results = linkedMapOf<String, String>()
        db.query("SELECT name, sql FROM sqlite_master WHERE type = 'trigger' ORDER BY name").use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val normalizedSql = cursor.getString(1).trim().replace(Regex("\\s+"), " ")
                results[name] = normalizedSql
            }
        }
        return results
    }

    private fun queryTableInfo(db: SupportSQLiteDatabase, table: String): List<String> {
        val cols = mutableListOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            val notNullIdx = cursor.getColumnIndexOrThrow("notnull")
            while (cursor.moveToNext()) {
                cols.add("${cursor.getString(nameIdx)}:${cursor.getString(typeIdx)}:${cursor.getInt(notNullIdx)}")
            }
        }
        return cols
    }
}
