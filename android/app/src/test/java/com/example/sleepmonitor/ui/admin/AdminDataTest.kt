package com.example.sleepmonitor.ui.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AdminDataTest {
    private val members = listOf(
        Member("1", "Đặng Thảo", 100, 400, 3, false),
        Member("2", "Ánh", 101, 0, 0, true),
        Member("3", "Mai", 102, 0, 0, false),
        Member("4", "An", 103, 450, 0, false)
    )

    @Test fun searchAndFilters() {
        fun names(query: String = "", group: Group = Group.ALL, order: Order = Order.NEWEST) =
            members.filtered(query, group, order).map { it.name }
        assertEquals(listOf("Đặng Thảo"), names("  DANG thao ", Group.MULTIPLE))
        assertEquals(listOf("Mai"), names(group = Group.UNUSED))
        assertEquals(emptyList<Member>(), members.filtered("", Group.UNUSED, Order.NEWEST, now = 200))
        assertEquals(listOf("Ánh"), names("Anh", Group.LOCKED))
        assertEquals(listOf("Đặng Thảo"), names(group = Group.ACTIVE))
        assertEquals(listOf("An", "Ánh", "Đặng Thảo", "Mai"), names(order = Order.NAME))
        assertEquals("An", names(order = Order.RECENT).first())
        assertEquals("Đặng Thảo", names(order = Order.SESSIONS).first())
    }

    @Test fun adminAddressAcceptsLocalHttpAndRemoteHttpsOnly() {
        for (url in listOf("http://10.0.2.2:8080", "http://172.20.10.7:8080", "http://192.168.1.20:8080", "https://sleep.example.org")) {
            assertEquals(url, serverAddress(" $url/ "))
        }
        for (url in listOf("http://sleep.example.org", "http://192.168.1.300:80", "http://172.32.0.1",
            "https://example.org/api", "https://admin@example.org", "http://localhost:99999", "https://example.org?query")) {
            assertThrows(IllegalArgumentException::class.java) { serverAddress(url) }
        }
    }
}
