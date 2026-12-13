package net.sqlcipher.database

import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import net.zetetic.database.sqlcipher.SQLiteDatabase

class SupportOpenHelperFactory(private val passphrase: ByteArray, private val hooked: Boolean = true) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        // Initialize SQLCipher libraries if needed
        try {
            System.loadLibrary("sqlcipher")
        } catch (e: Exception) {
            // Ignore if already loaded
        }
        return FrameworkSQLiteOpenHelperFactory().create(configuration)
    }
}
