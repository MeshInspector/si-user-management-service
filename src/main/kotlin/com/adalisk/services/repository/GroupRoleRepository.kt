package com.adalisk.services.repository

import com.adalisk.services.entity.GroupRole
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository

@JdbcRepository(dialect = Dialect.POSTGRES)
interface GroupRoleRepository : CoroutineCrudRepository<GroupRole, Long> {
    suspend fun deleteByGroupIdAndRoleId(groupId: Long, roleId: Long)
    suspend fun deleteByGroupId(groupId: Long)
    suspend fun deleteByRoleId(roleId: Long)

    @Query("DELETE FROM group_roles WHERE role_id IN (SELECT id FROM roles WHERE account_id = :accountId)")
    suspend fun deleteByAccountId(accountId: Long)

    @Query("SELECT * FROM group_roles ORDER BY id")
    suspend fun findAllOrdered(): List<GroupRole>
}
