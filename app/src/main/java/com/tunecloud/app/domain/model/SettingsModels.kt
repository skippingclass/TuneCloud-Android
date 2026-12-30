package com.tunecloud.app.domain.model

data class ServerConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
) {
    val isValid: Boolean
        get() = baseUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    fun normalizedBaseUrl(): String {
        val trimmed = baseUrl.trim().removeSuffix("/")
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}

enum class ThemeMode(val label: String) {
    MIDNIGHT("Midnight (TuneCloud)"),
    AMOLED("AMOLED Black"),
    LIGHT("Светлая"),
    SYSTEM("Системная"),
}

enum class StreamQuality(
    val label: String,
    val shortLabel: String,
    val formatParam: String?,
    val maxBitRateKbps: Int?,
) {
    ORIGINAL("Оригинал (Bit-perfect)", "ORIG", null, null),
    OPUS_192("Opus 192 kbps", "OPUS", "opus", 192),
    OPUS_128("Opus 128 kbps", "OPUS", "opus", 128),
    AAC_256("AAC 256 kbps", "AAC", "aac", 256),
    MP3_320("MP3 320 kbps", "MP3", "mp3", 320),
    MP3_192("MP3 192 kbps", "MP3", "mp3", 192),
}

enum class AlbumListType(val apiValue: String, val label: String) {
    RECENT("recent", "Недавно прослушанные"),
    NEWEST("newest", "Недавно добавленные"),
    FREQUENT("frequent", "Часто слушаемые"),
    RANDOM("random", "Случайные"),
    ALPHABETICAL_BY_NAME("alphabeticalByName", "По названию"),
    ALPHABETICAL_BY_ARTIST("alphabeticalByArtist", "По артисту"),
    STARRED("starred", "Избранные"),
}

enum class GridDensity(val columns: Int, val label: String) {
    STANDARD(2, "Стандартная"),
    COMPACT(3, "Компактная"),
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.MIDNIGHT,
    val useDynamicWallpaperColors: Boolean = false,
    val streamQuality: StreamQuality = StreamQuality.ORIGINAL,
    val audioCacheMaxMb: Int = 512,
    val gridDensity: GridDensity = GridDensity.STANDARD,
)
