package com.adalisk.services.service

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.cache.CacheClient
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.ApiIntegrationDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.util.UUID

const val DEFAULT_API_INTEGRATION_NAME = "API Integration"
const val SERVICE_USER_EMAIL_DOMAIN = "service.local"

data class ApiIntegrationResult(val integration: ApiIntegrationDto, val created: Boolean)

@Singleton
open class ApiIntegrationService(
    private val userRepository: UserRepository,
    private val userRoleRepository: UserRoleRepository,
    private val userGroupRepository: UserGroupRepository,
    private val roleRepository: RoleRepository,
    private val roleTemplateRepository: RoleTemplateRepository,
    private val accountRepository: AccountRepository,
    private val roleService: RoleService,
    private val userService: UserService,
    private val accessControlService: AccessControlService,
    private val userSecurityContext: UserSecurityContext,
    private val cacheClient: CacheClient,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    open suspend fun createApiIntegration(name: String?, accountUid: UUID): ApiIntegrationResult {
        if (!accessControlService.canManageApiIntegrations(accountUid)) {
            log.warn("User ${userSecurityContext.getCurrentUserUid()} attempted to create an API integration in account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to create an API integration in account uid: $accountUid")
        }

        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")

        val role = findOrCreateServiceUserRole(account)

        userRepository.findByAccountIdAndServiceUser(account.id, true)?.let { existing ->
            log.info("Account uid: $accountUid already has the service user ${existing.uid}, returning it")
            return ApiIntegrationResult(existing.toApiIntegrationDto(accountUid, role), created = false)
        }

        val serviceUser = createServiceUser(account, name ?: DEFAULT_API_INTEGRATION_NAME)
        userRoleRepository.save(UserRole(userId = serviceUser.id, roleId = role.id, createdBy = serviceUser.createdBy))

        log.info("Created service user ${serviceUser.uid} with role ${role.uid} in account uid: $accountUid")
        return ApiIntegrationResult(serviceUser.toApiIntegrationDto(accountUid, role), created = true)
    }

    @Transactional
    open suspend fun deleteApiIntegration(accountUid: UUID) {
        if (!accessControlService.canManageApiIntegrations(accountUid)) {
            log.warn("User ${userSecurityContext.getCurrentUserUid()} attempted to delete the API integration of account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to delete the API integration of account uid: $accountUid")
        }

        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        val serviceUser = userRepository.findByAccountIdAndServiceUser(account.id, true)
            ?: throw ObjectNotFoundException("Account with uid $accountUid has no API integration")

        cacheClient.evictItem(cacheKeyForUserPermissions(serviceUser.uid))
        userGroupRepository.deleteByUserId(serviceUser.id)
        userRoleRepository.deleteByUserId(serviceUser.id)
        userRepository.deleteById(serviceUser.id)

        log.info("Deleted service user ${serviceUser.uid} of account uid: $accountUid")
    }

    open suspend fun getServiceUserPermissions(accountUid: UUID): UserEffectivePermissionsDto? {
        val serviceUser = userRepository.findServiceUserByAccountUid(accountUid) ?: return null
        return userService.getUserEffectivePermissions(userUid = serviceUser.uid)
    }

    private suspend fun findOrCreateServiceUserRole(account: Account): Role {
        val template = roleTemplateRepository.findByRoleName(RoleName.SERVICE_USER)
            ?: throw ObjectNotFoundException("Role template ${RoleName.SERVICE_USER} not found")

        roleRepository.findByAccountIdAndRoleTemplateId(account.id, template.id)?.let { return it }

        val createdRole = roleService.createFromTemplateUidForAccount(template.uid, account.id)
        return roleRepository.findByUid(createdRole.uid!!)
            ?: throw ObjectNotFoundException("Role with uid ${createdRole.uid} not found right after creation")
    }

    private suspend fun createServiceUser(account: Account, name: String): User {
        val uid = UUID.randomUUID()
        val createdBy = userSecurityContext.getCurrentUserUid()?.let { userRepository.findByUid(it)?.id }

        return userRepository.save(
            User(
                uid = uid,
                firstName = name,
                lastName = DEFAULT_API_INTEGRATION_NAME,
                email = "api-integration-$uid@$SERVICE_USER_EMAIL_DOMAIN",
                username = uid.toString(),
                accountId = account.id,
                createdBy = createdBy,
                serviceUser = true,
            )
        )
    }

    private fun User.toApiIntegrationDto(accountUid: UUID, role: Role) = ApiIntegrationDto(
        userUid = uid,
        accountUid = accountUid,
        roleUid = role.uid,
        roleName = role.name,
        name = firstName,
        email = email,
    )
}
