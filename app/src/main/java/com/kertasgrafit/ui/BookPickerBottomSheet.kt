package com.kertasgrafit.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kertasgrafit.R
import com.kertasgrafit.ui.theme.EspressoSheetBg
import com.kertasgrafit.ui.theme.SheetScrim
import kotlinx.coroutines.launch

data class SheetOption(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val swatchColor: Color? = null
)

val BOOK_OPTIONS = listOf(
    SheetOption("spiral", R.string.book_spiral_name, R.string.book_spiral_desc),
    SheetOption("leather", R.string.book_leather_name, R.string.book_leather_desc),
    SheetOption("sketchbook", R.string.book_sketchbook_name, R.string.book_sketchbook_desc),
    SheetOption("pocket", R.string.book_pocket_name, R.string.book_pocket_desc)
)

val PAPER_OPTIONS = listOf(
    SheetOption("lined", R.string.paper_lined_name, R.string.paper_lined_desc),
    SheetOption("grid", R.string.paper_grid_name, R.string.paper_grid_desc),
    SheetOption("dot", R.string.paper_dot_name, R.string.paper_dot_desc),
    SheetOption("blank", R.string.paper_blank_name, R.string.paper_blank_desc)
)

val TONE_OPTIONS = listOf(
    SheetOption("cream", R.string.tone_cream_name, R.string.tone_cream_desc, swatchColor = Color(0xFFF3EBD6)),
    SheetOption("white", R.string.tone_white_name, R.string.tone_white_desc, swatchColor = Color(0xFFFAF9F5))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookPickerBottomSheet(
    selectedBook: String,
    selectedPaper: String,
    selectedTone: String,
    onSelectBook: (String) -> Unit,
    onSelectPaper: (String) -> Unit,
    onSelectTone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val dismissWithAnimation: ((() -> Unit)?) -> Unit = { after ->
        scope.launch {
            sheetState.hide()
        }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                onDismiss()
                after?.invoke()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 680.dp,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        containerColor = EspressoSheetBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = SheetScrim,
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f))
            )
        },
        modifier = Modifier
            .statusBarsPadding()
            .testTag("native_book_picker_sheet")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(EspressoSheetBg)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
        ) {
            val useTwoColumns = maxWidth >= 520.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FilledTonalIconButton(
                        onClick = { dismissWithAnimation(null) },
                        shape = RoundedCornerShape(8.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.testTag("close_book_picker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.sheet_close_cd),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    ExpressiveOptionSection(
                        title = stringResource(R.string.section_book_type),
                        options = BOOK_OPTIONS,
                        selectedId = selectedBook,
                        twoColumns = useTwoColumns,
                        onSelect = { id ->
                            dismissWithAnimation { onSelectBook(id) }
                        }
                    )
                    ExpressiveOptionSection(
                        title = stringResource(R.string.section_paper_pattern),
                        options = PAPER_OPTIONS,
                        selectedId = selectedPaper,
                        twoColumns = useTwoColumns,
                        onSelect = { id ->
                            dismissWithAnimation { onSelectPaper(id) }
                        }
                    )
                    ExpressiveOptionSection(
                        title = stringResource(R.string.section_paper_tone),
                        options = TONE_OPTIONS,
                        selectedId = selectedTone,
                        twoColumns = useTwoColumns,
                        onSelect = { id ->
                            dismissWithAnimation { onSelectTone(id) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveOptionSection(
    title: String,
    options: List<SheetOption>,
    selectedId: String,
    twoColumns: Boolean,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp)
        )

        if (twoColumns) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { option ->
                            ExpressiveOptionCard(
                                option = option,
                                selected = option.id == selectedId,
                                onClick = { onSelect(option.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.forEach { option ->
                    ExpressiveOptionCard(
                        option = option,
                        selected = option.id == selectedId,
                        onClick = { onSelect(option.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveOptionCard(
    option: SheetOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val cardCorner = if (selected) 7.dp else 6.dp
    val leadingCorner = if (selected) 7.dp else 5.dp
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val badgeBg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.24f)

    val shape = RoundedCornerShape(cardCorner)

    Surface(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .testTag("picker_option_${option.id}"),
        shape = shape,
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (option.swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(leadingCorner))
                        .background(option.swatchColor)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(leadingCorner)
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(leadingCorner))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = optionMaterialIcon(option.id),
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(option.titleRes),
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(option.descRes),
                    fontSize = 12.sp,
                    color = contentColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun optionMaterialIcon(optionId: String): ImageVector = when (optionId) {
    "spiral" -> Icons.Default.Book
    "leather" -> Icons.AutoMirrored.Filled.MenuBook
    "sketchbook" -> Icons.Default.Brush
    "pocket" -> Icons.AutoMirrored.Filled.StickyNote2
    "lined" -> Icons.AutoMirrored.Filled.FormatAlignLeft
    "grid" -> Icons.Default.GridOn
    "dot" -> Icons.Default.Apps
    else -> Icons.Default.CropPortrait
}
