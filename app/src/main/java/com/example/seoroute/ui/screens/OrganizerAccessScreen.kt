package com.example.seoroute.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seoroute.model.AdminAgencyItem
import com.example.seoroute.network.ApiUserDto
import com.example.seoroute.network.SeoRouteApiClient
import com.example.seoroute.ui.theme.SeoBackground
import com.example.seoroute.ui.theme.SeoBorder
import com.example.seoroute.ui.theme.SeoPrimary
import com.example.seoroute.ui.theme.SeoPrimaryLight
import com.example.seoroute.ui.theme.SeoSurface
import com.example.seoroute.ui.theme.SeoTextPrimary
import com.example.seoroute.ui.theme.SeoTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MIN_SEARCH_CHARS = 2
private val ErrorRed = Color(0xFFB91C1C)

/**
 * Admin page to give or take organizer access for one agency.
 * Assign: search every account by part of an email or name (server-side, 20 per page).
 * Remove: lists the agency's current organizers. Every change is confirmed first, and the server
 * refuses to move someone who already belongs to another agency.
 */
@Composable
fun OrganizerAccessScreen(
    agency: AdminAgencyItem,
    removingAccess: Boolean,
    onBack: () -> Unit,
    onSaved: (email: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val users = remember { mutableStateListOf<ApiUserDto>() }
    var nextPage by remember { mutableStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmUser by remember { mutableStateOf<ApiUserDto?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val trimmed = query.trim()
    val canSearch = removingAccess || trimmed.length >= MIN_SEARCH_CHARS

    BackHandler(enabled = !saving) { onBack() }

    suspend fun loadPage(page: Int, searchText: String) {
        loading = true
        error = null
        SeoRouteApiClient.fetchAdminUsers(
            query = searchText.takeIf { it.length >= MIN_SEARCH_CHARS },
            role = if (removingAccess) "organizer" else null,
            organizerId = if (removingAccess) agency.id else null,
            page = page
        ).onSuccess { result ->
            // Ignore a late answer for text the admin has already changed.
            if (searchText != query.trim()) return@onSuccess
            if (page == 1) users.clear()
            users += result.users
            nextPage = page + 1
            hasMore = result.hasMore
        }.onFailure { error = it.message ?: "Could not load accounts." }
        loading = false
    }

    // Search as the admin types, 300 ms after the last key.
    LaunchedEffect(trimmed, removingAccess) {
        users.clear()
        hasMore = false
        if (!canSearch) return@LaunchedEffect
        delay(300)
        loadPage(1, trimmed)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SeoBackground)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(enabled = !saving) { onBack() },
                shape = CircleShape,
                color = SeoSurface,
                border = BorderStroke(1.dp, SeoBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("←", color = SeoTextPrimary, fontSize = 18.sp)
                }
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column {
                Text(
                    text = if (removingAccess) "Remove organizer access" else "Assign organizer",
                    color = SeoTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(text = agency.name, color = SeoTextSecondary, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { if (!saving) query = it.take(100) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(if (removingAccess) "Filter by email or name" else "Search email or name") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (removingAccess) "Current organizers of ${agency.name}."
            else "People must have signed in to SeoRoute once. Type at least $MIN_SEARCH_CHARS characters.",
            color = SeoTextSecondary,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(users, key = { it.id }) { user ->
                val blockReason = blockReason(user, agency, removingAccess)
                UserRow(
                    user = user,
                    note = blockReason,
                    enabled = blockReason == null && !saving,
                    onClick = { confirmUser = user }
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when {
                        loading -> Text("Searching…", color = SeoTextSecondary, fontSize = 12.sp)
                        error != null -> Text(error.orEmpty(), color = ErrorRed, fontSize = 12.sp)
                        hasMore -> TextButton(onClick = { scope.launch { loadPage(nextPage, trimmed) } }) {
                            Text("Load more")
                        }
                        canSearch && users.isEmpty() -> Text(
                            if (removingAccess) "No organizers found." else "No accounts match \"$trimmed\".",
                            color = SeoTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    confirmUser?.let { user ->
        val account = "${user.name.ifBlank { user.email }} (${user.email})"
        AlertDialog(
            onDismissRequest = { if (!saving) confirmUser = null },
            title = { Text(if (removingAccess) "Remove access?" else "Assign organizer?") },
            text = {
                Text(
                    if (removingAccess) "Remove $account from ${agency.name}? Their role changes to attendee."
                    else "Make $account an organizer for ${agency.name}? Current role: ${roleLabel(user.role)}."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val result = if (removingAccess) {
                                SeoRouteApiClient.removeOrganizerAccess(user.id)
                            } else {
                                SeoRouteApiClient.assignOrganizerUser(user.id, agency.id)
                            }
                            saving = false
                            confirmUser = null
                            result.onSuccess { onSaved(user.email) }
                                .onFailure { error = it.message ?: "Could not update organizer access." }
                        }
                    }
                ) { Text(if (saving) "Working…" else if (removingAccess) "Remove" else "Assign") }
            },
            dismissButton = {
                TextButton(enabled = !saving, onClick = { confirmUser = null }) { Text("Cancel") }
            }
        )
    }
}

/** Why this account can't be picked, or null when it can. The server checks the same rules. */
private fun blockReason(user: ApiUserDto, agency: AdminAgencyItem, removingAccess: Boolean): String? = when {
    removingAccess -> null
    user.role.equals("admin", ignoreCase = true) -> "Platform admin"
    !user.isActive -> "Account disabled"
    user.organizerId != null && user.organizerId != agency.id -> "Belongs to another agency. Remove their access there first."
    user.role.equals("organizer", ignoreCase = true) -> "Already an organizer here"
    else -> null
}

@Composable
private fun UserRow(
    user: ApiUserDto,
    note: String?,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (note == null) 1f else 0.55f)
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = SeoSurface,
        border = BorderStroke(1.dp, SeoBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.name.ifBlank { user.email },
                    color = SeoTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = user.email,
                    color = SeoTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                note?.let { Text(it, color = ErrorRed, fontSize = 11.sp) }
            }
            Spacer(modifier = Modifier.size(8.dp))
            Box(
                modifier = Modifier
                    .background(SeoPrimaryLight, RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(roleLabel(user.role), color = SeoPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
