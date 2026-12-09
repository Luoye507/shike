package com.ddlradar.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class DdlDatabaseMigrationTest {
    @Test fun versionOneToTwoOnlyAddsANonNullChatNameWithAnEmptyDefault() {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)) { _, method, args ->
            check(method.name == "execSQL") { "Unexpected migration call: ${method.name}" }
            statements += requireNotNull(args)[0] as String
            Unit
        } as SupportSQLiteDatabase
        val migration = DdlDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)
        migration.migrate(db)
        assertEquals(listOf("ALTER TABLE ddl_tasks ADD COLUMN sourceChatName TEXT NOT NULL DEFAULT ''"), statements)
    }
}
