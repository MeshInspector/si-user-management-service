package com.adalisk.services.service

import com.adalisk.services.auth.Permission
import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.cache.CacheClient
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.RolePermissionsDto
import com.adalisk.services.dto.RoleUsersDto
import com.adalisk.services.dto.RoleWithTemplateDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RolePermission
import com.adalisk.services.entity.RoleTemplate
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toDtoWithTemplate
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.projection.toPaginatedResponse
import com.adalisk.services.region.RegionAccessPolicy
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.limits.AccountLimit
import com.adalisk.services.limits.AccountLimitsEnforcer
import io.micronaut.data.model.Pageable
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID

@Singleton
open class RoleService(
    private val roleRepository: RoleRepository,
    private val userRoleRepository: UserRoleRepository,
    private val groupRoleRepository: GroupRoleRepository,
    private val rolePermissionRepository: RolePermissionRepository,
    private val permissionRepository: PermissionRepository,
    private val accountRepository: AccountRepository,
    private val cacheClient: CacheClient,
    private val roleTemplateRepository: RoleTemplateRepository,
    private val accessControlService: AccessControlService,
    private val regionAccessPolicy: RegionAccessPolicy,
    private val userSecurityContext: UserSecurityContext,
    private val userRepository: UserRepository,
    private val accountLimitsEnforcer: AccountLimitsEnforcer,
) {
    private val log = LoggerFactory.getLogger(this::class.java)
    @Transactional
    open suspend fun getRoleByUid(uid: UUID): RoleDto {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")
        val account = accountRepository.findById(role.accountId)
        val accountUid = account?.uid ?: throw ObjectNotFoundException("Account with uid ${role.accountId} not found")
        if (!accessControlService.canViewAccount(accountUid)) {
            log.warn("User attempted to read role uid: $uid from account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to read role with uid: $uid")
        }
        return role.toDto(accountUid)
    }

    @Transactional
    open suspend fun getRoleWithTemplate(uid: UUID): RoleWithTemplateDto {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")
        val account = accountRepository.findById(role.accountId)
        val accountUid = account?.uid ?: throw ObjectNotFoundException("Account with uid ${role.accountId} not found")
        if (!accessControlService.canViewAccount(accountUid)) {
            log.warn("User attempted to read role uid: $uid from account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to read role with uid: $uid")
        }
        val roleTemplate = role.roleTemplateId?.let { roleTemplateRepository.findById(it) }
        return role.toDtoWithTemplate(accountUid, roleTemplate)
    }

    private suspend fun ensureCanCreateRole(account: Account) =
        accountLimitsEnforcer.ensureCanCreate(account, AccountLimit.MAX_ROLES_PER_ACCOUNT) {
            roleRepository.countByAccountId(account.id)
        }

    @Transactional
    open suspend fun createRole(role: RoleDto): RoleDto {
        val account = accountRepository.findByUid(role.accountUid)
            ?: throw ObjectNotFoundException("Account with uid ${role.accountUid} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to create role in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to create role in account uid: ${account.uid}")
        }
        ensureCanCreateRole(account)
        val roleEntity = role.toEntity(account.id)
        val savedRole = roleRepository.save(roleEntity)
        if (role.autoAssignToUsers) {
            roleRepository.assignRoleToAllUsersInAccount(savedRole.id, account.id)
        }
        if (role.autoAssignToGroups) {
            roleRepository.assignRoleToAllGroupsInAccount(savedRole.id, account.id)
        }
        if (role.autoAssignToUsers || role.autoAssignToGroups) {
            cacheClient.bulkEvict(roleRepository.getUserUidsHavingRole(savedRole.uid).map { cacheKeyForUserPermissions(it) })
        }
        return savedRole.toDto(account.uid)
    }

    @Transactional
    open suspend fun deleteRole(uid: UUID) {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to delete role uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to delete role with uid: $uid")
        }

        if (role.systemRole) {
            throw IllegalArgumentException("Cannot delete system role with uid $uid")
        }
        ensureClientCanEdit(role)

        val cacheKeys = roleRepository.getUserUidsHavingRole(uid).map { cacheKeyForUserPermissions(it) }

        userRoleRepository.deleteByRoleId(role.id)
        groupRoleRepository.deleteByRoleId(role.id)
        rolePermissionRepository.deleteByRoleId(role.id)
        roleRepository.deleteById(role.id)

        cacheClient.bulkEvict(cacheKeys)
    }

    @Transactional
    open suspend fun updateRole(uid: UUID, role: RoleDto): RoleDto {
        val roleToUpdate = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")

        val account = accountRepository.findById(roleToUpdate.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${roleToUpdate.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to update role uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to update role with uid: $uid")
        }

        if (roleToUpdate.systemRole) {
            throw IllegalArgumentException("Cannot update system role with uid $uid")
        }
        ensureClientCanEdit(roleToUpdate)

        val disabledStatusChanged = roleToUpdate.disabled != role.disabled

        roleToUpdate.disabled = role.disabled
        roleToUpdate.name = role.name
        roleToUpdate.description = role.description
        roleToUpdate.autoAssignToUsers = role.autoAssignToUsers
        roleToUpdate.autoAssignToGroups = role.autoAssignToGroups
        roleToUpdate.updatedWhen = OffsetDateTime.now()
        val savedRole = roleRepository.update(roleToUpdate)

        if (disabledStatusChanged) {
            val cacheKeys = roleRepository.getUserUidsHavingRole(uid).map { cacheKeyForUserPermissions(it) }
            cacheClient.bulkEvict(cacheKeys)
        }

        return savedRole.toDto(account.uid)
    }

    suspend fun getRoleListExtended(pageable: Pageable,
                                    accountUid: UUID?,
                                    searchTerm: String?): PaginatedResponse<RoleExtendedDto> {
        accountUid?.let { accessControlService.ensureAccountRegionAccessible(it) }
        val page = roleRepository.findRolesExtended(
            accountUid,
            searchTerm,
            regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery(),
            pageable
        )
        return page.toPaginatedResponse()
    }

    @Transactional
    open suspend fun assignPermissionToRole(roleUid: UUID, permissionUid: UUID): RolePermission {
        val role = roleRepository.findByUid(roleUid)
            ?: throw ObjectNotFoundException("Role with uid $roleUid not found")
        val permission = permissionRepository.findByUid(permissionUid)
            ?: throw ObjectNotFoundException("Permission with uid $permissionUid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to assign permission to role uid: $roleUid in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to assign permission to role uid: $roleUid")
        }
        if (permission.code == Permission.ROOT_ADMIN && !userSecurityContext.hasRootPermission()) {
            log.warn("Non-root user attempted to assign ROOT_ADMIN permission to role uid: $roleUid")
            throw IllegalAccessException("Only root admin can assign ROOT_ADMIN permission")
        }
        ensureClientCanEdit(role)
        if (!userSecurityContext.hasRootPermission() &&
            permissionRepository.findDistinctByAccountUid(account.uid).none { it.id == permission.id }
        ) {
            log.warn("User attempted to assign permission uid: $permissionUid not present in account uid: ${account.uid}")
            throw IllegalAccessException("Permission with uid $permissionUid is not available in the account")
        }

        val result = rolePermissionRepository.save(
            RolePermission(
                roleId = role.id,
                permissionId = permission.id
            )
        )
        detachFromTemplateUpgrades(role)

        val cacheKeys = roleRepository.getUserUidsHavingRole(roleUid).map { cacheKeyForUserPermissions(it) }
        cacheClient.bulkEvict(cacheKeys)

        return result
    }

    @Transactional
    open suspend fun unassignPermissionFromRole(roleUid: UUID, permissionUid: UUID) {
        val role = roleRepository.findByUid(roleUid)
            ?: throw ObjectNotFoundException("Role with uid $roleUid not found")
        val permission = permissionRepository.findByUid(permissionUid)
            ?: throw ObjectNotFoundException("Permission with uid $permissionUid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to unassign permission from role uid: $roleUid in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to unassign permission from role uid: $roleUid")
        }
        if (permission.code == Permission.ROOT_ADMIN && !userSecurityContext.hasRootPermission()) {
            log.warn("Non-root user attempted to unassign ROOT_ADMIN permission from role uid: $roleUid")
            throw IllegalAccessException("Only root admin can unassign ROOT_ADMIN permission")
        }

        if (role.systemRole && permission.systemPermission) {
            throw IllegalArgumentException("Cannot unassign system permission from system role with uid $roleUid")
        }
        ensureClientCanEdit(role)

        val result = rolePermissionRepository.deleteByRoleIdAndPermissionId(role.id, permission.id)
        detachFromTemplateUpgrades(role)

        val cacheKeys = roleRepository.getUserUidsHavingRole(roleUid).map { cacheKeyForUserPermissions(it) }
        cacheClient.bulkEvict(cacheKeys)

        return result
    }

    @Transactional
    open suspend fun updateStatus(uid: UUID, enabled: Boolean): RoleDto {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to update status of role uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to update status of role with uid: $uid")
        }

        if (role.systemRole) {
            throw IllegalArgumentException("Cannot change status of system role with uid $uid")
        }
        ensureClientCanEdit(role)

        role.disabled = !enabled
        role.updatedWhen = OffsetDateTime.now()

        val savedRole = roleRepository.update(role)

        val cacheKeys = roleRepository.getUserUidsHavingRole(uid).map { cacheKeyForUserPermissions(it) }
        cacheClient.bulkEvict(cacheKeys)

        return savedRole.toDto(account.uid)
    }

    @Transactional
    open suspend fun getRoleUsers(uid: UUID): RoleUsersDto {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")

        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read role users uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read users of role with uid: $uid")
        }

        val assignedUsers = roleRepository.findUsersByRoleUid(uid).map { it.toDto(account.uid, account.accountName) }
        val availableUsers = roleRepository.findAvailableUsersForRoleUid(uid).map { it.toDto(account.uid, account.accountName) }
        return RoleUsersDto(
            roleUid = role.uid,
            assignedUsers = assignedUsers,
            availableUsers = availableUsers
        )
    }

    @Transactional
    open suspend fun getRolePermissions(uid: UUID): RolePermissionsDto {
        val role = roleRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Role with uid $uid not found")

        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with id ${role.accountId} not found")
        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read role permissions uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read permissions of role with uid: $uid")
        }

        val hideRootAdmin = !userSecurityContext.hasRootPermission()
        val assignedPermissions = roleRepository.findPermissionsByRoleUid(uid)
            .filterNot { hideRootAdmin && it.code == Permission.ROOT_ADMIN }
            .map { it.toDto() }
        val accountPermissionIds = if (userSecurityContext.hasRootPermission()) {
            null
        } else {
            permissionRepository.findDistinctByAccountUid(account.uid).map { it.id }.toSet()
        }
        val availablePermissions = roleRepository.findAvailablePermissionsForRoleUid(uid)
            .filterNot { hideRootAdmin && it.code == Permission.ROOT_ADMIN }
            .filter { accountPermissionIds == null || it.id in accountPermissionIds }
            .map { it.toDto() }
        return RolePermissionsDto(
            roleUid = role.uid,
            assignedPermissions = assignedPermissions,
            availablePermissions = availablePermissions
        )
    }

    @Transactional
    open suspend fun createFromTemplateUid(templateUid: UUID, role: RoleDto): RoleDto {
        val account = accountRepository.findByUid(role.accountUid)
            ?: throw ObjectNotFoundException("Account with uid ${role.accountUid} not found")

        val roleTemplate = roleTemplateRepository.findByUid(templateUid)
            ?: throw ObjectNotFoundException("Role template with uid $templateUid not found")

        accessControlService.ensureAccountRegionAccessible(account.uid)
        ensureCanCreateRole(account)
        return createRoleFromTemplate(roleTemplate, account.id, account.uid, role.name).toDto(account.uid) // ignore all other fields except name. Later might be changed on edit role page
    }

    @Transactional
    open suspend fun createFromTemplateUidForAccount(templateUid: UUID, accountId: Long): RoleDto {
        val roleTemplate = roleTemplateRepository.findByUid(templateUid)
            ?: throw ObjectNotFoundException("Role template with uid $templateUid not found")

        val account = accountRepository.findById(accountId)
            ?: throw ObjectNotFoundException("Account with id $accountId not found")

        return createRoleFromTemplate(roleTemplate, accountId, account.uid, roleTemplate.roleName).toDto(account.uid)
    }

    @Transactional
    open suspend fun createPlanRolesForAccount(account: Account, planCode: String) {
        val templates = roleTemplateRepository.findPlanTemplatesMissingInAccount(planCode, account.appName.name, account.id)
        templates.forEach { template ->
            val role = createRoleFromTemplate(template, account.id, account.uid, template.roleName)
            if (template.defaultRole) {
                roleRepository.assignRoleToAccountOwners(role.id, account.id)
            }
            log.info("Created role ${role.uid} from $planCode template ${template.uid} in account ${account.uid}")
        }
    }

    @Transactional
    open suspend fun deleteOtherPlanRolesFromAccount(account: Account, planCode: String) {
        if (account.id == AccountService.DEFAULT_ACCOUNT_ID || userRepository.existsRootAdminInAccount(account.id)) {
            return
        }
        roleRepository.findRolesOfOtherPlans(account.id, planCode).forEach { role ->
            userRoleRepository.deleteByRoleId(role.id)
            groupRoleRepository.deleteByRoleId(role.id)
            rolePermissionRepository.deleteByRoleId(role.id)
            roleRepository.deleteById(role.id)
            log.info("Deleted role ${role.uid} of a plan other than $planCode from account ${account.uid}")
        }
    }

    private suspend fun createRoleFromTemplate(
        roleTemplate: RoleTemplate,
        accountId: Long,
        accountUid: UUID,
        roleName: String
    ): Role {
        if (roleTemplate.isRootAdminTemplate() && accountId != AccountService.DEFAULT_ACCOUNT_ID) {
            log.warn("Refused to create a role from the ${RoleName.ROOT_ADMIN} template in account uid: $accountUid")
            throw IllegalArgumentException("The ${RoleName.ROOT_ADMIN} role template can only be used in the MeshLib account")
        }

        val newRole = Role(
            uid = UUID.randomUUID(),
            name = roleName,
            description = roleTemplate.roleDescription,
            disabled = roleTemplate.disabled,
            accountId = accountId,
            systemRole = roleTemplate.systemRole,
            autoAssignToUsers = roleTemplate.autoAssignToUsers,
            autoAssignToGroups = roleTemplate.autoAssignToGroups,
            autoUpgradePermissionList = roleTemplate.autoUpgradePermissionList,
            roleTemplateId = roleTemplate.id,
            priority = roleTemplate.priority,
            clientEditable = roleTemplate.clientEditable,
        )

        val savedRole = roleRepository.save(newRole)

        roleTemplateRepository.copyPermissionsToRole(roleTemplate.id, savedRole.id)
        if (savedRole.autoAssignToUsers) {
            roleRepository.assignRoleToAllUsersInAccount(savedRole.id, accountId)
        }

        if (savedRole.autoAssignToGroups) {
            roleRepository.assignRoleToAllGroupsInAccount(savedRole.id, accountId)
        }

        return savedRole
    }

    private fun ensureClientCanEdit(role: Role) {
        if (!role.clientEditable && !userSecurityContext.hasRootPermission()) {
            log.warn("User attempted to modify non client-editable role uid: ${role.uid}")
            throw IllegalAccessException("Role with uid ${role.uid} can only be modified by a root admin")
        }
    }

    private suspend fun detachFromTemplateUpgrades(role: Role) {
        if (!role.autoUpgradePermissionList) return
        role.autoUpgradePermissionList = false
        role.updatedWhen = OffsetDateTime.now()
        roleRepository.update(role)
    }
}

private fun RoleTemplate.isRootAdminTemplate(): Boolean = systemRole && roleName == RoleName.ROOT_ADMIN
