plugins {
    id("com.android.library")
}

android {
    namespace = "com.whispercpp"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        
        ndk {
            abiFilters.addAll(listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
        }
        externalNativeBuild {
            cmake {
                if (project.hasProperty("GGML_HOME") && project.findProperty("GGML_CLBLAST") == "ON") {
                    arguments(
                        "-DGGML_HOME=${project.property("GGML_HOME")}",
                        "-DGGML_CLBLAST=ON",
                        "-DOPENCL_LIB=${project.property("OPENCL_LIB")}",
                        "-DCLBLAST_HOME=${project.property("CLBLAST_HOME")}",
                        "-DOPENCL_ROOT=${project.property("OPENCL_ROOT")}",
                        "-DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH",
                        "-DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=BOTH"
                    )
                } else if (project.hasProperty("GGML_HOME")) {
                    arguments("-DGGML_HOME=${project.property("GGML_HOME")}")
                }
                arguments("-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    ndkVersion = "25.2.9519653"
    externalNativeBuild {
        cmake {
            path = file("src/main/jni/whisper/CMakeLists.txt")
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.8.0")
}
