package com.alkkuni.core.drawer.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDateTime

/**
 * 서랍에 담긴 제품(V27). 회원·제품과는 FK 값만 둔다(ProductIngredient와 같은 방식).
 */
@Entity
@Table(name = "drawer_item")
class DrawerItem(
    @Column(nullable = false)
    val memberId: Long,
    @Column(nullable = false)
    val productId: Long,
    @Column(nullable = false)
    val createdAt: LocalDateTime,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}
