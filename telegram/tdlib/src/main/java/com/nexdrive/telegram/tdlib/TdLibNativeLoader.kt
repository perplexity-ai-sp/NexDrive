package com.nexdrive.telegram.tdlib

import android.os.Build

/**
 * Probes for the official compiled TDLib JNI shared object (`libtdjni.so`).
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
    val status =
      try {
        System.loadLibrary(libraryName)
        TdLibNativeStatus(
          isLoaded = true,
          libraryName = libraryName,
          supportedAbis = abis,
          errorMessage = null,
        )
      } catch (error: UnsatisfiedLinkError) {
        TdLibNativeStatus(
          isLoaded = false,
          libraryName = libraryName,
          supportedAbis = abis,
          errorMessage = error.message ?: "lib$libraryName.so not packaged in APK jniLibs",
        )
      } catch (securityError: SecurityException) {
        TdLibNativeStatus(
          isLoaded = false,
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
