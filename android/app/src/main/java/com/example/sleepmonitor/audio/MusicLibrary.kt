package com.example.sleepmonitor.audio

import android.content.Context
import com.example.sleepmonitor.R
import org.json.JSONObject

/** Ghep nhac co san voi cac tep nguoi dung da chon tren dien thoai. */
data class Track(val uri: String, val title: String)

data class Playback(val uri: String = "", val playing: Boolean = false, val error: String = "")

fun Context.musicPrefs() = getSharedPreferences("sleep-audio", Context.MODE_PRIVATE)

fun Context.tracks(): List<Track> {
    val local = JSONObject(musicPrefs().getString("files", "{}")!!)
    return listOf(
            R.raw.nocturne to "Dạ khúc",
            R.raw.rain to "Mưa đêm",
            R.raw.surf to "Sóng biển",
            R.raw.brook to "Suối chảy",
            R.raw.forest to "Rừng sớm",
            R.raw.white to "Nhiễu trắng",
        )
        .map { (res, name) -> Track("android.resource://$packageName/$res", name) } +
        local.keys().asSequence().map { Track(it, local.getString(it)) }.toList()
}
