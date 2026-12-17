plugins {
    id("overlay.library")
}

description = "Apply OpenAPI Overlay 1.2 to JSON and YAML documents."

dependencies {
    implementation(libs.jackson.databind)
    implementation(libs.jackson.yaml)
}
