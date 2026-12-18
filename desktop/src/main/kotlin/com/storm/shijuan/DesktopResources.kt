package com.storm.shijuan

object BuildConfig {
    const val DEBUG = false
    const val APPLICATION_ID = "com.storm.shijuan"
    const val VERSION_CODE = 113
    const val VERSION_NAME = "4.18"
}

object R {
    object drawable {
        const val ic_launcher = 1
        const val avatar_starwhiteisbusy = 2
        const val avatar_stormsnow2233 = 3
        const val winefox_thanks = 4
        const val stat_sys_download = 5
        const val stat_sys_download_done = 6
        const val stat_notify_error = 7
        const val ic_media_play = 8
        const val ic_media_pause = 9
        const val ic_media_next = 10
        const val ic_media_previous = 11
        const val ic_menu_close_clear_cancel = 12
    }

    object font {
        const val google_sans_bold = 101
        const val google_sans_medium = 102
        const val google_sans_regular = 103
        const val misans_latin = 104
    }

    object string {
        const val app_name = 201
    }

    fun resourcePath(id: Int): String? = when (id) {
        drawable.avatar_starwhiteisbusy -> "drawable/avatar_starwhiteisbusy.jpg"
        drawable.avatar_stormsnow2233 -> "drawable/avatar_stormsnow2233.jpg"
        drawable.winefox_thanks -> "drawable/winefox_thanks.jpg"
        font.google_sans_bold -> "font/google_sans_bold.ttf"
        font.google_sans_medium -> "font/google_sans_medium.ttf"
        font.google_sans_regular -> "font/google_sans_regular.ttf"
        font.misans_latin -> "font/misans_latin.ttf"
        else -> null
    }
}
