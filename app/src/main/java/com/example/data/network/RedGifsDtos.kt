package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "token") val token: String = ""
)

@JsonClass(generateAdapter = true)
data class GifsSearchResponseDto(
    @Json(name = "page") val page: Int = 1,
    @Json(name = "pages") val pages: Int = 1,
    @Json(name = "total") val total: Int = 0,
    @Json(name = "gifs") val gifs: List<GifDto> = emptyList(),
    @Json(name = "users") val users: List<UserDto> = emptyList(),
    @Json(name = "tags") val tags: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SingleGifResponseDto(
    @Json(name = "gif") val gif: GifDto? = null,
    @Json(name = "user") val user: UserDto? = null
)

@JsonClass(generateAdapter = true)
data class GifDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "createDate") val createDate: Long = 0L,
    @Json(name = "hasAudio") val hasAudio: Boolean = false,
    @Json(name = "width") val width: Int = 720,
    @Json(name = "height") val height: Int = 1280,
    @Json(name = "likes") val likes: Long = 0L,
    @Json(name = "views") val views: Long = 0L,
    @Json(name = "duration") val duration: Double = 0.0,
    @Json(name = "tags") val tags: List<String> = emptyList(),
    @Json(name = "verified") val verified: Boolean = false,
    @Json(name = "userName") val userName: String = "",
    @Json(name = "type") val type: Int = 1,
    @Json(name = "urls") val urls: GifUrlsDto = GifUrlsDto()
)

@JsonClass(generateAdapter = true)
data class GifUrlsDto(
    @Json(name = "hd") val hd: String? = null,
    @Json(name = "sd") val sd: String? = null,
    @Json(name = "poster") val poster: String? = null,
    @Json(name = "thumbnail") val thumbnail: String? = null,
    @Json(name = "vthumbnail") val vthumbnail: String? = null,
    @Json(name = "silent") val silent: String? = null
)

@JsonClass(generateAdapter = true)
data class UserDto(
    @Json(name = "username") val username: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "followers") val followers: Long = 0L,
    @Json(name = "following") val following: Long = 0L,
    @Json(name = "gifs") val gifs: Int = 0,
    @Json(name = "views") val views: Long = 0L,
    @Json(name = "verified") val verified: Boolean = false,
    @Json(name = "profileImageUrl") val profileImageUrl: String? = null,
    @Json(name = "url") val url: String? = null
)

@JsonClass(generateAdapter = true)
data class TrendingTagsResponseDto(
    @Json(name = "tags") val tags: List<TagDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TagDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "count") val count: Long = 0L
)
