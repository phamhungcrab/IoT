# Graph Report - backend  (2026-12-16)

## Corpus Check
- Corpus is ~41,109 words - fits in a single context window. You may not need a graph.

## Summary
- 2031 nodes · 7015 edges · 113 communities (59 shown, 54 thin omitted)
- Extraction: 88% EXTRACTED · 12% INFERRED · 0% AMBIGUOUS · INFERRED: 807 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- API Response & Error Handling
- Unit Testing & Kafka Mocks
- Batch Operations & Event Payloads
- Home Response DTOs
- Cryptography & BouncyCastle Primitives
- Home Join Request Handling
- JPA Entities & Lifecycle Hooks
- Room Response & Descriptions
- Smarthome Properties & JWT Config
- Auth Token Response DTOs
- User Profile DTOs
- Pagination Response DTOs
- Device Token Rotation & Lookup
- Device Response DTOs
- PKI Verification Service Tests
- Home Member Response DTOs
- Locale & Language Support
- PKI Certificate Generation
- Password & Device Patch DTOs
- API Response Logging Advice
- Servlet ECS Logging Filter Tests
- Provisioning & Controller Test Config
- Environment & Infrastructure Secrets
- MDC Context Propagation Tests
- Provisioning Nonce Store & JWT
- Device Entity & Certificates
- Spring Security & CORS Config
- Operation Failure Builders
- Automation Config Entity
- Home Permission & RBAC Service
- Servlet Logging & Locale Resolution
- Security Alert Entity & Types
- ThingsBoard Gateway & Cleanup
- Kafka Topics Configuration
- ThingsBoard Client Properties
- Operation Failure Codes
- Servlet I18n & Logging Autoconfig
- Control Log Entity
- JWT Auth Filter & ECS Fields
- Kafka Broker Environment Config
- ThingsBoard Integration Service
- Gradle Convention Plugins
- Device JPA Repository
- REST Security Exception Handlers
- Smarthome YAML Config Keys
- Docker Service Dependencies
- I18n Message Resolver
- Telemetry JDBC Batch Repository
- Localized Runtime Exceptions
- Base Event & User Payloads
- Docker Compose Stack Definition
- Project Documentation (HELP.md)
- Base36 & Numeric Conversion
- Agentic ECS Log Encoder
- MDC Context Propagator & Decorator
- Telemetry Record Entity
- User Controller Integration Tests
- X.509 Provisioning Integration Tests
- Test Application YAML Config
- Agentic ECS Encoder Tests
- Certificate Revocation Requests
- Schema & Telemetry Integration Tests
- Revoked Certificate Entity
- Docker Container Build & Ports
- Docker Volume Drivers
- Kafka Consumer Configuration
- JPA & Hibernate Properties
- ThingsBoard YAML Properties
- Device Controller Integration Tests
- Spring Jackson & Kafka Config
- Test Hibernate & JDBC Config
- Test ThingsBoard Properties
- Docker Container Logging Config
- Log Masker & Tests
- Snake Case JSON Contract Tests
- PKI Model Specs & Allowed Models
- Create User Request DTO
- Smarthome Spring Boot Entrypoint
- Actuator & Server Port Config
- Hikari Datasource Pool Config
- Docker Healthcheck Definitions
- Kafka Container Definition
- Postgres Container Definition
- Redis Container Definition
- Common JSON Snake Case Tests
- Test Spring Jackson Config
- Control Status Enum
- Room Controller Integration Tests
- Alert Severity Enum
- Redis Connection Config
- Flyway Migration Config
- Kafka Producer Config
- Home Controller Integration Tests
- Test Redis Config
- Test Flyway Config
- Kafka Topic Names Config
- Test Datasource Credentials
- Test JWT Expiration Config
- PKI Factory Shell Script

## God Nodes (most connected - your core abstractions)
1. `UserPrincipal` - 143 edges
2. `ApiResponse` - 96 edges
3. `DeviceEntity` - 56 edges
4. `UserEntity` - 56 edges
5. `HomeService` - 55 edges
6. `HomeEntity` - 49 edges
7. `DeviceRepository` - 49 edges
8. `DeviceProvisioningService` - 44 edges
9. `ResourceNotFoundException` - 42 edges
10. `PageResponse` - 42 edges

## Surprising Connections (you probably didn't know these)
- `ForbiddenException` --inherits--> `LocalizedRuntimeException`  [EXTRACTED]
  core/src/main/java/vn/edu/hust/smarthome/exception/ForbiddenException.java → common/src/main/java/vn/edu/hust/smarthome/common/api/exception/LocalizedRuntimeException.java
- `UnauthorizedException` --inherits--> `LocalizedRuntimeException`  [EXTRACTED]
  core/src/main/java/vn/edu/hust/smarthome/exception/UnauthorizedException.java → common/src/main/java/vn/edu/hust/smarthome/common/api/exception/LocalizedRuntimeException.java
- `BadRequestException` --inherits--> `LocalizedRuntimeException`  [EXTRACTED]
  common/src/main/java/vn/edu/hust/smarthome/common/api/exception/BadRequestException.java → common/src/main/java/vn/edu/hust/smarthome/common/api/exception/LocalizedRuntimeException.java
- `ResourceNotFoundException` --inherits--> `LocalizedRuntimeException`  [EXTRACTED]
  common/src/main/java/vn/edu/hust/smarthome/common/api/exception/ResourceNotFoundException.java → common/src/main/java/vn/edu/hust/smarthome/common/api/exception/LocalizedRuntimeException.java
- `BatchOperationResponse` --references--> `OperationFailure`  [EXTRACTED]
  common/src/main/java/vn/edu/hust/smarthome/common/api/response/BatchOperationResponse.java → common/src/main/java/vn/edu/hust/smarthome/common/api/response/OperationFailure.java

## Import Cycles
- None detected.

## Communities (113 total, 54 thin omitted)

### Community 0 - "API Response & Error Handling"
Cohesion: 0.06
Nodes (12): ApiResponse, I18nMessages, OpenApiConfig, AuthController, DeviceController, DeviceProvisioningController, HomeController, PkiAdminController (+4 more)

### Community 1 - "Unit Testing & Kafka Mocks"
Cohesion: 0.06
Nodes (22): DataInitializer, ConnectionStatus, OFFLINE, ONLINE, HomeRole, ADMIN, MEMBER, SystemRole (+14 more)

### Community 2 - "Batch Operations & Event Payloads"
Cohesion: 0.12
Nodes (23): BatchOperationResponse, OperationResponse, ChangePasswordRequest, HomeMembershipDto, LoginRequest, LogoutRequest, RefreshTokenRequest, PatchDeviceRequest (+15 more)

### Community 5 - "Home Join Request Handling"
Cohesion: 0.08
Nodes (9): BadRequestException, HomeJoinRequestResponse, JoinRequestStatus, APPROVED, CANCELLED, PENDING, REJECTED, HomeJoinRequestEntity (+1 more)

### Community 7 - "Room Response & Descriptions"
Cohesion: 0.10
Nodes (3): RoomResponse, RoomService, RoomServiceUnitTest

### Community 8 - "Smarthome Properties & JWT Config"
Cohesion: 0.09
Nodes (6): SmarthomeProperties, Cors, Jwt, ForbiddenException, PkiVerificationService, VerifiedDeviceCert

### Community 9 - "Auth Token Response DTOs"
Cohesion: 0.08
Nodes (5): AuthTokenResponse, RegisterRequest, RefreshTokenEntity, JwtTokenProvider, AuthService

### Community 10 - "User Profile DTOs"
Cohesion: 0.10
Nodes (4): UserProfileResponse, HomeMemberEntity, HomeMemberRepository, UserService

### Community 12 - "Device Token Rotation & Lookup"
Cohesion: 0.06
Nodes (6): RotateDeviceTokenResponse, HomeLookupResponse, RevokedCertificateResponse, RevokedCertLevel, DEVICE, INTERMEDIATE_CA

### Community 13 - "Device Response DTOs"
Cohesion: 0.06
Nodes (6): DeviceResponse, ProvisionedDeviceCredentialsResponse, DeviceType, ENVIRONMENT, OTHER, SECURITY

### Community 14 - "PKI Verification Service Tests"
Cohesion: 0.14
Nodes (5): PkiVerificationServiceTest, TestPkiFixtures, CaNode, DeviceBundle, Hierarchy

### Community 16 - "Locale & Language Support"
Cohesion: 0.13
Nodes (3): LocaleSupport, ServletRequestLocaleHelper, LocaleSupportAndI18nTest

### Community 17 - "PKI Certificate Generation"
Cohesion: 0.21
Nodes (3): PkiCertificateGenerator, GeneratedMaterial, PkiCliApplication

### Community 21 - "Servlet ECS Logging Filter Tests"
Cohesion: 0.14
Nodes (4): ServletEcsLoggingFilterTest, TestController, AuthControllerIntegrationTest, PreAuthorizeRbacMatrixTest

### Community 23 - "Environment & Infrastructure Secrets"
Cohesion: 0.09
Nodes (24): environment, CORS_ALLOWED_ORIGINS, JWT_ACCESS_EXPIRY_MS, JWT_REFRESH_EXPIRY_MS, JWT_SECRET, KAFKA_BOOTSTRAP_SERVERS, PKI_ROOT_CA_CERT_PATH, POSTGRES_DB (+16 more)

### Community 31 - "Automation Config Entity"
Cohesion: 0.10
Nodes (7): AutomationConfigEntity, EnvAutomationMode, AUTO, MANUAL, SecurityMode, AWAY, HOME

### Community 32 - "Home Permission & RBAC Service"
Cohesion: 0.23
Nodes (3): ResourceNotFoundException, HomePermissionService, UserAndHomeServiceUnitTest

### Community 34 - "Security Alert Entity & Types"
Cohesion: 0.13
Nodes (6): AlertType, ALARM_TRIGGERED, DEVICE_OFFLINE, INTRUSION_MOTION, SecurityAlertEntity, SecurityAlertRepository

### Community 35 - "ThingsBoard Gateway & Cleanup"
Cohesion: 0.19
Nodes (6): TransactionSynchronization, ThingsboardGateway, TbProvisionCommand, TbProvisionResult, ThingsboardService, RecordingThingsboardGateway

### Community 36 - "Kafka Topics Configuration"
Cohesion: 0.26
Nodes (3): KafkaTopicsConfig, Kafka, Topics

### Community 39 - "Operation Failure Codes"
Cohesion: 0.12
Nodes (16): FailureCode, ALREADY_EXISTS, BAD_REQUEST, CONFLICT, DESTINATION_ERROR, DESTINATION_NOT_FOUND, FORBIDDEN, INTERNAL_ERROR (+8 more)

### Community 43 - "Kafka Broker Environment Config"
Cohesion: 0.12
Nodes (16): KAFKA_ADVERTISED_LISTENERS, KAFKA_AUTO_CREATE_TOPICS_ENABLE, KAFKA_CONTROLLER_LISTENER_NAMES, KAFKA_CONTROLLER_QUORUM_VOTERS, KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS, KAFKA_INTER_BROKER_LISTENER_NAME, KAFKA_LISTENER_SECURITY_PROTOCOL_MAP, KAFKA_LISTENERS (+8 more)

### Community 45 - "Gradle Convention Plugins"
Cohesion: 0.25
Nodes (3): JavaConventionsPlugin, LibraryConventionsPlugin, SpringBootConventionsPlugin

### Community 48 - "Smarthome YAML Config Keys"
Cohesion: 0.13
Nodes (15): allowed-origins, access-expiration-ms, refresh-expiration-ms, secret, topics, challenge-ttl-seconds, root-ca-cert-path, smarthome (+7 more)

### Community 49 - "Docker Service Dependencies"
Cohesion: 0.13
Nodes (15): depends_on, kafka, postgres, redis, condition, command, container_name, depends_on (+7 more)

### Community 51 - "Telemetry JDBC Batch Repository"
Cohesion: 0.23
Nodes (3): TelemetryJdbcBatchRepository, TelemetryBucketPoint, TelemetryPoint

### Community 52 - "Localized Runtime Exceptions"
Cohesion: 0.22
Nodes (3): DuplicateResourceException, LocalizedRuntimeException, UnauthorizedException

### Community 53 - "Base Event & User Payloads"
Cohesion: 0.19
Nodes (3): BaseEvent, UserCreatedPayload, UserDeletedPayload

### Community 54 - "Docker Compose Stack Definition"
Cohesion: 0.15
Nodes (12): command, container_name, image, networks, profiles, restart, name, networks (+4 more)

### Community 55 - "Project Documentation (HELP.md)"
Cohesion: 0.23
Nodes (13): Flyway Migration, Getting Started (HELP.md), Gradle, LDAP Authentication, MongoDB, OAuth2, OCI Image Packaging, RESTful Web Service (+5 more)

### Community 56 - "Base36 & Numeric Conversion"
Cohesion: 0.17
Nodes (3): NumericConversion, Base36Decoder, Base36Encoder

### Community 62 - "Test Application YAML Config"
Cohesion: 0.17
Nodes (11): allowed-origins, thingboard, challenge-ttl-seconds, server, port, smarthome, cors, iot-platform (+3 more)

### Community 67 - "Docker Container Build & Ports"
Cohesion: 0.20
Nodes (10): build, container_name, networks, ports, profiles, restart, volumes, context (+2 more)

### Community 68 - "Docker Volume Drivers"
Cohesion: 0.20
Nodes (10): driver, name, driver, name, driver, name, volumes, kafka-data (+2 more)

### Community 69 - "Kafka Consumer Configuration"
Cohesion: 0.22
Nodes (9): auto-offset-reset, enable-auto-commit, key-deserializer, value-deserializer, bootstrap-servers, consumer, listener, ack-mode (+1 more)

### Community 70 - "JPA & Hibernate Properties"
Cohesion: 0.22
Nodes (9): ddl-auto, jdbc, batch_size, time_zone, hibernate, open-in-view, properties, hibernate (+1 more)

### Community 71 - "ThingsBoard YAML Properties"
Cohesion: 0.22
Nodes (9): thingsboard, api-key, base-url, mqtt-host, mqtt-port, password, rpc-timeout-ms, username (+1 more)

### Community 73 - "Spring Jackson & Kafka Config"
Cohesion: 0.22
Nodes (9): name, date-format, property-naming-strategy, time-zone, bootstrap-servers, spring, application, jackson (+1 more)

### Community 74 - "Test Hibernate & JDBC Config"
Cohesion: 0.22
Nodes (9): ddl-auto, jdbc, batch_size, time_zone, hibernate, open-in-view, properties, hibernate (+1 more)

### Community 75 - "Test ThingsBoard Properties"
Cohesion: 0.22
Nodes (9): thingsboard, api-key, base-url, mqtt-host, mqtt-port, password, rpc-timeout-ms, username (+1 more)

### Community 76 - "Docker Container Logging Config"
Cohesion: 0.33
Nodes (9): logging, logging, logging, driver, options, max-file, max-size, logging (+1 more)

### Community 83 - "Actuator & Server Port Config"
Cohesion: 0.25
Nodes (7): web, include, management, endpoints, server, port, exposure

### Community 84 - "Hikari Datasource Pool Config"
Cohesion: 0.25
Nodes (8): hikari, password, url, username, connection-timeout, maximum-pool-size, minimum-idle, datasource

### Community 85 - "Docker Healthcheck Definitions"
Cohesion: 0.54
Nodes (8): interval, retries, start_period, test, timeout, healthcheck, healthcheck, healthcheck

### Community 86 - "Kafka Container Definition"
Cohesion: 0.25
Nodes (8): container_name, hostname, image, networks, ports, restart, volumes, kafka

### Community 87 - "Postgres Container Definition"
Cohesion: 0.25
Nodes (8): container_name, hostname, image, networks, ports, restart, volumes, postgres

### Community 88 - "Redis Container Definition"
Cohesion: 0.25
Nodes (8): container_name, hostname, image, networks, ports, restart, volumes, redis

### Community 90 - "Test Spring Jackson Config"
Cohesion: 0.29
Nodes (7): name, date-format, property-naming-strategy, time-zone, spring, application, jackson

### Community 91 - "Control Status Enum"
Cohesion: 0.33
Nodes (5): ControlStatus, APPLIED, ERROR, REJECTED, TIMEOUT

### Community 93 - "Alert Severity Enum"
Cohesion: 0.40
Nodes (4): AlertSeverity, CRITICAL, INFO, WARNING

### Community 94 - "Redis Connection Config"
Cohesion: 0.40
Nodes (5): redis, host, port, timeout, data

### Community 95 - "Flyway Migration Config"
Cohesion: 0.40
Nodes (5): baseline-on-migrate, enabled, locations, validate-on-migrate, flyway

### Community 96 - "Kafka Producer Config"
Cohesion: 0.40
Nodes (5): producer, acks, key-serializer, retries, value-serializer

### Community 98 - "Test Redis Config"
Cohesion: 0.40
Nodes (5): redis, host, port, timeout, data

### Community 99 - "Test Flyway Config"
Cohesion: 0.40
Nodes (5): baseline-on-migrate, enabled, locations, validate-on-migrate, flyway

### Community 100 - "Kafka Topic Names Config"
Cohesion: 0.40
Nodes (5): topics, kafka, security-alerts, tb-lifecycle, tb-telemetry

### Community 101 - "Test Datasource Credentials"
Cohesion: 0.50
Nodes (4): password, url, username, datasource

### Community 102 - "Test JWT Expiration Config"
Cohesion: 0.50
Nodes (4): access-expiration-ms, refresh-expiration-ms, secret, jwt

### Community 104 - "PKI Factory Shell Script"
Cohesion: 0.83
Nodes (3): invoke_pki_cli(), pki-factory.sh script, usage()

## Knowledge Gaps
- **47 isolated node(s):** `NOT_FOUND`, `FORBIDDEN`, `CONFLICT`, `INVALID_REQUEST`, `ALREADY_EXISTS` (+42 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 573 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **54 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `FailureCode` connect `Operation Failure Codes` to `API Response & Error Handling`, `Batch Operations & Event Payloads`, `Operation Failure Builders`?**
  _High betweenness centrality (0.036) - this node is a cross-community bridge._
- **What connects `NOT_FOUND`, `FORBIDDEN`, `CONFLICT` to the rest of the system?**
  _47 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `API Response & Error Handling` be split into smaller, more focused modules?**
  _Cohesion score 0.05753461486758973 - nodes in this community are weakly interconnected._
- **Why does `UserPrincipal` connect `API Response & Error Handling` to `Unit Testing & Kafka Mocks`, `Batch Operations & Event Payloads`, `Home Response DTOs`, `Home Join Request Handling`, `Room Response & Descriptions`, `Smarthome Properties & JWT Config`, `Auth Token Response DTOs`, `User Profile DTOs`, `Pagination Response DTOs`, `Device Token Rotation & Lookup`, `Home Member Response DTOs`, `Servlet ECS Logging Filter Tests`, `Device Entity & Certificates`, `Auth & User Account DTOs`, `Home Permission & RBAC Service`, `ThingsBoard Client Properties`, `JWT Auth Filter & ECS Fields`, `Certificate Revocation Requests`, `Create User Request DTO`?**
  _High betweenness centrality (0.034) - this node is a cross-community bridge._
- **Should `Unit Testing & Kafka Mocks` be split into smaller, more focused modules?**
  _Cohesion score 0.06101010101010101 - nodes in this community are weakly interconnected._
- **Why does `UserEntity` connect `Unit Testing & Kafka Mocks` to `Home Permission & RBAC Service`, `Batch Operations & Event Payloads`, `Revoked Certificate Entity`, `Security Alert Entity & Types`, `Home Join Request Handling`, `JPA Entities & Lifecycle Hooks`, `Home Response DTOs`, `Control Log Entity`, `User Profile DTOs`, `Auth Token Response DTOs`, `Device Token Rotation & Lookup`, `Home Member Response DTOs`, `Auth & User Account DTOs`, `Automation Config Entity`?**
  _High betweenness centrality (0.026) - this node is a cross-community bridge._
- **Should `Batch Operations & Event Payloads` be split into smaller, more focused modules?**
  _Cohesion score 0.12207357859531773 - nodes in this community are weakly interconnected._