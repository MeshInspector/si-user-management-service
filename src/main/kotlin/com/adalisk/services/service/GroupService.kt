package com.adalisk.services.service

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.GroupRolesDto
import com.adalisk.services.dto.GroupUsersDto
import com.adalisk.services.dto.GroupsWithRolesListDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Group
import com.adalisk.services.entity.GroupRole
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.projection.toDto as projectionToDto
import com.adalisk.services.projection.toGroupList
import com.adalisk.services.region.RegionAccessPolicy
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.limits.AccountLimit
import com.adalisk.services.limits.AccountLimitsEnforcer
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import kotlinx.coroutines.flow.toList
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID

@Singleton
open class GroupService(
    private val groupRepository: GroupRepository,
    private val userGroupRepository: UserGroupRepository,
    private val groupRoleRepository: GroupRoleRepository,
    private val accountRepository: AccountRepository,
    private val roleRepository: RoleRepository,
    private val cacheClient: CacheClient,
    private val accessControlService: AccessControlService,
    private val regionAccessPolicy: RegionAccessPolicy,
    private val accountLimitsEnforcer: AccountLimitsEnforcer,
) {
    private val log = LoggerFactory.getLogger(this::class.java)

    @Transactional
    open suspend fun getGroupByUid(uid: UUID): GroupDto {
        val group = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")
        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${group.accountId} not found")
        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read group uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read group with uid: $uid")
        }
        return group.toDto(account.uid)
    }

    open suspend fun getGroupsByUids(uids: List<UUID>): List<GroupDto> {
        if (uids.isEmpty()) {
            return emptyList()
        }
        return groupRepository.findSummariesByUids(uids, regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery()).map { it.projectionToDto() }
    }

    @Transactional
    open suspend fun createGroup(group: GroupDto): GroupDto {
        val account = accountRepository.findByUid(group.accountUid) ?: throw ObjectNotFoundException("Account with uid ${group.accountUid} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to create group in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to create group in account uid: ${account.uid}")
        }
        accountLimitsEnforcer.ensureCanCreate(account, AccountLimit.MAX_GROUPS_PER_ACCOUNT) {
            groupRepository.countByAccountId(account.id)
        }
        val groupEntity = group.toEntity(account.id)
        val savedGroup = groupRepository.save(groupEntity)
        assignAutoAssignableRolesOnGroup(savedGroup, account)
        return savedGroup.toDto(account.uid)
    }

    open suspend fun assignAutoAssignableRolesOnGroup(group: Group, account: Account): List<GroupRole> {
        val autoAssignableRoles = roleRepository.findAutoAssignableOnGroupsRolesInAccount(
            account.id, group.id
        )
        return groupRoleRepository.saveAll(autoAssignableRoles.map { role ->
            GroupRole(
                groupId = group.id,
                roleId = role.id
            )
        }).toList()
    }

    @Transactional
    open suspend fun deleteGroup(uid: UUID) {
        val group = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to delete group uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to delete group with uid: $uid")
        }

        val cacheKeys = groupRepository.getAssignedUserUids(group.uid).map { cacheKeyForUserPermissions(it) }

        val groupId = group.id
        userGroupRepository.deleteByGroupId(groupId)
        groupRoleRepository.deleteByGroupId(groupId)
        groupRepository.deleteById(groupId)

        cacheClient.bulkEvict(cacheKeys)
    }

    @Transactional
    open suspend fun updateGroup(uid: UUID, group: GroupDto): GroupDto {
        val groupToUpdate = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")

        val account = accountRepository.findById(groupToUpdate.accountId)
            ?: throw ObjectNotFoundException("Account with id ${groupToUpdate.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to update group uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to update group with uid: $uid")
        }

        val updatedGroup = Group(
            id = groupToUpdate.id,
            uid = groupToUpdate.uid,
            name = group.name,
            accountId = groupToUpdate.accountId,
            disabled = group.disabled,
            createdWhen = groupToUpdate.createdWhen,
            updatedWhen = OffsetDateTime.now(),
            createdBy = groupToUpdate.createdBy
        )

        val savedGroup = groupRepository.update(updatedGroup)
        if (group.disabled != groupToUpdate.disabled) {
            cacheClient.bulkEvict(groupRepository.getAssignedUserUids(uid).map { cacheKeyForUserPermissions(it) })
        }

        return savedGroup.toDto(group.accountUid)
    }

    suspend fun getGroupListWithRolesAndAccount(): GroupsWithRolesListDto {
        val groups = groupRepository.findGroupsWithRolesAndAccount(regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery())
        return groups.toGroupList()
    }

    @Transactional
    open suspend fun getGroupListWithRolesAndAccount(accountUid: UUID): GroupsWithRolesListDto {
        if (!accountRepository.existsByUid(accountUid)) {
            throw ObjectNotFoundException("Account with uid $accountUid not found")
        }

        if (!accessControlService.canManageAccount(accountUid)) {
            throw IllegalAccessException("Insufficient permissions to read groups from account uid: $accountUid")
        }

        val groups = groupRepository.findGroupsWithRolesAndAccountByAccountUid(accountUid)
        return groups.toGroupList()
    }

    @Transactional
    open suspend fun assignRoleToGroup(groupUid: UUID, roleUid: UUID): GroupRole {
        val group = groupRepository.findByUid(groupUid)
            ?: throw ObjectNotFoundException("Group with uid $groupUid not found")
        val role = roleRepository.findByUid(roleUid)
            ?: throw ObjectNotFoundException("Role with uid $roleUid not found")

        if (group.accountId != role.accountId) {
            log.warn("User attempted to assign role uid: $roleUid from a different account to group uid: $groupUid")
            throw IllegalArgumentException("Role account does not match group's account")
        }

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to assign role to group uid: $groupUid in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to assign role to group with uid: $groupUid")
        }

        val result = groupRoleRepository.save(
            GroupRole(
                groupId = group.id,
                roleId = role.id
            )
        )
        cacheClient.bulkEvict(groupRepository.getAssignedUserUids(groupUid).map { cacheKeyForUserPermissions(it) })
        return result
    }

    @Transactional
    open suspend fun unassignRoleFromGroup(groupUid: UUID, roleUid: UUID) {
        val group = groupRepository.findByUid(groupUid)
            ?: throw ObjectNotFoundException("Group with uid $groupUid not found")
        val role = roleRepository.findByUid(roleUid)
            ?: throw ObjectNotFoundException("Role with uid $roleUid not found")

        if (group.accountId != role.accountId) {
            log.warn("User attempted to unassign role uid: $roleUid from a different account on group uid: $groupUid")
            throw IllegalArgumentException("Role account does not match group's account")
        }

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to unassign role from group uid: $groupUid in account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to unassign role from group with uid: $groupUid")
        }

        val result = groupRoleRepository.deleteByGroupIdAndRoleId(group.id, role.id)
        cacheClient.bulkEvict(groupRepository.getAssignedUserUids(groupUid).map { cacheKeyForUserPermissions(it) })
        return result
    }

    @Transactional
    open suspend fun disableGroup(uid: UUID): GroupDto {
        return updateStatus(uid, false)
    }

    @Transactional
    open suspend fun updateStatus(uid: UUID, enabled: Boolean): GroupDto {
        val group = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")
        if (!accessControlService.canManageAccount(account.uid)) {
            log.warn("User attempted to update status of group uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to update status of group with uid: $uid")
        }

        group.disabled = !enabled
        group.updatedWhen = OffsetDateTime.now()

        val savedGroup = groupRepository.update(group)
        cacheClient.bulkEvict(groupRepository.getAssignedUserUids(uid).map { cacheKeyForUserPermissions(it) })
        return savedGroup.toDto(account.uid)
    }

    @Transactional
    open suspend fun getGroupUsers(uid: UUID): GroupUsersDto {
        val group = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")

        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read group users uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read users of group with uid: $uid")
        }

        val assignedUsers = groupRepository.findUsersByGroupUid(uid).map { it.toDto(account.uid, account.accountName) }
        val availableUsers = groupRepository.findAvailableUsersForGroupUid(uid).map { it.toDto(account.uid, account.accountName) }
        return GroupUsersDto(
            groupUid = group.uid,
            assignedUsers = assignedUsers,
            availableUsers = availableUsers
        )
    }

    @Transactional
    open suspend fun getGroupRoles(uid: UUID): GroupRolesDto {
        val group = groupRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Group with uid $uid not found")

        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with id ${group.accountId} not found")

        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read group roles uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read roles of group with uid: $uid")
        }

        val assignedRoles = groupRepository.findRolesByGroupUid(uid).map { it.toDto(account.uid) }
        val availableRoles = groupRepository.findAvailableRolesForGroupUid(uid).map { it.toDto(account.uid) }
        return GroupRolesDto(
            groupUid = group.uid,
            assignedRoles = assignedRoles,
            availableRoles = availableRoles
        )
    }
}
