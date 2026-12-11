package com.adalisk.services.config

import io.micronaut.openapi.annotation.OpenAPIGroupInfo
import io.swagger.v3.oas.annotations.OpenAPIDefinition
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType
import io.swagger.v3.oas.annotations.info.Info
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.security.SecurityScheme
import io.swagger.v3.oas.annotations.tags.Tag

@OpenAPIDefinition(
    info = Info(
        title = "User Management API",
        version = "1.0.0",
        description = "The User Management API provides endpoints for retrieving and managing users, account membership, roles, groups, and effective permissions in SmileInspector. It helps integrations understand who the current user is, what account they belong to, what access they have, and how user assignments can be updated across the organization."
    ),
    security = [SecurityRequirement(name = "BearerAuth")]
)
@SecurityScheme(
    name = "BearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT"
)
@OpenAPIGroupInfo(
    names = ["public"],
    info = OpenAPIDefinition(
        info = Info(title = "User Management API", version = "1.0.0", description = "The User Management API provides endpoints for retrieving and managing users, account membership, roles, groups, and effective permissions in SmileInspector. It helps integrations understand who the current user is, what account they belong to, what access they have, and how user assignments can be updated across the organization."),
        security = [SecurityRequirement(name = "BearerAuth")],
        tags = [
            Tag(name = "Current Account", description = "Operations for the currently authenticated user's account"),
            Tag(name = "Users", description = "User management: CRUD, role and group assignments, current user info")
        ]
    )
)
@OpenAPIGroupInfo(
    names = ["private"],
    info = OpenAPIDefinition(
        info = Info(title = "User Management API (Private)", version = "1.0.0", description = "The User Management API provides endpoints for retrieving and managing users, account membership, roles, groups, and effective permissions in SmileInspector. It helps integrations understand who the current user is, what account they belong to, what access they have, and how user assignments can be updated across the organization."),
        security = [SecurityRequirement(name = "BearerAuth")],
        tags = [
            Tag(name = "Current Account", description = "Operations for the currently authenticated user's account"),
            Tag(name = "Users", description = "User management: CRUD, role and group assignments, current user info"),
            Tag(name = "Users (Private)", description = "Private API user operations: registration, import, app name management, and admin queries"),
            Tag(name = "Accounts", description = "Account management: create, update, delete, and list accounts"),
            Tag(name = "Roles", description = "Role management: create, update, delete roles and manage role-permission assignments"),
            Tag(name = "Permissions", description = "Permission management: create, update, delete, and list granular access rights"),
            Tag(name = "Groups", description = "Group management: create, update, delete groups and manage group membership and roles"),
            Tag(name = "Role Templates", description = "Role template management: reusable role definitions with predefined permission sets"),
        ]
    )
)
class OpenApiDefinition
