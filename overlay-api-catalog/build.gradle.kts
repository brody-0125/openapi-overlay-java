plugins {
    id("overlay.library")
}

description = "Build an RFC 9727 API catalog as an RFC 9264 JSON Linkset."

dependencies {
    implementation(libs.jackson.databind)
}
