package com.adalisk.services.utils

import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.Permission
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RolePermission
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.auth.Permission.ROOT_ADMIN as ROOT_ADMIN_PERMISSION
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import jakarta.inject.Singleton
import java.util.Date
import java.util.UUID

@Singleton
class UserGeneratorForSecurityPass(
    private val userRepository: UserRepository,
    private val permissionRepository: PermissionRepository,
    private val roleRepository: RoleRepository,
    private val rolePermissionRepository: RolePermissionRepository,
    private val userRoleRepository: UserRoleRepository,
    private val accountBillingStateRepository: AccountBillingStateRepository,
) {

    fun generateTestJwt(sub: String = "00000000-0000-0000-0000-0000000000ad"): String {
        return Jwts.builder()
            .subject(sub)
            .issuedAt(Date())
            .expiration(Date(System.currentTimeMillis() + 3600_000))
            .signWith(
                Keys.hmacShaKeyFor("this_is_a_very_very_long_32byte_test_secret_key".toByteArray()),
            )
            .compact()
    }

    suspend fun createRootAdmin(
        account: Account,
        uid: UUID,
        email: String,
        regionRestrictedAccess: Boolean = false,
    ): User = createUserWithPermission(account, uid, email, ROOT_ADMIN_PERMISSION, regionRestrictedAccess)

    suspend fun createUserWithPermission(
        account: Account,
        uid: UUID,
        email: String,
        permissionCode: String,
        regionRestrictedAccess: Boolean = false,
    ): User {
        val user = userRepository.save(
            User(
                uid = uid,
                firstName = "Test",
                lastName = email,
                email = email,
                accountId = account.id,
                username = email,
                regionRestrictedAccess = regionRestrictedAccess,
            )
        )
        val permission = permissionRepository.findByCodeInList(listOf(permissionCode)).firstOrNull()
            ?: permissionRepository.save(
                Permission(
                    uid = UUID.randomUUID(),
                    name = permissionCode,
                    code = permissionCode,
                    description = permissionCode,
                    disabled = false,
                    systemPermission = true,
                )
            )
        val role = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "$permissionCode role ${UUID.randomUUID()}",
                accountId = account.id,
                disabled = false,
                description = permissionCode,
                systemRole = false,
            )
        )
        rolePermissionRepository.save(RolePermission(roleId = role.id, permissionId = permission.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role.id))
        if (accountBillingStateRepository.findByAccountId(account.id) == null) {
            accountBillingStateRepository.save(
                AccountBillingState(
                    accountId = account.id,
                    planCode = BillingPlan.PlanCode.TRIAL,
                    planName = BillingPlan.PlanName.TRIAL,
                    billingPlanStatus = BillingPlanStatus.TRIAL,
                    accessStatus = AccessStatus.ACTIVE,
                    canPerformBillableOperations = true,
                )
            )
        }
        return user
    }

    suspend fun createUserWithAdminPermissions(account: Account): User {
        val user = userRepository.save(
            User(
                uid = UUID.fromString("00000000-0000-0000-0000-0000000000ad"),
                firstName = "Test",
                lastName = "User",
                email = "test.user@example.com",
                accountId = account.id,
                disabled = false,
                systemUser = false,
                username = "testuser"
            )
        )

        val permission = permissionRepository.save(
            Permission(
                uid = UUID.randomUUID(),
                name = "Root Admin",
                code = ROOT_ADMIN_PERMISSION,
                description = "Root Admin Permission",
                disabled = false,
                systemPermission = true
            )
        )

        val role = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Admin Role",
                accountId = account.id,
                disabled = false,
                description = "Admin Role",
                systemRole = true
            )
        )

        rolePermissionRepository.save(
            RolePermission(
                roleId = role.id,
                permissionId = permission.id
            )
        )

        userRoleRepository.save(
            UserRole(
                userId = user.id,
                roleId = role.id
            )
        )

        if (accountBillingStateRepository.findByAccountId(account.id) == null) {
            accountBillingStateRepository.save(
                AccountBillingState(
                    accountId = account.id,
                    planCode = BillingPlan.PlanCode.TRIAL,
                    planName = BillingPlan.PlanName.TRIAL,
                    billingPlanStatus = BillingPlanStatus.TRIAL,
                    accessStatus = AccessStatus.ACTIVE,
                    canPerformBillableOperations = true,
                )
            )
        }

        return user
    }
}
