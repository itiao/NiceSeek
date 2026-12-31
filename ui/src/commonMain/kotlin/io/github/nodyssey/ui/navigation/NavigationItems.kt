package io.github.nodyssey.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.kyant.backdrop.isRuntimeShaderSupported
import io.github.nodyssey.NotificationsKey
import io.github.nodyssey.PostListKey
import io.github.nodyssey.ProfileKey
import io.github.nodyssey.ui.common.BottomBarBand
import io.github.nodyssey.ui.common.bottomBarInset
import io.github.nodyssey.ui.resources.Res
import io.github.nodyssey.ui.resources.action_create_post
import io.github.nodyssey.ui.resources.action_search
import io.github.nodyssey.ui.resources.tab_home
import io.github.nodyssey.ui.resources.tab_notifications
import io.github.nodyssey.ui.resources.tab_profile
import io.github.plaza.designsys.component.LiquidGlassBottomTabs
import io.github.plaza.designsys.component.LocalLiquidGlassTabScale
import io.github.plaza.designsys.component.PlazaIcon
import io.github.plaza.designsys.component.UserAvatar
import io.github.plaza.designsys.theme.FloatingCapsuleShape
import io.github.plaza.designsys.theme.GlassSurfaceStyle
import io.github.plaza.designsys.theme.LocalLiquidGlassBackdrop
import io.github.plaza.designsys.theme.LocalPlazaDarkTheme
import io.github.plaza.designsys.theme.LocalPlazaLayers
import io.github.plaza.designsys.theme.backdropGlass
import io.github.plaza.designsys.theme.glassChromeSurface
import io.github.plaza.designsys.theme.glassNavigationContainerColor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The three places the app can be.
 *
 * 搜索 used to be a fourth. It is now reached from 首页's own app bar and lives on 首页's stack, which
 * is where a search started from the feed belongs: Back returns to the list it was started from
 * instead of to whatever the search tab was last left showing.
 *
 * Selected items switch to the filled icon rather than only changing colour — Material 3's own
 * "expressive" signal, and the one that still reads at a glance on a small dark screen.
 */
enum class TopLevelDestination(
    val key: NavKey,
    val label: StringResource,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    HOME(PostListKey, Res.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home),
    NOTIFICATIONS(
        NotificationsKey,
        Res.string.tab_notifications,
        Icons.Filled.Notifications,
        Icons.Outlined.Notifications,
    ),
    PROFILE(ProfileKey, Res.string.tab_profile, Icons.Filled.Person, Icons.Outlined.Person),
    ;

    companion object {
        fun forKey(key: NavKey?): TopLevelDestination? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The three items, described once for whichever form the window calls for.
 *
 * `NavigationSuiteScaffold` picks the bar, the rail or the drawer from the actual window size, so
 * this deliberately does not build a `NavigationBar` itself — on a tablet or an unfolded foldable a
 * bar pinned to the bottom edge is both wrong and, under targetSdk 36, unavoidable to end up in.
 *
 * When labels are shown, the suite item already exposes each label as the accessible name, so the
 * icon does not repeat it. The Android icon-only mode gives the icon that same accessible label.
 *
 * The glyph and the label are a step under Material's (20dp, 11sp), as the Lean round's 2a draws the
 * bar. The indicator is not sized separately: Material pads it around the icon, so it shrinks with it.
 */
@Composable
fun NodysseyNavigationItems(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    // v1 does not read notifications yet, so this is always zero — the slot exists so that turning
    // them on later is a data change rather than a layout change.
    unreadCount: Int = 0,
    showRestoredActions: Boolean = false,
    onSearch: () -> Unit = {},
    onCreatePost: () -> Unit = {},
    profileAvatarUrl: String? = null,
    profileName: String? = null,
) {
    NavigationSuiteDestinationItem(TopLevelDestination.HOME, current, unreadCount, onSelect, showLabel = !showRestoredActions)
    if (showRestoredActions) NavigationSuiteActionItem(Icons.Filled.Search, Res.string.action_search, onSearch, showLabel = false)
    NavigationSuiteDestinationItem(TopLevelDestination.NOTIFICATIONS, current, unreadCount, onSelect, showLabel = !showRestoredActions)
    if (showRestoredActions) NavigationSuiteActionItem(Icons.Filled.Edit, Res.string.action_create_post, onCreatePost, showLabel = false)
    NavigationSuiteDestinationItem(
        TopLevelDestination.PROFILE,
        current,
        unreadCount,
        onSelect,
        showLabel = !showRestoredActions,
        profileAvatarUrl = profileAvatarUrl.takeIf { profileName != null },
        profileName = profileName,
    )
}

@Composable
private fun NavigationSuiteDestinationItem(
    destination: TopLevelDestination,
    current: TopLevelDestination?,
    unreadCount: Int,
    onSelect: (TopLevelDestination) -> Unit,
    showLabel: Boolean = true,
    profileAvatarUrl: String? = null,
    profileName: String? = null,
) {
    val selected = destination == current
    val label = stringResource(destination.label)
    NavigationSuiteItem(
        selected = selected,
        onClick = { onSelect(destination) },
        icon = {
            if (destination == TopLevelDestination.PROFILE && profileName != null) {
                UserAvatar(
                    url = profileAvatarUrl,
                    name = profileName,
                    size = NavigationIconSize,
                    modifier = Modifier.semantics { contentDescription = label },
                )
            } else {
                PlazaIcon(
                    imageVector = if (selected) destination.selectedIcon else destination.icon,
                    contentDescription = if (showLabel) null else label,
                    modifier = Modifier.size(NavigationIconSize),
                )
            }
        },
        label =
        if (showLabel) {
            {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                )
            }
        } else {
            null
        },
        badge =
        if (destination == TopLevelDestination.NOTIFICATIONS && unreadCount > 0) {
            { Badge { Text(unreadCount.coerceAtMost(99).toString()) } }
        } else {
            null
        },
    )
}

@Composable
private fun NavigationSuiteActionItem(
    icon: ImageVector,
    label: StringResource,
    onClick: () -> Unit,
    showLabel: Boolean = true,
) {
    val labelText = stringResource(label)
    NavigationSuiteItem(
        selected = false,
        onClick = onClick,
        icon = { PlazaIcon(imageVector = icon, contentDescription = if (showLabel) null else labelText, modifier = Modifier.size(NavigationIconSize)) },
        label =
        if (showLabel) {
            {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
                )
            }
        } else {
            null
        },
    )
}

private val NavigationIconSize = 20.dp
private val GlassNavigationIconSize = 21.dp
private val RestoredAndroidBottomBarIconSize = 28.dp

private val GlassBottomBarShape = FloatingCapsuleShape
private val GlassPillIndicatorShape = FloatingCapsuleShape
private val TabGap = 4.dp

/** Safe-area positioning shared by the Compose and UIKit tab contents. */
@Composable
internal fun BottomNavigationBand(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BottomBarBand(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(
                start = 28.dp,
                end = 28.dp,
                bottom = bottomBarInset(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
            )
            .widthIn(max = 336.dp)
            .fillMaxWidth(),
    ) {
        content()
    }
}

/**
 * Floating bottom tabs, using a solid surface or Kyant's `drawBackdrop` against [LocalLiquidGlassBackdrop] so content scrolling behind the
 * capsule is blurred and refracted at the edges in real time, with a clean borderless tonal pill
 * highlighting the active tab (matching the iOS 26 Liquid Glass tab bar design).
 */
@Composable
internal fun FloatingBottomNavigationBar(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    unreadCount: Int = 0,
    showRestoredActions: Boolean = false,
    onSearch: () -> Unit = {},
    onCreatePost: () -> Unit = {},
    profileAvatarUrl: String? = null,
    profileName: String? = null,
) {
    BottomNavigationBand(modifier) {
        BottomNavigationTabs(current, onSelect, unreadCount, showRestoredActions, onSearch, onCreatePost, profileAvatarUrl, profileName)
    }
}

@Composable
internal fun BottomNavigationTabs(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    unreadCount: Int,
    showRestoredActions: Boolean = false,
    onSearch: () -> Unit = {},
    onCreatePost: () -> Unit = {},
    profileAvatarUrl: String? = null,
    profileName: String? = null,
) {
    val layers = LocalPlazaLayers.current
    val darkTheme = LocalPlazaDarkTheme.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val scheme = MaterialTheme.colorScheme
    val entries = TopLevelDestination.entries
    val selectedIndex =
        if (showRestoredActions) {
            when (current) {
                TopLevelDestination.HOME -> 0
                TopLevelDestination.NOTIFICATIONS -> 2
                TopLevelDestination.PROFILE -> 4
                null -> -1
            }
        } else {
            entries.indexOf(current)
        }
    val tabsCount = if (showRestoredActions) 5 else entries.size
    val iconSize = if (showRestoredActions) RestoredAndroidBottomBarIconSize else GlassNavigationIconSize

    fun selectAt(index: Int) {
        if (!showRestoredActions) {
            entries.getOrNull(index)?.let(onSelect)
            return
        }
        when (index) {
            0 -> onSelect(TopLevelDestination.HOME)
            1 -> onSearch()
            2 -> onSelect(TopLevelDestination.NOTIFICATIONS)
            3 -> onCreatePost()
            4 -> onSelect(TopLevelDestination.PROFILE)
        }
    }

    // Keep the same gesture handler and selected lens while navigation pauses capture.
    if (layers.backdropGlass && isRuntimeShaderSupported()) {
        LiquidGlassBottomTabs(
            selectedIndex = selectedIndex,
            tabsCount = tabsCount,
            onTabSelected = ::selectAt,
            backdrop = backdrop,
            containerColor = layers.glassNavigationContainerColor(darkTheme),
            accentColor = scheme.primary,
            darkTheme = darkTheme,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        ) {
            if (showRestoredActions) {
                FloatingTabItem(TopLevelDestination.HOME, current == TopLevelDestination.HOME, darkTheme, unreadCount, showLabel = false, iconSize = iconSize) { onSelect(TopLevelDestination.HOME) }
                FloatingActionItem(Icons.Filled.Search, Res.string.action_search, darkTheme, onSearch, showLabel = false, iconSize = iconSize)
                FloatingTabItem(TopLevelDestination.NOTIFICATIONS, current == TopLevelDestination.NOTIFICATIONS, darkTheme, unreadCount, showLabel = false, iconSize = iconSize) { onSelect(TopLevelDestination.NOTIFICATIONS) }
                FloatingActionItem(Icons.Filled.Edit, Res.string.action_create_post, darkTheme, onCreatePost, showLabel = false, iconSize = iconSize)
                FloatingTabItem(
                    TopLevelDestination.PROFILE,
                    current == TopLevelDestination.PROFILE,
                    darkTheme,
                    unreadCount,
                    showLabel = false,
                    iconSize = iconSize,
                    avatarUrl = profileAvatarUrl.takeIf { profileName != null },
                    avatarName = profileName,
                ) { onSelect(TopLevelDestination.PROFILE) }
            } else {
                entries.forEach { destination ->
                    FloatingTabItem(
                        destination = destination,
                        selected = destination == current,
                        darkTheme = darkTheme,
                        unreadCount = unreadCount,
                        onClick = { onSelect(destination) },
                    )
                }
            }
        }
        return
    }

    var lastSelectedIndex by remember { mutableIntStateOf(0) }
    SideEffect { if (selectedIndex >= 0) lastSelectedIndex = selectedIndex }
    val position by animateFloatAsState(
        targetValue = (if (selectedIndex >= 0) selectedIndex else lastSelectedIndex).toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "glassNavIndicator",
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (current == null) 0f else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "glassNavIndicatorAlpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .glassChromeSurface(
                layers = layers,
                darkTheme = darkTheme,
                shape = GlassBottomBarShape,
                elevated = true,
                backdrop = backdrop,
                style = GlassSurfaceStyle.Navigation,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .drawBehind {
                if (indicatorAlpha <= 0.001f) return@drawBehind
                val n = tabsCount
                val gap = TabGap.toPx()
                val itemWidth = (size.width - gap * (n - 1)) / n
                val left = position * (itemWidth + gap)
                val leftPx = if (layoutDirection == LayoutDirection.Rtl) size.width - left - itemWidth else left
                val outline = GlassPillIndicatorShape.createOutline(Size(itemWidth, size.height), layoutDirection, this)
                val indicatorColor =
                    if (layers.backdropGlass) {
                        (if (darkTheme) Color.White else Color.Black).copy(alpha = (if (darkTheme) 0.14f else 0.08f) * indicatorAlpha)
                    } else {
                        scheme.secondaryContainer.copy(alpha = (if (darkTheme) 0.56f else 0.68f) * indicatorAlpha)
                    }
                translate(left = leftPx) {
                    drawOutline(outline = outline, color = indicatorColor)
                }
            }
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TabGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showRestoredActions) {
            FloatingTabItem(TopLevelDestination.HOME, current == TopLevelDestination.HOME, darkTheme, unreadCount, showLabel = false, iconSize = iconSize) { onSelect(TopLevelDestination.HOME) }
            FloatingActionItem(Icons.Filled.Search, Res.string.action_search, darkTheme, onSearch, showLabel = false, iconSize = iconSize)
            FloatingTabItem(TopLevelDestination.NOTIFICATIONS, current == TopLevelDestination.NOTIFICATIONS, darkTheme, unreadCount, showLabel = false, iconSize = iconSize) { onSelect(TopLevelDestination.NOTIFICATIONS) }
            FloatingActionItem(Icons.Filled.Edit, Res.string.action_create_post, darkTheme, onCreatePost, showLabel = false, iconSize = iconSize)
            FloatingTabItem(
                TopLevelDestination.PROFILE,
                current == TopLevelDestination.PROFILE,
                darkTheme,
                unreadCount,
                showLabel = false,
                iconSize = iconSize,
                avatarUrl = profileAvatarUrl.takeIf { profileName != null },
                avatarName = profileName,
            ) { onSelect(TopLevelDestination.PROFILE) }
        } else {
            entries.forEach { destination ->
                FloatingTabItem(
                    destination = destination,
                    selected = destination == current,
                    darkTheme = darkTheme,
                    unreadCount = unreadCount,
                    onClick = { onSelect(destination) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.FloatingTabItem(
    destination: TopLevelDestination,
    selected: Boolean,
    darkTheme: Boolean,
    unreadCount: Int,
    showLabel: Boolean = true,
    avatarUrl: String? = null,
    avatarName: String? = null,
    iconSize: Dp = GlassNavigationIconSize,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dropletScale = LocalLiquidGlassTabScale.current
    val inactiveColor = scheme.onSurface.copy(alpha = if (darkTheme) 0.72f else 0.68f)
    val contentColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else inactiveColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "glassNavTabContent",
    )
    val label = stringResource(destination.label)

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                val s = dropletScale()
                scaleX = s
                scaleY = s
            }
            .clip(GlassPillIndicatorShape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .then(if (showLabel) Modifier else Modifier.semantics { contentDescription = label }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        BadgedBox(
            badge = {
                if (destination == TopLevelDestination.NOTIFICATIONS && unreadCount > 0) {
                    Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                }
            },
        ) {
            if (destination == TopLevelDestination.PROFILE && avatarName != null) {
                UserAvatar(url = avatarUrl, name = avatarName, size = iconSize)
            } else {
                PlazaIcon(
                    imageVector = if (selected) destination.selectedIcon else destination.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        if (showLabel) {
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RowScope.FloatingActionItem(
    icon: ImageVector,
    labelResource: StringResource,
    darkTheme: Boolean,
    onClick: () -> Unit,
    showLabel: Boolean = true,
    iconSize: Dp = GlassNavigationIconSize,
) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = scheme.onSurface.copy(alpha = if (darkTheme) 0.72f else 0.68f)
    val label = stringResource(labelResource)
    val dropletScale = LocalLiquidGlassTabScale.current

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                val scale = dropletScale()
                scaleX = scale
                scaleY = scale
            }
            .clip(GlassPillIndicatorShape)
            .selectable(
                selected = false,
                role = Role.Button,
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .then(if (showLabel) Modifier else Modifier.semantics { contentDescription = label }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        PlazaIcon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(iconSize))
        if (showLabel) {
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}
