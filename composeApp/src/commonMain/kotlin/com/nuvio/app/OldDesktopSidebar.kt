package com.nuvio.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.profiles.ActiveProfileMiniAvatar
import com.nuvio.app.features.profiles.AvatarCatalogItem
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.MAX_PROFILES
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.SidebarProfileSwitcherStack
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_nav_home
import nuvio.composeapp.generated.resources.compose_nav_library
import nuvio.composeapp.generated.resources.compose_nav_profile
import nuvio.composeapp.generated.resources.compose_nav_search
import nuvio.composeapp.generated.resources.compose_settings_page_root
import nuvio.composeapp.generated.resources.sidebar_library
import nuvio.composeapp.generated.resources.sidebar_search
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

// The menu of the old interface, frozen as it was in 2.1.0. New work goes to DesktopHoverSidebar.

private val OldSidebarExpandedContentWidth = 156.dp
private val OldSidebarItemHeight = 56.dp
private val OldSidebarIconSlotSize = 38.dp
private val OldSidebarIconSize = NuvioTokens.Icon.lg
private val OldSidebarProfileStackRowHeight = 44.dp
private val OldSidebarProfileStackRowGap = 4.dp
private val OldSidebarProfileStackTopGap = 6.dp
private val OldSidebarProfileStackNavGap = 12.dp

@Composable
internal fun OldDesktopSidebar(
    selectedTab: AppScreenTab,
    onTabSelected: (AppScreenTab) -> Unit,
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
    onWatchPartyClick: () -> Unit = {},
    sidebarExpanded: Boolean = false,
    sidebarWidth: Dp = DesktopSidebarCollapsedWidth,
    hoverSource: MutableInteractionSource = remember { MutableInteractionSource() },
    profileStackVisible: Boolean = false,
    onProfileStackVisibleChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    val activeProfile = profileState.activeProfile
    val profiles = profileState.profiles
    val activeProfileName = activeProfile?.name ?: stringResource(Res.string.compose_nav_profile)
    val profileTopPadding = statusBarPadding + 18.dp
    fun selectTab(tab: AppScreenTab) {
        onProfileStackVisibleChange(false)
        onTabSelected(tab)
    }

    Surface(
        modifier = modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .hoverable(hoverSource)
            .zIndex(NuvioTokens.Z.navigation),
        color = tokens.colors.background,
        contentColor = tokens.colors.textPrimary,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val profileStackRows = profiles.size + if (profiles.size < MAX_PROFILES) 1 else 0
            val profileStackHeight = if (profileStackRows > 0) {
                OldSidebarProfileStackRowHeight * profileStackRows +
                    OldSidebarProfileStackRowGap * (profileStackRows - 1)
            } else {
                0.dp
            }
            val profileStackTop = profileTopPadding + OldSidebarItemHeight + OldSidebarProfileStackTopGap
            val minNavTop = if (profileStackVisible) {
                profileStackTop + profileStackHeight + OldSidebarProfileStackNavGap
            } else {
                0.dp
            }
            val navColumnHeight = OldSidebarItemHeight * AppScreenTab.entries.size
            val centeredNavTop = ((maxHeight - navColumnHeight) / 2).coerceAtLeast(0.dp)
            val availableNavOffset = (maxHeight - navColumnHeight - centeredNavTop).coerceAtLeast(0.dp)
            val navColumnOffset = (minNavTop - centeredNavTop)
                .coerceIn(0.dp, availableNavOffset)
            val animatedNavColumnOffset by animateDpAsState(
                targetValue = navColumnOffset,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "desktop_sidebar_nav_offset",
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = profileTopPadding)
                    .fillMaxWidth()
                    .height(OldSidebarItemHeight)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onProfileStackVisibleChange(!profileStackVisible) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                OldSidebarProfileTrigger(
                    profile = activeProfile,
                    avatars = avatars,
                    label = activeProfileName,
                    expanded = sidebarExpanded,
                )
            }

            if (profileStackVisible) {
                SidebarProfileSwitcherStack(
                    onProfileSelected = onProfileSelected,
                    onAddProfileRequested = onAddProfileRequested,
                    onDismissRequest = { onProfileStackVisibleChange(false) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = profileStackTop)
                        .width(OldSidebarExpandedContentWidth)
                        .zIndex(NuvioTokens.Z.sheet),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = animatedNavColumnOffset)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OldSidebarItem(
                    label = stringResource(Res.string.compose_nav_home),
                    selected = selectedTab == AppScreenTab.Home,
                    expanded = sidebarExpanded,
                    onClick = { selectTab(AppScreenTab.Home) },
                ) { color ->
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = stringResource(Res.string.compose_nav_home),
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
                OldSidebarItem(
                    label = stringResource(Res.string.compose_nav_search),
                    selected = selectedTab == AppScreenTab.Search,
                    expanded = sidebarExpanded,
                    onClick = { selectTab(AppScreenTab.Search) },
                ) { color ->
                    Icon(
                        painter = painterResource(Res.drawable.sidebar_search),
                        contentDescription = stringResource(Res.string.compose_nav_search),
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
                OldSidebarItem(
                    label = stringResource(Res.string.compose_nav_library),
                    selected = selectedTab == AppScreenTab.Library,
                    expanded = sidebarExpanded,
                    onClick = { selectTab(AppScreenTab.Library) },
                ) { color ->
                    Icon(
                        painter = painterResource(Res.drawable.sidebar_library),
                        contentDescription = stringResource(Res.string.compose_nav_library),
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
                OldSidebarItem(
                    label = "Playlists",
                    selected = selectedTab == AppScreenTab.Playlists,
                    expanded = sidebarExpanded,
                    onClick = { selectTab(AppScreenTab.Playlists) },
                ) { color ->
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = "Playlists",
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
                OldSidebarItem(
                    label = "Watch Party",
                    selected = false,
                    expanded = sidebarExpanded,
                    onClick = onWatchPartyClick,
                ) { color ->
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "Watch Party",
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
                OldSidebarItem(
                    label = stringResource(Res.string.compose_settings_page_root),
                    selected = selectedTab == AppScreenTab.Settings,
                    expanded = sidebarExpanded,
                    onClick = { selectTab(AppScreenTab.Settings) },
                ) { color ->
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(Res.string.compose_settings_page_root),
                        modifier = Modifier.size(OldSidebarIconSize),
                        tint = color,
                    )
                }
            }
        }
    }
}

@Composable
private fun OldSidebarProfileTrigger(
    profile: NuvioProfile?,
    avatars: List<AvatarCatalogItem>,
    label: String,
    expanded: Boolean,
) {
    val tokens = MaterialTheme.nuvio

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(OldSidebarIconSlotSize),
                contentAlignment = Alignment.Center,
            ) {
                ActiveProfileMiniAvatar(
                    profile = profile,
                    avatars = avatars,
                    selected = false,
                    size = 32,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(animationSpec = tween(160)) + expandHorizontally(
                    expandFrom = Alignment.Start,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                ),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.Start,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                ) + fadeOut(
                    animationSpec = tween(80, delayMillis = 120),
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

@Composable
private fun OldSidebarItem(
    label: String,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val contentColor = if (selected) tokens.colors.textPrimary else tokens.colors.textMuted
    val iconColor = if (selected) tokens.colors.onAccent else contentColor

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(OldSidebarItemHeight)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(OldSidebarIconSlotSize),
                color = if (selected) tokens.colors.accent else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    icon(iconColor)
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(animationSpec = tween(160)) + expandHorizontally(
                    expandFrom = Alignment.Start,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                ),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.Start,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                ) + fadeOut(
                    animationSpec = tween(80, delayMillis = 120),
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}
