package com.nexdrive.telegram.tdlib

import android.os.Build

/**
 * Probes for the official compiled TDLib JNI shared object (`libtdjni.so`) and
 * Java bindings (`org.drinkless.tdlib.Client`).
 * Never simulates success when the native binary is absent from `jniLibs/`.
 */
interface TdLibNativeLoader {
  fun inspectAndLoad(): TdLibNativeStatus
}

class SystemTdLibNativeLoader(
  private val libraryName: String = DEFAULT_LIBRARY_NAME,
) : TdLibNativeLoader {

  @Volatile
  private var cachedStatus: TdLibNativeStatus? = null

  override fun inspectAndLoad(): TdLibNativeStatus {
    cachedStatus?.let { return it }
    val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
    val hasJavaBindings =
      runCatching {
        Class.forName("org.drinkless.tdlib.Client")
        Class.forName("org.drinkless.tdlib.TdApi")
        true
      }.getOrDefault(false)

    val status =
      try {
        System.loadLibrary(libraryName)
        TdLibNativeStatus(
          isLoaded = true,
          hasJavaBindings = hasJavaBindings,
          libraryName = libraryName,
          supportedAbis = abis,
          errorMessage =
            if (hasJavaBindings) null
            else "lib$libraryName.so loaded, but org.drinkless.tdlib.Client/TdApi bindings are missing",
        )
      } catch (error: UnsatisfiedLinkError) {
        TdLibNativeStatus(
          isLoaded = false,
          hasJavaBindings = hasJavaBindings,
          libraryName = libraryName,
          supportedAbis = abis,
          errorMessage = error.message ?: "lib$libraryName.so not packaged in APK jniLibs",
        )
      } catch (securityError: SecurityException) {
        TdLibNativeStatus(
          isLoaded = false,
          hasJavaBindings = hasJavaBindings,
          libraryName = libraryName,
          supportedAbis = abis,
          errorMessage = securityError.message ?: "Native library loading blocked by security policy",
        )
      }
    cachedStatus = status
    return status
  }

  companion object {
    const val DEFAULT_LIBRARY_NAME = "tdjni"
  }
}
