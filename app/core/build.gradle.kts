// Sky maths, pointing and the mount protocol. Plain Kotlin with no Android in it, so it
// runs and is tested on any computer and could be shared with an iPhone app later.
plugins {
  alias(libs.plugins.kotlin.jvm)
}

kotlin {
  jvmToolchain(21)
}

dependencies {
  testImplementation(libs.junit)
  testImplementation(libs.orgjson)
}

tasks.test {
  testLogging { events("failed"); showStandardStreams = true }
}
