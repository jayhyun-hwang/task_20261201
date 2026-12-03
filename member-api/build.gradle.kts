import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

group = "com.task"
version = "0.0.1"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// Spring Boot BOM 의 Kotlin 버전을 Kotlin 플러그인 버전과 맞춘다.
extra["kotlin.version"] = libs.versions.kotlin.get()

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
}

repositories {
    mavenCentral()
}

sourceSets {
    // DB 스키마·더미 데이터 SQL 은 infra/db 에만 두고, Flyway 가 classpath(migration/, seed/)에서 읽는다.
    main {
        resources.srcDir("infra/db")
    }
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.micrometer.tracing.opentelemetry)
    implementation(libs.micrometer.tracing.bridge.otel)
    implementation(libs.springdoc.openapi.webmvc.ui)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.flyway.postgresql)
}

testing {
    suites {
        // unit: DB·group-api 없이 실행한다.
        named<JvmTestSuite>("test") {
            useJUnitJupiter()
            dependencies {
                implementation(libs.spring.boot.starter.test)
                implementation(libs.spring.boot.starter.webmvc.test)
                implementation(libs.mockk)
                implementation(libs.archunit)
            }
        }

        // e2e: 앱을 실제로 띄우고 테스트 DB(더미 데이터 포함)에 연결한다. group-api 는 WireMock 으로 대체한다.
        register<JvmTestSuite>("e2eTest") {
            useJUnitJupiter()
            dependencies {
                implementation(project())
                implementation(libs.spring.boot.starter.test)
                implementation(libs.wiremock.standalone)
            }
            targets.all {
                testTask.configure {
                    shouldRunAfter(tasks.test)
                }
            }
        }

        // 풀스택 e2e: 실제로 떠 있는 member-api → group-api → DB 2개를 HTTP 로 검증한다. scripts/test-all.sh 가 실행한다.
        register<JvmTestSuite>("systemTest") {
            useJUnitJupiter()
            dependencies {
                implementation(libs.spring.boot.starter.test)
            }
            targets.all {
                testTask.configure {
                    shouldRunAfter(tasks.named("e2eTest"))
                }
            }
        }
    }
}

// e2e·시스템 테스트 코드에서도 main 의 의존성(Spring Web 등)을 쓴다.
listOf("e2eTestImplementation", "systemTestImplementation").forEach { name ->
    configurations.named(name) {
        extendsFrom(configurations.implementation.get())
    }
}

// JDK 21+ 는 실행 중 에이전트 동적 로딩을 막으므로, MockK 가 쓰는 ByteBuddy 에이전트를 테스트 JVM 시작 시 붙인다.
val byteBuddyAgent: Configuration = configurations.create("byteBuddyAgent")
dependencies {
    byteBuddyAgent("net.bytebuddy:byte-buddy-agent")
}

tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-javaagent:${byteBuddyAgent.singleFile}") })
    // 테스트 로그는 실행 로그(logs/)와 섞이지 않게 build/logs 에 남긴다.
    systemProperty("LOG_DIR", layout.buildDirectory.dir("logs").get().asFile.path)
    // e2e 는 외부 DB 상태에 의존하고, 회귀 테스트는 매번 실제로 실행되어야 하므로 캐시·up-to-date 를 쓰지 않는다.
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

tasks.named("check") {
    dependsOn(testing.suites.named("e2eTest"))
}

// API 시그니처 스냅샷(docs/openapi.yaml). 실행 중인 앱의 OpenAPI 문서와 다르면 e2e 가 실패한다.
// 의도한 API 변경이면 `infra/test.sh e2eTest -PupdateOpenApi` 로 파일을 갱신한다.
tasks.named<Test>("e2eTest") {
    systemProperty("openapi.snapshot", layout.projectDirectory.file("docs/openapi.yaml").asFile.path)
    systemProperty("openapi.update", providers.gradleProperty("updateOpenApi").isPresent)
}

// 로컬 런타임 실행(./gradlew bootRun)도 컨테이너(Dockerfile ENTRYPOINT)와 같게 JVM 시간대를 UTC 로 고정한다.
tasks.bootRun {
    jvmArgs("-Duser.timezone=UTC")
}

tasks.bootJar {
    archiveFileName = "app.jar"
}
