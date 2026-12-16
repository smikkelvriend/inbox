package com.smikkelvriend.inbox.data

import android.content.Context

object Prefs {
    private fun p(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Meldingen van de originele apps weghalen, zodat je alleen die van Inbox ziet. */
    fun hideOriginals(context: Context): Boolean = p(context).getBoolean("hide_originals", true)
    fun setHideOriginals(context: Context, on: Boolean) = p(context).edit().putBoolean("hide_originals", on).apply()
}
