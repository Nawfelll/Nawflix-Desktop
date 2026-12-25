package com.nuvio.app.features.settings

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.runtime.Composable
import com.nuvio.app.isDesktop
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.settingsRootContent(
    isTablet: Boolean,
    onPageClick: (SettingsPage) -> Unit,
    onSwitchProfileClick: (() -> Unit)? = null,
    onWatchPartyClick: (() -> Unit)? = null,
    showNotificationsEntry: Boolean = true,
    category: SettingsCategory? = null,
) {
    if (category != null && isDesktop && (category == SettingsCategory.Look || category == SettingsCategory.Watch || category == SettingsCategory.System)) {
        desktopPageGroups(category, showNotificationsEntry).forEachIndexed { index, rows ->
            item(key = "${category.name}-$index") {
                SettingsGroup(isTablet = isTablet) {
                    rows.forEachIndexed { row, (page, description) ->
                        if (row > 0) SettingsGroupDivider(isTablet = isTablet)
                        SettingsPageRow(page, description, isTablet, onPageClick)
                    }
                }
            }
        }
        settingsFooterContent(isTablet = isTablet)
        return
    }
    SettingsCategory.entries.filter { category == null || it == category }.forEach { group ->
        item(key = group.name) {
            SettingsGroup(isTablet = isTablet) {
                when (group) {
                    SettingsCategory.Letterboxd -> {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            com.nuvio.app.nawflix.LetterboxdSettings()
                        }
                    }
                    SettingsCategory.You -> {
                        SettingsPageRow(
                            page = SettingsPage.Account,
                            description = Res.string.compose_settings_root_account_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                        if (onSwitchProfileClick != null) {
                            SettingsGroupDivider(isTablet = isTablet)
                            SettingsNavigationRow(
                                title = stringResource(Res.string.compose_settings_root_switch_profile_title),
                                description = stringResource(Res.string.compose_settings_root_switch_profile_description),
                                icon = Icons.Default.People,
                                isTablet = isTablet,
                                onClick = onSwitchProfileClick,
                            )
                        }
                        if (onWatchPartyClick != null) {
                            SettingsGroupDivider(isTablet = isTablet)
                            SettingsNavigationRow(
                                title = stringResource(Res.string.party_title),
                                description = stringResource(Res.string.party_settings_description),
                                icon = Icons.Rounded.Groups,
                                isTablet = isTablet,
                                onClick = onWatchPartyClick,
                            )
                        }
                    }
                    SettingsCategory.Look -> {
                        SettingsPageRow(
                            page = SettingsPage.Appearance,
                            description = Res.string.settings_appearance_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsPageRow(
                            page = SettingsPage.Layout,
                            description = Res.string.compose_settings_root_layout_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                    }
                    SettingsCategory.Watch -> {
                        SettingsPageRow(
                            page = SettingsPage.ContentDiscovery,
                            description = Res.string.compose_settings_root_content_discovery_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsPageRow(
                            page = SettingsPage.Playback,
                            description = Res.string.settings_playback_subtitle,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                    }
                    SettingsCategory.Services -> {
                        SettingsPageRow(
                            page = SettingsPage.Integrations,
                            description = Res.string.compose_settings_root_integrations_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsPageRow(
                            page = SettingsPage.TraktAuthentication,
                            description = Res.string.compose_settings_root_tracking_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                    }
                    SettingsCategory.System -> {
                        if (showNotificationsEntry) {
                            SettingsPageRow(
                                page = SettingsPage.Notifications,
                                description = Res.string.compose_settings_root_notifications_description,
                                isTablet = isTablet,
                                onPageClick = onPageClick,
                            )
                            SettingsGroupDivider(isTablet = isTablet)
                        }
                        SettingsPageRow(
                            page = SettingsPage.Advanced,
                            description = Res.string.compose_settings_root_advanced_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsPageRow(
                            page = SettingsPage.About,
                            description = Res.string.compose_settings_root_about_description,
                            isTablet = isTablet,
                            onPageClick = onPageClick,
                        )
                    }
                }
            }
        }
    }
    settingsFooterContent(isTablet = isTablet)
}

/** The PC front page keeps to the everyday settings; "Avancé" holds everything else, in small groups. */
private fun desktopPageGroups(
    category: SettingsCategory,
    notifications: Boolean,
): List<List<Pair<SettingsPage, StringResource>>> = when (category) {
    SettingsCategory.Look -> listOf(listOf(SettingsPage.Appearance to Res.string.settings_appearance_description))
    SettingsCategory.Watch -> listOf(
        everydayPlaybackPages.map { page -> page to PlaybackSection.entries.first { it.page == page }.descriptionRes },
    )
    else -> listOf(
        listOf(
            SettingsPage.Layout to Res.string.compose_settings_root_layout_description,
            SettingsPage.ContentDiscovery to Res.string.compose_settings_root_content_discovery_description,
            SettingsPage.Playback to Res.string.settings_playback_subtitle,
        ),
        listOf(
            SettingsPage.Integrations to Res.string.compose_settings_root_integrations_description,
            SettingsPage.TraktAuthentication to Res.string.compose_settings_root_tracking_description,
        ),
        listOfNotNull(
            (SettingsPage.Notifications to Res.string.compose_settings_root_notifications_description).takeIf { notifications },
            SettingsPage.Advanced to Res.string.compose_settings_root_advanced_description,
            SettingsPage.About to Res.string.compose_settings_root_about_description,
        ),
    )
}

@Composable
private fun SettingsPageRow(
    page: SettingsPage,
    description: StringResource,
    isTablet: Boolean,
    onPageClick: (SettingsPage) -> Unit,
) {
    SettingsNavigationRow(
        title = stringResource(page.titleRes),
        description = stringResource(description),
        icon = page.icon,
        isTablet = isTablet,
        onClick = { onPageClick(page) },
    )
}
