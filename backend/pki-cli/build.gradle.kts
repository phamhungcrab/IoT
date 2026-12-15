plugins {
    id("vn.edu.hust.smarthome.java-conventions")
    application
}

group = "vn.edu.hust.smarthome"
version = "0.1.0-SNAPSHOT"

application {
    mainClass.set("vn.edu.hust.smarthome.pki.PkiCliApplication")
}

dependencies {
    implementation(libs.bcprov.jdk18on)
    implementation(libs.bcpkix.jdk18on)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
