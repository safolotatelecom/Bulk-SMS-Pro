package com.offlinebulksms

data class ContactItem(
    var name: String,
    var phone: String,
    var consented: Boolean,
    var status: String = "Pending"
)

object BangladeshPhone {
    fun normalize(raw: String): String? {
        var s = raw.trim().replace(Regex("[\\s()\\-]"), "")
        if (s.startsWith("+880")) s = "0" + s.removePrefix("+880")
        else if (s.startsWith("880")) s = "0" + s.removePrefix("880")
        else if (s.startsWith("00880")) s = "0" + s.removePrefix("00880")
        if (s.matches(Regex("^01[3-9]\\d{8}$"))) return s
        return null
    }
}
