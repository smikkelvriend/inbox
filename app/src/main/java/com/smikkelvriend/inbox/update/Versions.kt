package com.smikkelvriend.inbox.update

/** Versies vergelijken zoals "v1.2.10" > "1.2.9". */
object Versions {
    fun parse(v: String): List<Int>? {
        val core = v.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
        val parts = core.split(".")
        if (parts.isEmpty() || parts.size > 3) return null
        return parts.map { it.toIntOrNull() ?: return null } + List(3 - parts.size) { 0 }
    }

    /** true als [candidate] nieuwer is dan [current]. Onleesbare versies zijn nooit nieuwer. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate) ?: return false
        val b = parse(current) ?: return true
        for (i in 0 until 3) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }
}
