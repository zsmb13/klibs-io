plugins {
    id("klibs.spring")
    id("klibs.mock")
}

dependencies {
    implementation(projects.core.scmOwner)
}
