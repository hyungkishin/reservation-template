package com.reservation.interfaces.api

data class ApiResponse<T>(
    val meta: Metadata,
    val data: T?,
) {
    data class Metadata(
        val result: Result,
        val errorCode: String?,
        val message: String?,
    ) {
        enum class Result { SUCCESS, FAIL }

        companion object {
            fun success() = Metadata(Result.SUCCESS, null, null)
            fun fail(errorCode: String, message: String) = Metadata(Result.FAIL, errorCode, message)
        }
    }

    companion object {
        fun <T> success(data: T?): ApiResponse<T> = ApiResponse(Metadata.success(), data)
        fun success(): ApiResponse<Unit> = ApiResponse(Metadata.success(), null)
        fun fail(errorCode: String, message: String): ApiResponse<Unit> =
            ApiResponse(Metadata.fail(errorCode, message), null)
    }
}
