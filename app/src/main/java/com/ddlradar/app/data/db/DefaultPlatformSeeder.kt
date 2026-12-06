package com.ddlradar.app.data.db

import com.ddlradar.app.data.model.MiniProgramHost
import com.ddlradar.app.data.model.PlatformType

object DefaultPlatformSeeder {

    fun defaultPlatforms(): List<PlatformConfigEntity> = listOf(
        PlatformConfigEntity(
            name = "学习通",
            type = PlatformType.NATIVE_APP,
            packageName = "com.chaoxing.mobile",
            matchKeywords = "学习通,超星,chaoxing",
            colorHex = 0xFF2563EB,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "雨课堂",
            type = PlatformType.NATIVE_APP,
            packageName = "com.xuetangx.ykt",
            matchKeywords = "雨课堂,xuetangx",
            colorHex = 0xFF0EA5E9,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "荷塘雨课堂",
            type = PlatformType.NATIVE_APP,
            packageName = "com.xuetangx.ykt.hetang",
            matchKeywords = "荷塘雨课堂,荷塘",
            colorHex = 0xFF0284C7,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "长江雨课堂",
            type = PlatformType.NATIVE_APP,
            packageName = "com.xuetangx.ykt.changjiang",
            matchKeywords = "长江雨课堂,长江",
            colorHex = 0xFF0369A1,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "微信",
            type = PlatformType.NATIVE_APP,
            packageName = "com.tencent.mm",
            matchKeywords = "微信,课程群",
            colorHex = 0xFF16A34A,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = true
        ),
        PlatformConfigEntity(
            name = "QQ",
            type = PlatformType.NATIVE_APP,
            packageName = "com.tencent.mobileqq",
            matchKeywords = "QQ,班群,课程群",
            colorHex = 0xFF0284C7,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = true
        ),
        PlatformConfigEntity(
            name = "TIM",
            type = PlatformType.NATIVE_APP,
            packageName = "com.tencent.tim",
            matchKeywords = "TIM",
            colorHex = 0xFF2563EB,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = true
        ),
        PlatformConfigEntity(
            name = "钉钉",
            type = PlatformType.NATIVE_APP,
            packageName = "com.alibaba.android.rimet",
            matchKeywords = "钉钉",
            colorHex = 0xFF1D4ED8,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = true
        ),
        PlatformConfigEntity(
            name = "企业微信",
            type = PlatformType.NATIVE_APP,
            packageName = "com.tencent.wework",
            matchKeywords = "企业微信",
            colorHex = 0xFF0D9488,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = true
        ),
        PlatformConfigEntity(
            name = "中国大学MOOC",
            type = PlatformType.NATIVE_APP,
            packageName = "com.netease.edu.ucmooc",
            matchKeywords = "中国大学MOOC,慕课,icourse163",
            colorHex = 0xFF059669,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "智慧树/知到",
            type = PlatformType.NATIVE_APP,
            packageName = "com.able.wisdomtree",
            matchKeywords = "智慧树,知到,zhihuishu",
            colorHex = 0xFF7C3AED,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "U校园",
            type = PlatformType.NATIVE_APP,
            packageName = "com.unipus.ucampus",
            matchKeywords = "U校园,unipus",
            colorHex = 0xFFEA580C,
            isBuiltIn = true,
            listenNotifications = true,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "教务系统",
            type = PlatformType.WEBSITE,
            packageName = "",
            hostApp = MiniProgramHost.NONE,
            targetUrlOrScheme = "",
            matchKeywords = "教务系统,教务处,选课系统,jwxt,评教,考试安排",
            colorHex = 0xFFDC2626,
            isBuiltIn = true,
            listenNotifications = false,
            isChatApp = false
        ),
        PlatformConfigEntity(
            name = "班级小管家",
            type = PlatformType.MINI_PROGRAM,
            packageName = "",
            hostApp = MiniProgramHost.WECHAT,
            targetUrlOrScheme = "",
            matchKeywords = "班级小管家,接龙管家,每日交作业",
            colorHex = 0xFF0D9488,
            isBuiltIn = true,
            listenNotifications = false,
            isChatApp = false
        )
    )

    suspend fun ensureSeeded(platformDao: PlatformDao) {
        if (platformDao.count() == 0) {
            platformDao.insertAll(defaultPlatforms())
        }
    }
}
