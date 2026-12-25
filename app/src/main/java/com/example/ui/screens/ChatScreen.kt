package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.UiState
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.LanguageMode
import com.example.domain.model.MessageRole
import com.example.ui.components.CyberAiMark
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorStatePanel
import com.example.ui.components.OfflineBanner
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.GenerationState

private val StarterPrompts = listOf(
    "Summarize my day plan clearly",
    "Habari! Eleza kwa kifupi usalama wa mtandao",
    "Help me write a clean research outline",
    "Tafsiri na ueleze maana ya Risk-to-Reward ratio",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversationsState: UiState<List<Conversation>>,
    messagesState: UiState<List<ChatMessage>>,
    selectedConversationId: String?,
    generationState: GenerationState,
    defaultLanguageMode: LanguageMode,
    isOnline: Boolean,
    onSelectConversation: (String) -> Unit,
    onCreateConversation: () -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onLanguageChange: (LanguageMode) -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val activeConversation = conversations.firstOrNull { it.id == selectedConversationId }
    val activeLanguage = activeConversation?.resolvedLanguageMode() ?: defaultLanguageMode

    var showHistorySheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var deleteTarget by remember { mutableStateOf<Conversation?>(null) }
    var showLanguageMenu by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 760.dp

        if (isWideLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                ConversationHistoryPane(
                    conversationsState = conversationsState,
                    selectedConversationId = selectedConversationId,
                    onSelect = onSelectConversation,
                    onNewChat = onCreateConversation,
                    onRenameRequest = { renameTarget = it },
                    onDeleteRequest = { deleteTarget = it },
                    modifier = Modifier
                        .width(290.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChatConversationPane(
                    activeConversation = activeConversation,
                    messagesState = messagesState,
                    generationState = generationState,
                    activeLanguage = activeLanguage,
                    isOnline = isOnline,
                    showHistoryButton = false,
                    showLanguageMenu = showLanguageMenu,
                    onToggleLanguageMenu = { showLanguageMenu = !showLanguageMenu },
                    onDismissLanguageMenu = { showLanguageMenu = false },
                    onLanguageSelect = {
                        showLanguageMenu = false
                        onLanguageChange(it)
                    },
                    onOpenHistory = {},
                    onNewChat = onCreateConversation,
                    onRenameActive = { activeConversation?.let { renameTarget = it } },
                    onSendMessage = onSendMessage,
                    onRetryMessage = onRetryMessage,
                    onStopGeneration = onStopGeneration,
                    onDismissError = onDismissError,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            ChatConversationPane(
                activeConversation = activeConversation,
                messagesState = messagesState,
                generationState = generationState,
                activeLanguage = activeLanguage,
                isOnline = isOnline,
                showHistoryButton = true,
                showLanguageMenu = showLanguageMenu,
                onToggleLanguageMenu = { showLanguageMenu = !showLanguageMenu },
                onDismissLanguageMenu = { showLanguageMenu = false },
                onLanguageSelect = {
                    showLanguageMenu = false
                    onLanguageChange(it)
                },
                onOpenHistory = { showHistorySheet = true },
                onNewChat = onCreateConversation,
                onRenameActive = { activeConversation?.let { renameTarget = it } },
                onSendMessage = onSendMessage,
                onRetryMessage = onRetryMessage,
                onStopGeneration = onStopGeneration,
                onDismissError = onDismissError,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    if (showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ConversationHistoryPane(
                conversationsState = conversationsState,
                selectedConversationId = selectedConversationId,
                onSelect = {
                    onSelectConversation(it)
                    showHistorySheet = false
                },
                onNewChat = {
                    onCreateConversation()
                    showHistorySheet = false
                },
                onRenameRequest = { renameTarget = it },
                onDeleteRequest = { deleteTarget = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp),
            )
        }
    }

    renameTarget?.let { target ->
        RenameConversationDialog(
            initialTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                onRenameConversation(target.id, newTitle)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.chat_delete_confirm_title)) },
            text = { Text(stringResource(R.string.chat_delete_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteConversation(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ChatConversationPane(
    activeConversation: Conversation?,
    messagesState: UiState<List<ChatMessage>>,
    generationState: GenerationState,
    activeLanguage: LanguageMode,
    isOnline: Boolean,
    showHistoryButton: Boolean,
    showLanguageMenu: Boolean,
    onToggleLanguageMenu: () -> Unit,
    onDismissLanguageMenu: () -> Unit,
    onLanguageSelect: (LanguageMode) -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onRenameActive: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val isBusy = generationState is GenerationState.WaitingForFirstToken ||
        generationState is GenerationState.Streaming

    LaunchedEffect(messages.size, generationState) {
        val total = messages.size + if (generationState !is GenerationState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Header bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showHistoryButton) {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier.testTag("chat_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = stringResource(R.string.chat_history),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    CyberAiMark(size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = activeConversation != null, onClick = onRenameActive),
                    ) {
                        Text(
                            text = activeConversation?.title ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isOnline) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.secondary
                                    ),
                            )
                            Text(
                                text = if (isOnline) "Personal Assistant · ${activeLanguage.shortLabel}"
                                else "Offline · Cached",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = onToggleLanguageMenu,
                            modifier = Modifier.testTag("chat_language_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Translate,
                                contentDescription = stringResource(R.string.settings_language),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = onDismissLanguageMenu,
                        ) {
                            LanguageMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (mode == activeLanguage) "✓ ${mode.label}" else mode.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    },
                                    onClick = { onLanguageSelect(mode) },
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("chat_new_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.chat_new),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        if (!isOnline) {
            OfflineBanner(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }

        // Message stream area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                messagesState is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                messagesState is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ErrorStatePanel(message = messagesState.message)
                    }
                }

                messages.isEmpty() && generationState is GenerationState.Idle -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EmptyStatePanel(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            title = stringResource(R.string.chat_empty_title),
                            subtitle = stringResource(R.string.chat_empty_subtitle),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            items(StarterPrompts) { prompt ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onSendMessage(prompt) },
                                    label = {
                                        Text(
                                            text = prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("chat_message_list"),
                    ) {
                        items(messages, key = { it.id.ifEmpty { "${it.role}_${it.content.hashCode()}" } }) { msg ->
                            MessageBubble(message = msg)
                        }

                        when (generationState) {
                            is GenerationState.WaitingForFirstToken -> {
                                item(key = "gen_loading") {
                                    AssistantStreamingBubble(
                                        text = stringResource(R.string.chat_thinking),
                                        label = "GEMINI · CONNECTING",
                                        isLoading = true,
                                    )
                                }
                            }

                            is GenerationState.Streaming -> {
                                item(key = "gen_stream") {
                                    AssistantStreamingBubble(
                                        text = generationState.partialText,
                                        label = "${generationState.modelUsed.uppercase()} · STREAMING",
                                        isLoading = false,
                                    )
                                }
                            }

                            is GenerationState.Error -> {
                                item(key = "gen_error") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ErrorStatePanel(
                                            message = generationState.message,
                                            retryLabel = stringResource(R.string.chat_retry),
                                            onRetry = { onRetryMessage(generationState.failedPrompt) },
                                        )
                                        TextButton(onClick = onDismissError) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                            }

                            is GenerationState.Idle -> Unit
                        }
                    }
                }
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_input_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (!isBusy && inputText.isNotBlank()) {
                                    val prompt = inputText
                                    inputText = ""
                                    onSendMessage(prompt)
                                }
                            },
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field"),
                    )

                    if (isBusy) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            IconButton(
                                onClick = onStopGeneration,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("chat_stop_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = stringResource(R.string.chat_stop),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    } else {
                        val canSend = inputText.isNotBlank()
                        Surface(
                            color = if (canSend) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    if (canSend) {
                                        val prompt = inputText
                                        inputText = ""
                                        onSendMessage(prompt)
                                    }
                                },
                                enabled = canSend,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("chat_send_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.chat_send),
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.resolvedRole() == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 540.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (!isUser) {
                    Text(
                        text = (message.modelName ?: "MR CYBER AI").uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

@Composable
private fun AssistantStreamingBubble(
    text: String,
    label: String,
    isLoading: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 540.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = 4.dp,
                bottomEnd = 16.dp,
            ),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = text,
                    style = if (isLoading) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    color = if (isLoading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun ConversationHistoryPane(
    conversationsState: UiState<List<Conversation>>,
    selectedConversationId: String?,
    onSelect: (String) -> Unit,
    onNewChat: () -> Unit,
    onRenameRequest: (Conversation) -> Unit,
    onDeleteRequest: (Conversation) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.chat_history),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            StatusPill(
                text = "SYNCED",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                dotColor = MaterialTheme.colorScheme.tertiary,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onNewChat,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("history_new_chat_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.AddComment,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.chat_new))
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (conversationsState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                ErrorStatePanel(message = conversationsState.message)
            }

            is UiState.Success -> {
                if (conversationsState.data.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        title = stringResource(R.string.chat_no_history),
                        subtitle = "Create a new thread to begin.",
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(conversationsState.data, key = { it.id }) { conv ->
                            val isSelected = conv.id == selectedConversationId
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(conv.id) }
                                    .testTag("conversation_item_${conv.id}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Column(modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 6.dp, end = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = conv.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { onRenameRequest(conv) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = stringResource(R.string.chat_rename),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(onClick = { onDeleteRequest(conv) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.chat_delete),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (conv.lastMessagePreview.isNotBlank()) {
                                        Text(
                                            text = conv.lastMessagePreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameConversationDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_rename_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text(stringResource(R.string.chat_rename_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
