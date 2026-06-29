package com.reservation.application.example

import com.reservation.domain.example.ExampleModel

data class ExampleResult(
    val id: Long,
    val name: String,
    val description: String,
) {
    companion object {
        fun from(model: ExampleModel) = ExampleResult(model.id, model.name, model.description)
    }
}
