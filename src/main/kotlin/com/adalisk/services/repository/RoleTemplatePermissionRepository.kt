package com.adalisk.services.repository

import com.adalisk.services.entity.RoleTemplatePermission
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository

@JdbcRepository(dialect = Dialect.POSTGRES)
interface RoleTemplatePermissionRepository : CoroutineCrudRepository<RoleTemplatePermission, Long> {
    suspend fun deleteByRoleTemplateId(roleTemplateId: Long)
    suspend fun deleteByPermissionId(permissionId: Long)
    suspend fun deleteByRoleTemplateIdAndPermissionId(roleTemplateId: Long, permissionId: Long)
    suspend fun findByRoleTemplateId(roleTemplateId: Long): List<RoleTemplatePermission>
}
