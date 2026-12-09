package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraMotion
import com.example.model.StoryboardDraft
import com.example.model.StoryboardScene
import com.example.ui.components.SampleAiNoticeBanner
import com.example.ui.theme.CineTeal
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.RenderUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryboardScreen(
    draft: StoryboardDraft?,
    regeneratingSceneId: String?,
    renderUiState: RenderUiState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onNarrationChange: (String, String) -> Unit,
    onCaptionChange: (String, String) -> Unit,
    onMotionChange: (String, CameraMotion) -> Unit,
    onDurationChange: (String, Int) -> Unit,
    onRegenerateScene: (String) -> Unit,
    onRemoveScene: (String) -> Unit,
    onAddScene: () -> Unit,
    onRenderMp4: () -> Unit,
    onResetRenderError: () -> Unit
) {
    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Storyboard Director",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        if (draft != null) {
                            Text(
                                text = "${draft.style.displayName} • ${draft.aspectRatio.shortTag} • ${draft.totalDurationSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = CinemaGold
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("storyboard_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBg)
            )
        }
    ) { innerPadding ->
        if (draft == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No active storyboard. Start in Studio.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (draft.isSampleAi) {
                        item {
                            SampleAiNoticeBanner(compact = true)
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = onTitleChange,
                            label = { Text("Video Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CinemaAmber,
                                unfocusedBorderColor = StudioSurfaceBorder,
                                focusedContainerColor = StudioSurface,
                                unfocusedContainerColor = StudioSurface,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }

                    items(draft.scenes, key = { it.id }) { scene ->
                        SceneEditorCard(
                            scene = scene,
                            previewRatio = draft.aspectRatio.previewRatio,
                            isRegenerating = regeneratingSceneId == scene.id,
                            canDelete = draft.scenes.size > 1,
                            onNarrationChange = { onNarrationChange(scene.id, it) },
                            onCaptionChange = { onCaptionChange(scene.id, it) },
                            onMotionChange = { onMotionChange(scene.id, it) },
                            onDurationChange = { onDurationChange(scene.id, it) },
                            onRegenerateVisual = { onRegenerateScene(scene.id) },
                            onRemove = { onRemoveScene(scene.id) }
                        )
                    }

                    item {
                        OutlinedButton(
                            onClick = onAddScene,
                            enabled = regeneratingSceneId == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_scene_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StudioSurfaceBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = CinemaGold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.cta_add_scene),
                                color = CinemaGold
                            )
                        }
                    }
                }

                // Bottom Render Bar
                Surface(
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioSurfaceBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (renderUiState is RenderUiState.Error) {
                            Text(
                                text = renderUiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.clickable { onResetRenderError() }
                            )
                        }
                        Button(
                            onClick = onRenderMp4,
                            enabled = renderUiState !is RenderUiState.Rendering,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("render_mp4_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinemaAmber,
                                contentColor = Color(0xFF140904)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${stringResource(R.string.cta_render_video)} (${draft.totalDurationSeconds}s)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            // Full-screen translucent rendering progress overlay
            if (renderUiState is RenderUiState.Rendering) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 380.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CinemaAmber,
                                trackColor = StudioSurfaceElevated
                            )
                            Text(
                                text = "Forging MP4 Video",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = renderUiState.stage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            LinearProgressIndicator(
                                progress = { renderUiState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = CinemaAmber,
                                trackColor = StudioSurfaceElevated
                            )
                            Text(
                                text = "${(renderUiState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = CinemaGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneEditorCard(
    scene: StoryboardScene,
    previewRatio: Float,
    isRegenerating: Boolean,
    canDelete: Boolean,
    onNarrationChange: (String) -> Unit,
    onCaptionChange: (String) -> Unit,
    onMotionChange: (CameraMotion) -> Unit,
    onDurationChange: (Int) -> Unit,
    onRegenerateVisual: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioSurfaceBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CinemaAmber.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "SCENE ${scene.index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CinemaGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Duration steppers
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioSurfaceElevated
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "−",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier
                                    .clickable { onDurationChange(scene.durationSeconds - 1) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            Text(
                                text = "${scene.durationSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = CineTeal,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier
                                    .clickable { onDurationChange(scene.durationSeconds + 1) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (canDelete) {
                        IconButton(onClick = onRemove) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove scene",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            // Visual Frame Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioSurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val framePath = scene.frameImagePath
                if (!framePath.isNullOrBlank() && File(framePath).exists()) {
                    AsyncImage(
                        model = File(framePath),
                        contentDescription = "Scene ${scene.index + 1} visual frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(previewRatio.coerceIn(0.56f, 1.8f))
                            .fillMaxSize()
                    )
                }
                if (isRegenerating) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianBg.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CinemaAmber)
                    }
                }

                OutlinedButton(
                    onClick = onRegenerateVisual,
                    enabled = !isRegenerating,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = CinemaGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New Frame",
                        style = MaterialTheme.typography.labelSmall,
                        color = CinemaGold
                    )
                }
            }

            OutlinedTextField(
                value = scene.narration,
                onValueChange = onNarrationChange,
                label = { Text("Voiceover Narration") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaAmber,
                    unfocusedBorderColor = StudioSurfaceBorder,
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurfaceElevated,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            OutlinedTextField(
                value = scene.caption,
                onValueChange = onCaptionChange,
                label = { Text("On-Screen Caption") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaAmber,
                    unfocusedBorderColor = StudioSurfaceBorder,
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurfaceElevated,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            // Camera Motion Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraMotion.entries.forEach { motion ->
                    val selected = scene.cameraMotion == motion
                    FilterChip(
                        selected = selected,
                        onClick = { onMotionChange(motion) },
                        label = {
                            Text(
                                text = motion.label,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CinemaAmber.copy(alpha = 0.22f),
                            selectedLabelColor = CinemaGold,
                            containerColor = StudioSurfaceElevated,
                            labelColor = TextSecondary
                        )
                    )
                }
            }
        }
    }
}
