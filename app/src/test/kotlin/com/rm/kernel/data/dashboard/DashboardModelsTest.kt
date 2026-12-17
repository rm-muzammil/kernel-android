package com.rm.kernel.data.dashboard

import com.rm.kernel.data.Dimension
import com.rm.kernel.data.LifeScoreResult
import com.rm.kernel.data.NetResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardModelsTest {

    @Test
    fun `parses live streak shape including each weekday status and freeze fields`() {
        val raw = """
            {
              "date":"2026-12-17",
              "current":0,
              "longest":3,
              "todayQualified":false,
              "todayPrayersDone":1,
              "rule":"five_prayers",
              "freeze":{"balance":0,"max":2,"earnedEvery":7,"usedToday":false},
              "week":[
                {"date":"2026-12-14","weekday":"Mon","status":"qualified"},
                {"date":"2026-12-15","weekday":"Tue","status":"frozen"},
                {"date":"2026-12-16","weekday":"Wed","status":"missed"},
                {"date":"2026-12-17","weekday":"Thu","status":"today"},
                {"date":"2026-12-18","weekday":"Fri","status":"upcoming"},
                {"date":"2026-12-19","weekday":"Sat","status":"upcoming"},
                {"date":"2026-12-20","weekday":"Sun","status":"upcoming"}
              ],
              "updatedAt":"2026-12-17T16:51:15.650Z"
            }
        """.trimIndent()

        val streak = requireNotNull(parseStreak(raw))
        assertEquals("2026-12-17", streak.date)
        assertEquals(0, streak.current)
        assertEquals(3, streak.longest)
        assertFalse(streak.todayQualified)
        assertEquals(1, streak.todayPrayersDone)
        assertEquals("five_prayers", streak.rule)
        assertEquals(StreakFreeze(0, 2, 7, false), streak.freeze)
        assertEquals(
            listOf("qualified", "frozen", "missed", "today", "upcoming", "upcoming", "upcoming"),
            streak.week.map { it.status }
        )
        assertFalse(streak.isMock)
    }

    @Test
    fun `uses a marked mock streak for a not found endpoint`() {
        val mock = mockPrayerStreak()
        val fallback = streakFallbackFor(NetResult.HttpError(404, "Not found"), null, mock)

        assertEquals(mock, fallback)
        assertTrue(requireNotNull(fallback).isMock)
    }

    @Test
    fun `faith score is extracted as a bounded integer from LifeScoreResult`() {
        val result = LifeScoreResult(
            dimensions = listOf(
                Dimension(slug = "character", name = "Character", score = 70.0),
                Dimension(slug = "faith", name = "Faith", score = 83.8)
            )
        )

        assertEquals(83, result.faithScore())
        assertNull(LifeScoreResult(dimensions = listOf(Dimension(slug = "faith", score = null))).faithScore())
        assertEquals(100, LifeScoreResult(dimensions = listOf(Dimension(slug = "faith", score = 120.0))).faithScore())
    }
}
