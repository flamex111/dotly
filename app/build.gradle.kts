plugins{id("com.android.application");id("org.jetbrains.kotlin.android");id("org.jetbrains.kotlin.plugin.compose")}
android{namespace="com.flamex111.dotly";compileSdk=35
 defaultConfig{applicationId="com.flamex111.dotly";minSdk=29;targetSdk=35;versionCode=6;versionName="0.6.0-live"}
 buildTypes{release{isMinifyEnabled=false}}
 buildFeatures{compose=true}
 compileOptions{sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17}
 kotlinOptions{jvmTarget="17"}}
dependencies{
 val bom=platform("androidx.compose:compose-bom:2024.09.00")
 implementation(bom);implementation("androidx.activity:activity-compose:1.9.2")
 implementation("androidx.compose.material:material-icons-extended")
 implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
 implementation("androidx.savedstate:savedstate-ktx:1.2.1")
 implementation("androidx.compose.material3:material3");implementation("androidx.compose.ui:ui")
 implementation("androidx.compose.foundation:foundation")
 implementation("androidx.core:core-ktx:1.13.1")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")}
