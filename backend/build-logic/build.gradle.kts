plugins {
    id("java")
    id("java-gradle-plugin")
}

group = "vn.edu.hust.smarthome"
version = "1.0-SNAPSHOT"

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-gradle-plugin:${libs.versions.spring.boot.get()}")
    implementation("io.spring.gradle:dependency-management-plugin:${libs.versions.spring.dependency.management.get()}")
}

gradlePlugin {
    plugins {
        create("javaConventions") {
            id = "vn.edu.hust.smarthome.java-conventions"
            implementationClass =
                "vn.edu.hust.smarthome.buildlogic.JavaConventionsPlugin"
        }

        create("libraryConventions") {
            id = "vn.edu.hust.smarthome.library-conventions"
            implementationClass =
                "vn.edu.hust.smarthome.buildlogic.LibraryConventionsPlugin"
        }

        create("springBootConventions") {
            id = "vn.edu.hust.smarthome.spring-boot-conventions"
            implementationClass =
                "vn.edu.hust.smarthome.buildlogic.SpringBootConventionsPlugin"
        }
    }
}

tasks.test {
    useJUnitPlatform()
}
