package com.alkkuni.core.drawer.repository

import com.alkkuni.core.drawer.entity.DrawerItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query

interface DrawerItemRepository : JpaRepository<DrawerItem, Long> {

    // 최근에 담은 것부터
    fun findAllByMemberIdOrderByCreatedAtDescIdDesc(memberId: Long): List<DrawerItem>

    fun countByMemberId(memberId: Long): Long

    fun existsByMemberIdAndProductId(memberId: Long, productId: Long): Boolean

    // 파생 delete는 행을 읽은 뒤 하나씩 지워서 DELETE 한 번으로 한다
    @Modifying
    @Query("DELETE FROM DrawerItem d WHERE d.memberId = :memberId AND d.productId = :productId")
    fun deleteByMemberIdAndProductId(memberId: Long, productId: Long): Int
}
