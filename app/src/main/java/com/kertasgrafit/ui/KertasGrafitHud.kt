package com.kertasgrafit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Light
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kertasgrafit.R
import com.kertasgrafit.engine.BookMath
import com.kertasgrafit.model.AppUiState
import com.kertasgrafit.model.PENCIL_SWATCHES
import com.kertasgrafit.model.PageMode
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import com.kertasgrafit.ui.theme.AmberLampActive
import com.kertasgrafit.ui.theme.AmberToggleBg
import com.kertasgrafit.ui.theme.AmberToggleBorder
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun KertasGrafitHud(
    state: AppUiState,
    vm: MainViewModel,
    modifier: Modifier = Modifier
) {
    val bookLabel = BookMath.BOOK_SPECS[state.bookType]?.label ?: "Jurnal Kulit"

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val wideLayout = maxWidth >= 680.dp
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val cornerMarginPx = with(density) { 12.dp.toPx() }
        val cornerBtnSizePx = with(density) { 48.dp.toPx() }
        var topChromeHeightPx by remember { mutableIntStateOf(0) }

        // Dismiss open popovers when tapping backdrop
        if (state.showToolPopover || state.showCamPopover) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = vm::dismissPopovers
                    )
            )
        }

        // Projected corner < / > buttons anchored to book corners
        if (state.isOpen && !state.zenMode && state.cornerNav.valid) {
            val prevX = (state.cornerNav.prevX - cornerBtnSizePx * 0.5f)
                .coerceIn(cornerMarginPx, (widthPx - cornerBtnSizePx - cornerMarginPx).coerceAtLeast(cornerMarginPx))
            val prevY = (state.cornerNav.prevY - cornerBtnSizePx - 8f)
                .coerceIn(cornerMarginPx, (heightPx - cornerBtnSizePx - cornerMarginPx).coerceAtLeast(cornerMarginPx))
            val nextX = (state.cornerNav.nextX - cornerBtnSizePx * 0.5f)
                .coerceIn(cornerMarginPx, (widthPx - cornerBtnSizePx - cornerMarginPx).coerceAtLeast(cornerMarginPx))
            val nextY = (state.cornerNav.nextY - cornerBtnSizePx - 8f)
                .coerceIn(cornerMarginPx, (heightPx - cornerBtnSizePx - cornerMarginPx).coerceAtLeast(cornerMarginPx))

            CornerFlipButton(
                icon = Icons.Default.ChevronLeft,
                contentDesc = stringResource(R.string.action_prev_page),
                enabled = state.canFlipPrev,
                onClick = { vm.flipPage(-1) },
                modifier = Modifier
                    .offset { IntOffset(prevX.roundToInt(), prevY.roundToInt()) }
                    .testTag("corner_prev_page")
            )
            CornerFlipButton(
                icon = Icons.Default.ChevronRight,
                contentDesc = stringResource(R.string.action_next_page),
                enabled = state.canFlipNext,
                onClick = { vm.flipPage(1) },
                modifier = Modifier
                    .offset { IntOffset(nextX.roundToInt(), nextY.roundToInt()) }
                    .testTag("corner_next_page")
            )
        }

        // Top HUD Column (Top Bar + Floating Toolbar + Popovers)
        AnimatedVisibility(
            visible = !state.zenMode,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { topChromeHeightPx = it.height },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // Top Row: Brand cluster + Actions cluster
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudPillSurface(
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_app_bookmark),
                                contentDescription = stringResource(R.string.app_name),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.brand_name),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (wideLayout) {
                                VerticalPillDivider()
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = bookLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Text(
                                    text = "${state.paperType.label} · ${state.paperTone.label}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    HudPillSurface {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            HudTonalAction(
                                icon = if (state.isOpen) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.Book,
                                label = stringResource(if (state.isOpen) R.string.action_close_book else R.string.action_open_book),
                                selected = !state.isOpen,
                                onClick = vm::toggleBookOpen,
                                showLabel = wideLayout,
                                modifier = Modifier.testTag("toggle_book_button")
                            )
                            HudIconBtn(
                                icon = if (state.timeOfDay == TimeOfDay.NIGHT) Icons.Default.DarkMode else Icons.Default.SettingsBrightness,
                                contentDesc = stringResource(R.string.action_camera_menu),
                                selected = state.showCamPopover || state.deskLampOn,
                                onClick = vm::toggleCamPopover,
                                modifier = Modifier.testTag("cam_menu_button")
                            )
                            HudIconBtn(
                                icon = if (state.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDesc = stringResource(R.string.action_mute_toggle),
                                selected = state.muted,
                                onClick = vm::toggleMute,
                                modifier = Modifier.testTag("mute_button")
                            )
                            HudIconBtn(
                                icon = Icons.Default.VisibilityOff,
                                contentDesc = stringResource(R.string.action_hide_ui),
                                selected = false,
                                onClick = vm::toggleZenMode,
                                modifier = Modifier.testTag("zen_hide_button")
                            )
                        }
                    }
                }

                // Main Docked Floating Toolbar
                HudPillSurface(
                    modifier = Modifier.widthIn(max = 960.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HudToolButton(
                            icon = Icons.Default.Edit,
                            label = stringResource(R.string.tool_pencil),
                            selected = state.tool == ToolType.PENCIL,
                            onClick = { vm.setTool(ToolType.PENCIL) },
                            showLabel = wideLayout,
                            modifier = Modifier.testTag("tool_pencil_button")
                        )
                        HudToolButton(
                            icon = Icons.Default.AutoFixHigh,
                            label = stringResource(R.string.tool_eraser),
                            selected = state.tool == ToolType.ERASER,
                            onClick = { vm.setTool(ToolType.ERASER) },
                            showLabel = wideLayout,
                            modifier = Modifier.testTag("tool_eraser_button")
                        )
                        HudToolButton(
                            icon = Icons.Default.PhotoCamera,
                            label = stringResource(R.string.tool_camera),
                            selected = state.tool == ToolType.CAMERA,
                            onClick = { vm.setTool(ToolType.CAMERA) },
                            showLabel = wideLayout,
                            modifier = Modifier.testTag("tool_camera_button")
                        )

                        // Color Dot + Grade + Tool Popover trigger
                        Surface(
                            onClick = vm::toggleToolPopover,
                            shape = RoundedCornerShape(7.dp),
                            color = if (state.showToolPopover) AmberToggleBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (state.showToolPopover) AmberToggleBorder else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .testTag("tool_settings_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(state.pencilColorArgb))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.72f), CircleShape)
                                )
                                Text(
                                    text = if (state.tool == ToolType.ERASER) "${state.brushSize.toInt()}" else state.pencilGrade.id,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = stringResource(R.string.tool_settings),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Toggle 3D Pencil visibility
                        HudToolButton(
                            icon = if (state.showHandPencil) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            label = stringResource(R.string.tool_3d_pencil),
                            selected = state.showHandPencil,
                            useSubtleActive = true,
                            onClick = vm::toggleHandPencil,
                            showLabel = wideLayout,
                            modifier = Modifier.testTag("toggle_3d_pencil_button")
                        )

                        VerticalPillDivider()

                        // Page mode toggle + counter
                        HudToolButton(
                            icon = if (state.pageMode == PageMode.DOUBLE) Icons.AutoMirrored.Filled.ChromeReaderMode else Icons.Default.Description,
                            label = stringResource(if (state.pageMode == PageMode.DOUBLE) R.string.mode_double_page else R.string.mode_single_page),
                            selected = false,
                            onClick = vm::togglePageMode,
                            showLabel = true,
                            modifier = Modifier.testTag("page_mode_button")
                        )
                        Text(
                            text = state.pageCounterText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )

                        VerticalPillDivider()

                        HudIconBtn(
                            icon = Icons.AutoMirrored.Filled.Undo,
                            contentDesc = stringResource(R.string.action_undo),
                            selected = false,
                            onClick = vm::undo,
                            modifier = Modifier.testTag("undo_button")
                        )
                        HudIconBtn(
                            icon = Icons.Default.DeleteOutline,
                            contentDesc = stringResource(R.string.action_clear_page),
                            selected = false,
                            tint = MaterialTheme.colorScheme.error,
                            onClick = vm::clearActivePage,
                            modifier = Modifier.testTag("clear_page_button")
                        )

                        // Book & Paper Picker Primary CTA
                        Surface(
                            onClick = vm::openBookPicker,
                            shape = RoundedCornerShape(7.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .testTag("customize_book_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CollectionsBookmark,
                                    contentDescription = if (wideLayout) null else stringResource(R.string.action_customize),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_customize),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                }

                // Tool Popover (centered under toolbar)
                AnimatedVisibility(
                    visible = state.showToolPopover,
                    enter = fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.96f),
                    exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.96f)
                ) {
                    ToolSettingsPopover(state = state, vm = vm)
                }
            }
        }

        // Camera / Environment Vertical Popover (right side directly below top bar & toolbar)
        AnimatedVisibility(
            visible = !state.zenMode && state.showCamPopover,
            enter = fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.96f),
            exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 12.dp)
                .offset { IntOffset(0, topChromeHeightPx) }
        ) {
            CameraEnvironmentPopover(state = state, vm = vm)
        }

        // Zen Restore Button
        AnimatedVisibility(
            visible = state.zenMode,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
        ) {
            Surface(
                onClick = vm::toggleZenMode,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("zen_restore_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.action_show_ui),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_show_ui),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Bottom Animated Toast
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, AmberToggleBorder),
                shadowElevation = 8.dp
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun HudPillSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
private fun VerticalPillDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun HudIconBtn(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean,
    tint: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) AmberToggleBg else Color.Transparent
    val fg = tint ?: if (selected) AmberLampActive else MaterialTheme.colorScheme.onSurface
    val btnShape = RoundedCornerShape(7.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(btnShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(btnShape)
                .background(bg)
                .then(
                    if (selected) Modifier.border(1.dp, AmberToggleBorder, btnShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = contentDesc, tint = fg, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun HudTonalAction(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    showLabel: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(38.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = if (showLabel) 12.dp else 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (showLabel) null else label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp)
            )
            if (showLabel) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun HudToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    useSubtleActive: Boolean = false,
    onClick: () -> Unit,
    showLabel: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = when {
        selected && useSubtleActive -> AmberToggleBg
        selected -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val fg = when {
        selected && useSubtleActive -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = bg,
        border = if (selected && useSubtleActive) BorderStroke(1.dp, AmberToggleBorder) else null,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = if (showLabel) 11.dp else 10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = if (showLabel) null else label, tint = fg, modifier = Modifier.size(18.dp))
            if (showLabel) {
                Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CornerFlipButton(
    icon: ImageVector,
    contentDesc: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val btnShape = RoundedCornerShape(7.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(btnShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = btnShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 0.92f else 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = if (enabled) 6.dp else 0.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolSettingsPopover(state: AppUiState, vm: MainViewModel) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 3.dp,
        modifier = Modifier.widthIn(max = 420.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.tool != ToolType.ERASER) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.label_graphite),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(54.dp)
                    )
                    PencilGrade.entries.forEach { grade ->
                        val active = state.pencilGrade == grade
                        Surface(
                            onClick = { vm.setPencilGrade(grade) },
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .weight(1f)
                                .testTag("grade_${grade.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = grade.id,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PENCIL_SWATCHES.forEach { swatch ->
                        val active = state.pencilColorArgb == swatch.argb
                        val swatchShape = if (active) RoundedCornerShape(7.dp) else CircleShape
                        val interactionSource = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .weight(1f)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null
                                ) { vm.setPencilSwatch(swatch) }
                                .testTag("swatch_${swatch.hex}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (active) 28.dp else 24.dp)
                                    .clip(swatchShape)
                                    .background(swatch.color)
                                    .indication(interactionSource, ripple(bounded = true))
                                    .border(
                                        width = if (active) 2.5.dp else 1.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                        shape = swatchShape
                                    )
                            )
                        }
                    }
                }
            }

            var sliderValue by remember(state.brushSize) { mutableFloatStateOf(state.brushSize) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.label_size),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(54.dp)
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { v ->
                        sliderValue = v
                        vm.setBrushSizeLive(v)
                    },
                    onValueChangeFinished = {
                        vm.commitBrushSize(sliderValue)
                    },
                    valueRange = 2.0f..18.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("brush_size_slider")
                )
                Text(
                    text = String.format(Locale.US, "%.1f", sliderValue),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(34.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraEnvironmentPopover(state: AppUiState, vm: MainViewModel) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HudIconBtn(
                icon = Icons.Default.LightMode,
                contentDesc = stringResource(R.string.action_day_mode),
                selected = state.timeOfDay == TimeOfDay.DAY,
                onClick = { vm.setTimeOfDay(TimeOfDay.DAY) },
                modifier = Modifier.testTag("cam_day_item")
            )
            HudIconBtn(
                icon = Icons.Default.DarkMode,
                contentDesc = stringResource(R.string.action_night_mode),
                selected = state.timeOfDay == TimeOfDay.NIGHT,
                onClick = { vm.setTimeOfDay(TimeOfDay.NIGHT) },
                modifier = Modifier.testTag("cam_night_item")
            )
            HudIconBtn(
                icon = Icons.Default.VerticalAlignBottom,
                contentDesc = stringResource(R.string.action_top_down_camera),
                selected = false,
                onClick = vm::resetCameraTopDown,
                modifier = Modifier.testTag("cam_top_down_item")
            )
            HudIconBtn(
                icon = Icons.Default.CenterFocusStrong,
                contentDesc = stringResource(R.string.action_reset_camera),
                selected = false,
                onClick = vm::resetCamera,
                modifier = Modifier.testTag("cam_reset_item")
            )
            HudIconBtn(
                icon = Icons.Default.Window,
                contentDesc = stringResource(R.string.action_toggle_window),
                selected = state.windowOpen,
                onClick = vm::toggleWindowOpen,
                modifier = Modifier.testTag("cam_window_item")
            )
            HudIconBtn(
                icon = Icons.Default.WaterDrop,
                contentDesc = stringResource(R.string.action_toggle_ambient),
                selected = state.ambientEnabled,
                onClick = vm::toggleAmbient,
                modifier = Modifier.testTag("cam_ambient_item")
            )
            HudIconBtn(
                icon = Icons.Default.Light,
                contentDesc = stringResource(R.string.action_toggle_desk_lamp),
                selected = state.deskLampOn,
                onClick = vm::toggleDeskLamp,
                modifier = Modifier.testTag("cam_lamp_item")
            )
        }
    }
}

