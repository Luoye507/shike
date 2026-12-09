package com.ddlradar.app.data.backup

import com.ddlradar.app.data.db.DdlTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupManagerTest {
    @Test fun chatNameSurvivesBackupExportAndImport() {
        val task = DdlTaskEntity(title = "实验报告", courseName = "软件工程", deadlineEpochMillis = 123,
            sourceChatName = "软件工程课程群")
        val raw = BackupManager.encodeBackup(BackupManager.BackupPayload(schemaVersion = 1,
            tasks = listOf(BackupManager.TaskBackupDto.fromEntity(task))))
        assertEquals(true, raw.contains("\"sourceChatName\": \"软件工程课程群\""))
        val restored = BackupManager.decodeBackup(raw).tasks.single().toEntity()
        assertEquals(task.sourceChatName, restored.sourceChatName)
        assertEquals(task.title, restored.title)
        assertEquals(task.deadlineEpochMillis, restored.deadlineEpochMillis)
    }

    @Test fun legacyV14AndV15BackupsWithoutChatNameRestoreAnEmptyName() {
        val raw = """{"schemaVersion":1,"tasks":[{"title":"旧作业","courseName":"软件工程","deadlineEpochMillis":123}]}"""
        val task = BackupManager.decodeBackup(raw).tasks.single().toEntity()
        assertEquals("", task.sourceChatName)
        assertEquals("旧作业", task.title)
    }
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
