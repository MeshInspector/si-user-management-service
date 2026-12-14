# User Management Service

This service provides functionality for managing groups, users, roles and permissions.
It is also responsible for JWT token enrichment and providing effective list of permissions for users.

#### Recommended JDK: AWS Corretto 21 (optimized for AWS Graviton processors & AWS in general)

# Importing users from Cognito Pool
After first installation, we don't have users in the database and therefore cannot run UI import functionality.
For that purpose you can call /v1/users/actions/import directly using Postman or curl with the API token (`API_TOKEN`).
After initial import is done, you can use UI import functionality any time.

# License

The source code in this repository is licensed under the GNU General Public License v3.0 only (`GPL-3.0-only`). The full text is in [LICENSE](LICENSE).
