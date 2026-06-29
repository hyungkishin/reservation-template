package com.reservation.domain.example

import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class ExampleService(
    private val exampleRepository: ExampleRepository,
) {
    @Transactional
    fun create(name: String, description: String): ExampleModel =
        exampleRepository.save(ExampleModel(name, description))

    @Transactional(readOnly = true)
    fun getName(id: Long): String =
        exampleRepository.findNameById(id)
            ?: throw CoreException(ErrorType.NOT_FOUND, "[id=$id] 예시를 찾을 수 없습니다.")
}
