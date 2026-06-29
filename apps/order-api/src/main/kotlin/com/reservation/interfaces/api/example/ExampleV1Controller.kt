package com.reservation.interfaces.api.example

import com.reservation.application.example.ExampleFacade
import com.reservation.interfaces.api.ApiResponse
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/examples")
class ExampleV1Controller(
    private val exampleFacade: ExampleFacade,
) {
    @PostMapping
    fun create(@Valid @RequestBody request: ExampleV1Dto.CreateRequest): ApiResponse<ExampleV1Dto.ExampleResponse> =
        exampleFacade.create(request.name, request.description)
            .let { ExampleV1Dto.ExampleResponse.from(it) }
            .let { ApiResponse.success(it) }

    @GetMapping("/{id}/name")
    fun getName(@PathVariable id: Long): ApiResponse<String> =
        ApiResponse.success(exampleFacade.getName(id))
}
