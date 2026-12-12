package id.nocturne.music.model

@JvmInline
value class SongId(val value: String) {
    init {
        require(value.isNotBlank()) { "SongId must not be blank" }
    }

    override fun toString(): String = value
}

@JvmInline
value class AlbumId(val value: String) {
    init {
        require(value.isNotBlank()) { "AlbumId must not be blank" }
    }

    override fun toString(): String = value
}

@JvmInline
value class ArtistId(val value: String) {
    init {
        require(value.isNotBlank()) { "ArtistId must not be blank" }
    }

    override fun toString(): String = value
}

@JvmInline
value class PlaylistId(val value: String) {
    init {
        require(value.isNotBlank()) { "PlaylistId must not be blank" }
    }

    override fun toString(): String = value
}
