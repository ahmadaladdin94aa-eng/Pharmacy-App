package dev.dotp.rx.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Screen breakpoint categories following Android / Material guidelines:
 * - [COMPACT]: width < 600 dp (phones in portrait)
 * - [MEDIUM]: width 600..839 dp (tablets, small foldables, half-screen desktop windows)
 * - [EXPANDED]: width >= 840 dp (desktop windows, large tablets in landscape)
 */
enum class WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        fun compute(widthDp: Float): WindowSizeClass = when {
            widthDp < 600f -> COMPACT
            widthDp < 840f -> MEDIUM
            else -> EXPANDED
        }

        fun compute(widthDp: Int): WindowSizeClass = compute(widthDp.toFloat())

        fun compute(width: Dp): WindowSizeClass = compute(width.value)
    }
}

val LocalWindowSizeClass = compositionLocalOf { WindowSizeClass.COMPACT }

/**
 * Computes and remembers [WindowSizeClass] inside a [BoxWithConstraintsScope].
 */
@Composable
fun BoxWithConstraintsScope.rememberWindowSizeClass(): WindowSizeClass =
    remember(maxWidth) { WindowSizeClass.compute(maxWidth) }

/**
 * Fallback composable to retrieve current [WindowSizeClass] from composition local.
 */
@Composable
fun rememberWindowSizeClass(): WindowSizeClass = LocalWindowSizeClass.current

/**
 * Navigation item specification for [AdaptiveNavScaffold].
 */
data class AdaptiveNavItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

/**
 * Multi-size-class shell scaffold:
 * - [WindowSizeClass.COMPACT]: bottom bar with floating dock
 * - [WindowSizeClass.MEDIUM]: navigation rail on the start side (80dp)
 * - [WindowSizeClass.EXPANDED]: full sidebar on the start side (240dp) with hover state and icon+label
 */
@Composable
fun AdaptiveNavScaffold(
    items: List<AdaptiveNavItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    overrideSizeClass: WindowSizeClass? = null,
    header: (@Composable () -> Unit)? = null,
    content: @Composable (WindowSizeClass) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val sizeClass = overrideSizeClass ?: rememberWindowSizeClass()
        CompositionLocalProvider(LocalWindowSizeClass provides sizeClass) {
            when (sizeClass) {
                WindowSizeClass.COMPACT -> {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        topBar = { topBar?.invoke() },
                        bottomBar = {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
                            ) {
                                FloatingDock(
                                    items = items.map { DockItem(it.key, it.label, it.icon, it.badgeCount) },
                                    selectedKey = selectedKey,
                                    onSelect = onSelect,
                                )
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            content(sizeClass)
                        }
                    }
                }

                WindowSizeClass.MEDIUM -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(80.dp)
                                .fillMaxHeight(),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = OliveElevation.flat,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(vertical = OliveSpacing.md),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                            ) {
                                header?.invoke()
                                items.forEach { item ->
                                    AdaptiveRailItem(
                                        item = item,
                                        selected = item.key == selectedKey,
                                        onSelect = onSelect,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            topBar?.invoke()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                content(sizeClass)
                            }
                        }
                    }
                }

                WindowSizeClass.EXPANDED -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(240.dp)
                                .fillMaxHeight(),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = OliveElevation.flat,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                            ) {
                                if (header != null) {
                                    header()
                                    Spacer(modifier = Modifier.height(OliveSpacing.sm))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(OliveSpacing.xs))
                                }
                                items.forEach { item ->
                                    AdaptiveSidebarItem(
                                        item = item,
                                        selected = item.key == selectedKey,
                                        onSelect = onSelect,
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            topBar?.invoke()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                content(sizeClass)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveRailItem(
    item: AdaptiveNavItem,
    selected: Boolean,
    onSelect: (String) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val language = LocalLocale.current.language

    val bg = when {
        selected -> scheme.secondaryContainer
        isHovered -> scheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    val fg = if (selected) scheme.onSecondaryContainer else scheme.onSurface

    Surface(
        onClick = { onSelect(item.key) },
        shape = OliveShapeTokens.md,
        color = bg,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(68.dp)
            .padding(OliveSpacing.xs),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (selected) scheme.primary else fg,
                    modifier = Modifier.size(20.dp),
                )
                if (item.badgeCount > 0) {
                    Surface(
                        shape = OliveShapeTokens.full,
                        color = scheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Text(
                            text = formatDigitsForLocale(item.badgeCount, language),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = scheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AdaptiveSidebarItem(
    item: AdaptiveNavItem,
    selected: Boolean,
    onSelect: (String) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val language = LocalLocale.current.language

    val bg = when {
        selected -> scheme.secondaryContainer
        isHovered -> scheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    val fg = if (selected) scheme.onSecondaryContainer else scheme.onSurface

    Surface(
        onClick = { onSelect(item.key) },
        shape = OliveShapeTokens.md,
        color = bg,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (selected) scheme.primary else fg,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.badgeCount > 0) {
                Surface(
                    shape = OliveShapeTokens.full,
                    color = if (selected) scheme.primary else scheme.surfaceVariant,
                ) {
                    Text(
                        text = formatDigitsForLocale(item.badgeCount, language),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = OliveSpacing.xs, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Centered column container for management screens on [WindowSizeClass.EXPANDED] layouts
 * with a customizable maximum width (default: 720dp).
 */
@Composable
fun AdaptiveManagementContainer(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 720.dp,
    content: @Composable () -> Unit,
) {
    val sizeClass = LocalWindowSizeClass.current
    if (sizeClass == WindowSizeClass.EXPANDED) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(modifier = Modifier.fillMaxWidth().widthIn(max = maxWidth)) {
                content()
            }
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
    }
}
