package com.ddlradar.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupManagerTest {
    @Test fun acceptsSupportedSchemaAndIgnoresLegacyUnknownFields() {
        BackupManager.validateBackup("""{"schemaVersion":1,"legacyAiSettings":{"apiKey":"legacy"},"tasks":[],"platforms":[]}""")
    }

    @Test fun rejectsUnsupportedSchemaVersions() {
        listOf(0, -1, 2).forEach { version ->
            val error = assertThrows(IllegalArgumentException::class.java) {
                BackupManager.validateBackup("""{"schemaVersion":$version}""")
            }
            assertEquals(true, error.message!!.contains("schemaVersion"))
        }
    }

    @Test fun rejectsIllegalEnumWithFieldAndValue() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            BackupManager.validateBackup("""{"schemaVersion":1,"tasks":[{"title":"T","courseName":"C","deadlineEpochMillis":1,"status":"UNKNOWN"}]}""")
        }
        assertEquals(true, error.message!!.contains("tasks[0].status"))
        assertEquals(true, error.message!!.contains("UNKNOWN"))
    }
}
