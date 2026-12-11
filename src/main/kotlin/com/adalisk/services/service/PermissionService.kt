package com.adalisk.services.service

import com.adalisk.services.auth.Permission
import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleTemplatePermissionRepository
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import java.time.OffsetDateTime
import java.util.UUID

@Singleton
open class PermissionService(
    private val permissionRepository: PermissionRepository,
    private val rolePermissionRepository: RolePermissionRepository,
    private val roleTemplatePermissionRepository: RoleTemplatePermissionRepository,
    private val userSecurityContext: UserSecurityContext,
) {
    suspend fun getPermissionByUid(uid: UUID): PermissionDto {
        val permission = permissionRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Permission with uid $uid not found")
        return permission.toDto()
    }

    suspend fun createPermission(permission: PermissionDto): PermissionDto {
        val permissionEntity = permission.toEntity()
        val savedPermission = permissionRepository.save(permissionEntity)
        return savedPermission.toDto()
    }

    @Transactional
    open suspend fun deletePermission(uid: UUID) {
        val permission = permissionRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Permission with uid $uid not found")

        if (permission.systemPermission) {
            throw IllegalArgumentException("Cannot delete system permission with uid $uid")
        }

        val permissionId = permission.id
        roleTemplatePermissionRepository.deleteByPermissionId(permissionId)
        rolePermissionRepository.deleteByPermissionId(permissionId)
        permissionRepository.deleteById(permissionId)
    }

    @Transactional
    open suspend fun updatePermission(uid: UUID, permission: PermissionDto): PermissionDto {
        val permissionToUpdate = permissionRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Permission with uid $uid not found")

        if (permissionToUpdate.systemPermission) {
            throw IllegalArgumentException("Cannot update system permission with uid $uid")
        }

        permissionToUpdate.disabled = permission.disabled
        permissionToUpdate.name = permission.name
        permissionToUpdate.code = permission.code
        permissionToUpdate.description = permission.description
        permissionToUpdate.billable = permission.billable
        permissionToUpdate.updatedWhen = OffsetDateTime.now()
        val savedPermission = permissionRepository.update(permissionToUpdate)
        return savedPermission.toDto()
    }

    suspend fun getAllPermissions(): List<PermissionDto> {
        return permissionRepository.findAllOrdered().map { it.toDto() }.toList()
    }

    @Transactional
    open suspend fun getPermissionsByAccountUid(accountUid: UUID): List<PermissionDto> {
        val hideRootAdmin = !userSecurityContext.hasRootPermission()
        return permissionRepository.findDistinctByAccountUid(accountUid)
            .filterNot { hideRootAdmin && it.code == Permission.ROOT_ADMIN }
            .map { it.toDto() }
    }

    @Transactional
    open suspend fun updateStatus(uid: UUID, enabled: Boolean): PermissionDto {
        val permission = permissionRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Permission with uid $uid not found")

        if (permission.systemPermission) {
            throw IllegalArgumentException( "Cannot change status of system permission with uid $uid")
        }

        permission.disabled = !enabled
        permission.updatedWhen = OffsetDateTime.now()

        val savedPermission = permissionRepository.update(permission)
        return savedPermission.toDto()
    }
}
