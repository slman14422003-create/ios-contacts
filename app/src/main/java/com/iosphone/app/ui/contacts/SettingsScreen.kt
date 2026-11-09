package com.iosphone.app.ui.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.AppSettings
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.domain.Duplicates
import com.iosphone.app.ui.common.IosSegmented
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.SettingsGroup
import com.iosphone.app.ui.common.SettingsPickerRow
import com.iosphone.app.ui.common.SettingsRow
import com.iosphone.app.ui.common.SettingsScaffold
import com.iosphone.app.ui.common.SettingsTint
import com.iosphone.app.ui.common.SettingsToggleRow

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val data = LocalAppData.current
    val nav = LocalNav.current
    val transfer = rememberVcardTransfer()
    val duplicateGroups = remember(data.contacts) { Duplicates.find(data.contacts).size }

    val callLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            AppSettings.changeShowFrequent(true)
            data.invalidate()
        } else {
            Toast.makeText(context, context.getString(R.string.call_log_needed), Toast.LENGTH_LONG).show()
        }
    }

    SettingsScaffold(stringResource(R.string.settings_title), onBack = { nav.pop() }) {
        SettingsGroup(header = stringResource(R.string.manage_contacts)) {
            SettingsRow(
                title = stringResource(R.string.merge_duplicates),
                icon = Icons.Filled.CallMerge,
                iconColor = SettingsTint.Blue,
                value = if (duplicateGroups > 0) duplicateGroups.toString() else null,
            ) { nav.push(Route.Duplicates) }
            SettingsRow(
                title = stringResource(R.string.import_contacts),
                icon = Icons.Filled.FileDownload,
                iconColor = SettingsTint.Green,
            ) { transfer.importFile() }
            SettingsRow(
                title = stringResource(R.string.export_contacts),
                icon = Icons.Filled.FileUpload,
                iconColor = SettingsTint.Orange,
                last = true,
            ) { transfer.exportFile(data.contacts) }
        }

        SettingsGroup(header = stringResource(R.string.contacts_list)) {
            SettingsPickerRow(
                title = stringResource(R.string.sort_by),
                icon = Icons.Filled.SortByAlpha,
                iconColor = SettingsTint.Purple,
                options = listOf(stringResource(R.string.first_name), stringResource(R.string.last_name)),
                selected = AppSettings.sortBy,
            ) { AppSettings.changeSortBy(it) }
            SettingsPickerRow(
                title = stringResource(R.string.name_format),
                icon = Icons.Filled.Person,
                iconColor = SettingsTint.Indigo,
                options = listOf(stringResource(R.string.format_first_last), stringResource(R.string.format_last_first)),
                selected = AppSettings.nameFormat,
            ) { AppSettings.changeNameFormat(it) }
            SettingsToggleRow(
                title = stringResource(R.string.numbers_only),
                icon = Icons.Filled.Phone,
                iconColor = SettingsTint.Teal,
                checked = AppSettings.hideNoNumber,
                last = true,
            ) {
                AppSettings.changeHideNoNumber(it)
                data.invalidate()
            }
        }

        SettingsGroup(footer = stringResource(R.string.show_frequent_footer)) {
            SettingsToggleRow(
                title = stringResource(R.string.show_favorites),
                icon = Icons.Filled.Star,
                iconColor = SettingsTint.Yellow,
                checked = AppSettings.showFavorites,
            ) { AppSettings.changeShowFavorites(it) }
            SettingsToggleRow(
                title = stringResource(R.string.show_frequent),
                icon = Icons.Filled.History,
                iconColor = SettingsTint.Pink,
                checked = AppSettings.showFrequent,
                last = true,
            ) { on ->
                if (!on) {
                    AppSettings.changeShowFrequent(false)
                } else if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                    AppSettings.changeShowFrequent(true)
                } else {
                    callLogLauncher.launch(Manifest.permission.READ_CALL_LOG)
                }
            }
        }

        SettingsGroup(header = stringResource(R.string.appearance)) {
            Column(Modifier.padding(12.dp)) {
                IosSegmented(
                    options = listOf(
                        stringResource(R.string.appearance_auto),
                        stringResource(R.string.appearance_light),
                        stringResource(R.string.appearance_dark),
                    ),
                    selected = AppSettings.appearance,
                    onSelect = { AppSettings.changeAppearance(it) },
                )
            }
        }
    }
}
