plugins {
    id("klibs.spring-cloud")
    id("klibs.mock")
    id("klibs.persistence")
}

dependencies {
    implementation(projects.core.scmOwner)
    implementation(projects.core.storage)
    implementation(projects.integrations.scm)
    implementation(libs.okhttp)
    implementation(libs.markdown)
}
