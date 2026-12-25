# Unreleased
* jdbc: @FlattenColumns property can now be nullable (when all it's values are nulls)

# 2.2.0
* update to Kotlin 2.5
  * add `-Xcompanion-blocks` in your project, as some Klite classes now use `companion {}` blocks
  * drop `.Companion` in Klite imports, e.g. constants from `klite.StatusCode` and `klite.Decimal`:
    `find . -name '*.kt' -exec sed -i '/^import klite\./s/\.Companion//' {} +`
  * beware that IntelliJ 2026.3 "Optimize imports" may remove these imports as unused, see [KTIJ-41570](https://youtrack.jetbrains.com/issue/KTIJ-41570) (already fixed, update your IDE when available)
* server: `kotlinx-coroutines` is no longer a dependency, add it to your project if you use it directly or have annotated `suspend` routes
* json: add support for `-Xfull-value-classes`, which are treated like data classes, only `@JvmInline` ones are unwrapped to a single value
* json: `object` subtypes of sealed classes can now be parsed
* json: objects and TS types are now rendered in property declaration, due to the change in Kotlin 2.5.0 reflection
* email: drop charset declaration from `EmailContent` as some server can re-encode multipart and get confused
* email: render action button as table with paddings, so it looks nicely in Outlook
* email: optional common footer for all emails from `emails.footerHtml` label (or overridden `EmailContent.footerHtml`)
* email: default sender name is now the `title` label in the language of `EmailContent`, set `MAIL_FROM_NAME` to use the same name for all languages
* jdbc: do not fail when querying with `::someField to []` - pass it to DB and expect it to return empty result
* slf4j: `RequestMDCContext` now also copies MDC values to `AppScope.async` tasks, using the new `AppScope.contextCopier` hook
* server: graceful shutdown now waits for interrupted requests (e.g. open event streams) to finish before running `onStop` handlers, e.g. closing the DB
* server: auto-collapse Before handlers to reduce stack trace lengths

# 2.1.6
* json: custom value converters receive the JSON key of the value, so they can render specific properties differently
* json: add more format options for json schema, including correction that `time` and `date-time` should contain timezone offset
* email: fix that `SmtpEmailSender` can send to multiple CC and BCC recipients
* email: convert newlines to <br> tags in html emails as desktop Outlook and maybe other clients don't support `white-space: pre-line` css
* ai: McpRoutes.renderResult() can now be overridden to customize how the result is rendered into JSON
* ai: improve input token caching on retry for non-storing inference providers (e.g. Hetzner)
* ai: experimental `CloudFlareClient` renamed to `ClairicExtractionClient`, as it is specific to the Clairic model
* server: `.mdToHtml()` introduced to do basic LLM output formatting

# 2.1.5
* server: routes log and metrics report the original path definitions (e.g. `/users/:id`) instead of derived regex/OpenAPI paths
* server: detect FB-embedded browsers and report them as `FBAN/FBIOS` in `Browser`
* server/jobs: `SHUTDOWN_TIMEOUT_SEC` (defaults to 5) configures the graceful shutdown timeout for both requests and jobs
* jobs: stop accepting new runs before the HTTP drain starts and log a warning if they don't stop in time
* json: `toJsonSchema()` accepts `skipFields` to omit optional properties from the generated schema
* core/json: `JsonHttpClient` has a `logStart` option to log the request separately from the response, enabled for AI clients
* core: `TypedHttpClient.getSSE/postSSE` skip the `[DONE]` end-of-stream marker sent by OpenAI-compatible APIs (e.g. Nebius Token Factory)
* ai:
  * `DataExtractor` avoids sending large files to AI clients when retrying if previous_request_id is available
  * `OpenAIClient` has a `store` param to ask for replay failed questions using cached tokens for non-OpenAI URLs
  * `DataExtractor` skips `id`, `createdAt` and `updatedAt` fields that have default values, for all AI clients
  * Introduced `CloudFlareClient` for Clairic model, which can extract structured data from documents and images
  * Support for Mistral's fractional timestamps
  * Gemini API key is now hidden from logs
* email:
  * `SmtpEmailSender` now logs also CC and BCC recipients
  * `EmailMessage` exposes raw headers via `headers(name)`, `replyTo` and `deliveredTo` are now derived from those headers
  * `IMAP_HOST` is now required
  * `ImapEmailReader` keeps the store connected between calls and reconnects only when the session was lost, so a poll doesn't login on every run
  * `ImapEmailReader` fetches message bodies with PEEK, so a message is marked seen only after its handler succeeds and a failed one is retried on the next run
  * `ImapEmailReader` now has connection, read and write timeouts, configurable via `IMAP_TIMEOUT_SEC` (defaults to 30) or `timeout` constructor param
  * `ImapEmailReader` no longer holds its lock while the folder is in use, so a long-running `useFolder` (e.g. an IDLE-style listener) doesn't block `process`/`fetch` in other threads

# 2.1.4
* server: session is no longer loaded from `SessionStore` on every response, only if the request has actually used it - saves a DB query per request with `DBSessionStore`
* server: regex routes containing only escapes as special chars (e.g. `"/v\\d".toRegex()`) are matched again - fix after 2.1.0
* server: MultipartParser defaults for fields to `text/plain` if no `Content-Type` is provided, as per the RFC
* json: `JsonParser` caches properties of parsed classes, making parsing into typed objects up to 2x faster
* json: rendering and parsing of small Strings no longer allocates full 8K buffers, making them several times faster
* oauth: `OAuthClient` no longer logs request payloads and responses, which contained client secret, tokens and user profile
* email: `decodeHeader()` is now provided for decoding of `=?UTF-8?B?...?=` encoded headers

# 2.1.3
* server: `metrics()` exposes JVM metrics under standard Micrometer/Prometheus names (e.g. `jvm_memory_used_bytes{area="heap"}`, `process_start_time_seconds`, `jvm_threads_live_threads`), so that pre-defined Grafana JVM dashboards work, e.g. [JVM (Micrometer)](https://grafana.com/grafana/dashboards/4701)
* server: `metrics()` also exposes memory pools, buffer pools, thread states, `process_memory_*_bytes`, `process_threads`
* server: `metrics()` route now always renders OpenMetrics format, also if Prometheus-compatible scrapers request `text/plain`
* Note: if using jlink, `jdk.management` module is now required, not only `java.management`
* server: `Labeled` metric values are rendered as OpenMetrics labels (with escaping), `Timer` can be used for custom timing metrics, null metric values and labels are skipped
* jdbc: `PooledDataSource` metrics renamed to HikariCP-like names under `metricsPrefix` (default `db_pool`); use `metricsPrefix = "hikaricp"` for HikariCP dashboard compatibility
* ai: `TokenUsage` fields are now `Long` to avoid overflow when summed and exported as `gen_ai_client_*` metrics (Spring AI compatible naming)
* jobs: `JobRunner` metrics renamed to standard `executor_*{name="jobs"}`
* server: `OpenMetricsRenderer` now responds with `application/openmetrics-text` based on the `Accept` header (was checking request `Content-Type`)
* json: TSGenerator no longer prints a type twice when it was already printed as a referenced type

# 2.1.2
* core: `KType.convertFrom()` introduced to convert a parsed Node (Maps, Iterables, and scalars) into a type-safe object tree
* ai: McpRoutes now uses a full json schema for more complex input types
* jdbc: `query`/`select` support named parameters, e.g. `query("... where a = :a", ":a" to 1)`, for complex SQL
* jdbc: `call()` variant introduced to call stored functions returning a cursor/table
* jdbc: `BaseRepository.entityClass` will now detect the entity class even if the repository is subclassed multiple times
* Minor security improvements:
  * server: `XForwardedHttpExchange` splits `X-Forwarded-For` on commas with or without spaces, so clients can't spoof `remoteAddress` behind proxies that don't add spaces
  * server: `escapeJs()` also escapes backticks and `$`, so it is safe inside JS template literals
  * oauth: `JWT.verify(secret)` compares HMAC signatures in constant time
  * oauth: `MicrosoftOAuthClient` takes the email from the id_token and requires the `xms_edov` claim (configure it in the Entra app registration), instead of trusting Graph `mail`/`userPrincipalName`
  * email: `EmailContent.bodyHtml` HTML-escapes substitutions, so user-supplied values can't inject markup. Override `htmlSubstitutions` to pass trusted HTML
  * slf4j: `EcsJsonLogger` and `StackTraceOptimizingJsonLogger` escape backslashes and all control chars, so logged values (e.g. request paths) can't inject JSON fields

# 2.1.1
* core: `Config.useEnvFile()` can now process `${OTHER_VAR}` interpolations from earlier variables
* jdbc: bind empty collections as an untyped `'{}'` parameter, so `insertBatch()`/`upsertBatch()` work when entities mix empty and non-empty array values
* jdbc: `Decimal` values are also sent as untyped parameters, letting the database infer the column type, so generated SQL no longer contains `::decimal` casts
* jdbc: `jsonb()` now returns `JsonValue` (serialized JSON bound as an untyped parameter) instead of ?::jsonb casts
* ai: introduce `DataExtractor.extractResponse()` that also returns the RawResponse with `TokenUsage`
* email: add Reply-To support for incoming emails
* json: TSGenerator `-r` option now works properly without scanning other classes in classpath

# 2.1.0
* core/http: simplify RequestModifier usage
* json: `toJsonSchema()` now describes Map key/value types using propertyNames/additionalProperties
* json: support for ByteArray in TSGenerator test data generation
* json: `JsonMapper.fieldsOnly` to skip computed properties (no backing field) when rendering
* jdbc: `dbJsonMapper` now stores only field-backed properties in jsonb (skips computed ones)
* jdbc: serialize TSID as bigint in jsonb to make it compatible with Postgres bigint type (TSID is stored as bigint)
* jdbc: `rs.getString("alias.field")` for joined tables now works on all databases and with tables without an id column
* jdbc: remove auto-fallback to `docker-compose` from `docker compose`, use `DOCKER_COMPOSE` env var to override
* jdbc: DBMigrator skips unchanged .sql files via a combined stamp + contexts stored in db_changelog comment (jar CRC-32 or lastModified)
* jdbc: DBSessionStore introduced as alternative to CookieSessionStore for storing sessions in the database, useful when guaranteed logout is needed
* server: `clear()` now sets `Session.isNew` back to true
* server: CookieSessionStore now expires the cookie when the session becomes empty, so logout removes it
* server: slightly faster request routing
* server: `Server.httpExchangeCreator` is now a lambda for better performance (change to `Server(httpExchangeCreator = ::XForwardedHttpExchange)` if needed)
* server: `urlEncode()` is now path-safe (avoids +, uses %20 instead)
* server: `CorsHandler.allowedCredentials` now defaults to false unless specific `allowedOrigins` are provided, to avoid sending cookies to all origins
* server: `HttpExchange.query` now returns still encoded string value that can be safely appended to redirected URLs
* server: speed-up `MultipartParser`, read multipart boundary from Content-Type header instead of body for correctness
* oauth: reject logins if we get `email_verified=false` from the provider, to avoid unverified emails in the system
* i18n: added `Lang.translateOrNull()`
* ai: AIClient can now accept multiple image or document files as an input
* ai: AIClient.Response now includes TokenUsage
* ai: PDFExtractor is deprecated, it now sends the whole file to DataExtractor instead of extracting text with PDFBox (some PDFs are image-based)
* ai/core: DataExtractor/TypedHttpClient no longer retries on 4xx errors (malformed requests, auth, rate limits), only on transient failures
* smtp: module was renamed to *email*, update references
* email: EmailContent.bodyHtml support added
* email: `headers` in EmailContent or `send()` to add arbitrary message headers (e.g. In-Reply-To to thread a reply)
* email: ImapEmailReader introduced for reading incoming mail over IMAP
* xml: expose `secureDocumentBuilderFactory` and `secureXMLInputFactory` for use in other modules
* xml: `XmlParser` can now produce `@XmlPath`-annotated objects from DOM trees

# 2.0.7
* xml: @XmlPath now supports attribute predicates to filter elements by attribute value, e.g. `item[@type=something]`
* core: creation of StatusCode is now supported by Converter by default
* core: change default http read timeouts to 1 minute to cover more cases, still can be overridden case-by-case
* core: more SSE helpers: `HttpClient.getSSE/postSSE`, increase default read timeouts to 24 hours
* ai: DataExtractor/PDFExtractor now support nested and collection types by providing full JSON schema to the LLM
* server: `bodySizeLimit()` introduced to limit request body size for security reasons

# 2.0.6
* jdbc: all extensions can now be used on either a DataSource or an existing Connection
* jdbc: db.isPostgres checks are now strictly per-DataSource/Connection, not global
* server: log Forbidden requests as WARN instead of ERROR, to avoid alerting on them
* xml: added some utility functions to manipulate string-based xml
* core: `InputStream.parseSSE()` and `JsonHttpClient.getSSE/postSSE` introduced for parsing Server-Sent Events streams
* ai: `DataExtractor` can now be used separately from `PDFExtractor` for e.g. extracting from images
* ai: `AiClient.stream()` introduced for streaming of LLM responses

# 2.0.4
* jdbc: let tryLock/unlock not eat exceptions; also log if unlock returns false
* jdbc: insertBatch()/upsertBatch() now work properly with mixing of nullable and not nullable @JsonColumn
* jobs: fix locking/unlocking of non-transactional jobs that should not run in parallel
* json: flush partial buffer when generating of json fails
* openapi: guarantee that /openapi.json is rendered as json, no matter which renderers are used in the project
* server: new `securityBan()` decorator to ban IPs for requesting blacklisted paths

# 2.0.3
* server: AppScope.async will now log any exceptions to avoid silent failures
* json: use explicit buffering in JsonParser and JsonReader to speed up by ~25% (avoids virtual calls and char-int conversions)
* jdbc: optimize `in`/`not in` for Postgres to avoid generating unique select statements depending on the number of elements
* ai: McpRoutes are now available for easier building of custom MCP servers
* ai: both AIClient.query now supports images as input
* ai: extra params can be provided to either AIClient on creation, e.g. `mapOf("store" to false)`
* json: `KType.toJsonSchema()` moved from openapi module and is now public, can be useful for requesting structured outputs from AI clients

# 2.0.1
* json: TSGenerator -r option introduced to generate types only for input/output types of route classes; skipping unreferenced data classes that exist in the project
* xml: XmlPath annotations should build precise element paths now for performance
* xml: XmlParser.keys affects only how properties without @XmlPath are handled, @XmlPath uses original paths
* push: fixes in payload encryption
* smtp: can now specify BCC addresses
* ai: new module for calling AI clients and extracting data from PDF
* core/json: `TypedHttpClient` and `JsonHttpClient` will not auto-retry 429 (Too Many Requests) responses

# 2.0.0
* server: workerPool now uses JVM Virtual Threads, Java 21+ is now required, NUM_WORKERS config option is deprecated
  * Most `suspend` modifiers were removed from klite itself
  * Annotated suspend routes are still supported
  * Use `runBlocking {}` if you need to run suspending functions elsewhere, e.g. in jobs
* server: ErrorResponse is now RFC 7807 compatible (some fields renamed)
* server: RequestLogger uses ERROR level for failed requests for easier alert triggering
* server: remove KeyCipher compatibility with lower-security ECB mode introduced in 1.8.3
* jdbc: optional dependency to json module added and functions jsonb() and getJson() are now provided
* jdbc: introduce `@JsonColumn` and `@FlattenColumns` annotations for entity properties to avoid redefining of mappers/persisters just for that
* oauth: implement JWT HMAC/RSA/ES signature verification
* oauth: support for fetching of OpenID Connect (OIDC) configuration/keys
* slf4j: EcsJsonLogger introduced for ECS-compatible JSON logging
* slf4j: MDC is now supported with `use<RequestMDCContext>()`
* i18n: Lang.jsonMapper is no longer public to avoid mistakes of using it for other purposes. Create your own JsonMapper if you need it
* core: klite.nodes.Node introduced as base of JsonNode and XmlNode with common functionality
* xml: `parseNodes()` now always parses attributes with @ prefix, no matter if the element has children or not, to avoid confusion
* xml: `parse()` now supports nested data classes annotated with @XmlPath
* json: TSGenerator will now include referenced types even if they come from external modules, to avoid missing types in generated TS files
* json: TSGenerator can now convert enums with additional properties
* json: `@JsonSubTypes` annotation allows for polymorphic parsing/rendering of sealed classes and interfaces
* push: a new module with `WebPushClient` introduced for sending push notifications to browsers

# 1.9.0
* server: make it possible to override instanceId/prefix in RequestIdGenerator to support vendor-specific instance id headers, like FLY_ALLOC_ID
* server: metrics() now exposes RSS memory usage of the whole JVM process on Linux
* server: useHashCodeAsETag() now takes produces different ETags for different requested Content-Type, even if the content is the same
* json: report line numbers in JsonParseException for better debugging of json parsing errors
* json: make parser stricter according to the spec: disallow newlines inside of strings and unary plus
* json: increase JsonRenderer performance by ~10%
* oauth: OAuthUserProvider.initSession() can now be overridden to set additional session attributes
* jdbc: add @IgnorableReturnValue for some functions to avoid warnings when -Xreturn-value-checker is enabled
* jdbc: db.upsert() now takes uniqueFields as a Set instead of comma-separated string
* jdbc: use a dedicated connection in consumeNotifications() with a connLifetime parameter to avoid environment-specific timeouts
* jdbc: batch functions now take Iterable instead of Sequence because sequence is less efficient in practice (backwards-incompatible change, easy to fix)

# 1.8.3
* jdbc: set UpdatetableEntity.updatedAt to millisecond precision to avoid issues with rapid re-saving of entities
* jdbc: support Float fields coming from DB as Double values
* json: change detection on how to render inline classes based on String constructor and cache the knowledge in JsonMapper instance for better performance
* server: add backwards-compatibility to KeyCipher, so that CookieSessionStore can still decrypt old cookies encrypted with ECB mode, but new cookies will be encrypted with GCM mode for better security introduced in 1.8.2

# 1.8.2
* JDK 17+ is now required
* jdbc: support for null conversion of @JvmInline classes (e.g. TSID) when reading from DB
* server: detectBrowser() will not detect bots in addition to the browser version they emulate
* server: KeyGenerator can now use non-default salt using KEY_SALT
* server: KeyCipher/CookieSessionStore now uses GCM mode for better security (cannot decrypt old cookies)
* oauth: verify that returned id_token is not expired
* oauth: use random state parameter for better security
* jdbc: any() operator now quotes column names if necessary
* jdbc: disallow multiple statements (;) in changeset file substitutions if coming from env vars

# 1.8.1
* server: map FileNotFoundException and NoSuchFileException to 404 status code by default
* core: TSIDGenerator.generateValue() can now accept desired timestamp instead of current one
* jdbc: `PostgresNotifier.consumeNotifications()` will now reconnect automatically if connection is lost
* jdbc: `PooledConnection.longUsed` can now be used to mark connections not to trigger `leakChecker`
* i18n: setting of Lang.jsonFiles can be used to load additional language files, e.g. for server-side-only translations

# 1.8.0
* server: StatusCodeExceptions will now contain stack trace in dev mode
* server: HttpExchange.attr/attrPut can be used for class-based attributes
* server: introduce `rateLimit()` decorator
* server: support for UTF-8 fileName (in Content-Disposition header)
* jdbc: Transaction now supports multiple DataSources (one connection per each)
* jdbc: Postgres: unwrap `PGobject` values automatically for non-standard types like `citext`
* json: Sequence can now be rendered to json directly (as an array)

# 1.7.3
* openapi: fix detection of default (undefined) schema implementation
* openapi: better support for annotation instances created directly in Kotlin code
* server/openapi: fix analyzing of class-decorated handlers for OpenAPI generation
* core/openapi: fix initialization of Converter-supported types in OpenAPI generation
* json: deprecate KeyConverter and ValueConverter in favor of the ones in `klite-core` module
* server: basicAuth() helper
* jdbc: `DockerCompose.startDB()` will now wait until DB actually accepts connections
* jdbc: support kotlin.uuid.Uuid and kotlin.time.Instant by default

# 1.7.2
* server: HttpServer now accepts connections inside of workerPool, not single thread - for better scalability under very heavy load
* server: `start()` method now accepts socketBacklog parameter that can be fine-tuned if you have 1000s of parallel connections
* server/jobs: ensure that JobRunner logs with the same instanceId as the Server (they use the same RequestIdGenerator now)
* server: `metrics()` can be provided with custom access annotations and includes `requestsActive` metric now
* server: `metrics()` can output Prometheus/OpenMetrics format if `Accept` header requests it
* jdbc: `metrics()` for PooledDataSource connection pool include `"count"` and `"dropped"` metrics now
* jdbc: changesets now support providing multiple comma-separated contexts
* jdbc: PooledDataSource now logs number of connections in the pool when dropping previous ones
* jdbc: BaseCrudRepository.get(forUpdate = true) now uses "for no key update" for Postgres to avoid unnecessary child rows locking

# 1.7.1
* GitHub organization changed to keksworks - update your dependency organization
* jdbc: PooledDataSource.queryTimeout can be configured separately from pool connection timeout
* server: MultipartParser and MultipartRenderer now support binary data/files
* server: nullable List of @QueryParam will now get null value if parameter is missing, not empty list
* server: introduced Metrics for publishing of app metrics, and a metrics() handler
* server: RequestTransactionHandler now supports exclude methods, to skip transactions for e.g. GET/HEAD requests
* core: new extensions for easier working with Java HttpClient, like get()/post()/put()
* xml: new module for fast and lightweight XML parsing
* Java 25 support

# 1.7.0
* core: TSIDGenerator can now be used with custom classes outside TSID companion
* core/jdbc: Any.toValues()/BaseCrudRepository.persister() will now return KProperty1 keys, not Strings for added type-safety.
  - If you need to use String keys, use `toValues().mapKeys { it.key.name }`
  - You may get "column specified more than once" errors if you have code like `entity.toValues() + ("hello" to 123)`, replace `"hello"` with `Entity::hello` in that case
  - It is now recommended to use `toValues()` for both providing values and skipping them, e.g. `entity.toValues(Entity::field1 = "other value, skip = setOf(Entity::field2))` - this avoids creation of intermediate maps and is faster
  - PropValue type alias now accepts 2 type arguments, so replace usages of `PropValue<T>` with `PropValue<T, *>`
* json: `toJsonValues()` introduced for the cases when you want to modify how an entity is serialized into json (e.g. remove some keys)
* jdbc: introduce @Column annotation to override DB column names for entity fields, previous internal typealias `Column` renamed to `ColName`
* jdbc: make it possible to override how Enum/Array is stored using JdbcConverter, default to toString() for enums
* jdbc: db.upsert() will now work as SQL MERGE for non-Postgres databases
* server: use<>() call will fail if called inside context {} for Extensions that need Server-level initialization
* server: allow body in DELETE requests, as sometimes people do that #117
* json: improved detection if inline classes should be rendered as their value type or a string
* jackson: DeserializationFeature.FAIL_ON_TRAILING_TOKENS is now enabled by default
* smtp: SmtpEmailSender will now log the successful email sent (to address and subject)
* openapi:
  * skip @AttrParam from OpenAPI spec
  * allow specifying SwaggerUI config parameters in openApi() function
  * skip @ApiResponse responseCode=default

# 1.6.16
* jdbc: restore exactly the same checksums of DBMigrator changesets containing comments

# 1.6.15
* core: log current active ENV when it is initialized
* jdbc: improve AlreadyExistsException message (always starts with errors.alreadyExists)
* jdbc: better handling of comments inside quoted strings in migration scripts
* csv: support for providing a different encoding than UTF-8 when parsing or generating
* openapi: adding openApi() to context will now add /openapi.json, /openapi.html and /openapi routes, which will also serve Swagger-UI automatically

# 1.6.14
* jdbc: add helpful details to Postgres exception "no hstore extension installed"
* core: TSID.deterministic introduced for using in test data generation
* json: TSGenerator updates
  * wraps records with enum keys into Partial<T> to avoid TS wanting all the keys to be present
  * outputs provided custom types as separate types and references them
  * accepts -o and -p arguments for simpler usage
  * optionally can generate test data from Kotlin objects using -t

# 1.6.13
* core: added PATCH method to TypedHttpClient
* jdbc: can use Config ENV vars in migration scripts
* jdbc-test: JUnitAssertionImprover removed, as Atrium 1.3+ improved error messages itself
* server: disallow direct assignments to `HttpExchange.responseType` to avoid confusion, `HttpExchange.send()` or `startResponse()` must be used to bypass renderers

# 1.6.12
* jdbc: fixed `neq` operator, it was accidentally broken in 1.6.11

# 1.6.11
* smtp: new module introduced for sending emails over SMTP
* server: expose Server.listen and bound Server.address as separate properties #93
* server: Server.use() can register extensions that implement multiple supported interfaces at the same time
* server: useOnly() will now add parser/renderer if it wasn't yet registered, to avoid confusion
* server: HttpExchange.rawBody can now be accessed more than once (is a lazy property now)
* jdbc: `distinct` and `notDistinct` operators introduced for where expressions
* jdbc: PooledDataSource: DB connections closed by server now correctly decrease connection pool size
* json: fixed some very specific regressions in TSGenerator

# 1.6.10
* server: `Server(InetSocketAddress(0))` can now be used to bind to any available port.
* server: make idle restarts quick #96
* server: initialize `HttpExchange.pathParams` even no route is matched (404), for decorators #82
* server: put list into queryParams if user specifies multiple parameters with the same name, introduce `e.queryList` #63
* jdbc: between operator introduced with open and closed ranges, also in and notIn
* jdbc: @NoTransaction can now be used on jobs
* jdbc: fixed usage of multiple different DataSources when there is an active transaction
* jdbc: allow calling of `PooledConnection.close()` multiple times #80
* jdbc: support for automatic persisting/mapping of arrays of @JvmInline classes (e.g. TSID)
* json: fix TSGenerator on Windows
* json: TSGenerator will now use more type-safe string template types for java.time classes, e.g. `${number}-${number}-${number}` instead of `string`
* slf4j: allow providing of `LOGGER_CLASS` via `.env` file if `Config.useEnvFile()` is called before any logging calls #92
* jackson: serialize enums using their toString() method by default, this fixes `openapi` module usage with `jackson` #88
* liquibase: do not close jdbc connection if it was passed by user #81

# 1.6.9
* core: logger(name) is now accessible without a class instance context
* core: Any.logger() will now take the closest non-anonymous superclass
* server: errors.on<SomeException>(StatusCode) convenience reified function added
* server: AssetsHandler will now allow serving of SPA index.html even if requested directory in assets exists
* jdbc: BaseCrudRepository.list() and by() now both have the suffix parameter
* jdbc: handle Postgres "cached plan must not change result type" exception by enabling autosave=conservative by default

# 1.6.8
* server: ErrorHandler now supports finding of handlers using exception super classes
* jobs: fix deprecated schedule() method implementation

# 1.6.7
* core: Converter can now force initialize type arguments' companion objects
* core: Decimal.absoluteValue and Decimal.sign introduced, like other numeric types in Kotlin
* core: Registry and TypedHttpClient moved from server module, so that JsonHttpClient can be used without the server
* server: HttpExchange.path<>(), query<>(), and session<>() now allow for automatic String conversion into value types
* server: Browser class better detects various iOS browsers that run on Apple WebKit
* jobs: deprecated non-Duration schedule() methods
* oauth: support for missing first or last names or locale
* jdbc: [initial support](jdbc/src/PostgresNotifier.kt) for Postgres listen/notify
* slf4j: fix length optimization of stack traces in StackTraceOptimizingLogger

# 1.6.6
* core: Converter will force initialize companion objects to better support `init { Converter.use {...} }`
* core: Converter now supports inline classes with multiple constructors automatically
* core: Converter now supports any static(String) method automatically, not only parse()
* core: Cache keepAlive function introduced to prolong external cache entries
* server: KeyCipher now uses base64UrlEncode() internally instead of plain base64
* jdbc: db.upsert() now uses `excluded` special table name for update part instead of setting values twice

# 1.6.5
* core: simple Cache with expiration timer implemented
* oauth: AppleOAuthClient updated and tested
* oauth: JWT helper class introduced
* jdbc: introduced db.upsertBatch()
* jobs: runOnce() introduced for convenience
* json: throw more descriptive errors from JsonNode.get() in case of missing keys

# 1.6.4
* core: added common value types for Email, Phone, and Password, also StringValue base class
* jdbc: introduced db.insertBatch()
* jdbc: deprecated Entity interface (UUID-based), which can be replaced with BaseEntity<UUID>
* jdbc: support SqlComputed with other operators, e.g. `where = "date" lte SqlComputed("currrent_date")`
* server: added path to annotated(), to make paths more visible in one place
* server: make a few more Server properties public (sessionStore, notFoundHandler, etc)
* server: bugfix after 1.6.0: wrap notFoundHandler correctly to produce correct 404 response
* server: NotFoundRoute introduced to be easily distinguishable from normal routes
* oauth: new experimental OAuth 2.0 login module

# 1.6.3
* server: added support for SSE (Server-Side Events) to `HttpExchange`
* json: improve parsing of complex types with parameters
* jdbc: introduce `NullableId` for entities with null ids until they are persisted.
* jdbc: introduce `UpdatableEntity` for optimistic locking in `BaseRepository.save`

# 1.6.2
* server: fix check for requested assets being inside of assets directory
* server: introduced FormDataRenderer
* core/json: KClass.createFrom will report missing parameters in a nicer way
* core: conversion of enum values from string is now case-insensitive
* json: can convert number to a custom type using opts.values
* json: TSGenerator: better detection of types of inline classes with several computed properties
* jdbc: upsert() now has skipUpdateFields parameter

# 1.6.1
* jdbc: and() introduced in addition to or() for more convenient composition of where expressions
* Kotlin and other dependency updates

# 1.6.0
* server: notFoundHandler is now decorated separately in each context, so that decorators can intercept and handle missing routes (e.g. CorsHandler)
* server: ErrorHandler will now omit the default message thrown by first() function ("List/Collection is empty.") and generate a standard 404 NotFound response
* server: ThrowableHandler now has HttpExchange as receiver for cleaner code, as it is not used in most handlers anyway
* server: ThrowableHandler returning null will now proceed with next handler, eventually producing error 500 if not handled
* server: Route is now a KAnnotatedElement, so that findAnnotation/hasAnnotation() functions from kotlin-reflect should be used on it (not backwards-compatible)
* jdbc: startDevDB() will now throw an exception if docker-compose returns a non-zero exit code
* jdbc: deprecated 1.4.x functions removed, please upgrade from 1.4.x to 1.5.0 first, fix deprecations, and then to 1.6.x
* openapi: new module that can generate OpenAPI json spec file for all routes in a context

# 1.5.6
* jdbc: DB_READONLY=true env var can be used to make the whole app read-only (e.g. when migrating the DB, instead of Heroku maintenance mode)
* jdbc: CrudRepository.get() now has optional forUpdate parameter
* HttpExchange.fileName() added for setting of Content-Disposition
* json bugfix: json within json (and '\') are now properly escaped
* json bugfix: render Any type as 'any' instead of 'string' in TSGenerator
* csv: new module for CSV parsing/generation

# 1.5.5
* jdbc: support reading of collections of Decimal from DB array columns
* jdbc: db.upsert() now has an optional "where" parameter
* server: AssetsHandler.headerModifier now gets file parameter to make decisions based on it
* server: allow having annotations on AssetsHandler for e.g. access checks

# 1.5.4
* json: ValueConverter can now be used to transform strings into types
* json: JsonNode.getList() signature fixed
* json: improve error message when trying to parse an empty stream
* json: JsonParser.readArray can now be used to stream json arrays without loading them into memory
* jdbc: close connection (return to pool) even if autoCommit/commit/rollback fails
* server: support for boolean query parameters without values, e.g. ?flag
* server: support for anonymous handler annotations (fixed in Kotlin 1.8)

# 1.5.3
* server: TypedHttpClient/JsonHttpClient uses a better logger name (from nearest user class)
* json/jackson: TypedHttpClient/JsonHttpClient now have overridable trimToLog property in case you need to process how requests/responses are logged
* jobs: JobRunner.schedule() now takes kotlin.time.Duration values
* jdbc: PooledDataSource - a simple and easy to configure connection pool (used in DBModule by default)
* jdbc: use HikariModule instead of DBModule if you still want to use Hikari (also add dependency on com.zaxxer:HikariCP)
* liquibase/serialization - dependencies updated

# 1.5.2
* core: experimental Decimal class to be used for monetary values, with numerical equality (unlike BigDecimal)
* core/json: use default values for explicitly passed nulls if property is not nullable
* core/json: unwrap InvocationTargetException, so that any validation exceptions thrown from data class constructors is propagated properly
* core/json: workaround for a bug in kotlin-reflect, which boxes null values even if nullable inline type is used: https://youtrack.jetbrains.com/issue/KT-57590
* json: TSGenerator can now receive additional library types to generate from command-line, e.g. klite.TSID
* i18n: do not trim translations by default (keep all whitespace)
* jdbc: support binding of Int values to data classes (DB usually returns integers as Long)
* jdbc: possibility to use table aliases when getting of columns from ResultSet with joins/using create (Postgres only)
* jdbc: allow whitespace between -- and keywords in changeset sql files
* server: default RequestLogFormatter will not log StatusCodeExceptions anymore
* server: useHashCodeAsETag() introduced to avoid sending of same responses
* server: run onStop handlers in reverse order of registration, so that e.g. connection pool is stopped after jobs are stopped
* jobs: do not start new jobs on shutdown while waiting for running jobs to finish

# 1.5.1
* json: ValueConverter.from() can now have access to the expected KType
* json: TSGenerator to generate TypeScript types for data classes/enums
* server: AppScope.async now is the standard async function that returns a Deferred. Use AppScope.launch if you want exceptions to be logged

# 1.5.0
* core: toValues() functions moved here from klite-jdbc
* core: TSID introduced as an alternative to UUID
* json: new lightweight json parser
* i18n: now uses the lightweight klite-json, not jackson
* jackson: package changed to klite.jackson to avoid conflicts with klite-json
* jackson: .parse<T> extension function now passes type parameters to Jackson, not only the main class
* jdbc: fromValues() was renamed to create()
* jdbc: switched db.select() <-> db.query(), taking "where" as a list or varargs, to allow for duplicated columns

The release is **not fully backwards-compatible**, however most old functions are provided as @Deprecated.

This will migrate the most important parts:
`find -name '*.kt' -exec sed -ri 's/klite.json./klite.jackson./; s/mapOfNotNull/notNullValues/; /db\.(query|select)/{N; s/db\.query/db.xxxselect/g; s/db\.select/db.query/g; s/mapOf/listOf/g; s/emptyMap/emptyList/g};' {} \; -exec sed -ri 's/db\.xxxselect/db\.select/; s/(db.update\(.*, )mapOf\((.*?\)), (mapOf\(.*?\))\)/\1\3, \2/; s/(db.delete\(.*, )mapOf\((.*?)\)/\1\2/' {} \;`

**Beware**: if you use the replacement above, then make sure that no deprecated query/select usages are left, i.e. check that all "where" maps are replaced with lists/varargs, which is done automatically only if on the same or next line.

You may also use IDEA migration of deprecations, but it will most likely [break code formatting, etc](https://youtrack.jetbrains.com/issue/KTIJ-24870).
Also, you may need to add some imports manually.

# 1.4.5
* jdbc: allow using $${json}$$ in migration scripts without treating it as substitutions
* jobs: do not unlock already running jobs after failing to lock (a problem for 3 instances with jobs or more)

# 1.4.4
* jobs: locked jobs did not release DB connection (bug introduced in 1.4.2)

# 1.4.3
* core: the new core module, to make it possible to use jdbc module without the server
* core: mapOfNotNull() now accepts keys of any type
* core: Converter.supports() now finds supported converters automatically, even if not used previously
* jdbc: db.count() introduced
* jdbc: box @JvmInline classes when loading from DB
* jdbc: allow same column multiple times in or() and deprecate NullOrOp()
* server: do not wrap exceptions already containing parameter name in annotated routes
* server: TypedHttpClient introduced as a more generic foundation for JsonHttpClient
* jackson: JsonHttpClient now accepts KType as non-reified parameters instead of KClass<*> for better type parameter support

# 1.4.2
* server: fallback to `docker compose` without dash
* server: shorten json stack traces by cutting repeating class/package names
* jdbc: emptyArray literal support '{}' - replaces previous EmptyOf() handling in toValues()
* jdbc: jsonb() and stuff that should work for both insert and update must use SqlComputed() now
* jdbc: CrudRepository now skips null where tokens for easier conditionals
* jobs: do not allow running of same jobs in parallel by default - useful in case of multiple instances

# 1.4.1
* server: skip "broken pipe" and "connection reset" exceptions by default
* server: request log now contains exception name that caused the status code to change
* jdbc: orExpr() and or() functions for where expressions
* jackson: be able to override JavaTimeModule settings more easily

# 1.4.0
* server: MimeTypes is now a singleton object
* jdbc: DBMigrator introduced to replace Liquibase in most cases
* jdbc: ClosedRange and OpenRange support
* jdbc: SqlExpr implements equals for easier parameter-based mocking
