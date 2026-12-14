package com.example.sleepmonitor.domain

// Che do tu dong dung gio dia phuong. Gia tri cu khong hop le se tro ve tu dong.
enum class AppearanceMode(val label: String) {
    AUTOMATIC("Tự động"),
    LIGHT("Sáng"),
    DARK("Tối");

    companion object {
        fun fromStored(value: String?) = entries.firstOrNull { it.name == value } ?: AUTOMATIC
    }
}

fun usesDarkTheme(mode: AppearanceMode, hour: Int): Boolean =
    when (mode) {
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
        AppearanceMode.AUTOMATIC -> hour !in 6..17
    }
