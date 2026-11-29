package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.PreferencesRepository
import com.example.domain.SafRootInfo
import com.example.domain.SortDirection
import com.example.domain.SortField
import com.example.domain.UserPreferences
import com.example.domain.ViewLayoutMode
import com.nexdrive.telegram.tdlib.TdLogicalDriveType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexDriveDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexdrive_prefs")

class PreferencesRepositoryImpl(private val context: Context) : PreferencesRepository {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val LANGUAGE = stringPreferencesKey("language")
    val VIEW_MODE = stringPreferencesKey("view_mode")
    val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
    val SORT_FIELD = stringPreferencesKey("sort_field")
    val SORT_DIRECTION = stringPreferencesKey("sort_direction")
    val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val BIOMETRIC_UNLOCK = booleanPreferencesKey("biometric_unlock")
    val ACTIVE_CLOUD_DRIVE = stringPreferencesKey("active_cloud_drive")
    val PRIVATE_CHANNEL_CHAT_ID = longPreferencesKey("private_channel_chat_id")
    val PRIVATE_CHANNEL_TITLE = stringPreferencesKey("private_channel_title")
    val LAST_TELEGRAM_USER_ID = longPreferencesKey("last_telegram_user_id")
    val SAF_ROOTS = stringSetPreferencesKey("saf_roots")
  }

  override val preferences: Flow<UserPreferences> =
    context.nexDriveDataStore.data.map { prefs ->
      UserPreferences(
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
          ?: AppThemeMode.SYSTEM,
        dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
        language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
          ?: AppLanguage.SYSTEM,
        defaultViewMode = prefs[Keys.VIEW_MODE]?.let { runCatching { ViewLayoutMode.valueOf(it) }.getOrNull() }
          ?: ViewLayoutMode.LIST,
        showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
        sortField = prefs[Keys.SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() }
          ?: SortField.NAME,
        sortDirection = prefs[Keys.SORT_DIRECTION]?.let { runCatching { SortDirection.valueOf(it) }.getOrNull() }
          ?: SortDirection.ASC,
        appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
        biometricUnlockEnabled = prefs[Keys.BIOMETRIC_UNLOCK] ?: true,
        activeCloudDrive = prefs[Keys.ACTIVE_CLOUD_DRIVE]?.let { runCatching { TdLogicalDriveType.valueOf(it) }.getOrNull() }
          ?: TdLogicalDriveType.SAVED_MESSAGES,
        privateChannelChatId = prefs[Keys.PRIVATE_CHANNEL_CHAT_ID] ?: 0L,
        privateChannelTitle = prefs[Keys.PRIVATE_CHANNEL_TITLE].orEmpty(),
      )
    }

  override val safRoots: Flow<List<SafRootInfo>> =
    context.nexDriveDataStore.data.map { prefs ->
      prefs[Keys.SAF_ROOTS]
        .orEmpty()
        .mapNotNull { encoded ->
          val parts = encoded.split('|', limit = 3)
          if (parts.size == 3) {
            SafRootInfo(
              uriString = parts[0],
              displayName = parts[1],
              addedAtMillis = parts[2].toLongOrNull() ?: 0L,
            )
          } else null
        }
        .sortedByDescending { it.addedAtMillis }
    }

  override suspend fun setThemeMode(mode: AppThemeMode) {
    context.nexDriveDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  override suspend fun setDynamicColor(enabled: Boolean) {
    context.nexDriveDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
  }

  override suspend fun setLanguage(language: AppLanguage) {
    context.nexDriveDataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  override suspend fun setDefaultViewMode(mode: ViewLayoutMode) {
    context.nexDriveDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
  }

  override suspend fun setShowHiddenFiles(show: Boolean) {
    context.nexDriveDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
  }

  override suspend fun setSort(field: SortField, direction: SortDirection) {
    context.nexDriveDataStore.edit {
      it[Keys.SORT_FIELD] = field.name
      it[Keys.SORT_DIRECTION] = direction.name
    }
  }

  override suspend fun setAppLockEnabled(enabled: Boolean) {
    context.nexDriveDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
  }

  override suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
    context.nexDriveDataStore.edit { it[Keys.BIOMETRIC_UNLOCK] = enabled }
  }

  override suspend fun setActiveCloudDrive(driveType: TdLogicalDriveType) {
    context.nexDriveDataStore.edit { it[Keys.ACTIVE_CLOUD_DRIVE] = driveType.name }
  }

  override suspend fun setPrivateChannel(chatId: Long, title: String) {
    context.nexDriveDataStore.edit {
      it[Keys.PRIVATE_CHANNEL_CHAT_ID] = chatId
      it[Keys.PRIVATE_CHANNEL_TITLE] = title.trim()
      it[Keys.ACTIVE_CLOUD_DRIVE] = TdLogicalDriveType.PRIVATE_CHANNEL.name
    }
  }

  override suspend fun clearPrivateChannel() {
    context.nexDriveDataStore.edit {
      it[Keys.PRIVATE_CHANNEL_CHAT_ID] = 0L
      it[Keys.PRIVATE_CHANNEL_TITLE] = ""
      it[Keys.ACTIVE_CLOUD_DRIVE] = TdLogicalDriveType.SAVED_MESSAGES.name
    }
  }

  override suspend fun syncTelegramAccount(userId: Long): Boolean {
    if (userId == 0L) return false
    var switchedAccount = false
    context.nexDriveDataStore.edit { prefs ->
      val prev = prefs[Keys.LAST_TELEGRAM_USER_ID] ?: 0L
      if (prev != 0L && prev != userId) {
        prefs[Keys.PRIVATE_CHANNEL_CHAT_ID] = 0L
        prefs[Keys.PRIVATE_CHANNEL_TITLE] = ""
        prefs[Keys.ACTIVE_CLOUD_DRIVE] = TdLogicalDriveType.SAVED_MESSAGES.name
        switchedAccount = true
      }
      prefs[Keys.LAST_TELEGRAM_USER_ID] = userId
    }
    return switchedAccount
  }

  override suspend fun addSafRoot(root: SafRootInfo) {
    context.nexDriveDataStore.edit { prefs ->
      val current = prefs[Keys.SAF_ROOTS].orEmpty().filterNot { it.startsWith("${root.uriString}|") }
      val safeName = root.displayName.replace("|", " ")
      prefs[Keys.SAF_ROOTS] = (current + "${root.uriString}|$safeName|${root.addedAtMillis}").toSet()
    }
  }

  override suspend fun removeSafRoot(uriString: String) {
    context.nexDriveDataStore.edit { prefs ->
      val current = prefs[Keys.SAF_ROOTS].orEmpty().filterNot { it.startsWith("$uriString|") }
      prefs[Keys.SAF_ROOTS] = current.toSet()
    }
  }
}
