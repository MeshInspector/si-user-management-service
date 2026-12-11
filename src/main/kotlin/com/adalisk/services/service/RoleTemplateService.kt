package com.adalisk.services.service

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.dto.RoleTemplatePermissionsDto
import com.adalisk.services.entity.RoleTemplatePermission
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplatePermissionRepository
import com.adalisk.services.repository.RoleTemplateRepository
import io.micronaut.data.model.Page
import io.micronaut.data.model.Pageable
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import java.util.UUID

@Singleton
open class RoleTemplateService(
    private val roleTemplateRepository: RoleTemplateRepository,
    private val roleTemplatePermissionRepository: RoleTemplatePermissionRepository,
    private val roleRepository: RoleRepository,
    private val permissionRepository: PermissionRepository,
    private val cacheClient: CacheClient,
) {
    @Transactional
    open suspend fun getByUid(uid: UUID): RoleTemplateDto {
        return roleTemplateRepository.findByUid(uid)?.toDto()
            ?: throw ObjectNotFoundException("Role Template with uid $uid not found")
    }

    @Transactional
    open suspend fun deleteByUid(uid: UUID) {
        val roleTemplate = roleTemplateRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role Template with uid $uid not found")

        roleTemplatePermissionRepository.deleteByRoleTemplateId(roleTemplate.id)
        roleRepository.clearReferenceToTemplate(roleTemplate.id)
        roleTemplateRepository.deleteByUid(uid)
    }

    @Transactional
    open suspend fun create(template: RoleTemplateDto): RoleTemplateDto {
        return roleTemplateRepository.save(
            template.toEntity()
        ).toDto()
    }

    @Transactional
    open suspend fun update(uid: UUID, template: RoleTemplateDto): RoleTemplateDto {
        val toUpdate = roleTemplateRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role Template with id $uid not found")

        val existing = roleTemplateRepository.findByRoleName(template.roleName)
        if (existing != null && existing.id != toUpdate.id) {
            throw IllegalStateException("RoleTemplate with name ${template.roleName} already exists")
        }

        val updated = toUpdate.copy(
            roleName = template.roleName,
            roleDescription = template.roleDescription,
            autoAssignToUsers = template.autoAssignToUsers,
            autoAssignToGroups = template.autoAssignToGroups,
            autoUpgradePermissionList = template.autoUpgradePermissionList,
            systemRole = template.systemRole,
            disabled = template.disabled,
            defaultRole = template.defaultRole,
            appName = template.appName,
            planCode = template.planCode,
        )
        return roleTemplateRepository.update(updated).toDto()
    }

    @Transactional
    open suspend fun assignPermissionToRoleTemplate(roleTemplateUid: UUID, permissionUid: UUID): RoleTemplatePermission {
        val roleTemplate = roleTemplateRepository.findByUid(roleTemplateUid)
            ?: throw ObjectNotFoundException("Role template with uid $roleTemplateUid not found")
        val permission = permissionRepository.findByUid(permissionUid)
            ?: throw ObjectNotFoundException("Permission with uid $permissionUid not found")

        val result = roleTemplatePermissionRepository.save(
            RoleTemplatePermission(
                roleTemplateId = roleTemplate.id,
                permissionId = permission.id
            )
        )

        if (roleTemplate.autoUpgradePermissionList) {
            roleRepository.assignPermissionOnRolesFromTemplate(roleTemplate.id, permission.id)
            val cacheKeys = roleTemplateRepository.getUserUidsHavingRoleTemplate(roleTemplate.id)
                .map { cacheKeyForUserPermissions(it) }
            cacheClient.bulkEvict(cacheKeys)
        }

        return result
    }

    @Transactional
    open suspend fun getRoleTemplatePermissions(roleTemplateUid: UUID): RoleTemplatePermissionsDto {
        val roleTemplate = roleTemplateRepository.findByUid(roleTemplateUid)
            ?: throw ObjectNotFoundException("Role template with uid $roleTemplateUid not found")

        val assignedPermissions = roleTemplateRepository.findPermissionsByRoleTemplateId(roleTemplate.id).map { it.toDto() }
        val availablePermissions = roleTemplateRepository.findAvailablePermissionsForRoleTemplateId(roleTemplate.id).map { it.toDto() }
        return RoleTemplatePermissionsDto(
            assignedPermissions = assignedPermissions,
            availablePermissions = availablePermissions
        )
    }

    @Transactional
    open suspend fun unassignPermissionFromRoleTemplate(roleTemplateUid: UUID, permissionUid: UUID) {
        val roleTemplate = roleTemplateRepository.findByUid(roleTemplateUid)
            ?: throw ObjectNotFoundException("Role template with uid $roleTemplateUid not found")
        val permission = permissionRepository.findByUid(permissionUid)
            ?: throw ObjectNotFoundException("Permission with uid $permissionUid not found")

        roleTemplatePermissionRepository.deleteByRoleTemplateIdAndPermissionId(
            roleTemplate.id,
            permission.id
        )

        if (roleTemplate.autoUpgradePermissionList) {
            roleRepository.unassignPermissionFromRolesFromTemplate(roleTemplate.id, permission.id)
            val cacheKeys = roleTemplateRepository.getUserUidsHavingRoleTemplate(roleTemplate.id)
                .map { cacheKeyForUserPermissions(it) }
            cacheClient.bulkEvict(cacheKeys)
        }
    }

    @Transactional
    open suspend fun list(pageable: Pageable, searchTerm: String?): Page<RoleTemplateDto> {
        val trimmedSearchTerm = searchTerm?.trim()
        return roleTemplateRepository.findByKeyword(trimmedSearchTerm, pageable).map { it.toDto() }
    }
}