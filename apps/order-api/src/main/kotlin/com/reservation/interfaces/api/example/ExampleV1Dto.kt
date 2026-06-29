package com.reservation.interfaces.api.example

import com.reservation.application.example.ExampleResult
import jakarta.validation.constraints.NotBlank

class ExampleV1Dto {
    data class CreateRequest(
        @field:NotBlank val name: String,
        @field:NotBlank val description: String,
    )

    data class ExampleResponse(
        val id: Long,
        val name: String,
        val description: String,
    ) {
        companion object {
            fun from(result: ExampleResult) = ExampleResponse(result.id, result.name, result.description)
        }
    }
}
