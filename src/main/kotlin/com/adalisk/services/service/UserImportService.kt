package com.adalisk.services.service

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.context.annotation.Value
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.util.UUID

@Singleton
open class UserImportService(
    private val userService: UserService,
    @Value("\${cognito.user-pool-id}")
    private val userPoolId: String,
    private val roleRepository: RoleRepository,
    private val accountRepository: AccountRepository,
    private val userRepository: UserRepository,
    private val rolePermissionRepository: RolePermissionRepository,
    private val userRoleRepository: UserRoleRepository,
    private val userGroupRepository: UserGroupRepository,
    private val backgroundTaskManager: BackgroundTaskManager,
    private val cognitoClientService: CognitoIdentityProviderWrapper,
    private val cacheClient: CacheClient,
    private val accountService: AccountService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open suspend fun reImportUsersAsync() {
        backgroundTaskManager.runBackground {
            reImportUsersAndLog()
        }
    }

    open suspend fun reImportUsersAndLog() {
        val startTime = System.currentTimeMillis()

        log.info("Starting user import from Cognito with user pool ID: $userPoolId in the background task.")
        val importStartTime = System.currentTimeMillis()
        val updatedUsersCount = importAllUsers()
        log.info("Imported $updatedUsersCount users successfully. Import took ${System.currentTimeMillis() - importStartTime} ms, Overall elapsed time: ${System.currentTimeMillis() - startTime} ms")
    }

    open suspend fun importAllUsers(): Int {
        val importedUsersNumber = cognitoClientService.iterateOverAllUsers { usersChunk ->
            importUsersChunk(usersChunk)
            log.info("Imported ${usersChunk.size} users in this batch")
        }
        log.info("Imported $importedUsersNumber users successfully from Cognito.")
        return importedUsersNumber
    }

    /**
     * Transactional over only one chunk of users. 60 in avg.
     */
    @Transactional
    open suspend fun importUsersChunk(users: List<UserDto>) {
        val userUids = users.mapNotNull { it.uid }
        if (userUids.isNotEmpty()) {
            val rolesIdToBeDeleted = roleRepository.findRoleIdsWithOnlyOneUserByUserUids(userUids)
            rolePermissionRepository.deleteRolesWithOnlyOneUserByUserUids(userUids)
            userRoleRepository.deleteForRolesWithOnlyOneUserByUserUids(userUids)
            roleRepository.deleteByIds(rolesIdToBeDeleted)
            userGroupRepository.deleteByUserUids(userUids)
        }
        users.forEach { user -> importOneUser(user) }
    }

    open suspend fun importOneUser(user: UserDto) {
        try {
            log.info("Importing user: $user")
            val userUid: UUID = user.uid ?: throw ObjectNotFoundException("User UID is null")
            if (userService.userExists(userUid)) {
                log.info("User exists: $user")
                val userDtoForUpdate = UpdateUserDto(
                    firstName = user.firstName,
                    lastName = user.lastName,
                    accountUid = user.accountUid,
                    disabled = user.disabled
                )
                val updatedUserDto = userService.updateUser(userUid, userDtoForUpdate, false)
                if (updatedUserDto.accountUid == null) {
                    throw ObjectNotFoundException("Account UID is null")
                }
                val existingAccount = accountRepository.findByUid(updatedUserDto.accountUid!!)
                    ?: throw ObjectNotFoundException("Account with uid ${updatedUserDto.accountUid} not found")
                val existingUser = userRepository.findByUid(userUid) ?: throw ObjectNotFoundException("User with uid $userUid not found")
                userService.assignDefaultRolesOnUser(existingUser, existingAccount)
                userService.assignAutoAssignableRolesOnUser(existingUser, existingAccount)
                userService.assignRootAdminRoleIfNeeded(existingUser, existingAccount)
            } else {
                log.info("Importing new user: $user")
                val accountDto = AccountDto(accountName = userService.formAccountName(user), appName = AppName.MESHINSPECTOR)
                val createdAccountEntity = accountService.createAccount(accountDto)
                userService.createUserInAccount(user, createdAccountEntity)
            }
            cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
        } catch (e: IllegalArgumentException) {
            log.error("Error while importing user: ${user}. Error: ${e.message}")
        }
    }

    @Transactional
    open suspend fun importUserByEmail(email: String): Int {
        val usersToBeImported = cognitoClientService.findUsersByEmail(email)
        if (usersToBeImported.isEmpty()) {
            throw ObjectNotFoundException("User with email $email not found")
        }
        importUsersChunk(usersToBeImported)
        log.info("Imported user $usersToBeImported successfully from Cognito.")
        return 1
    }
}
