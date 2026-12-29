dependencies {
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}

// Use an integer for version numbers
version = 5

cloudstream {
    // All of these properties are optional, you can safely remove any of them.

    description = "18+"
    authors = listOf("Strix986")

    /**
    * Status int as one of the following:
    * 0: Down
    * 1: Ok
    * 2: Slow
    * 3: Beta-only
    **/
    status = 1 // Will be 3 if unspecified

    tvTypes = listOf("Movie", "NSFW")

    requiresResources = false
    language = "si"

    // Random CC logo I found
    iconUrl = "https://pornxnow.me/wp-content/uploads/2019/05/favicon-pornxnow.png"
}

android {
    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}