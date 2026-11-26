package com.example.data.network

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit-контракт RedGifs API v2, побудований за специфікацією асинхронної бібліотеки redgifs.
 */
interface RedGifsApiService {

    @GET("v2/auth/temporary")
    suspend fun getTemporaryToken(): AuthResponseDto

    @GET("v2/gifs/search")
    suspend fun searchGifs(
        @Query("tags") tags: String? = null,
        @Query("order") order: String = "trending",
        @Query("count") count: Int = 20,
        @Query("page") page: Int = 1,
        @Query("type") type: String = "g"
    ): GifsSearchResponseDto

    @GET("v2/feeds/trending/popular")
    suspend fun getTrendingFeed(
        @Query("count") count: Int = 20,
        @Query("page") page: Int = 1
    ): GifsSearchResponseDto

    @GET("v2/gifs/{id}")
    suspend fun getGifById(
        @Path("id") id: String
    ): SingleGifResponseDto

    @GET("v2/tags/trending")
    suspend fun getTrendingTags(): TrendingTagsResponseDto

    @GET("v2/tags/suggest")
    suspend fun getTagSuggestions(
        @Query("query") query: String
    ): List<String?>

    @GET("v2/search/creators")
    suspend fun searchCreators(
        @Query("query") query: String,
        @Query("count") count: Int = 20,
        @Query("page") page: Int = 1
    ): CreatorsSearchResponseDto

    @GET("v2/users/{username}")
    suspend fun getUserProfile(
        @Path("username") username: String
    ): UserDto

    @GET("v2/users/{username}/search")
    suspend fun searchUserMedia(
        @Path("username") username: String,
        @Query("order") order: String = "new",
        @Query("count") count: Int = 20,
        @Query("page") page: Int = 1,
        @Query("type") type: String = "g"
    ): GifsSearchResponseDto
}
