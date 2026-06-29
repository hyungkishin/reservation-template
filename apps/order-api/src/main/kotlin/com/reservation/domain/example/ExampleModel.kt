package com.reservation.domain.example

import com.reservation.jpa.BaseEntity
import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table

/**
 * 도메인 모델이자 JPA @Entity (베이스 컨벤션: 엔티티-도메인 미분리).
 * 쓰기는 이 엔티티로, 조회는 jOOQ 로 한다.
 */
@Entity
@Table(name = "example")
class ExampleModel(
    name: String,
    description: String,
) : BaseEntity() {
    @Column(name = "name", nullable = false)
    var name: String = name
        protected set

    @Column(name = "description", nullable = false)
    var description: String = description
        protected set

    init {
        if (name.isBlank()) throw CoreException(ErrorType.BAD_REQUEST, "이름은 비어있을 수 없습니다.")
        if (description.isBlank()) throw CoreException(ErrorType.BAD_REQUEST, "설명은 비어있을 수 없습니다.")
    }
}
