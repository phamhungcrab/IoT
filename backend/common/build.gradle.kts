plugins {
    id("vn.edu.hust.smarthome.java-conventions")
    id("vn.edu.hust.smarthome.spring-boot-conventions")
}

group = "vn.edu.hust.smarthome.common"
version = "1.0.0"

dependencies {
    implementation(libs.spring.web)
    compileOnly(libs.spring.boot.starter.web)
    compileOnly(libs.spring.boot.starter.validation)
    compileOnly("ch.qos.logback:logback-classic")
    compileOnly("org.slf4j:slf4j-api")

    // ============================================================
    // Lombok
    // ============================================================
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)

    // ============================================================
    // Logger
    // ============================================================
    implementation(libs.logback.ecs.encoder)
    compileOnly(libs.io.opentelemetry.api)

    implementation(libs.jackson.annotations)

    // ============================================================
    // Testing
    // ============================================================
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.web)
    testImplementation(libs.io.opentelemetry.api)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    enabled = false
}

tasks.named<Jar>("jar") {
    enabled = true
    archiveClassifier.set("")
}
