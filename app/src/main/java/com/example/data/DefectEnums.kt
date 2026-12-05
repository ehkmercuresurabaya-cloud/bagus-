package com.example.data

enum class DefectDepartment(val label: String, val shortCode: String) {
    ENGINEERING("Engineering", "ENG"),
    HOUSEKEEPING("Housekeeping", "HK"),
    PUBLIC_AREA("Public Area", "PA"),
    FRONT_OFFICE("Front Office", "FO"),
    FB_SERVICE("F&B / Kitchen", "FB"),
    IT_SECURITY("IT & Security", "SEC");

    companion object {
        fun fromString(raw: String?): DefectDepartment {
            val v = raw?.trim()?.lowercase().orEmpty()
            return when {
                v.contains("eng") || v.contains("teknik") || v.contains("mep") -> ENGINEERING
                v.contains("house") || v.contains("hk") || v.contains("kamar") -> HOUSEKEEPING
                v.contains("public") || v.contains("pa") || v.contains("lobby") -> PUBLIC_AREA
                v.contains("front") || v.contains("fo") || v.contains("recep") -> FRONT_OFFICE
                v.contains("f&b") || v.contains("fb") || v.contains("kitchen") || v.contains("rest") -> FB_SERVICE
                v.contains("it") || v.contains("sec") || v.contains("cctv") -> IT_SECURITY
                else -> ENGINEERING
            }
        }
    }
}

enum class DefectPriority(val label: String, val sortOrder: Int) {
    URGENT("Urgent", 0),
    HIGH("High", 1),
    MEDIUM("Medium", 2),
    LOW("Low", 3);

    companion object {
        fun fromString(raw: String?): DefectPriority {
            val v = raw?.trim()?.lowercase().orEmpty()
            return when {
                v.contains("urg") || v.contains("kritis") || v.contains("darurat") -> URGENT
                v.contains("high") || v.contains("tinggi") || v.contains("major") -> HIGH
                v.contains("low") || v.contains("rendah") || v.contains("minor") -> LOW
                else -> MEDIUM
            }
        }
    }
}

enum class DefectStatus(val label: String, val sortOrder: Int) {
    OPEN("Open", 0),
    IN_PROGRESS("In Progress", 1),
    RESOLVED("Resolved", 2),
    VERIFIED("Verified", 3);

    companion object {
        fun fromString(raw: String?): DefectStatus {
            val v = raw?.trim()?.lowercase().orEmpty()
            return when {
                v.contains("verif") || v.contains("closed") || v.contains("ok") -> VERIFIED
                v.contains("resolv") || v.contains("done") || v.contains("selesai") || v.contains("fixed") -> RESOLVED
                v.contains("prog") || v.contains("proses") || v.contains("kerja") -> IN_PROGRESS
                else -> OPEN
            }
        }
    }
}

object DefectCategoryPresets {
    val items = listOf(
        "AC / HVAC",
        "Plumbing & Sanitary",
        "Electrical & Lighting",
        "Door Lock & Keycard",
        "Furniture & Woodwork",
        "Wall, Paint & Ceiling",
        "Flooring & Carpet",
        "Housekeeping & Linen",
        "TV, Wi-Fi & Electronics",
        "Safety & Fire Alarm",
        "Lainnya"
    )
}
