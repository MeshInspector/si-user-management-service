package com.adalisk.services.repository

import com.adalisk.services.entity.Permission
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface PermissionRepository : CoroutineCrudRepository<Permission, Long> {
    suspend fun findByUid(uid: UUID): Permission?

    @Query("SELECT * FROM permissions ORDER BY id")
    suspend fun findAllOrdered(): List<Permission>

    suspend fun findByCode(code: String): Permission
    suspend fun findByCodeInList(codes: List<String>): List<Permission>

    @Query(
        """
    SELECT DISTINCT p.*
    FROM permissions p
    JOIN role_permissions rp ON p.id = rp.permission_id
    JOIN roles r ON r.id = rp.role_id
    JOIN accounts a ON a.id = r.account_id
    WHERE a.uid = :accountUid
    ORDER BY p.id
    """
    )
    suspend fun findDistinctByAccountUid(accountUid: UUID): List<Permission>
}
