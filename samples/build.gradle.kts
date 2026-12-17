plugins {
    base
}

tasks.check {
    dependsOn(":samples:petclinic:check")
    dependsOn(":samples:webflux:check", ":samples:standalone:check", ":samples:catalog:check")
}
