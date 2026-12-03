plugins {
    id("dev.slne.surf.api.gradle.paper-plugin")
}

// A plugin called surf-core-paper for the integration test server only. The real surf-core-paper needs Redis,
// RabbitMQ, the surf-core microservice and further plugins (surf-punish-paper, LuckPerms, MiniPlaceholders); the
// runtime plugin only needs its API services, which this stub provides. Never published.
surfPaperPluginApi {
    mainClass("dev.slne.surf.polarpaper.integration.surfcore.SurfCoreStubPlugin")

    testing {
        enabled = false
    }
}

paper {
    name = "surf-core-paper"
}

dependencies {
    // Bundled, so the runtime plugin finds the API (and this stub through its services) on this plugin's class path
    implementation(libs.surf.core.api.paper)
}

// surf-paper-api provides these at runtime, as for the runtime plugin
configurations.runtimeClasspath {
    exclude(group = "org.jetbrains.kotlin")
    exclude(group = "org.jetbrains.kotlinx")
    exclude(group = "org.jetbrains", module = "annotations")
    exclude(group = "org.slf4j")
}
