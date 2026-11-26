package com.example.data.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "token") val token: String? = null
)

@JsonClass(generateAdapter = true)
data class GifsSearchResponseDto(
    @Json(name = "page") val page: Int? = null,
    @Json(name = "pages") val pages: Int? = null,
    @Json(name = "total") val total: Int? = null,
    @Json(name = "gifs") val gifs: List<GifDto?>? = null,
    @Json(name = "users") val users: List<UserDto?>? = null,
    @Json(name = "tags") val tags: List<String?>? = null
)

@JsonClass(generateAdapter = true)
data class SingleGifResponseDto(
    @Json(name = "gif") val gif: GifDto? = null,
    @Json(name = "user") val user: UserDto? = null
)

@JsonClass(generateAdapter = true)
data class GifDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "createDate") val createDate: Long? = null,
    @Json(name = "hasAudio") val hasAudio: Boolean? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "likes") val likes: Long? = null,
    @Json(name = "views") val views: Long? = null,
    @Json(name = "duration") val duration: Double? = null,
    @Json(name = "tags") val tags: List<String?>? = null,
    @Json(name = "verified") val verified: Boolean? = null,
    @Json(name = "userName") val userName: String? = null,
    @Json(name = "type") val type: Int? = null,
    @Json(name = "urls") val urls: GifUrlsDto? = null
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
    @Json(name = "username") val username: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "description") val description: String? = null,
    @Json(name = "followers") val followers: Long? = null,
    @Json(name = "following") val following: Long? = null,
    @Json(name = "gifs") val gifs: Int? = null,
    @Json(name = "views") val views: Long? = null,
    @Json(name = "verified") val verified: Boolean? = null,
    @Json(name = "profileImageUrl") val profileImageUrl: String? = null,
    @Json(name = "url") val url: String? = null
)

@JsonClass(generateAdapter = true)
data class TrendingTagsResponseDto(
    @Json(name = "tags") val tags: List<TagDto?>? = null
)

@JsonClass(generateAdapter = true)
data class TagDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "count") val count: Long? = null
)

@JsonClass(generateAdapter = true)
data class CreatorsSearchResponseDto(
    @Json(name = "page") val page: Int? = null,
    @Json(name = "pages") val pages: Int? = null,
    @Json(name = "total") val total: Int? = null,
    @Json(name = "items") val items: List<UserDto?>? = null
)
