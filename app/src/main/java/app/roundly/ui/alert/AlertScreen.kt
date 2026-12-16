package app.roundly.ui.alert

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import app.roundly.R
import app.roundly.core.model.AppSettings
import app.roundly.core.model.ThemeMode
import app.roundly.ui.preview.ThemePreviews
import app.roundly.ui.theme.Motion
import app.roundly.ui.theme.RoundlyTheme
import app.roundly.ui.theme.Sizes
import app.roundly.ui.theme.Spacing

/**
 * Full-bleed, calm alert: large centred label, the time beneath, and two big buttons in the
 * thumb zone. Each queued alert crossfades in turn.
 */
@Composable
fun AlertScreen(
    state: AlertUiState,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onSnoozeFor: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            AnimatedContent(
                targetState = state,
                contentKey = { it.occurrenceId },
                transitionSpec = { fadeIn(Motion.long()) togetherWith fadeOut(Motion.medium()) },
                label = "alert-content",
            ) { s ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                ) {
                    Text(
                        text = s.label,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        text = s.time,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        text = s.detail,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (s.waiting > 0) {
                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            text = pluralStringResource(R.plurals.alert_waiting, s.waiting, s.waiting),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Button(
                    onClick = onDone,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.alertButtonHeight),
                ) { Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleLarge) }
                FilledTonalButton(
                    onClick = onSnooze,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.alertButtonHeight),
                ) {
                    Text(
                        stringResource(R.string.action_snooze_minutes, state.snoozeMinutes),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                if (!state.isTest) {
                    SnoozeChoices(
                        defaultMinutes = state.snoozeMinutes,
                        onSnoozeFor = onSnoozeFor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // Keyed on the occurrence so a half-finished hold never carries over to the
                    // next queued alert.
                    key(state.occurrenceId) {
                        HoldToDeleteButton(onDelete = onDelete, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/**
 * Quick alternative snooze lengths. The default is left out: the big Snooze button covers it.
 */
@Composable
private fun SnoozeChoices(defaultMinutes: Int, onSnoozeFor: (Int) -> Unit, modifier: Modifier = Modifier) {
    val choices = AppSettings.SNOOZE_CHOICES.filter { it != defaultMinutes && it in AppSettings.SNOOZE_RANGE }
    if (choices.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.snooze_for_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        choices.forEach { minutes ->
            val description = stringResource(R.string.cd_snooze_for, minutes)
            AssistChip(
                onClick = { onSnoozeFor(minutes) },
                label = { Text(stringResource(R.string.chip_minutes, minutes)) },
                modifier = Modifier
                    .heightIn(min = Sizes.minTouchTarget)
                    .semantics { contentDescription = description },
            )
        }
    }
}

/** How long the delete control must be held. Long enough that a stray touch never deletes. */
private const val HOLD_TO_DELETE_MS = 2_000

/**
 * A quiet, outlined control that deletes the alarm only after a continuous ~2 s hold. A fill
 * sweeps across while held; lifting or sliding off early drains it and does nothing.
 * TalkBack users get the same action as a custom long-click action.
 */
@Composable
private fun HoldToDeleteButton(onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var fired by remember { mutableStateOf(false) }

    val errorColor = MaterialTheme.colorScheme.error
    val fillColor = errorColor.copy(alpha = 0.24f)
    val shape = MaterialTheme.shapes.large
    val contentDescription = stringResource(R.string.cd_hold_to_delete)
    val a11yActionLabel = stringResource(R.string.a11y_action_delete_alarm)

    fun fire() {
        if (fired) return
        fired = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        currentOnDelete()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = Sizes.minTouchTarget)
            .clip(shape)
            .border(1.dp,errorColor.copy(alpha = 0.6f), shape)
            .drawBehind {
                drawRect(fillColor, size = Size(size.width * progress.value, size.height))
            }
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                role = Role.Button
                onLongClick(label = a11yActionLabel) {
                    fire()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (fired) return@awaitEachGesture
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val fill = scope.launch {
                        val remaining = (HOLD_TO_DELETE_MS * (1f - progress.value)).toInt()
                        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
                        fire()
                    }
                    // Track the finger until it lifts, slides off, or the hold completes.
                    while (fill.isActive) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val p = change.position
                        val outside = p.x < 0f || p.y < 0f || p.x > size.width || p.y > size.height
                        if (!change.pressed || outside) break
                        change.consume()
                    }
                    if (!fired) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f, tween(Motion.MEDIUM_MS, easing = Motion.Standard)) }
                    }
                }
            }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Text(
            text = stringResource(R.string.action_hold_to_delete),
            style = MaterialTheme.typography.titleMedium,
            color = errorColor,
        )
    }
}

@ThemePreviews
@Composable
private fun AlertScreenPreview() {
    RoundlyTheme {
        AlertScreen(
            state = AlertUiState(
                occurrenceId = "1@0",
                label = "Drink water",
                time = "12:40",
                detail = "Step 2 of 3 · alert 1 of 2",
                waiting = 1,
                ready = true,
            ),
            onDone = {},
            onSnooze = {},
            onSnoozeFor = {},
            onDelete = {},
        )
    }
}

@ThemePreviews
@Composable
private fun AlertScreenNightPreview() {
    RoundlyTheme(themeMode = ThemeMode.TRUE_DARK) {
        AlertScreen(
            state = AlertUiState(occurrenceId = "1@0", label = "Posture check", time = "02:15", detail = "Due at 02:15", ready = true),
            onDone = {},
            onSnooze = {},
            onSnoozeFor = {},
            onDelete = {},
        )
    }
}
